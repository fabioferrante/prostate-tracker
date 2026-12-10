package com.prostatetracker.core.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Lançada quando a Google Drive API retorna HTTP `401 Unauthorized` ou `403 Forbidden`
 * (revogação externa de token ou escopo insuficiente — `TC-060`).
 */
class DriveAuthRevokedException(
    val httpCode: Int,
    message: String,
) : IOException(message)

/**
 * Lançada em falhas transitórias de rede ou HTTP `429` / `5xx` elegíveis a retry com backoff.
 */
class DriveTransientException(
    val httpCode: Int?,
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/**
 * Lançada em erros HTTP 4xx não relacionados a revogação de autenticação.
 */
class DriveApiException(
    val httpCode: Int,
    message: String,
) : IOException(message)

/**
 * Cliente REST v3 leve sobre `OkHttpClient` para o `appDataFolder` do Google Drive.
 * `baseUrl` é injetável (padrão `https://www.googleapis.com`) para permitir testes determinísticos
 * com `MockWebServer` sem rede externa.
 */
class DriveAppDataClient(
    private val okHttpClient: OkHttpClient,
    baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = defaultJson,
) {
    private val normalizedBaseUrl: String = baseUrl.trimEnd('/')

    /**
     * `GET /drive/v3/files?spaces=appDataFolder&fields=files(id,name,modifiedTime)`
     */
    suspend fun listAppDataFiles(accessToken: String): List<DriveAppDataFile> = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank()) { "accessToken must not be blank" }
        val url = "$normalizedBaseUrl/drive/v3/files?spaces=appDataFolder&fields=files(id,name,modifiedTime)"
        val request = Request.Builder()
            .url(url)
            .header(HEADER_AUTHORIZATION, "Bearer $accessToken")
            .get()
            .build()

        val bodyText = executeForString(request)
        val parsed = json.decodeFromString<DriveFileListResponse>(bodyText)
        parsed.files
    }

    /**
     * `GET /drive/v3/files/{fileId}?alt=media`
     */
    suspend fun downloadFile(accessToken: String, fileId: String): ByteArray = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank()) { "accessToken must not be blank" }
        require(fileId.isNotBlank()) { "fileId must not be blank" }
        val url = "$normalizedBaseUrl/drive/v3/files/$fileId?alt=media"
        val request = Request.Builder()
            .url(url)
            .header(HEADER_AUTHORIZATION, "Bearer $accessToken")
            .get()
            .build()

        executeForBytes(request)
    }

    /**
     * `POST /upload/drive/v3/files?uploadType=multipart` (criação) ou
     * `PATCH /upload/drive/v3/files/{existingFileId}?uploadType=multipart` (atualização atômica).
     */
    suspend fun uploadMultipartFile(
        accessToken: String,
        fileName: String,
        bytes: ByteArray,
        existingFileId: String? = null,
        mimeType: String = MIME_OCTET_STREAM,
    ): DriveAppDataFile = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank()) { "accessToken must not be blank" }
        require(fileName.isNotBlank()) { "fileName must not be blank" }

        val boundary = "pt_sync_${UUID.randomUUID().toString().replace("-", "")}"
        val metadataJson = if (existingFileId == null) {
            json.encodeToString(
                DriveCreateMetadata(
                    name = fileName,
                    parents = listOf(APP_DATA_FOLDER),
                ),
            )
        } else {
            json.encodeToString(DriveUpdateMetadata(name = fileName))
        }

        val multipartPayload = buildMultipartRelatedBody(
            boundary = boundary,
            metadataJson = metadataJson,
            contentBytes = bytes,
            mimeType = mimeType,
        )

        val requestBody = multipartPayload.toRequestBody(
            "multipart/related; boundary=$boundary".toMediaType(),
        )

        val url = if (existingFileId == null) {
            "$normalizedBaseUrl/upload/drive/v3/files?uploadType=multipart&fields=id,name,modifiedTime"
        } else {
            "$normalizedBaseUrl/upload/drive/v3/files/$existingFileId?uploadType=multipart&fields=id,name,modifiedTime"
        }

        val builder = Request.Builder()
            .url(url)
            .header(HEADER_AUTHORIZATION, "Bearer $accessToken")

        val request = if (existingFileId == null) {
            builder.post(requestBody).build()
        } else {
            builder.patch(requestBody).build()
        }

        val responseText = executeForString(request)
        json.decodeFromString<DriveAppDataFile>(responseText)
    }

    /**
     * `DELETE /drive/v3/files/{fileId}`
     */
    suspend fun deleteFile(accessToken: String, fileId: String) = withContext(Dispatchers.IO) {
        require(accessToken.isNotBlank()) { "accessToken must not be blank" }
        require(fileId.isNotBlank()) { "fileId must not be blank" }

        val url = "$normalizedBaseUrl/drive/v3/files/$fileId"
        val request = Request.Builder()
            .url(url)
            .header(HEADER_AUTHORIZATION, "Bearer $accessToken")
            .delete()
            .build()

        executeForBytes(request)
        Unit
    }

    private fun executeForString(request: Request): String =
        String(executeForBytes(request), StandardCharsets.UTF_8)

    private fun executeForBytes(request: Request): ByteArray {
        val response = try {
            okHttpClient.newCall(request).execute()
        } catch (io: IOException) {
            throw DriveTransientException(
                httpCode = null,
                message = "Network error communicating with Google Drive",
                cause = io,
            )
        }

        response.use { res ->
            val code = res.code
            val rawBytes = res.body?.bytes() ?: ByteArray(0)
            if (res.isSuccessful) {
                return rawBytes
            }
            when (code) {
                401, 403 -> throw DriveAuthRevokedException(
                    httpCode = code,
                    message = "Google Drive authorization revoked or insufficient scope (HTTP $code)",
                )
                429, in 500..599 -> throw DriveTransientException(
                    httpCode = code,
                    message = "Google Drive transient server error (HTTP $code)",
                )
                else -> throw DriveApiException(
                    httpCode = code,
                    message = "Google Drive API error (HTTP $code)",
                )
            }
        }
    }

    private fun buildMultipartRelatedBody(
        boundary: String,
        metadataJson: String,
        contentBytes: ByteArray,
        mimeType: String,
    ): ByteArray {
        val out = ByteArrayOutputStream(metadataJson.length + contentBytes.size + 256)
        fun writeAscii(text: String) {
            out.write(text.toByteArray(StandardCharsets.UTF_8))
        }
        writeAscii("--$boundary\r\n")
        writeAscii("Content-Type: application/json; charset=UTF-8\r\n\r\n")
        writeAscii(metadataJson)
        writeAscii("\r\n--$boundary\r\n")
        writeAscii("Content-Type: $mimeType\r\n\r\n")
        out.write(contentBytes)
        writeAscii("\r\n--$boundary--\r\n")
        return out.toByteArray()
    }

    @Serializable
    private data class DriveFileListResponse(
        val files: List<DriveAppDataFile> = emptyList(),
    )

    @Serializable
    private data class DriveCreateMetadata(
        val name: String,
        val parents: List<String>,
    )

    @Serializable
    private data class DriveUpdateMetadata(
        val name: String,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://www.googleapis.com"
        const val APP_DATA_FOLDER = "appDataFolder"
        const val MIME_OCTET_STREAM = "application/octet-stream"
        private const val HEADER_AUTHORIZATION = "Authorization"

        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
