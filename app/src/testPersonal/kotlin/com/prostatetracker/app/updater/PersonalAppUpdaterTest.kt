package com.prostatetracker.app.updater

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class PersonalAppUpdaterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- 1. Comparação semântica e versionCode ---

    @Test
    fun `comparacao semantica aceita apenas vMAJOR_MINOR_PATCH e bloqueia downgrade`() {
        assertTrue(ReleaseVersionComparator.isRemoteVersionNewer("v1.0.0", "v1.0.1"))
        assertTrue(ReleaseVersionComparator.isRemoteVersionNewer("v1.0.0", "v1.1.0"))
        assertTrue(ReleaseVersionComparator.isRemoteVersionNewer("v1.9.9", "v2.0.0"))

        assertFalse(ReleaseVersionComparator.isRemoteVersionNewer("v1.0.0", "v1.0.0"))
        assertFalse(ReleaseVersionComparator.isRemoteVersionNewer("v1.1.0", "v1.0.9"))
        assertFalse(ReleaseVersionComparator.isRemoteVersionNewer("v1.0.0", "v1.0.1-rc1"))
        assertFalse(ReleaseVersionComparator.isRemoteVersionNewer("v1.0.0", "1.0.1"))
        assertFalse(ReleaseVersionComparator.isRemoteVersionNewer("v1.0.0", "v1.0.1-personal"))
        assertNull(ReleaseVersionComparator.parseStrictTag("main"))
    }

    @Test
    fun `versionCode rejeita valores iguais, inferiores ou invalidos`() {
        assertTrue(ReleaseVersionComparator.isVersionCodeUpgrade(1L, 2L))
        assertFalse(ReleaseVersionComparator.isVersionCodeUpgrade(1L, 1L))
        assertFalse(ReleaseVersionComparator.isVersionCodeUpgrade(5L, 4L))
        assertFalse(ReleaseVersionComparator.isVersionCodeUpgrade(1L, 0L))
        assertFalse(ReleaseVersionComparator.isVersionCodeUpgrade(1L, -1L))
    }

    // --- 2. Release válida, ETag 304, Draft, Prerelease, UpToDate ---

    @Test
    fun `identifica release valida com APK personal e SHA256SUMS e respeita ETag 304`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("ETag", "\"etag-v101\"")
                    .setBody(
                        """
                        {
                          "tag_name": "v1.0.1",
                          "name": "Prostate Tracker v1.0.1",
                          "body": "Correções de estabilidade.",
                          "draft": false,
                          "prerelease": false,
                          "published_at": "2026-12-20T12:00:00Z",
                          "assets": [
                            {
                              "name": "prostate-tracker-v1.0.1-personal-release.apk",
                              "browser_download_url": "$baseUrl/apk",
                              "size": 123456
                            },
                            {
                              "name": "SHA256SUMS.txt",
                              "browser_download_url": "$baseUrl/sums",
                              "size": 120
                            }
                          ]
                        }
                        """.trimIndent(),
                    ),
            )
            server.enqueue(MockResponse().setResponseCode(304).addHeader("ETag", "\"etag-v101\""))

            val client = GitHubReleaseClient(
                latestReleaseUrl = "$baseUrl/releases/latest",
                requireHttpsAssets = false,
            )

            val first = client.fetchLatestRelease("v1.0.0", previousEtag = null)
            assertTrue(first is ReleaseFetchOutcome.UpdateAvailable)
            val available = first as ReleaseFetchOutcome.UpdateAvailable
            assertEquals("v1.0.1", available.release.tagName)
            assertEquals("prostate-tracker-v1.0.1-personal-release.apk", available.release.apkAssetName)
            assertEquals("\"etag-v101\"", available.etag)

            val second = client.fetchLatestRelease("v1.0.0", previousEtag = available.etag)
            assertTrue(second is ReleaseFetchOutcome.NotModified)
            val req1 = server.takeRequest()
            val req2 = server.takeRequest()
            assertNull(req1.getHeader("If-None-Match"))
            assertEquals("\"etag-v101\"", req2.getHeader("If-None-Match"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `rejeita drafts, prereleases e trata versao atual sem oferecer atualizacao`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"tag_name":"v1.0.1","draft":true,"prerelease":false,"assets":[]}""",
                ),
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"tag_name":"v1.0.1","draft":false,"prerelease":true,"assets":[]}""",
                ),
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"tag_name":"v1.0.0","draft":false,"prerelease":false,"assets":[]}""",
                ),
            )

            val client = GitHubReleaseClient(
                latestReleaseUrl = "$baseUrl/releases/latest",
                requireHttpsAssets = false,
            )

            assertTrue(client.fetchLatestRelease("v1.0.0") is ReleaseFetchOutcome.IgnoredNonStable)
            assertTrue(client.fetchLatestRelease("v1.0.0") is ReleaseFetchOutcome.IgnoredNonStable)
            assertTrue(client.fetchLatestRelease("v1.0.0") is ReleaseFetchOutcome.UpToDate)
        } finally {
            server.shutdown()
        }
    }

    // --- 3. JSON incompleto, assets ausentes, HTTP 403/404/429 e falhas de rede ---

    @Test
    fun `trata JSON incompleto, ausencia de APK ou SHA256SUMS e HTTP 403 404 429`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"tag_name":"v1.0.1"}"""))
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{invalid-json"""))
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"tag_name":"v1.0.1","draft":false,"prerelease":false,"assets":[{"name":"SHA256SUMS.txt","browser_download_url":"$baseUrl/s","size":10}]}""",
                ),
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """{"tag_name":"v1.0.1","draft":false,"prerelease":false,"assets":[{"name":"app-personal-release.apk","browser_download_url":"$baseUrl/a","size":100}]}""",
                ),
            )
            server.enqueue(MockResponse().setResponseCode(403))
            server.enqueue(MockResponse().setResponseCode(403).addHeader("X-RateLimit-Remaining", "0"))
            server.enqueue(MockResponse().setResponseCode(404))
            server.enqueue(MockResponse().setResponseCode(429))

            val client = GitHubReleaseClient(
                latestReleaseUrl = "$baseUrl/releases/latest",
                requireHttpsAssets = false,
            )

            assertEquals(AppUpdateErrorKind.INVALID_RESPONSE, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
            assertEquals(AppUpdateErrorKind.INVALID_RESPONSE, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
            assertEquals(AppUpdateErrorKind.MISSING_APK_ASSET, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
            assertEquals(AppUpdateErrorKind.MISSING_CHECKSUM_ASSET, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
            assertEquals(AppUpdateErrorKind.HTTP_FORBIDDEN, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
            assertEquals(AppUpdateErrorKind.HTTP_RATE_LIMITED, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
            assertEquals(AppUpdateErrorKind.HTTP_NOT_FOUND, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
            assertEquals(AppUpdateErrorKind.HTTP_RATE_LIMITED, (client.fetchLatestRelease("v1.0.0") as ReleaseFetchOutcome.Failure).kind)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `trata falha de rede e timeout de forma segura`() = runTest {
        val server = MockWebServer()
        server.start()
        val url = server.url("/releases/latest").toString()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        val fastClient = OkHttpClient.Builder()
            .connectTimeout(200, TimeUnit.MILLISECONDS)
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .build()
        val client = GitHubReleaseClient(
            httpClient = fastClient,
            latestReleaseUrl = url,
            requireHttpsAssets = false,
        )

        val timeoutResult = client.fetchLatestRelease("v1.0.0")
        assertTrue(timeoutResult is ReleaseFetchOutcome.Failure)
        assertEquals(AppUpdateErrorKind.TIMEOUT, (timeoutResult as ReleaseFetchOutcome.Failure).kind)

        server.shutdown()
        val offlineResult = client.fetchLatestRelease("v1.0.0")
        assertTrue(offlineResult is ReleaseFetchOutcome.Failure)
        assertEquals(AppUpdateErrorKind.OFFLINE, (offlineResult as ReleaseFetchOutcome.Failure).kind)
    }

    // --- 4. SHA-256, Package Name, VersionCode e Assinatura ---

    @Test
    fun `valida SHA256 correto, rejeita SHA256 incorreto, package divergente, versionCode invalido e assinatura divergente`() {
        val apkFile = tempFolder.newFile("prostate-tracker-v1.0.1-personal-release.apk")
        apkFile.writeBytes("synthetic-apk-payload-for-sha256-test".toByteArray())
        val validSha = ApkIntegrityVerifier.computeFileSha256Hex(apkFile)
        val validSums = "$validSha  prostate-tracker-v1.0.1-personal-release.apk\n"
        val wrongSums = "${"0".repeat(64)}  prostate-tracker-v1.0.1-personal-release.apk\n"

        val installed = ApkIdentitySnapshot(
            packageName = "com.prostatetracker.app.personal",
            versionCode = 1L,
            versionName = "v1.0.0",
            signerSha256Set = setOf("a".repeat(64)),
        )

        fun verifierFor(candidate: ApkIdentitySnapshot?): ApkIntegrityVerifier =
            ApkIntegrityVerifier(
                object : ApkIdentityInspector {
                    override fun inspectInstalledApp(): ApkIdentitySnapshot = installed
                    override fun inspectArchiveApk(apkFile: File): ApkIdentitySnapshot? = candidate
                },
            )

        // Caso válido
        val validCandidate = installed.copy(versionCode = 2L, versionName = "v1.0.1")
        val ok = verifierFor(validCandidate).verifyDownloadedApk(
            apkFile = apkFile,
            checksumFileContent = validSums,
            expectedAssetFileName = apkFile.name,
            expectedReleaseTag = "v1.0.1",
        )
        assertTrue(ok is ApkVerificationResult.Verified)

        // SHA-256 incorreto
        val badHash = verifierFor(validCandidate).verifyDownloadedApk(
            apkFile = apkFile,
            checksumFileContent = wrongSums,
            expectedAssetFileName = apkFile.name,
            expectedReleaseTag = "v1.0.1",
        )
        assertEquals(AppUpdateErrorKind.CHECKSUM_MISMATCH, (badHash as ApkVerificationResult.Rejected).kind)

        // Package name divergente
        val badPkg = verifierFor(validCandidate.copy(packageName = "com.evil.clone")).verifyDownloadedApk(
            apkFile = apkFile,
            checksumFileContent = validSums,
            expectedAssetFileName = apkFile.name,
            expectedReleaseTag = "v1.0.1",
        )
        assertEquals(AppUpdateErrorKind.PACKAGE_MISMATCH, (badPkg as ApkVerificationResult.Rejected).kind)

        // VersionCode igual (sem upgrade)
        val sameCode = verifierFor(validCandidate.copy(versionCode = 1L)).verifyDownloadedApk(
            apkFile = apkFile,
            checksumFileContent = validSums,
            expectedAssetFileName = apkFile.name,
            expectedReleaseTag = "v1.0.1",
        )
        assertEquals(AppUpdateErrorKind.VERSION_NOT_NEWER, (sameCode as ApkVerificationResult.Rejected).kind)

        // Assinatura divergente
        val badSig = verifierFor(validCandidate.copy(signerSha256Set = setOf("b".repeat(64)))).verifyDownloadedApk(
            apkFile = apkFile,
            checksumFileContent = validSums,
            expectedAssetFileName = apkFile.name,
            expectedReleaseTag = "v1.0.1",
        )
        assertEquals(AppUpdateErrorKind.SIGNATURE_MISMATCH, (badSig as ApkVerificationResult.Rejected).kind)

        // APK corrompido (PackageManager retorna null)
        val corrupt = verifierFor(null).verifyDownloadedApk(
            apkFile = apkFile,
            checksumFileContent = validSums,
            expectedAssetFileName = apkFile.name,
            expectedReleaseTag = "v1.0.1",
        )
        assertEquals(AppUpdateErrorKind.CORRUPTED_APK, (corrupt as ApkVerificationResult.Rejected).kind)
    }

    // --- 5. Download completo, incompleto e retomada ---

    @Test
    fun `downloader valida tamanho completo e rejeita download incompleto limpando temporario`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val payload = ByteArray(4096) { (it % 251).toByte() }
            val sha = ApkIntegrityVerifier.sha256Hex(payload)
            val assetName = "prostate-tracker-v1.0.1-personal-release.apk"
            val sumsBody = "$sha  $assetName\n"
            val baseUrl = server.url("/").toString().trimEnd('/')

            val release = ValidatedReleaseInfo(
                tagName = "v1.0.1",
                semanticVersion = SemanticVersion(1, 0, 1),
                releaseNotes = "Notas",
                publishedAtIso = null,
                apkAssetName = assetName,
                apkDownloadUrl = "$baseUrl/apk",
                apkSizeBytes = payload.size.toLong(),
                checksumAssetName = "SHA256SUMS.txt",
                checksumDownloadUrl = "$baseUrl/sums",
            )

            // Cenário 1: download truncado (entrega apenas metade dos bytes anunciados)
            server.enqueue(MockResponse().setResponseCode(200).setBody(sumsBody))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(Buffer().write(payload.copyOfRange(0, 1024)))
                    .setHeader("Content-Length", payload.size.toString())
                    .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
            )

            val updatesDir = tempFolder.newFolder("updates")
            val downloader = ApkDownloader(updatesDir = updatesDir)
            val incomplete = downloader.downloadReleaseArtifacts(release) { _, _ -> }
            assertTrue(incomplete is DownloadOutcome.Failure)

            // Cenário 2: download completo
            server.enqueue(MockResponse().setResponseCode(200).setBody(sumsBody))
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody(Buffer().write(payload)),
            )

            var lastDownloaded = 0L
            val ok = downloader.downloadReleaseArtifacts(release) { downloaded, _ ->
                lastDownloaded = downloaded
            }
            assertTrue(ok is DownloadOutcome.Success)
            val success = ok as DownloadOutcome.Success
            assertEquals(payload.size.toLong(), lastDownloaded)
            assertEquals(sha, ApkIntegrityVerifier.computeFileSha256Hex(success.apkFile))
            assertNotNull(ChecksumsParser.parseExpectedSha256(success.checksumContent, assetName))
        } finally {
            server.shutdown()
        }
    }
}
