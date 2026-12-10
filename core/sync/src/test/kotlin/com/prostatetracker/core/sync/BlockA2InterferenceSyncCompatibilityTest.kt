package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.PreAnalyticalInterferenceEntity
import com.prostatetracker.core.model.InterferenceType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class BlockA2InterferenceSyncCompatibilityTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun legacyBackupJsonWithoutResolvedDateDeserializesCleanly() {
        val legacyJson = """
            {
              "id": "ev-legacy",
              "examId": "ex-1",
              "interferenceType": "UTI_ACTIVE_OR_LT_6W",
              "hoursBeforeCollection": null,
              "notes": "legacy",
              "createdAt": 1000,
              "updatedAt": 2000
            }
        """.trimIndent()

        val decoded = json.decodeFromString<SyncPreAnalyticalInterferenceRecord>(legacyJson)
        assertNull(decoded.eventDateIso)
        assertNull(decoded.resolvedDateIso)

        val entity = decoded.toEntity()
        assertEquals(InterferenceType.UTI_ACTIVE_OR_LT_6W, entity.interferenceType)
        assertNull(entity.eventDate)
        assertNull(entity.resolvedDate)
    }

    @Test
    fun interferenceWithEventAndResolvedDatesRoundTripsThroughSync() {
        val entity = PreAnalyticalInterferenceEntity(
            id = "ev-2",
            examId = "ex-2",
            interferenceType = InterferenceType.ACUTE_OR_RECENT_PROSTATITIS_LT_6W,
            eventDate = LocalDate.of(2026, 11, 1),
            resolvedDate = LocalDate.of(2026, 11, 18),
            createdAt = 1000L,
            updatedAt = 2000L,
        )
        val encoded = json.encodeToString(entity.toSyncRecord())
        val decoded = json.decodeFromString<SyncPreAnalyticalInterferenceRecord>(encoded).toEntity()
        assertEquals(LocalDate.of(2026, 11, 1), decoded.eventDate)
        assertEquals(LocalDate.of(2026, 11, 18), decoded.resolvedDate)
    }
}
