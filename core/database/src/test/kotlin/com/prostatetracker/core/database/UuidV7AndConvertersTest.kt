package com.prostatetracker.core.database

import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.PsaUnit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/**
 * Testes unitários de `UuidV7Generator`, `ProstateTrackerTypeConverters` e redação `toString()` das entidades.
 */
class UuidV7AndConvertersTest {

    private val converters = ProstateTrackerTypeConverters()

    @Test
    fun `UUID v7 conforms to RFC 9562 version 7 variant 2 and preserves chronological order`() {
        val t1 = 1_796_438_400_000L
        val t2 = t1 + 1_500L
        val t3 = t2 + 60_000L

        val u1 = UuidV7Generator.generate(t1)
        val u2 = UuidV7Generator.generate(t2)
        val u3 = UuidV7Generator.generate(t3)

        listOf(u1, u2, u3).forEach { raw ->
            val parsed = UUID.fromString(raw)
            assertEquals(7, parsed.version(), "Expected UUID version 7")
            assertEquals(2, parsed.variant(), "Expected RFC 4122 variant 2")
        }

        assertEquals(t1, UuidV7Generator.extractTimestampMs(u1))
        assertEquals(t2, UuidV7Generator.extractTimestampMs(u2))
        assertEquals(t3, UuidV7Generator.extractTimestampMs(u3))

        assertTrue(u1 < u2, "UUID v7 must be lexicographically sortable by timestamp")
        assertTrue(u2 < u3, "UUID v7 must be lexicographically sortable by timestamp")
    }

    @Test
    fun `BigDecimal converter preserves exact canonical decimal precision without floating-point drift`() {
        val values = listOf("0.01", "3.42", "0.122", "50.61888", "0.000001")
        values.forEach { literal ->
            val bd = BigDecimal(literal)
            val encoded = converters.fromBigDecimal(bd)
            assertEquals(literal, encoded)
            assertEquals(0, bd.compareTo(converters.toBigDecimal(encoded)))
        }
        assertNull(converters.fromBigDecimal(null))
        assertNull(converters.toBigDecimal(null))
        assertNull(converters.toBigDecimal("   "))
    }

    @Test
    fun `LocalDate and enum converters round-trip accurately`() {
        val date = LocalDate.of(2026, 12, 5)
        assertEquals("2026-12-05", converters.fromLocalDate(date))
        assertEquals(date, converters.toLocalDate("2026-12-05"))

        GuidelineProfile.entries.forEach {
            assertEquals(it, converters.toGuidelineProfile(converters.fromGuidelineProfile(it)))
        }
        PsaUnit.entries.forEach {
            assertEquals(it, converters.toPsaUnit(converters.fromPsaUnit(it)))
        }
        CalibrationStandard.entries.forEach {
            assertEquals(it, converters.toCalibrationStandard(converters.fromCalibrationStandard(it)))
        }
        EngineStatus.entries.forEach {
            assertEquals(it, converters.toEngineStatus(converters.fromEngineStatus(it)))
        }
        InterferenceType.entries.forEach {
            assertEquals(it, converters.toInterferenceType(converters.fromInterferenceType(it)))
        }
    }

    @Test
    fun `entities redact PHI and clinical values in toString()`() {
        val profile = PatientProfileEntity(
            id = UuidV7Generator.generate(),
            displayName = "João da Silva",
            birthDate = LocalDate.of(1965, 5, 12),
            createdAt = 1L,
            updatedAt = 1L,
        )
        assertFalse(profile.toString().contains("João"))
        assertFalse(profile.toString().contains("1965"))
        assertEquals("PatientProfileEntity(id=***)", profile.toString())

        val exam = PsaExamEntity(
            id = UuidV7Generator.generate(),
            patientId = profile.id,
            collectionDate = LocalDate.of(2026, 11, 20),
            psaTotalOriginal = BigDecimal("4.20"),
            psaTotalNgMl = BigDecimal("4.20"),
            createdAt = 1L,
            updatedAt = 1L,
        )
        assertFalse(exam.toString().contains("4.20"))
        assertFalse(exam.toString().contains("2026-11-20"))
        assertEquals("PsaExamEntity(id=***)", exam.toString())
    }
}
