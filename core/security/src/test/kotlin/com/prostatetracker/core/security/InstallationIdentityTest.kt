package com.prostatetracker.core.security

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class InstallationIdentityTest {

    private class InMemoryDataStore(
        initial: AppPreferences = AppPreferences(),
    ) : DataStore<AppPreferences> {
        private val state = MutableStateFlow(initial)
        override val data: Flow<AppPreferences> = state
        override suspend fun updateData(transform: suspend (t: AppPreferences) -> AppPreferences): AppPreferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }

    @Test
    fun `getOrCreateLocalDeviceId generates valid UUID once and remains stable across calls`() = runTest {
        val store = SecurePreferencesStore(InMemoryDataStore())

        val firstId = store.getOrCreateLocalDeviceId()
        val secondId = store.getOrCreateLocalDeviceId()
        val requiredId = store.requireValidLocalDeviceId()

        assertEquals(firstId, secondId)
        assertEquals(firstId, requiredId)
        assertEquals(UUID.fromString(firstId).toString(), firstId)

        val prefs = store.currentPreferences()
        assertTrue(prefs.localInstallationIdentityInitialized)
        assertEquals(firstId, prefs.localInstallationDeviceId)
    }

    @Test
    fun `AppPreferences toString redacts localInstallationDeviceId and initialized flag`() = runTest {
        val store = SecurePreferencesStore(InMemoryDataStore())
        val deviceId = store.getOrCreateLocalDeviceId()

        val rendered = store.currentPreferences().toString()
        assertFalse(rendered.contains(deviceId))
        assertFalse(rendered.contains("localInstallationDeviceId"))
        assertFalse(rendered.contains("localInstallationIdentityInitialized"))
    }

    @Test
    fun `corrupted identity after initialization fails closed without silent regeneration`() = runTest {
        val corruptedCases = listOf(null, "", "   ", "not-a-uuid", "1-2-3-4-5")

        for (corruptedValue in corruptedCases) {
            val dataStore = InMemoryDataStore(
                AppPreferences(
                    localInstallationDeviceId = corruptedValue,
                    localInstallationIdentityInitialized = true,
                ),
            )
            val store = SecurePreferencesStore(dataStore)

            var threwGetOrCreate = false
            try {
                store.getOrCreateLocalDeviceId()
            } catch (_: InstallationIdentityCorruptedException) {
                threwGetOrCreate = true
            }
            assertTrue(threwGetOrCreate, "Expected InstallationIdentityCorruptedException for '$corruptedValue'")

            var threwRequire = false
            try {
                store.requireValidLocalDeviceId()
            } catch (_: InstallationIdentityCorruptedException) {
                threwRequire = true
            }
            assertTrue(threwRequire, "Expected InstallationIdentityCorruptedException for '$corruptedValue'")

            // Fail-closed: estado corrompido não foi regenerado silenciosamente
            val prefs = store.currentPreferences()
            assertTrue(prefs.localInstallationIdentityInitialized)
            assertEquals(corruptedValue, prefs.localInstallationDeviceId)
        }
    }

    @Test
    fun `recoverLocalDeviceIdExplicitly replaces corrupted identity with fresh valid UUID`() = runTest {
        val dataStore = InMemoryDataStore(
            AppPreferences(
                localInstallationDeviceId = "corrupted-id",
                localInstallationIdentityInitialized = true,
            ),
        )
        val store = SecurePreferencesStore(dataStore)

        val recovered = store.recoverLocalDeviceIdExplicitly()
        assertEquals(UUID.fromString(recovered).toString(), recovered)
        assertEquals(recovered, store.requireValidLocalDeviceId())
        assertTrue(store.currentPreferences().localInstallationIdentityInitialized)
    }

    @Test
    fun `preexisting valid UUID before initialization flag is preserved and marked initialized`() = runTest {
        val presetUuid = UUID.randomUUID().toString()
        val store = SecurePreferencesStore(
            InMemoryDataStore(
                AppPreferences(
                    localInstallationDeviceId = presetUuid,
                    localInstallationIdentityInitialized = false,
                ),
            ),
        )

        val resolved = store.getOrCreateLocalDeviceId()
        assertEquals(presetUuid, resolved)
        assertTrue(store.currentPreferences().localInstallationIdentityInitialized)
    }

    @Test
    fun `clearAll resets installation identity and allows generating a new distinct UUID`() = runTest {
        val store = SecurePreferencesStore(InMemoryDataStore())
        val originalId = store.getOrCreateLocalDeviceId()

        store.clearAll()
        val afterClear = store.currentPreferences()
        assertNull(afterClear.localInstallationDeviceId)
        assertFalse(afterClear.localInstallationIdentityInitialized)

        val postWipeId = store.getOrCreateLocalDeviceId()
        assertNotEquals(originalId, postWipeId)
        assertTrue(store.currentPreferences().localInstallationIdentityInitialized)
    }

    @Test
    fun `two independent installations or simulated reinstall generate distinct causal identities`() = runTest {
        val installA = SecurePreferencesStore(InMemoryDataStore())
        val installB = SecurePreferencesStore(InMemoryDataStore())

        val idA = installA.getOrCreateLocalDeviceId()
        val idB = installB.getOrCreateLocalDeviceId()

        assertNotEquals(idA, idB)
    }
}
