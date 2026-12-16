package com.prostatetracker.app.updater

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String? = null,
    @SerialName("name")
    val name: String? = null,
    @SerialName("body")
    val body: String? = null,
    @SerialName("draft")
    val draft: Boolean? = null,
    @SerialName("prerelease")
    val prerelease: Boolean? = null,
    @SerialName("published_at")
    val publishedAt: String? = null,
    @SerialName("assets")
    val assets: List<GitHubAssetDto>? = null,
)

@Serializable
data class GitHubAssetDto(
    @SerialName("name")
    val name: String? = null,
    @SerialName("browser_download_url")
    val browserDownloadUrl: String? = null,
    @SerialName("size")
    val size: Long? = null,
    @SerialName("content_type")
    val contentType: String? = null,
)

data class ValidatedReleaseInfo(
    val tagName: String,
    val semanticVersion: SemanticVersion,
    val releaseNotes: String,
    val publishedAtIso: String?,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val checksumAssetName: String,
    val checksumDownloadUrl: String,
) {
    fun toSummary(): AvailableReleaseSummary = AvailableReleaseSummary(
        tagName = tagName,
        releaseNotes = releaseNotes,
        apkFileName = apkAssetName,
        apkSizeBytes = apkSizeBytes,
        publishedAtIso = publishedAtIso,
    )
}

/**
 * Faz o parse de `SHA256SUMS.txt` no formato padrão GNU/coreutils:
 * `<64-hex>  <filename>` ou `<64-hex> *<filename>`
 */
object ChecksumsParser {
    private val LINE_REGEX = Regex("^([0-9a-fA-F]{64})\\s+\\*?(.+)$")

    fun parseExpectedSha256(
        checksumFileContent: String,
        targetFileName: String,
    ): String? {
        if (targetFileName.isBlank()) return null
        val normalizedTarget = targetFileName.trim()
        for (rawLine in checksumFileContent.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val match = LINE_REGEX.matchEntire(line) ?: continue
            val hash = match.groupValues[1].lowercase()
            val filePath = match.groupValues[2].trim()
            val baseName = filePath.substringAfterLast('/').substringAfterLast('\\')
            if (filePath == normalizedTarget || baseName == normalizedTarget) {
                return hash
            }
        }
        return null
    }
}
