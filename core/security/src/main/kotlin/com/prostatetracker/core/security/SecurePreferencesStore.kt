package com.prostatetracker.core.security

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.dataStoreFile
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Serializer Jetpack DataStore que cifra e autentica `AppPreferences` (JSON)
 * utilizando Google Tink AEAD (`AES256_GCM`).
 * Substitui integralmente `EncryptedSharedPreferences` (proibido por `seguranca.md` §2.1).
 */
class EncryptedAppPreferencesSerializer(
    private val aead: Aead,
    private val json: Json = defaultJson,
) : Serializer<AppPreferences> {

    override val defaultValue: AppPreferences = AppPreferences()

    override suspend fun readFrom(input: InputStream): AppPreferences {
        val encryptedBytes = input.readBytes()
        if (encryptedBytes.isEmpty()) {
            return defaultValue
        }
        return try {
            val plaintext = aead.decrypt(encryptedBytes, ASSOCIATED_DATA)
            val decoded = plaintext.toString(StandardCharsets.UTF_8)
            json.decodeFromString<AppPreferences>(decoded)
        } catch (e: Exception) {
            throw CorruptionException("Unable to decrypt or deserialize AppPreferences", e)
        }
    }

    override suspend fun writeTo(t: AppPreferences, output: OutputStream) {
        val plaintext = json.encodeToString(t).toByteArray(StandardCharsets.UTF_8)
        val encrypted = aead.encrypt(plaintext, ASSOCIATED_DATA)
        output.write(encrypted)
    }

    companion object {
        private val ASSOCIATED_DATA = "prostate_tracker_app_prefs_v1".toByteArray(StandardCharsets.UTF_8)

        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}

/**
 * Repositório seguro de preferências baseado em Jetpack DataStore + Google Tink AEAD (`AES256_GCM`).
 */
@Singleton
class SecurePreferencesStore(
    private val dataStore: DataStore<AppPreferences>,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(
        dataStore = createDefaultDataStore(context),
    )

    val preferencesFlow: Flow<AppPreferences> = dataStore.data

    suspend fun currentPreferences(): AppPreferences = dataStore.data.first()

    suspend fun update(transform: (AppPreferences) -> AppPreferences): AppPreferences =
        dataStore.updateData(transform)

    suspend fun setThemeMode(themeMode: ThemeMode) {
        update { it.copy(themeMode = themeMode) }
    }

    suspend fun setLanguageTag(languageTag: String) {
        update { it.copy(languageTag = languageTag) }
    }

    suspend fun setGuidelineProfile(guidelineProfile: String) {
        update { it.copy(guidelineProfile = guidelineProfile) }
    }

    suspend fun setAnalyticsOptInEnabled(enabled: Boolean) {
        update { it.copy(analyticsOptInEnabled = enabled) }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        update { it.copy(biometricEnabled = enabled) }
    }

    suspend fun setLockTimeoutSeconds(seconds: Int) {
        require(seconds >= 0) { "lockTimeoutSeconds must be non-negative" }
        update { it.copy(lockTimeoutSeconds = seconds) }
    }

    suspend fun setSyncConfiguration(
        syncEnabled: Boolean,
        googleAccountEmail: String? = null,
        lastSyncEpochMillis: Long? = null,
    ) {
        update { current ->
            current.copy(
                syncEnabled = syncEnabled,
                googleAccountEmail = googleAccountEmail ?: current.googleAccountEmail,
                lastSyncEpochMillis = lastSyncEpochMillis ?: current.lastSyncEpochMillis,
            )
        }
    }

    suspend fun saveWrappedDbDek(wrappedCompact: String) {
        update { it.copy(dbDekWrappedBase64 = wrappedCompact) }
    }

    suspend fun saveWrappedSyncDek(wrappedCompact: String?) {
        update { it.copy(syncDekWrappedBase64 = wrappedCompact) }
    }

    suspend fun saveVaultSalt(vaultSaltBase64: String) {
        update { it.copy(vaultSaltBase64 = vaultSaltBase64) }
    }

    /**
     * Persiste a configuração do Indicador Pessoal (`USER-INDICATOR-001`).
     * Guarda obrigatória: se `enabled == true`, `thresholdNgMl` DEVE ser um `BigDecimal` válido e `> 0`.
     * Mesmo quando `enabled == false`, qualquer valor não-nulo de `thresholdNgMl` é validado como `BigDecimal > 0`.
     */
    suspend fun savePersonalIndicator(enabled: Boolean, thresholdNgMl: String?) {
        val canonicalThreshold: String? = if (thresholdNgMl == null) {
            if (enabled) {
                throw IllegalArgumentException(
                    "Personal indicator threshold must be a positive BigDecimal when enabled",
                )
            }
            null
        } else {
            val trimmed = thresholdNgMl
            if (trimmed.isBlank() || trimmed.any { it.isWhitespace() }) {
                throw IllegalArgumentException("Personal indicator threshold cannot be blank or contain whitespace")
            }
            val parsed = try {
                BigDecimal(trimmed)
            } catch (e: NumberFormatException) {
                throw IllegalArgumentException("Personal indicator threshold must be a valid BigDecimal", e)
            }
            if (parsed.compareTo(BigDecimal.ZERO) <= 0) {
                throw IllegalArgumentException("Personal indicator threshold must be strictly greater than zero")
            }
            parsed.toPlainString()
        }

        update { current ->
            current.copy(
                personalIndicatorEnabled = enabled,
                personalIndicatorThresholdNgMl = canonicalThreshold,
            )
        }
    }

    suspend fun setAgendaClinicalSuggestionsEnabled(enabled: Boolean) {
        update { it.copy(agendaClinicalSuggestionsEnabled = enabled) }
    }

    suspend fun setAgendaNotificationsEnabled(enabled: Boolean) {
        update { it.copy(agendaNotificationsEnabled = enabled) }
    }

    suspend fun setAgendaLeadDays(leadDays: Int) {
        require(leadDays in 0..30) { "agendaLeadDays must be between 0 and 30" }
        update { it.copy(agendaLeadDays = leadDays) }
    }

    suspend fun setAgendaNotificationTime(hour: Int, minute: Int) {
        require(hour in 0..23) { "agendaNotificationHour must be between 0 and 23" }
        require(minute in 0..59) { "agendaNotificationMinute must be between 0 and 59" }
        update {
            it.copy(
                agendaNotificationHour = hour,
                agendaNotificationMinute = minute,
            )
        }
    }

    suspend fun setAgendaStrictLockscreenPrivacy(strict: Boolean) {
        update { it.copy(agendaStrictLockscreenPrivacy = strict) }
    }

    suspend fun resetAgendaPreferences() {
        update {
            it.copy(
                agendaClinicalSuggestionsEnabled = AppPreferences.DEFAULT_AGENDA_CLINICAL_SUGGESTIONS_ENABLED,
                agendaNotificationsEnabled = AppPreferences.DEFAULT_AGENDA_NOTIFICATIONS_ENABLED,
                agendaLeadDays = AppPreferences.DEFAULT_AGENDA_LEAD_DAYS,
                agendaNotificationHour = AppPreferences.DEFAULT_AGENDA_NOTIFICATION_HOUR,
                agendaNotificationMinute = AppPreferences.DEFAULT_AGENDA_NOTIFICATION_MINUTE,
                agendaStrictLockscreenPrivacy = AppPreferences.DEFAULT_AGENDA_STRICT_LOCKSCREEN_PRIVACY,
            )
        }
    }

    /**
     * Retorna a identidade causal estável desta instalação (`localInstallationDeviceId`).
     *
     * Garantia G1 (Bloco B.3.2):
     * - Se já inicializada (`localInstallationIdentityInitialized == true`), valida estritamente
     *   o UUID armazenado; se nulo, vazio ou inválido, lança [InstallationIdentityCorruptedException]
     *   (fail-closed, sem regeneração silenciosa).
     * - Se ainda não inicializada, preserva UUID válido pré-existente ou gera um novo UUID v4 uma única vez,
     *   marcando `localInstallationIdentityInitialized = true`.
     */
    suspend fun getOrCreateLocalDeviceId(): String {
        var resolvedId: String? = null
        update { current ->
            if (current.localInstallationIdentityInitialized) {
                val existing = current.localInstallationDeviceId
                if (!isValidInstallationUuid(existing)) {
                    throw InstallationIdentityCorruptedException(
                        "Local installation causal identity is missing or corrupted after initialization",
                    )
                }
                resolvedId = existing
                current
            } else {
                val existing = current.localInstallationDeviceId
                val nextId = when {
                    existing == null -> UUID.randomUUID().toString()
                    isValidInstallationUuid(existing) -> existing
                    else -> throw InstallationIdentityCorruptedException(
                        "Local installation causal identity contains an invalid UUID value",
                    )
                }
                resolvedId = nextId
                current.copy(
                    localInstallationDeviceId = nextId,
                    localInstallationIdentityInitialized = true,
                )
            }
        }
        return requireNotNull(resolvedId) {
            "Failed to resolve local installation device id"
        }
    }

    /**
     * Valida estritamente a identidade causal local sem regeneração silenciosa quando corrompida.
     * Inicializa apenas na primeira execução (`localInstallationIdentityInitialized == false`).
     */
    suspend fun requireValidLocalDeviceId(): String {
        val current = currentPreferences()
        return if (current.localInstallationIdentityInitialized) {
            val existing = current.localInstallationDeviceId
            if (!isValidInstallationUuid(existing)) {
                throw InstallationIdentityCorruptedException(
                    "Local installation causal identity is corrupted; explicit recovery required",
                )
            }
            existing!!
        } else {
            getOrCreateLocalDeviceId()
        }
    }

    /**
     * Recuperação explícita da identidade causal (chamada apenas sob fluxo explícito de recuperação
     * ou pós-wipe). Gera um novo UUID v4 válido e marca a identidade como inicializada.
     */
    suspend fun recoverLocalDeviceIdExplicitly(): String {
        val freshId = UUID.randomUUID().toString()
        update { current ->
            current.copy(
                localInstallationDeviceId = freshId,
                localInstallationIdentityInitialized = true,
            )
        }
        return freshId
    }

    suspend fun clearAll() {
        update { AppPreferences() }
    }

    companion object {
        private const val DATASTORE_FILE_NAME = "prostate_tracker_secure_prefs.enc"
        private const val TINK_KEYSET_NAME = "prostate_tracker_tink_prefs_keyset"
        private const val TINK_PREFS_FILE = "prostate_tracker_tink_keyset_storage"
        private const val TINK_MASTER_KEY_URI = "android-keystore://prostate_tracker_tink_master_key"

        internal fun isValidInstallationUuid(candidate: String?): Boolean {
            if (candidate.isNullOrBlank()) return false
            if (candidate != candidate.trim()) return false
            return try {
                val parsed = UUID.fromString(candidate)
                parsed.toString().equals(candidate, ignoreCase = true)
            } catch (_: IllegalArgumentException) {
                false
            }
        }

        private fun createDefaultDataStore(context: Context): DataStore<AppPreferences> {
            AeadConfig.register()
            val keysetHandle = AndroidKeysetManager.Builder()
                .withSharedPref(context, TINK_KEYSET_NAME, TINK_PREFS_FILE)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri(TINK_MASTER_KEY_URI)
                .build()
                .keysetHandle
            val aead = keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            return DataStoreFactory.create(
                serializer = EncryptedAppPreferencesSerializer(aead),
                scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
                produceFile = { context.dataStoreFile(DATASTORE_FILE_NAME) },
            )
        }
    }
}
