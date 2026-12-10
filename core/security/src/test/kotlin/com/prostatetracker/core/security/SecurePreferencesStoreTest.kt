package com.prostatetracker.core.security

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class SecurePreferencesStoreTest {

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
    fun `initial AppPreferences has personal indicator disabled and null threshold`() = runTest {
        val store = SecurePreferencesStore(InMemoryDataStore())

        val prefs = store.currentPreferences()
        assertFalse(prefs.personalIndicatorEnabled)
        assertNull(prefs.personalIndicatorThresholdNgMl)
    }

    @Test
    fun `savePersonalIndicator persists valid positive BigDecimal and allows disabling`() = runTest {
        val store = SecurePreferencesStore(InMemoryDataStore())

        store.savePersonalIndicator(enabled = true, thresholdNgMl = "0.40")
        val enabledPrefs = store.currentPreferences()
        assertTrue(enabledPrefs.personalIndicatorEnabled)
        assertEquals("0.40", enabledPrefs.personalIndicatorThresholdNgMl)

        store.savePersonalIndicator(enabled = false, thresholdNgMl = "0.40")
        val disabledKeepingThreshold = store.currentPreferences()
        assertFalse(disabledKeepingThreshold.personalIndicatorEnabled)
        assertEquals("0.40", disabledKeepingThreshold.personalIndicatorThresholdNgMl)

        store.savePersonalIndicator(enabled = false, thresholdNgMl = null)
        val cleared = store.currentPreferences()
        assertFalse(cleared.personalIndicatorEnabled)
        assertNull(cleared.personalIndicatorThresholdNgMl)
    }

    @Test
    fun `savePersonalIndicator rejects enabling with null threshold`() {
        val store = SecurePreferencesStore(InMemoryDataStore())

        assertThrows(IllegalArgumentException::class.java) {
            runTest {
                store.savePersonalIndicator(enabled = true, thresholdNgMl = null)
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "   ", "0", "0.00", "-0.40", "-1", "abc", "NaN", "Infinity", " 0.40"])
    fun `savePersonalIndicator rejects invalid threshold values when enabled or disabled`(invalidValue: String) {
        val store = SecurePreferencesStore(InMemoryDataStore())

        assertThrows(IllegalArgumentException::class.java) {
            runTest {
                store.savePersonalIndicator(enabled = true, thresholdNgMl = invalidValue)
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runTest {
                store.savePersonalIndicator(enabled = false, thresholdNgMl = invalidValue)
            }
        }
    }
}
