package com.prostatetracker.app.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class ApkIdentitySnapshot(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val signerSha256Set: Set<String>,
)

interface ApkIdentityInspector {
    fun inspectInstalledApp(): ApkIdentitySnapshot?
    fun inspectArchiveApk(apkFile: File): ApkIdentitySnapshot?
}

class AndroidApkIdentityInspector(
    private val context: Context,
) : ApkIdentityInspector {

    @Suppress("DEPRECATION")
    override fun inspectInstalledApp(): ApkIdentitySnapshot? {
        val pm = context.packageManager
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            }
        }.getOrNull() ?: return null
        return info.toIdentitySnapshot()
    }

    @Suppress("DEPRECATION")
    override fun inspectArchiveApk(apkFile: File): ApkIdentitySnapshot? {
        if (!apkFile.exists() || !apkFile.isFile) return null
        val pm = context.packageManager
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            }
        }.getOrNull() ?: return null
        return info.toIdentitySnapshot()
    }

    private fun PackageInfo.toIdentitySnapshot(): ApkIdentitySnapshot? {
        val pkg = packageName ?: return null
        val vName = versionName.orEmpty()
        val vCode = longVersionCode
        val signers = extractSignerSha256Set(this)
        return ApkIdentitySnapshot(
            packageName = pkg,
            versionCode = vCode,
            versionName = vName,
            signerSha256Set = signers,
        )
    }

    private fun extractSignerSha256Set(info: PackageInfo): Set<String> {
        val signingInfo = info.signingInfo ?: return emptySet()
        val signatures = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        } ?: return emptySet()

        return signatures.mapNotNull { sig ->
            runCatching { ApkIntegrityVerifier.sha256Hex(sig.toByteArray()) }.getOrNull()
        }.toSet()
    }
}

sealed interface ApkVerificationResult {
    data class Verified(
        val actualSha256: String,
        val candidateIdentity: ApkIdentitySnapshot,
    ) : ApkVerificationResult

    data class Rejected(
        val kind: AppUpdateErrorKind,
        val detail: String,
    ) : ApkVerificationResult
}

class ApkIntegrityVerifier(
    private val identityInspector: ApkIdentityInspector,
) {
    fun verifyDownloadedApk(
        apkFile: File,
        checksumFileContent: String,
        expectedAssetFileName: String,
        expectedReleaseTag: String,
    ): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.CORRUPTED_APK,
                detail = "Arquivo APK ausente ou vazio",
            )
        }

        // 1. Validar SHA-256 esperado no SHA256SUMS.txt
        val expectedSha256 = ChecksumsParser.parseExpectedSha256(checksumFileContent, expectedAssetFileName)
            ?: return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.CHECKSUM_MISMATCH,
                detail = "Checksum esperado não encontrado para $expectedAssetFileName",
            )

        // 2. Calcular SHA-256 local do arquivo baixado
        val actualSha256 = runCatching { computeFileSha256Hex(apkFile) }.getOrNull()
            ?: return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.CORRUPTED_APK,
                detail = "Falha ao calcular SHA-256 local do APK",
            )

        val hashMatches = MessageDigest.isEqual(
            expectedSha256.lowercase().toByteArray(Charsets.US_ASCII),
            actualSha256.lowercase().toByteArray(Charsets.US_ASCII),
        )
        if (!hashMatches) {
            return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.CHECKSUM_MISMATCH,
                detail = "Divergência de integridade SHA-256 no APK baixado",
            )
        }

        // 3. Inspecionar identidade instalada e identidade do APK baixado
        val installed = identityInspector.inspectInstalledApp()
            ?: return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.SIGNATURE_MISMATCH,
                detail = "Não foi possível ler a assinatura do aplicativo instalado",
            )

        val candidate = identityInspector.inspectArchiveApk(apkFile)
            ?: return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.CORRUPTED_APK,
                detail = "APK corrompido ou ilegível pelo PackageManager",
            )

        // 4. Package name idêntico
        if (candidate.packageName != installed.packageName) {
            return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.PACKAGE_MISMATCH,
                detail = "Package name divergente: esperado ${installed.packageName}, recebido ${candidate.packageName}",
            )
        }

        // 5. VersionCode estritamente maior (sem downgrade ou reinstalação da mesma versão)
        if (!ReleaseVersionComparator.isVersionCodeUpgrade(installed.versionCode, candidate.versionCode)) {
            return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.VERSION_NOT_NEWER,
                detail = "versionCode do APK (${candidate.versionCode}) não é superior ao instalado (${installed.versionCode})",
            )
        }

        // 6. VersionName válido e coerente com a tag da release
        val candidateSemVer = ReleaseVersionComparator.parseStrictTag(candidate.versionName)
        val expectedSemVer = ReleaseVersionComparator.parseStrictTag(expectedReleaseTag)
        if (candidateSemVer == null || expectedSemVer == null || candidateSemVer != expectedSemVer) {
            return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.VERSION_NOT_NEWER,
                detail = "versionName do APK (${candidate.versionName}) diverge da tag $expectedReleaseTag",
            )
        }

        // 7. Certificado de assinatura deve corresponder ao app instalado
        if (installed.signerSha256Set.isEmpty() || candidate.signerSha256Set.isEmpty()) {
            return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.SIGNATURE_MISMATCH,
                detail = "Certificado de assinatura ausente no APK ou na instalação atual",
            )
        }

        val hasMatchingSigner = installed.signerSha256Set.any { it in candidate.signerSha256Set }
        if (!hasMatchingSigner) {
            return ApkVerificationResult.Rejected(
                kind = AppUpdateErrorKind.SIGNATURE_MISMATCH,
                detail = "Certificado de assinatura do APK não corresponde ao aplicativo instalado",
            )
        }

        return ApkVerificationResult.Verified(
            actualSha256 = actualSha256,
            candidateIdentity = candidate,
        )
    }

    companion object {
        fun computeFileSha256Hex(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun sha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
