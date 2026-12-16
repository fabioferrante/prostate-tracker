package com.prostatetracker.app.updater

/**
 * Parser e comparador estrito de versões no padrão `vMAJOR.MINOR.PATCH`.
 *
 * Regras:
 * - Aceita exclusivamente tags no formato `^v(\d+)\.(\d+)\.(\d+)$`.
 * - Rejeita prereleases (ex.: `v1.0.1-rc1`, `v1.0.1-beta`), sufixos de flavor, commits ou strings vazias.
 * - Compara versão semântica e `versionCode` de forma estrita (nunca permite downgrade ou igual).
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
) : Comparable<SemanticVersion> {
    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        return patch.compareTo(other.patch)
    }

    fun toTag(): String = "v$major.$minor.$patch"
}

object ReleaseVersionComparator {
    private val STRICT_TAG_REGEX = Regex("^v(\\d+)\\.(\\d+)\\.(\\d+)$")

    fun parseStrictTag(rawTag: String?): SemanticVersion? {
        val trimmed = rawTag?.trim() ?: return null
        val match = STRICT_TAG_REGEX.matchEntire(trimmed) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].toIntOrNull() ?: return null
        return SemanticVersion(major = major, minor = minor, patch = patch)
    }

    /**
     * Retorna `true` somente se `remoteTag` for válida e estritamente maior que `installedVersionName`.
     */
    fun isRemoteVersionNewer(
        installedVersionName: String,
        remoteTag: String,
    ): Boolean {
        val installed = parseStrictTag(installedVersionName) ?: return false
        val remote = parseStrictTag(remoteTag) ?: return false
        return remote > installed
    }

    /**
     * Valida que o `versionCode` do APK baixado é válido (> 0) e estritamente superior ao instalado.
     */
    fun isVersionCodeUpgrade(
        installedVersionCode: Long,
        candidateVersionCode: Long,
    ): Boolean {
        if (installedVersionCode <= 0L || candidateVersionCode <= 0L) return false
        return candidateVersionCode > installedVersionCode
    }
}
