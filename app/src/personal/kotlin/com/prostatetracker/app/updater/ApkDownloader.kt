package com.prostatetracker.app.updater

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

sealed interface DownloadOutcome {
    data class Success(
        val apkFile: File,
        val checksumContent: String,
    ) : DownloadOutcome

    data class Failure(
        val kind: AppUpdateErrorKind,
        val detail: String,
    ) : DownloadOutcome
}

class ApkDownloader(
    private val updatesDir: File,
    private val httpClient: OkHttpClient = defaultDownloadHttpClient(),
) {
    private val activeCall = AtomicReference<Call?>(null)

    fun cancelActiveDownload() {
        activeCall.getAndSet(null)?.cancel()
    }

    fun cleanupAllTemporaryFiles() {
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }
    }

    suspend fun downloadReleaseArtifacts(
        release: ValidatedReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        if (!updatesDir.exists() && !updatesDir.mkdirs()) {
            return@withContext DownloadOutcome.Failure(
                kind = AppUpdateErrorKind.DOWNLOAD_FAILED,
                detail = "Não foi possível preparar diretório privado de atualizações",
            )
        }

        // Remove arquivos de versões antigas mantendo eventual .part da mesma tag para retomada segura
        val safeTag = release.tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val partFile = File(updatesDir, "$safeTag.apk.part")
        val finalFile = File(updatesDir, "$safeTag.apk")
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.name != partFile.name && existing.name != finalFile.name) {
                runCatching { existing.delete() }
            }
        }

        // 1. Baixar SHA256SUMS.txt primeiro (pequeno, valida existência antes de trafegar o APK)
        val checksumContent = when (val checksumRes = downloadTextAsset(release.checksumDownloadUrl)) {
            is TextDownloadResult.Success -> checksumRes.text
            is TextDownloadResult.Failure -> return@withContext DownloadOutcome.Failure(
                kind = checksumRes.kind,
                detail = checksumRes.detail,
            )
        }

        if (ChecksumsParser.parseExpectedSha256(checksumContent, release.apkAssetName) == null) {
            return@withContext DownloadOutcome.Failure(
                kind = AppUpdateErrorKind.CHECKSUM_MISMATCH,
                detail = "SHA256SUMS.txt não contém entrada válida para ${release.apkAssetName}",
            )
        }

        // 2. Baixar APK com suporte a retomada segura via HTTP Range
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val resumeOffset = if (existingBytes in 1L until release.apkSizeBytes) existingBytes else 0L
        if (resumeOffset == 0L && partFile.exists()) {
            runCatching { partFile.delete() }
        }

        val requestBuilder = Request.Builder()
            .url(release.apkDownloadUrl)
            .header("User-Agent", "ProstateTracker-Android-Updater")
            .get()
        if (resumeOffset > 0L) {
            requestBuilder.header("Range", "bytes=$resumeOffset-")
        }

        val call = httpClient.newCall(requestBuilder.build())
        activeCall.set(call)

        try {
            val response = call.execute()
            response.use { res ->
                val isPartialResume = res.code == 206 && resumeOffset > 0L
                if (res.code != 200 && !isPartialResume) {
                    val kind = when (res.code) {
                        403 -> AppUpdateErrorKind.HTTP_FORBIDDEN
                        404 -> AppUpdateErrorKind.HTTP_NOT_FOUND
                        429 -> AppUpdateErrorKind.HTTP_RATE_LIMITED
                        in 500..599 -> AppUpdateErrorKind.HTTP_SERVER_ERROR
                        else -> AppUpdateErrorKind.DOWNLOAD_FAILED
                    }
                    return@withContext DownloadOutcome.Failure(
                        kind = kind,
                        detail = "Falha HTTP ${res.code} ao baixar APK",
                    )
                }

                val body = res.body ?: return@withContext DownloadOutcome.Failure(
                    kind = AppUpdateErrorKind.DOWNLOAD_INCOMPLETE,
                    detail = "Corpo vazio ao baixar APK",
                )

                val appendMode = isPartialResume
                val startingBytes = if (appendMode) resumeOffset else 0L
                val responseLength = body.contentLength()
                val expectedTotalBytes = when {
                    responseLength > 0L -> startingBytes + responseLength
                    release.apkSizeBytes > 0L -> release.apkSizeBytes
                    else -> -1L
                }

                var totalWritten = startingBytes
                onProgress(totalWritten, expectedTotalBytes.coerceAtLeast(0L))

                body.byteStream().use { input ->
                    FileOutputStream(partFile, appendMode).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            totalWritten += read
                            onProgress(totalWritten, expectedTotalBytes.coerceAtLeast(0L))
                        }
                        output.flush()
                    }
                }

                // Verifica completude real do download (evita arquivo truncado)
                if (expectedTotalBytes > 0L && totalWritten != expectedTotalBytes) {
                    runCatching { partFile.delete() }
                    return@withContext DownloadOutcome.Failure(
                        kind = AppUpdateErrorKind.DOWNLOAD_INCOMPLETE,
                        detail = "Download incompleto ($totalWritten de $expectedTotalBytes bytes)",
                    )
                }

                if (release.apkSizeBytes > 0L && partFile.length() != release.apkSizeBytes) {
                    runCatching { partFile.delete() }
                    return@withContext DownloadOutcome.Failure(
                        kind = AppUpdateErrorKind.DOWNLOAD_INCOMPLETE,
                        detail = "Tamanho do APK baixado diverge do informado pela release",
                    )
                }

                if (finalFile.exists()) {
                    runCatching { finalFile.delete() }
                }
                if (!partFile.renameTo(finalFile)) {
                    runCatching { partFile.delete() }
                    return@withContext DownloadOutcome.Failure(
                        kind = AppUpdateErrorKind.DOWNLOAD_FAILED,
                        detail = "Não foi possível finalizar arquivo de atualização",
                    )
                }

                return@withContext DownloadOutcome.Success(
                    apkFile = finalFile,
                    checksumContent = checksumContent,
                )
            }
        } catch (e: CancellationException) {
            runCatching { call.cancel() }
            runCatching { partFile.delete() }
            throw e
        } catch (e: SocketTimeoutException) {
            return@withContext DownloadOutcome.Failure(
                kind = AppUpdateErrorKind.TIMEOUT,
                detail = "Tempo esgotado durante o download da atualização",
            )
        } catch (e: IOException) {
            if (call.isCanceled()) {
                runCatching { partFile.delete() }
                throw CancellationException("Download cancelado pelo usuário")
            }
            return@withContext DownloadOutcome.Failure(
                kind = AppUpdateErrorKind.DOWNLOAD_FAILED,
                detail = "Falha de rede durante o download da atualização",
            )
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }

    private sealed interface TextDownloadResult {
        data class Success(val text: String) : TextDownloadResult
        data class Failure(val kind: AppUpdateErrorKind, val detail: String) : TextDownloadResult
    }

    private fun downloadTextAsset(url: String): TextDownloadResult {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "ProstateTracker-Android-Updater")
            .get()
            .build()
        val call = httpClient.newCall(request)
        activeCall.set(call)
        return try {
            call.execute().use { res ->
                if (!res.isSuccessful) {
                    val kind = when (res.code) {
                        403 -> AppUpdateErrorKind.HTTP_FORBIDDEN
                        404 -> AppUpdateErrorKind.HTTP_NOT_FOUND
                        429 -> AppUpdateErrorKind.HTTP_RATE_LIMITED
                        in 500..599 -> AppUpdateErrorKind.HTTP_SERVER_ERROR
                        else -> AppUpdateErrorKind.DOWNLOAD_FAILED
                    }
                    return TextDownloadResult.Failure(kind, "Falha HTTP ${res.code} ao baixar SHA256SUMS.txt")
                }
                val text = res.body?.string().orEmpty()
                if (text.isBlank()) {
                    TextDownloadResult.Failure(AppUpdateErrorKind.INVALID_RESPONSE, "SHA256SUMS.txt vazio")
                } else {
                    TextDownloadResult.Success(text)
                }
            }
        } catch (e: SocketTimeoutException) {
            TextDownloadResult.Failure(AppUpdateErrorKind.TIMEOUT, "Timeout ao baixar SHA256SUMS.txt")
        } catch (e: IOException) {
            TextDownloadResult.Failure(AppUpdateErrorKind.DOWNLOAD_FAILED, "Erro de rede ao baixar SHA256SUMS.txt")
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }

    companion object {
        fun defaultDownloadHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
