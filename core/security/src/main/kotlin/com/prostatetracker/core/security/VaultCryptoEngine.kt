package com.prostatetracker.core.security

import kotlinx.serialization.Serializable
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Additional Authenticated Data (AAD) canônico de 5 campos conforme `seguranca.md` §4.2
 * e `sincronizacao-google.md`:
 * `format_version || profile_uuid || key_version || upload_timestamp || file_role`
 */
data class VaultAad(
    val formatVersion: Int,
    val profileUuid: String,
    val keyVersion: Int,
    val uploadTimestamp: Long,
    val fileRole: String,
) {
    init {
        require(formatVersion > 0) { "formatVersion must be positive" }
        require(profileUuid.isNotBlank()) { "profileUuid must not be blank" }
        require(keyVersion > 0) { "keyVersion must be positive" }
        require(uploadTimestamp >= 0L) { "uploadTimestamp must be non-negative" }
        require(fileRole.isNotBlank()) { "fileRole must not be blank" }
    }

    fun toCanonicalString(): String =
        "$formatVersion|$profileUuid|$keyVersion|$uploadTimestamp|$fileRole"

    fun toCanonicalBytes(): ByteArray =
        toCanonicalString().toByteArray(StandardCharsets.UTF_8)
}

/**
 * Payload cifrado em AES-256-GCM (IV 12 bytes + ciphertext com tag de autenticação 128-bit).
 */
data class EncryptedPayload(
    val iv: ByteArray,
    val ciphertext: ByteArray,
) {
    init {
        require(iv.size == VaultCryptoEngine.GCM_IV_SIZE_BYTES) {
            "IV must be ${VaultCryptoEngine.GCM_IV_SIZE_BYTES} bytes"
        }
        require(ciphertext.size >= VaultCryptoEngine.GCM_TAG_SIZE_BYTES) {
            "Ciphertext must contain at least the 16-byte GCM authentication tag"
        }
    }

    fun toByteArray(): ByteArray = iv + ciphertext

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedPayload) return false
        return iv.contentEquals(other.iv) && ciphertext.contentEquals(other.ciphertext)
    }

    override fun hashCode(): Int = 31 * iv.contentHashCode() + ciphertext.contentHashCode()

    override fun toString(): String = "EncryptedPayload(ivBytes=${iv.size}, ciphertextBytes=${ciphertext.size})"

    companion object {
        fun fromByteArray(raw: ByteArray): EncryptedPayload {
            require(raw.size >= VaultCryptoEngine.GCM_IV_SIZE_BYTES + VaultCryptoEngine.GCM_TAG_SIZE_BYTES) {
                "Encrypted payload too short"
            }
            val iv = raw.copyOfRange(0, VaultCryptoEngine.GCM_IV_SIZE_BYTES)
            val ciphertext = raw.copyOfRange(VaultCryptoEngine.GCM_IV_SIZE_BYTES, raw.size)
            return EncryptedPayload(iv = iv, ciphertext = ciphertext)
        }
    }
}

/**
 * Manifesto Dual-Wrap (`vault_header.json`) para criptografia Zero-Knowledge no Google Drive:
 * - Via 1: `SYNC_DEK` envolvida por `KEK_PASSPHRASE` (PBKDF2-HMAC-SHA256 >= 600.000 iterações).
 * - Via 2: `SYNC_DEK` envolvida por `KEK_RECOVERY` (HKDF-SHA256 sobre Recovery Key 256-bit).
 */
@Serializable
data class DualWrapHeader(
    val formatVersion: Int = 1,
    val keyVersion: Int = 1,
    val kdfAlgorithm: String = VaultCryptoEngine.PBKDF2_ALGORITHM,
    val kdfIterations: Int,
    val passphraseSaltBase64: String,
    val wrappedDekPassphraseIvBase64: String,
    val wrappedDekPassphraseCiphertextBase64: String,
    val recoverySaltBase64: String,
    val wrappedDekRecoveryIvBase64: String,
    val wrappedDekRecoveryCiphertextBase64: String,
) {
    override fun toString(): String =
        "DualWrapHeader(formatVersion=$formatVersion, keyVersion=$keyVersion, kdf=$kdfAlgorithm/$kdfIterations)"
}

/**
 * Motor criptográfico E2EE puro (Zero Android) compatível com `seguranca.md` e `sincronizacao-google.md`:
 * - AES-256-GCM com IV aleatório de 96 bits, tag de 128 bits e AAD de 5 campos.
 * - Dual-Wrap da `SYNC_DEK` (Passphrase via PBKDF2-HMAC-SHA256 + Recovery Key 256-bit via HKDF-SHA256).
 */
class VaultCryptoEngine(
    private val pbkdf2Iterations: Int = MIN_PRODUCTION_PBKDF2_ITERATIONS,
    allowReducedIterationsForTesting: Boolean = false,
    private val secureRandom: SecureRandom = SecureRandom(),
) {
    init {
        if (allowReducedIterationsForTesting) {
            require(pbkdf2Iterations >= 1_000) {
                "pbkdf2Iterations must be >= 1_000 even in tests"
            }
        } else {
            require(pbkdf2Iterations >= MIN_PRODUCTION_PBKDF2_ITERATIONS) {
                "Production PBKDF2 iterations must be >= $MIN_PRODUCTION_PBKDF2_ITERATIONS (OWASP)"
            }
        }
    }

    /**
     * Gera uma `SYNC_DEK` aleatória de 256 bits (32 bytes).
     */
    fun generateSyncDek(): ByteArray = ByteArray(KEY_SIZE_BYTES).also { secureRandom.nextBytes(it) }

    /**
     * Gera uma Chave de Recuperação de 256 bits (32 bytes) formatada em 8 grupos de 8 dígitos hexadecimais
     * maiúsculos separados por hífen (ex.: `A1B2C3D4-E5F60718-...`) para anotação física offline.
     */
    fun generateRecoveryKey(): CharArray {
        val raw = ByteArray(KEY_SIZE_BYTES)
        secureRandom.nextBytes(raw)
        return try {
            formatRecoveryKeyHex(raw)
        } finally {
            raw.fill(0)
        }
    }

    /**
     * Cifra `plaintext` com `syncDek` (AES-256-GCM, IV aleatório 12 bytes, tag 128-bit, AAD de 5 campos).
     */
    fun encryptPayload(
        syncDek: ByteArray,
        plaintext: ByteArray,
        aad: VaultAad,
    ): EncryptedPayload {
        require(syncDek.size == KEY_SIZE_BYTES) { "SYNC_DEK must be $KEY_SIZE_BYTES bytes" }
        return aesGcmEncrypt(
            key = syncDek,
            plaintext = plaintext,
            aadBytes = aad.toCanonicalBytes(),
        )
    }

    /**
     * Decifra `payload` com `syncDek` validando a tag GCM e os 5 campos do `aad`.
     * Lança `javax.crypto.AEADBadTagException` se houver adulteração de ciphertext, IV, chave ou AAD.
     */
    fun decryptPayload(
        syncDek: ByteArray,
        payload: EncryptedPayload,
        aad: VaultAad,
    ): ByteArray {
        require(syncDek.size == KEY_SIZE_BYTES) { "SYNC_DEK must be $KEY_SIZE_BYTES bytes" }
        return aesGcmDecrypt(
            key = syncDek,
            iv = payload.iv,
            ciphertext = payload.ciphertext,
            aadBytes = aad.toCanonicalBytes(),
        )
    }

    /**
     * Cria o cabeçalho Dual-Wrap envolvendo `syncDek` simultaneamente pela Passphrase do usuário
     * e pela Recovery Key de 256 bits.
     */
    fun createDualWrapHeader(
        syncDek: ByteArray,
        passphrase: CharArray,
        recoveryKey: CharArray,
        keyVersion: Int = 1,
        formatVersion: Int = 1,
    ): DualWrapHeader {
        require(syncDek.size == KEY_SIZE_BYTES) { "SYNC_DEK must be $KEY_SIZE_BYTES bytes" }
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        require(recoveryKey.isNotEmpty()) { "Recovery key must not be empty" }

        val passphraseSalt = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        val recoverySalt = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }

        val kekPassphrase = derivePassphraseKek(passphrase, passphraseSalt, pbkdf2Iterations)
        val recoveryRawBytes = parseRecoveryKeyToBytes(recoveryKey)
        val kekRecovery = hkdfSha256(
            ikm = recoveryRawBytes,
            salt = recoverySalt,
            info = HKDF_RECOVERY_INFO,
            outputLength = KEY_SIZE_BYTES,
        )

        return try {
            val wrappedPass = aesGcmEncrypt(
                key = kekPassphrase,
                plaintext = syncDek,
                aadBytes = AAD_PASSPHRASE_WRAP,
            )
            val wrappedRecovery = aesGcmEncrypt(
                key = kekRecovery,
                plaintext = syncDek,
                aadBytes = AAD_RECOVERY_WRAP,
            )
            val encoder = Base64.getEncoder()
            DualWrapHeader(
                formatVersion = formatVersion,
                keyVersion = keyVersion,
                kdfAlgorithm = PBKDF2_ALGORITHM,
                kdfIterations = pbkdf2Iterations,
                passphraseSaltBase64 = encoder.encodeToString(passphraseSalt),
                wrappedDekPassphraseIvBase64 = encoder.encodeToString(wrappedPass.iv),
                wrappedDekPassphraseCiphertextBase64 = encoder.encodeToString(wrappedPass.ciphertext),
                recoverySaltBase64 = encoder.encodeToString(recoverySalt),
                wrappedDekRecoveryIvBase64 = encoder.encodeToString(wrappedRecovery.iv),
                wrappedDekRecoveryCiphertextBase64 = encoder.encodeToString(wrappedRecovery.ciphertext),
            )
        } finally {
            kekPassphrase.fill(0)
            kekRecovery.fill(0)
            recoveryRawBytes.fill(0)
        }
    }

    /**
     * Desenvolve `SYNC_DEK` utilizando a Passphrase do usuário (Via 1).
     * Lança `AEADBadTagException` se a passphrase estiver incorreta.
     */
    fun unwrapWithPassphrase(
        header: DualWrapHeader,
        passphrase: CharArray,
    ): ByteArray {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        val decoder = Base64.getDecoder()
        val salt = decoder.decode(header.passphraseSaltBase64)
        val iv = decoder.decode(header.wrappedDekPassphraseIvBase64)
        val ciphertext = decoder.decode(header.wrappedDekPassphraseCiphertextBase64)
        val kekPassphrase = derivePassphraseKek(passphrase, salt, header.kdfIterations)
        return try {
            aesGcmDecrypt(
                key = kekPassphrase,
                iv = iv,
                ciphertext = ciphertext,
                aadBytes = AAD_PASSPHRASE_WRAP,
            )
        } finally {
            kekPassphrase.fill(0)
            salt.fill(0)
            iv.fill(0)
            ciphertext.fill(0)
        }
    }

    /**
     * Desenvolve `SYNC_DEK` utilizando a Chave de Recuperação de 256 bits (Via 2).
     * Lança `AEADBadTagException` se a recovery key estiver incorreta.
     */
    fun unwrapWithRecoveryKey(
        header: DualWrapHeader,
        recoveryKey: CharArray,
    ): ByteArray {
        require(recoveryKey.isNotEmpty()) { "Recovery key must not be empty" }
        val decoder = Base64.getDecoder()
        val salt = decoder.decode(header.recoverySaltBase64)
        val iv = decoder.decode(header.wrappedDekRecoveryIvBase64)
        val ciphertext = decoder.decode(header.wrappedDekRecoveryCiphertextBase64)
        val recoveryRawBytes = parseRecoveryKeyToBytes(recoveryKey)
        val kekRecovery = hkdfSha256(
            ikm = recoveryRawBytes,
            salt = salt,
            info = HKDF_RECOVERY_INFO,
            outputLength = KEY_SIZE_BYTES,
        )
        return try {
            aesGcmDecrypt(
                key = kekRecovery,
                iv = iv,
                ciphertext = ciphertext,
                aadBytes = AAD_RECOVERY_WRAP,
            )
        } finally {
            kekRecovery.fill(0)
            recoveryRawBytes.fill(0)
            salt.fill(0)
            iv.fill(0)
            ciphertext.fill(0)
        }
    }

    /**
     * Re-envolve a `SYNC_DEK` existente com uma nova Passphrase (Cenário 2 de recuperação),
     * preservando o wrap da Recovery Key e incrementando `keyVersion`.
     */
    fun rotatePassphrase(
        syncDek: ByteArray,
        existingHeader: DualWrapHeader,
        newPassphrase: CharArray,
    ): DualWrapHeader {
        require(syncDek.size == KEY_SIZE_BYTES) { "SYNC_DEK must be $KEY_SIZE_BYTES bytes" }
        require(newPassphrase.isNotEmpty()) { "New passphrase must not be empty" }

        val newSalt = ByteArray(SALT_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        val newKek = derivePassphraseKek(newPassphrase, newSalt, pbkdf2Iterations)
        return try {
            val wrapped = aesGcmEncrypt(
                key = newKek,
                plaintext = syncDek,
                aadBytes = AAD_PASSPHRASE_WRAP,
            )
            val encoder = Base64.getEncoder()
            existingHeader.copy(
                keyVersion = existingHeader.keyVersion + 1,
                kdfIterations = pbkdf2Iterations,
                passphraseSaltBase64 = encoder.encodeToString(newSalt),
                wrappedDekPassphraseIvBase64 = encoder.encodeToString(wrapped.iv),
                wrappedDekPassphraseCiphertextBase64 = encoder.encodeToString(wrapped.ciphertext),
            )
        } finally {
            newKek.fill(0)
        }
    }

    private fun derivePassphraseKek(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_SIZE_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun aesGcmEncrypt(
        key: ByteArray,
        plaintext: ByteArray,
        aadBytes: ByteArray,
    ): EncryptedPayload {
        val iv = ByteArray(GCM_IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val secretKey = SecretKeySpec(key, AES_ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_SIZE_BITS, iv))
        cipher.updateAAD(aadBytes)
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(iv = iv, ciphertext = ciphertext)
    }

    private fun aesGcmDecrypt(
        key: ByteArray,
        iv: ByteArray,
        ciphertext: ByteArray,
        aadBytes: ByteArray,
    ): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        val secretKey = SecretKeySpec(key, AES_ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_SIZE_BITS, iv))
        cipher.updateAAD(aadBytes)
        return cipher.doFinal(ciphertext)
    }

    /**
     * HKDF-SHA256 (RFC 5869) Extract + Expand puro em JVM padrão.
     */
    private fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        outputLength: Int,
    ): ByteArray {
        val hmacExtract = Mac.getInstance(HMAC_SHA256_ALGORITHM)
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        hmacExtract.init(SecretKeySpec(effectiveSalt, HMAC_SHA256_ALGORITHM))
        val prk = hmacExtract.doFinal(ikm)

        return try {
            val result = ByteArray(outputLength)
            var t = ByteArray(0)
            var offset = 0
            var counter: Byte = 1
            while (offset < outputLength) {
                val hmacExpand = Mac.getInstance(HMAC_SHA256_ALGORITHM)
                hmacExpand.init(SecretKeySpec(prk, HMAC_SHA256_ALGORITHM))
                hmacExpand.update(t)
                hmacExpand.update(info)
                hmacExpand.update(counter)
                t = hmacExpand.doFinal()
                val copyLen = minOf(t.size, outputLength - offset)
                System.arraycopy(t, 0, result, offset, copyLen)
                offset += copyLen
                counter = (counter + 1).toByte()
            }
            t.fill(0)
            result
        } finally {
            prk.fill(0)
        }
    }

    private fun formatRecoveryKeyHex(raw: ByteArray): CharArray {
        val hexChars = "0123456789ABCDEF"
        val sb = StringBuilder(raw.size * 2 + 7)
        for (i in raw.indices) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-')
            }
            val v = raw[i].toInt() and 0xFF
            sb.append(hexChars[v ushr 4])
            sb.append(hexChars[v and 0x0F])
        }
        return CharArray(sb.length) { idx -> sb[idx] }.also {
            for (i in 0 until sb.length) sb.setCharAt(i, '\u0000')
        }
    }

    private fun parseRecoveryKeyToBytes(recoveryKey: CharArray): ByteArray {
        val cleaned = ArrayList<Char>(KEY_SIZE_BYTES * 2)
        for (ch in recoveryKey) {
            if (ch != '-' && !ch.isWhitespace()) {
                cleaned.add(ch.uppercaseChar())
            }
        }
        if (cleaned.size == KEY_SIZE_BYTES * 2 && cleaned.all { it in '0'..'9' || it in 'A'..'F' }) {
            val out = ByteArray(KEY_SIZE_BYTES)
            for (i in 0 until KEY_SIZE_BYTES) {
                val hi = Character.digit(cleaned[i * 2], 16)
                val lo = Character.digit(cleaned[i * 2 + 1], 16)
                out[i] = ((hi shl 4) or lo).toByte()
            }
            return out
        }
        // Fallback determinístico UTF-8 para chaves em formato customizado/legado
        val str = String(cleaned.toCharArray())
        return str.toByteArray(StandardCharsets.UTF_8)
    }

    companion object {
        const val KEY_SIZE_BYTES = 32
        const val KEY_SIZE_BITS = 256
        const val SALT_SIZE_BYTES = 16
        const val GCM_IV_SIZE_BYTES = 12
        const val GCM_TAG_SIZE_BYTES = 16
        const val GCM_TAG_SIZE_BITS = 128
        const val MIN_PRODUCTION_PBKDF2_ITERATIONS = 600_000
        const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val HMAC_SHA256_ALGORITHM = "HmacSHA256"
        private const val AES_ALGORITHM = "AES"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

        private val AAD_PASSPHRASE_WRAP = "passphrase_wrap".toByteArray(StandardCharsets.UTF_8)
        private val AAD_RECOVERY_WRAP = "recovery_wrap".toByteArray(StandardCharsets.UTF_8)
        private val HKDF_RECOVERY_INFO = "prostate-tracker-recovery-wrap-v1".toByteArray(StandardCharsets.UTF_8)
    }
}
