package com.prostatetracker.core.database

import androidx.room.TypeConverter
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.PsaUnit
import java.math.BigDecimal
import java.time.LocalDate

/**
 * TypeConverters oficiais do Room (`modelo-dados.md` §1):
 * - `BigDecimal` <-> `TEXT` decimal canônico (`toPlainString()`), jamais `REAL`/IEEE-754.
 * - `LocalDate` <-> `TEXT` ISO-8601 (`YYYY-MM-DD`), jamais epoch millis.
 * - Enums clínicos canônicos de `:core:model`.
 */
class ProstateTrackerTypeConverters {

    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? = value?.toPlainString()

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? = value?.takeIf { it.isNotBlank() }?.let(::BigDecimal)

    @TypeConverter
    fun fromLocalDate(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun toLocalDate(value: String?): LocalDate? = value?.takeIf { it.isNotBlank() }?.let(LocalDate::parse)

    @TypeConverter
    fun fromGuidelineProfile(value: GuidelineProfile?): String? = value?.name

    @TypeConverter
    fun toGuidelineProfile(value: String?): GuidelineProfile? =
        value?.let { GuidelineProfile.valueOf(it) }

    @TypeConverter
    fun fromPsaUnit(value: PsaUnit?): String? = value?.name

    @TypeConverter
    fun toPsaUnit(value: String?): PsaUnit? =
        value?.let { PsaUnit.valueOf(it) }

    @TypeConverter
    fun fromCalibrationStandard(value: CalibrationStandard?): String? = value?.name

    @TypeConverter
    fun toCalibrationStandard(value: String?): CalibrationStandard? =
        value?.let { CalibrationStandard.valueOf(it) }

    @TypeConverter
    fun fromEngineStatus(value: EngineStatus?): String? = value?.name

    @TypeConverter
    fun toEngineStatus(value: String?): EngineStatus? =
        value?.let { EngineStatus.valueOf(it) }

    @TypeConverter
    fun fromInterferenceType(value: InterferenceType?): String? = value?.name

    @TypeConverter
    fun toInterferenceType(value: String?): InterferenceType? =
        value?.let { InterferenceType.valueOf(it) }
}
