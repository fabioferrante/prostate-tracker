package com.prostatetracker.core.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Material de chave encapsulado (IV + ciphertext em Base64) produzido pela `LOCAL_KEK`.
 */
data class WrappedKeyMaterial(
    val ivBase64: String,
    val ciphertextBase64: String,
) {
    fun toCompactString(): String = "$ivBase64.$ciphertextBase64"

    override fun toString(): String = "WrappedKeyMaterial(redacted=true)"

    companion object {
        fun fromCompactString(encoded: String): WrappedKeyMaterial {
            val parts = encoded.split('.')
            require(parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                "Malformed wrapped key material"
            }
            return WrappedKeyMaterial(ivBase64 = parts[0], ciphertextBase64 = parts[1])
        }
    }
}

/**
 * Gerencia a hierarquia local de chaves no Android Keystore (`LOCAL_KEK` -> `DB_DEK`):
 * - `LOCAL_KEK`: AES-256-GCM residente no hardware (tenta StrongBox com fallback automático para TEE).
 * - `DB_DEK`: chave simétrica aleatória de 32 bytes (256 bits) usada para abrir o banco SQLCipher.
 * - Buffers sensíveis (`ByteArray`) são zerados (`fill(0)`) imediatamente após o uso.
 */
@Singleton
class KeystoreManager @Inject constructor() {

    private val secureRandom = SecureRandom()

    /**
     * Gera uma nova `DB_DEK` de 256 bits (32 bytes) via `SecureRandom`.
     * O chamador é responsável por zerar o array (`wipe(dek)`) após o uso.
     */
    fun generateDatabaseDek(): ByteArray = ByteArray(DB_DEK_SIZE_BYTES).also { secureRandom.nextBytes(it) }

    /**
     * Garante a existência da `LOCAL_KEK` no Android Keystore.
     * Tenta `StrongBox` primeiro e realiza fallback transparente para TEE caso
     * `StrongBoxUnavailableException` seja lançada pelo dispositivo.
     *
     * @param requireUserAuthentication quando `true`, vincula a chave à autenticação do usuário
     * (`AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL`, nativo a partir de `minSdk = 30`),
     * mantendo `setInvalidatedByBiometricEnrollment(false)` conforme `seguranca.md` §3.2.
     */
    fun getOrCreateLocalKek(
        alias: String = LOCAL_KEK_ALIAS,
        requireUserAuthentication: Boolean = false,
    ): SecretKey {
        val keyStore = loadAndroidKeyStore()
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) {
            return existing
        }
        return try {
            generateLocalKek(
                alias = alias,
                useStrongBox = true,
                requireUserAuthentication = requireUserAuthentication,
            )
        } catch (_: StrongBoxUnavailableException) {
            generateLocalKek(
                alias = alias,
                useStrongBox = false,
                requireUserAuthentication = requireUserAuthentication,
            )
        }
    }

    /**
     * Inicializa um `Cipher` de cifragem com `LOCAL_KEK` (usado para `BiometricPrompt.CryptoObject`).
     * Propaga [KeyPermanentlyInvalidatedException] para que a UI entre em `RECOVERY_REQUIRED`.
     */
    @Throws(KeyPermanentlyInvalidatedException::class)
    fun createEncryptCipher(
        alias: String = LOCAL_KEK_ALIAS,
        requireUserAuthentication: Boolean = false,
    ): Cipher {
        val key = getOrCreateLocalKek(alias, requireUserAuthentication)
        return Cipher.getInstance(AES_GCM_TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
    }

    /**
     * Inicializa um `Cipher` de decifragem com `LOCAL_KEK` e IV fornecido
     * (usado para `BiometricPrompt.CryptoObject` ao desbloquear a `DB_DEK`).
     */
    @Throws(KeyPermanentlyInvalidatedException::class)
    fun createDecryptCipher(
        iv: ByteArray,
        alias: String = LOCAL_KEK_ALIAS,
        requireUserAuthentication: Boolean = false,
    ): Cipher {
        val key = getOrCreateLocalKek(alias, requireUserAuthentication)
        return Cipher.getInstance(AES_GCM_TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        }
    }

    /**
     * Envolve (cifra) a `DB_DEK` utilizando a `LOCAL_KEK` (ou um `Cipher` já autenticado via `CryptoObject`).
     */
    fun wrapDek(
        dbDek: ByteArray,
        authenticatedCipher: Cipher? = null,
        alias: String = LOCAL_KEK_ALIAS,
    ): WrappedKeyMaterial {
        require(dbDek.size == DB_DEK_SIZE_BYTES) {
            "DB_DEK must be $DB_DEK_SIZE_BYTES bytes"
        }
        val cipher = authenticatedCipher ?: createEncryptCipher(alias = alias, requireUserAuthentication = false)
        val ciphertext = cipher.doFinal(dbDek)
        val iv = cipher.iv
        return WrappedKeyMaterial(
            ivBase64 = Base64.getEncoder().encodeToString(iv),
            ciphertextBase64 = Base64.getEncoder().encodeToString(ciphertext),
        )
    }

    /**
     * Desenvolve (decifra) a `DB_DEK` utilizando a `LOCAL_KEK` (ou um `Cipher` já autenticado via `CryptoObject`).
     * O chamador DEVE zerar o `ByteArray` retornado (`wipe(dek)`) após abrir o banco SQLCipher.
     */
    fun unwrapDek(
        wrapped: WrappedKeyMaterial,
        authenticatedCipher: Cipher? = null,
        alias: String = LOCAL_KEK_ALIAS,
    ): ByteArray {
        val iv = Base64.getDecoder().decode(wrapped.ivBase64)
        val ciphertext = Base64.getDecoder().decode(wrapped.ciphertextBase64)
        return try {
            val cipher = authenticatedCipher
                ?: createDecryptCipher(iv = iv, alias = alias, requireUserAuthentication = false)
            cipher.doFinal(ciphertext)
        } finally {
            wipe(iv)
            wipe(ciphertext)
        }
    }

    /**
     * Remove a `LOCAL_KEK` do Android Keystore (usado apenas no fluxo explícito de `WIPED`/reset).
     */
    fun deleteLocalKek(alias: String = LOCAL_KEK_ALIAS) {
        val keyStore = loadAndroidKeyStore()
        if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
        }
    }

    private fun generateLocalKek(
        alias: String,
        useStrongBox: Boolean,
        requireUserAuthentication: Boolean,
    ): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE_PROVIDER)
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(LOCAL_KEK_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .setIsStrongBoxBacked(useStrongBox)

        if (requireUserAuthentication) {
            builder
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                    0,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(30)
            }
        }

        keyGenerator.init(builder.build())
        return keyGenerator.generateKey()
    }

    private fun loadAndroidKeyStore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) }

    companion object {
        const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val LOCAL_KEK_ALIAS = "prostate_tracker_local_kek_v1"
        const val LOCAL_BIOMETRIC_KEK_ALIAS = "prostate_tracker_local_bio_kek_v1"
        const val DB_DEK_SIZE_BYTES = 32
        private const val LOCAL_KEK_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

        /**
         * Limpa de forma segura um array de bytes sensível da memória.
         */
        fun wipe(bytes: ByteArray?) {
            bytes?.fill(0)
        }

        /**
         * Limpa de forma segura um array de caracteres sensível da memória.
         */
        fun wipe(chars: CharArray?) {
            chars?.fill('\u0000')
        }
    }
}
