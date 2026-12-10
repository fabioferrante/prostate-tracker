package com.prostatetracker.core.security

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import javax.crypto.AEADBadTagException

/**
 * Testes unitários criptográficos E2EE do `VaultCryptoEngine` (`TC-051`–`TC-054`, `TC-058`, `TC-059`).
 */
class VaultCryptoEngineTest {

    private val engine = VaultCryptoEngine(
        pbkdf2Iterations = 10_000,
        allowReducedIterationsForTesting = true,
    )

    private val baseAad = VaultAad(
        formatVersion = 1,
        profileUuid = "0193c1f0-0000-7000-8000-000000000001",
        keyVersion = 1,
        uploadTimestamp = 1_796_438_400_000L,
        fileRole = "base_snapshot",
    )

    @Test
    fun `production constructor enforces OWASP minimum 600k PBKDF2 iterations`() {
        assertThrows(IllegalArgumentException::class.java) {
            VaultCryptoEngine(pbkdf2Iterations = 100_000, allowReducedIterationsForTesting = false)
        }
        val prodEngine = VaultCryptoEngine(
            pbkdf2Iterations = VaultCryptoEngine.MIN_PRODUCTION_PBKDF2_ITERATIONS,
            allowReducedIterationsForTesting = false,
        )
        assertEquals(32, prodEngine.generateSyncDek().size)
    }

    @Test
    fun `encrypt and decrypt payload with AES-256-GCM and 5-field AAD succeeds`() {
        val syncDek = engine.generateSyncDek()
        val plaintext = """{"psaTotal":"3.42","unit":"NG_ML"}""".toByteArray(StandardCharsets.UTF_8)

        val encrypted = engine.encryptPayload(syncDek, plaintext, baseAad)
        assertEquals(12, encrypted.iv.size)
        assertFalse(encrypted.ciphertext.contentEquals(plaintext))

        val roundTrip = EncryptedPayload.fromByteArray(encrypted.toByteArray())
        val decrypted = engine.decryptPayload(syncDek, roundTrip, baseAad)
        assertArrayEquals(plaintext, decrypted)
    }

    @Test
    fun `tampering any of the 5 AAD fields fails with AEADBadTagException`() {
        val syncDek = engine.generateSyncDek()
        val plaintext = "clinical-delta-payload".toByteArray(StandardCharsets.UTF_8)
        val encrypted = engine.encryptPayload(syncDek, plaintext, baseAad)

        val tamperedAads = listOf(
            baseAad.copy(formatVersion = 2),
            baseAad.copy(profileUuid = "0193c1f0-0000-7000-8000-000000000999"),
            baseAad.copy(keyVersion = 2),
            baseAad.copy(uploadTimestamp = baseAad.uploadTimestamp + 1L),
            baseAad.copy(fileRole = "sync_manifest"),
        )

        tamperedAads.forEach { wrongAad ->
            assertThrows(AEADBadTagException::class.java) {
                engine.decryptPayload(syncDek, encrypted, wrongAad)
            }
        }
    }

    @Test
    fun `flipping a single bit in ciphertext fails with AEADBadTagException`() {
        val syncDek = engine.generateSyncDek()
        val plaintext = "psa-exam-immutable-blob".toByteArray(StandardCharsets.UTF_8)
        val encrypted = engine.encryptPayload(syncDek, plaintext, baseAad)

        val corrupted = encrypted.ciphertext.copyOf()
        corrupted[0] = (corrupted[0].toInt() xor 0x01).toByte()

        assertThrows(AEADBadTagException::class.java) {
            engine.decryptPayload(syncDek, EncryptedPayload(encrypted.iv, corrupted), baseAad)
        }
    }

    @Test
    fun `dual-wrap unwraps SYNC_DEK with both passphrase and 256-bit recovery key`() {
        val syncDek = engine.generateSyncDek()
        val passphrase = "minha-frase-clinica-segura-2026".toCharArray()
        val recoveryKey = engine.generateRecoveryKey()

        // 8 grupos de 8 hex chars separados por 7 hífens = 71 chars
        assertEquals(71, recoveryKey.size)
        assertTrue(String(recoveryKey).matches(Regex("([0-9A-F]{8}-){7}[0-9A-F]{8}")))

        val header = engine.createDualWrapHeader(syncDek, passphrase, recoveryKey)

        val unwrappedByPass = engine.unwrapWithPassphrase(header, passphrase)
        assertArrayEquals(syncDek, unwrappedByPass)

        val unwrappedByRecovery = engine.unwrapWithRecoveryKey(header, recoveryKey)
        assertArrayEquals(syncDek, unwrappedByRecovery)

        // Tolerante a lowercase e espaços na digitação manual da Recovery Key
        val messyRecovery = String(recoveryKey).lowercase().replace('-', ' ').toCharArray()
        val unwrappedMessy = engine.unwrapWithRecoveryKey(header, messyRecovery)
        assertArrayEquals(syncDek, unwrappedMessy)
    }

    @Test
    fun `lost passphrase fails unwrap but recovery key recovers SYNC_DEK and rotates passphrase`() {
        val syncDek = engine.generateSyncDek()
        val originalPassphrase = "passphrase-original-forte".toCharArray()
        val recoveryKey = engine.generateRecoveryKey()
        val header = engine.createDualWrapHeader(syncDek, originalPassphrase, recoveryKey)

        // Passphrase errada falha imediatamente
        assertThrows(AEADBadTagException::class.java) {
            engine.unwrapWithPassphrase(header, "passphrase-errada".toCharArray())
        }

        // Recovery key errada falha imediatamente
        assertThrows(AEADBadTagException::class.java) {
            engine.unwrapWithRecoveryKey(header, engine.generateRecoveryKey())
        }

        // Recovery key correta recupera a SYNC_DEK
        val recoveredDek = engine.unwrapWithRecoveryKey(header, recoveryKey)
        assertArrayEquals(syncDek, recoveredDek)

        // Rotação de passphrase preserva recovery key e incrementa keyVersion
        val newPassphrase = "nova-passphrase-apos-recuperacao".toCharArray()
        val rotatedHeader = engine.rotatePassphrase(recoveredDek, header, newPassphrase)
        assertEquals(header.keyVersion + 1, rotatedHeader.keyVersion)
        assertArrayEquals(syncDek, engine.unwrapWithPassphrase(rotatedHeader, newPassphrase))
        assertArrayEquals(syncDek, engine.unwrapWithRecoveryKey(rotatedHeader, recoveryKey))
    }

    @Test
    fun `TC-053 simultaneous loss of passphrase and recovery key fails remote vault decryption explicitly without corrupting local data`() {
        val syncDek = engine.generateSyncDek()
        val originalPassphrase = "passphrase-perdida-cenario-4".toCharArray()
        val originalRecoveryKey = engine.generateRecoveryKey()
        val header = engine.createDualWrapHeader(syncDek, originalPassphrase, originalRecoveryKey)

        val localClinicalPlaintext = """{"patientId":"p-053","psaTotal":"3.12"}""".toByteArray(StandardCharsets.UTF_8)
        val localBackupCopy = localClinicalPlaintext.copyOf()
        val remoteEncryptedVault = engine.encryptPayload(syncDek, localClinicalPlaintext, baseAad)
        val remoteCiphertextSnapshot = remoteEncryptedVault.ciphertext.copyOf()

        // Cenário 4 (TC-053): perda simultânea da passphrase e da Recovery Key
        val wrongPassphrase = "tentativa-passphrase-incorreta".toCharArray()
        val wrongRecoveryKey = engine.generateRecoveryKey()

        assertThrows(AEADBadTagException::class.java) {
            engine.unwrapWithPassphrase(header, wrongPassphrase)
        }
        assertThrows(AEADBadTagException::class.java) {
            engine.unwrapWithRecoveryKey(header, wrongRecoveryKey)
        }

        // Tentar decifrar o cofre remoto com chave arbitrária também falha explicitamente com AEADBadTagException
        val unrelatedKey = engine.generateSyncDek()
        assertThrows(AEADBadTagException::class.java) {
            engine.decryptPayload(unrelatedKey, remoteEncryptedVault, baseAad)
        }

        // Sem corrupção do ciphertext remoto e mantendo integridade total dos dados locais
        assertArrayEquals(remoteCiphertextSnapshot, remoteEncryptedVault.ciphertext)
        assertArrayEquals(localBackupCopy, localClinicalPlaintext)
    }
}
