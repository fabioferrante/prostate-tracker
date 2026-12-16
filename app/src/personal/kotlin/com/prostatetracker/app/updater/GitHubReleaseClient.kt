package com.prostatetracker.app.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed interface ReleaseFetchOutcome {
    data class NotModified(val etag: String?) : ReleaseFetchOutcome
    data class UpToDate(
        val latestTag: String,
        val etag: String?,
    ) : ReleaseFetchOutcome

    data class UpdateAvailable(
        val release: ValidatedReleaseInfo,
        val etag: String?,
    ) : ReleaseFetchOutcome

    data class IgnoredNonStable(
        val reason: String,
        val etag: String?,
    ) : ReleaseFetchOutcome

    data class Failure(
        val kind: AppUpdateErrorKind,
        val detail: String,
    ) : ReleaseFetchOutcome
}

class GitHubReleaseClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val latestReleaseUrl: String = DEFAULT_LATEST_RELEASE_URL,
    private val requireHttpsAssets: Boolean = true,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    suspend fun fetchLatestRelease(
        installedVersionName: String,
        previousEtag: String? = null,
    ): ReleaseFetchOutcome = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder()
            .url(latestReleaseUrl)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "ProstateTracker-Android-Updater")
            .get()

        if (!previousEtag.isNullOrBlank()) {
            requestBuilder.header("If-None-Match", previousEtag)
        }

        val response = try {
            httpClient.newCall(requestBuilder.build()).execute()
        } catch (e: SocketTimeoutException) {
            return@withContext ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.TIMEOUT,
                detail = "Timeout ao consultar GitHub Releases",
            )
        } catch (e: UnknownHostException) {
            return@withContext ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.OFFLINE,
                detail = "Sem conexão de rede para consultar atualizações",
            )
        } catch (e: IOException) {
            return@withContext ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.OFFLINE,
                detail = "Falha de rede ao consultar atualizações",
            )
        }

        response.use { res ->
            val etag = res.header("ETag")
            when (res.code) {
                304 -> return@withContext ReleaseFetchOutcome.NotModified(etag = etag ?: previousEtag)
                403 -> {
                    val remaining = res.header("X-RateLimit-Remaining")
                    val kind = if (remaining == "0") {
                        AppUpdateErrorKind.HTTP_RATE_LIMITED
                    } else {
                        AppUpdateErrorKind.HTTP_FORBIDDEN
                    }
                    return@withContext ReleaseFetchOutcome.Failure(
                        kind = kind,
                        detail = "HTTP 403 ao consultar GitHub Releases",
                    )
                }
                404 -> return@withContext ReleaseFetchOutcome.Failure(
                    kind = AppUpdateErrorKind.HTTP_NOT_FOUND,
                    detail = "Nenhuma release pública encontrada (HTTP 404)",
                )
                429 -> return@withContext ReleaseFetchOutcome.Failure(
                    kind = AppUpdateErrorKind.HTTP_RATE_LIMITED,
                    detail = "Limite de requisições atingido (HTTP 429)",
                )
                in 500..599 -> return@withContext ReleaseFetchOutcome.Failure(
                    kind = AppUpdateErrorKind.HTTP_SERVER_ERROR,
                    detail = "Erro temporário no servidor GitHub (HTTP ${res.code})",
                )
                !in 200..299 -> return@withContext ReleaseFetchOutcome.Failure(
                    kind = AppUpdateErrorKind.INVALID_RESPONSE,
                    detail = "Resposta HTTP inesperada (${res.code})",
                )
            }

            val bodyString = res.body?.string().orEmpty()
            if (bodyString.isBlank()) {
                return@withContext ReleaseFetchOutcome.Failure(
                    kind = AppUpdateErrorKind.INVALID_RESPONSE,
                    detail = "Resposta vazia da API de releases",
                )
            }

            val dto = try {
                json.decodeFromString(GitHubReleaseDto.serializer(), bodyString)
            } catch (e: SerializationException) {
                return@withContext ReleaseFetchOutcome.Failure(
                    kind = AppUpdateErrorKind.INVALID_RESPONSE,
                    detail = "JSON inválido na resposta da API de releases",
                )
            } catch (e: IllegalArgumentException) {
                return@withContext ReleaseFetchOutcome.Failure(
                    kind = AppUpdateErrorKind.INVALID_RESPONSE,
                    detail = "Formato inválido na resposta da API de releases",
                )
            }

            return@withContext evaluateReleaseDto(
                dto = dto,
                installedVersionName = installedVersionName,
                etag = etag,
            )
        }
    }

    internal fun evaluateReleaseDto(
        dto: GitHubReleaseDto,
        installedVersionName: String,
        etag: String?,
    ): ReleaseFetchOutcome {
        val tagName = dto.tagName?.trim()
        if (tagName.isNullOrEmpty() || dto.draft == null || dto.prerelease == null || dto.assets == null) {
            return ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.INVALID_RESPONSE,
                detail = "JSON de release incompleto (campos obrigatórios ausentes)",
            )
        }

        if (dto.draft) {
            return ReleaseFetchOutcome.IgnoredNonStable(
                reason = "Release marcada como draft ignorada",
                etag = etag,
            )
        }

        if (dto.prerelease) {
            return ReleaseFetchOutcome.IgnoredNonStable(
                reason = "Release marcada como prerelease ignorada",
                etag = etag,
            )
        }

        val remoteVersion = ReleaseVersionComparator.parseStrictTag(tagName)
            ?: return ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.INVALID_RESPONSE,
                detail = "Tag fora do padrão vMAJOR.MINOR.PATCH: $tagName",
            )

        if (!ReleaseVersionComparator.isRemoteVersionNewer(installedVersionName, tagName)) {
            return ReleaseFetchOutcome.UpToDate(
                latestTag = tagName,
                etag = etag,
            )
        }

        val apkAsset = selectPersonalApkAsset(dto.assets)
            ?: return ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.MISSING_APK_ASSET,
                detail = "Nenhum APK Personal Release encontrado na release $tagName",
            )

        val checksumAsset = selectChecksumAsset(dto.assets)
            ?: return ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.MISSING_CHECKSUM_ASSET,
                detail = "Arquivo SHA256SUMS.txt ausente na release $tagName",
            )

        val apkUrl = apkAsset.browserDownloadUrl?.trim().orEmpty()
        val checksumUrl = checksumAsset.browserDownloadUrl?.trim().orEmpty()
        if (!isAllowedDownloadUrl(apkUrl) || !isAllowedDownloadUrl(checksumUrl)) {
            return ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.INVALID_RESPONSE,
                detail = "URL de download inválida ou insegura na release $tagName",
            )
        }

        val apkSize = apkAsset.size ?: 0L
        if (apkSize <= 0L) {
            return ReleaseFetchOutcome.Failure(
                kind = AppUpdateErrorKind.INVALID_RESPONSE,
                detail = "Tamanho inválido para o APK na release $tagName",
            )
        }

        return ReleaseFetchOutcome.UpdateAvailable(
            release = ValidatedReleaseInfo(
                tagName = tagName,
                semanticVersion = remoteVersion,
                releaseNotes = dto.body?.trim().orEmpty(),
                publishedAtIso = dto.publishedAt,
                apkAssetName = apkAsset.name!!.trim(),
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize,
                checksumAssetName = checksumAsset.name!!.trim(),
                checksumDownloadUrl = checksumUrl,
            ),
            etag = etag,
        )
    }

    private fun selectPersonalApkAsset(assets: List<GitHubAssetDto>): GitHubAssetDto? {
        val apks = assets.filter { asset ->
            val name = asset.name?.trim().orEmpty()
            name.endsWith(".apk", ignoreCase = true) &&
                !name.contains("storeNeutral", ignoreCase = true) &&
                !name.contains("neutral", ignoreCase = true) &&
                !name.contains("debug", ignoreCase = true)
        }
        return apks.firstOrNull { it.name.orEmpty().contains("personal", ignoreCase = true) }
            ?: apks.firstOrNull()
    }

    private fun selectChecksumAsset(assets: List<GitHubAssetDto>): GitHubAssetDto? {
        return assets.firstOrNull { asset ->
            val name = asset.name?.trim().orEmpty()
            name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                name.equals("SHA256SUMS", ignoreCase = true)
        }
    }

    private fun isAllowedDownloadUrl(url: String): Boolean {
        if (url.isBlank()) return false
        return if (requireHttpsAssets) {
            url.startsWith("https://", ignoreCase = true)
        } else {
            url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
        }
    }

    companion object {
        const val DEFAULT_LATEST_RELEASE_URL =
            "https://api.github.com/repos/fabioferrante/prostate-tracker/releases/latest"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
