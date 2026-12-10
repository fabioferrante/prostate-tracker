package com.prostatetracker.core.security

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Path

class AgendaPreferencesTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun defaultPreferencesFollowDecisionDB5OptionA() {
        val defaults = AppPreferences()
        assertTrue(defaults.agendaClinicalSuggestionsEnabled)
        assertFalse(defaults.agendaNotificationsEnabled)
        assertEquals(7, defaults.agendaLeadDays)
        assertEquals(9, defaults.agendaNotificationHour)
        assertEquals(0, defaults.agendaNotificationMinute)
        assertTrue(defaults.agendaStrictLockscreenPrivacy)
    }

    @Test
    fun legacyPreferencesJsonWithoutAgendaFieldsDeserializesWithDB5Defaults() = runTest {
        AeadConfig.register()
        val aead = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        val serializer = EncryptedAppPreferencesSerializer(aead)

        val legacyJson = """
            {"themeMode":"DARK","languageTag":"pt-BR","guidelineProfile":"EAU_2026","biometricEnabled":true}
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val encrypted = aead.encrypt(legacyJson, "prostate_tracker_app_prefs_v1".toByteArray(StandardCharsets.UTF_8))

        val decoded = serializer.readFrom(ByteArrayInputStream(encrypted))
        assertEquals(ThemeMode.DARK, decoded.themeMode)
        assertTrue(decoded.biometricEnabled)
        assertTrue(decoded.agendaClinicalSuggestionsEnabled)
        assertFalse(decoded.agendaNotificationsEnabled)
        assertEquals(7, decoded.agendaLeadDays)
        assertEquals(9, decoded.agendaNotificationHour)
        assertEquals(0, decoded.agendaNotificationMinute)
        assertTrue(decoded.agendaStrictLockscreenPrivacy)
    }

    @Test
    fun storeUpdatesValidatesAndResetsAgendaPreferences() = runTest {
        AeadConfig.register()
        val aead = KeysetHandle.generateNew(KeyTemplates.get("AES256_GCM"))
            .getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        val dataStore: DataStore<AppPreferences> = DataStoreFactory.create(
            serializer = EncryptedAppPreferencesSerializer(aead),
            scope = backgroundScope,
            produceFile = { tempDir.resolve("prefs_agenda_test.enc").toFile() },
        )
        val store = SecurePreferencesStore(dataStore)

        store.setAgendaClinicalSuggestionsEnabled(false)
        store.setAgendaNotificationsEnabled(true)
        store.setAgendaLeadDays(14)
        store.setAgendaNotificationTime(8, 30)
        store.setAgendaStrictLockscreenPrivacy(false)

        val updated = store.currentPreferences()
        assertFalse(updated.agendaClinicalSuggestionsEnabled)
        assertTrue(updated.agendaNotificationsEnabled)
        assertEquals(14, updated.agendaLeadDays)
        assertEquals(8, updated.agendaNotificationHour)
        assertEquals(30, updated.agendaNotificationMinute)
        assertFalse(updated.agendaStrictLockscreenPrivacy)

        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { store.setAgendaLeadDays(45) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { store.setAgendaNotificationTime(24, 0) }
        }

        store.resetAgendaPreferences()
        val reset = store.currentPreferences()
        assertTrue(reset.agendaClinicalSuggestionsEnabled)
        assertFalse(reset.agendaNotificationsEnabled)
        assertEquals(7, reset.agendaLeadDays)
        assertEquals(9, reset.agendaNotificationHour)
        assertEquals(0, reset.agendaNotificationMinute)
        assertTrue(reset.agendaStrictLockscreenPrivacy)
    }
}
