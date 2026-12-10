package com.prostatetracker.core.sync

import com.prostatetracker.core.security.VaultCryptoEngine
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Onda 2 — Testes de continuidade OAuth / Google Drive (`appDataFolder`):
 * - Confirma escopo mínimo `drive.appdata`.
 * - Confirma que respostas HTTP 401 e 403 retornam `AuthRequired` sem corromper estado.
 * - Confirma acesso restrito a `spaces=appDataFolder` e retomada limpa após renovação do token.
 */
class OAuthContinuityAndRevocationTest {

    private lateinit var server: MockWebServer
    private lateinit var client: DriveAppDataClient
    private val crypto = VaultCryptoEngine(
        pbkdf2Iterations = 1_000,
        allowReducedIterationsForTesting = true,
    )

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = DriveAppDataClient(
            okHttpClient = OkHttpClient(),
            baseUrl = server.url("/").toString(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `escopo OAuth permanece estritamente limitado a drive appdata`() {
        assertEquals(
            "https://www.googleapis.com/auth/drive.appdata",
            DriveAuthorizationProvider.DRIVE_APPDATA_SCOPE,
        )
    }

    @Test
    fun `HTTP 401 e 403 retornam AuthRequired e requisicao consulta apenas appDataFolder`() = runTest {
        val orchestrator = DriveSyncOrchestrator(
            driveClient = client,
            vaultCryptoEngine = crypto,
            conflictResolver = SyncConflictResolver(),
        )
        val dek = ByteArray(32) { it.toByte() }

        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"unauthorized"}"""))
        val result401 = orchestrator.inspectRemoteVault(accessToken = "expired-token")
        assertTrue(result401 is RemoteVaultInspection.AuthRequired)

        val req401 = server.takeRequest()
        assertTrue(req401.path.orEmpty().contains("spaces=appDataFolder"))
        assertEquals("Bearer expired-token", req401.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":"forbidden"}"""))
        val result403 = orchestrator.pullLatestSnapshot(
            accessToken = "revoked-token",
            syncDek = dek,
        )
        assertTrue(result403 is PullSnapshotResult.AuthRequired)
    }

    @Test
    fun `reconexao com novo token apos 401 retoma inspecao do cofre com sucesso`() = runTest {
        val orchestrator = DriveSyncOrchestrator(
            driveClient = client,
            vaultCryptoEngine = crypto,
            conflictResolver = SyncConflictResolver(),
        )

        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"expired"}"""))
        val expiredResult = orchestrator.inspectRemoteVault(accessToken = "old-token")
        assertTrue(expiredResult is RemoteVaultInspection.AuthRequired)

        // Após renovação silenciosa / reconexão OAuth: lista vazia em appDataFolder (cofre novo)
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        val refreshedResult = orchestrator.inspectRemoteVault(accessToken = "fresh-token")
        assertTrue(refreshedResult is RemoteVaultInspection.Empty)

        server.takeRequest() // 401
        val reqRefreshed = server.takeRequest()
        assertEquals("Bearer fresh-token", reqRefreshed.getHeader("Authorization"))
        assertTrue(reqRefreshed.path.orEmpty().contains("spaces=appDataFolder"))
    }
}
