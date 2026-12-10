package com.prostatetracker.core.guidelines

import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.RiskTier
import com.prostatetracker.core.model.RuleMessageKey
import java.math.BigDecimal
import java.time.LocalDate

const val RuleCatalogVersion: String = "1.0.0-v1-2026.12"
const val EngineContractVersion: String = "1.0.0"
val RuleCatalogEffectiveDate: LocalDate = LocalDate.of(2026, 12, 5)

/**
 * Força da recomendação de RM multiparamétrica pré-biópsia segundo a diretriz.
 */
enum class MpMriRecommendationStrength {
    STRONG,
    CONDITIONAL_MAY_USE,
    NOT_APPLICABLE_NO_SCREENING,
}

/**
 * Posição da diretriz quanto ao Toque Retal (DRE) em homens assintomáticos.
 */
enum class DrePosition {
    COMPLEMENTARY_SUPPORTED,
    DEEMPHASIZED_ASYMPTOMATIC,
    OPTIONAL_SHARED_DECISION,
    SYMPTOMATIC_DIAGNOSTIC_ONLY,
}

/**
 * Referência bibliográfica auditável (REF-01 a REF-33).
 */
data class GuidelineReference(
    val id: String,
    val evidenceLevel: String,
    val institutionOrAuthors: String,
    val title: String,
    val yearOrVersion: String,
    val urlOrDoi: String,
)

/**
 * Metadados versionados de uma regra clínica do catálogo.
 */
data class GuidelineRuleMetadata(
    val ruleId: String,
    val name: String,
    val group: String,
    val catalogVersion: String = RuleCatalogVersion,
    val effectiveDate: LocalDate = RuleCatalogEffectiveDate,
    val referenceIds: List<String>,
    val limitationsSummary: String,
    val defaultMessageKey: RuleMessageKey,
)

/**
 * Parâmetros clínicos determinísticos de um perfil de diretriz.
 */
data class GuidelineProfileSpec(
    val profile: GuidelineProfile,
    val officialName: String,
    val version: String,
    val effectiveDate: LocalDate = RuleCatalogEffectiveDate,
    val referenceIds: List<String>,
    val standardStartAge: Int,
    val highRiskStartAge: Int,
    val veryHighGeneticStartAge: Int,
    val individualizeAge: Int,
    val typicalStopAge: Int,
    val lifeExpectancyThresholdYears: Int,
    val psaThresholdStandard: BigDecimal,
    /** true = `>= threshold` (ex.: ACS_2026, AUA_SUO_2026); false = `> threshold` (estrito, ex.: BR, EAU, NCCN). */
    val psaThresholdInclusive: Boolean,
    val psaThresholdOver75: BigDecimal? = null,
    val confirmRepeatWindowCode: String,
    val mpMriRecommendationStrength: MpMriRecommendationStrength,
    val drePosition: DrePosition,
    val supportsRoutineAsymptomaticScreening: Boolean,
    val contrastingProfiles: List<GuidelineProfile>,
    val knownDivergencesSummary: String,
) {
    fun startAgeFor(riskTier: RiskTier): Int = when (riskTier) {
        RiskTier.STANDARD -> standardStartAge
        RiskTier.HIGH -> highRiskStartAge
        RiskTier.VERY_HIGH_GENETIC -> veryHighGeneticStartAge
    }

    /**
     * Retorna o limiar operacional de PSA total (ng/mL) considerando idade e sintomas.
     * Para UK_NSC_NICE_2026 em sintomáticos, aplica limiares etários NICE NG12.
     */
    fun thresholdFor(patientAgeYears: Int, isSymptomatic: Boolean): BigDecimal {
        if (profile == GuidelineProfile.UK_NSC_NICE_2026 && isSymptomatic) {
            return when {
                patientAgeYears < 50 -> BigDecimal("2.50")
                patientAgeYears < 60 -> BigDecimal("3.50")
                patientAgeYears < 70 -> BigDecimal("4.50")
                else -> BigDecimal("6.50")
            }
        }
        if (psaThresholdOver75 != null && patientAgeYears > 75) {
            return psaThresholdOver75
        }
        return psaThresholdStandard
    }

    /**
     * Avalia se [psaTotalNgMl] atinge ou ultrapassa o limiar de elevação da diretriz.
     */
    fun isAboveElevationThreshold(
        psaTotalNgMl: BigDecimal,
        patientAgeYears: Int,
        isSymptomatic: Boolean,
    ): Boolean {
        val threshold = thresholdFor(patientAgeYears, isSymptomatic)
        val cmp = psaTotalNgMl.compareTo(threshold)
        return if (psaThresholdInclusive) cmp >= 0 else cmp > 0
    }
}
