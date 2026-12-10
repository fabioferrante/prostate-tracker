package com.prostatetracker.core.model

import java.time.LocalDate

/**
 * Classificação operacional de prioridade clínica do produto (Bloco A.1 / A.2).
 * Não representa escore diagnóstico ou classificação médica autônoma.
 */
enum class TemporalPriority {
    P0_BLOCKED,
    P1_PRIORITY_MEDICAL_EVALUATION,
    P2_CONFIRMATORY_REPEAT,
    P3_CONDITIONED_FOLLOW_UP,
    P4_PERIODIC_PREVENTIVE,
    P5_INFORMATIONAL,
}

/**
 * Natureza da orientação temporal produzida pelo motor clínico.
 */
enum class TemporalGuidanceKind {
    /** Bloqueio absoluto de geração temporal (ex.: ONCOLOGY_BLOCKED, INVALID_INPUT). */
    BLOCKED,

    /** Orientação exclusivamente informativa, sem prazo numérico convertível em data. */
    INFORMATIONAL_ONLY,

    /**
     * Sugestão temporal condicional estritamente opt-in, fundamentada em janela explícita
     * de diretriz ou padrão pré-analítico/farmacológico verificado.
     */
    CONDITIONAL_WINDOW_SUGGESTION,
}

/**
 * Unidade explícita da janela temporal (sem valores fictícios ou zero).
 */
enum class TemporalUnit {
    HOURS,
    DAYS,
    WEEKS,
    MONTHS,
    YEARS,
}

/**
 * Marco de referência a partir do qual uma janela temporal condicional é contada.
 */
enum class TemporalAnchorType {
    EXAM_COLLECTION_DATE,
    INTERFERENCE_RESOLUTION_DATE,
    INTERFERENCE_EVENT_DATE,
    MEDICATION_START_DATE,
    NONE,
}

/**
 * Motivo explícito pelo qual nenhuma janela numérica foi gerada ou a geração foi bloqueada.
 */
enum class TemporalBlockReason {
    ONCOLOGY_BLOCKED,
    INVALID_PHYSICAL_INPUT,
    PRIORITY_MEDICAL_EVALUATION_REQUIRED,
    MISSING_INTERFERENCE_RESOLUTION_DATE,
    MISSING_INTERFERENCE_EVENT_DATE,
    MISSING_FIVE_ARI_STATUS,
    MISSING_MEDICATION_START_DATE,
    NO_NUMERIC_GUIDELINE_INTERVAL,
    AGE_BELOW_GUIDELINE_START,
    AGE_REQUIRES_LIFE_EXPECTANCY_EVALUATION,
    INSUFFICIENT_CLINICAL_DATA,
    NON_SCREENING_POLICY,
    DISTRIBUTION_FLAVOR_NEUTRAL,
}

/**
 * Especificação tipada de uma janela temporal fundamentada.
 * Permite janelas abertas em um dos extremos (ex.: EAU "até 8 anos" -> `minAmount = null, maxAmount = 8`;
 * biópsia "pelo menos 6 semanas" -> `minAmount = 6, maxAmount = null`) sem inventar valores fictícios.
 */
data class TemporalWindowSpec(
    val minAmount: Int? = null,
    val maxAmount: Int? = null,
    val unit: TemporalUnit,
    val anchorType: TemporalAnchorType,
    val anchorDate: LocalDate? = null,
    val earliestDate: LocalDate? = null,
    val latestDate: LocalDate? = null,
) {
    init {
        require(minAmount != null || maxAmount != null) {
            "TemporalWindowSpec requer ao menos minAmount ou maxAmount"
        }
        require(minAmount == null || minAmount > 0) { "minAmount deve ser positivo" }
        require(maxAmount == null || maxAmount > 0) { "maxAmount deve ser positivo" }
        if (minAmount != null && maxAmount != null) {
            require(minAmount <= maxAmount) { "minAmount não pode exceder maxAmount" }
        }
    }
}

/**
 * Contrato tipado de orientação temporal produzido pelo Motor Clínico (Bloco A.2).
 *
 * Separação arquitetural:
 * `Motor clínico -> TemporalFollowUpGuidance -> (Futura Agenda opt-in) -> (Futuras Notificações)`
 *
 * Invariantes obrigatórias:
 * - Independente de Android, Compose, Room e WorkManager.
 * - `window` é estritamente `null` quando `kind != CONDITIONAL_WINDOW_SUGGESTION`.
 * - Jamais contém datas ou intervalos fictícios; ausência de prazo é representada explicitamente.
 * - Jamais incorpora ou é influenciado pelo Indicador Pessoal de Atenção (`USER-INDICATOR-001`).
 */
data class TemporalFollowUpGuidance(
    val priority: TemporalPriority,
    val kind: TemporalGuidanceKind,
    val window: TemporalWindowSpec? = null,
    val requiresUserConfirmation: Boolean = true,
    val requiresPhysicianDiscussion: Boolean = true,
    val allowsManualPhysicianDate: Boolean = true,
    val blockReason: TemporalBlockReason? = null,
    val sourceRuleId: String,
    val suppressedRuleIds: List<String> = emptyList(),
    val guidelineProfile: GuidelineProfile,
    val guidelineVersion: String,
    val ruleCatalogVersion: String,
    val referenceIds: List<String>,
    val justificationKey: RuleMessageKey,
    val conditionsSummary: List<String> = emptyList(),
    val sourceDataRefs: List<String> = emptyList(),
    val evaluationSnapshotId: String,
    val isPersonalIndicatorExcluded: Boolean = true,
) {
    init {
        if (kind == TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION) {
            require(window != null) {
                "CONDITIONAL_WINDOW_SUGGESTION requer TemporalWindowSpec fundamentado"
            }
            require(requiresUserConfirmation) {
                "Sugestões temporais clínicas são estritamente opt-in (requiresUserConfirmation = true)"
            }
        } else {
            require(window == null) {
                "Orientação $kind não pode carregar janela temporal numérica"
            }
        }
        require(isPersonalIndicatorExcluded) {
            "USER-INDICATOR-001 nunca pode originar ou alterar TemporalFollowUpGuidance"
        }
    }
}
