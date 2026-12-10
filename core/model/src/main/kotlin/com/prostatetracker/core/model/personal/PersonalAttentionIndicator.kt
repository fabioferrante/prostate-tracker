package com.prostatetracker.core.model.personal

import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale

/**
 * Identificador canônico do Indicador Pessoal configurável pelo usuário.
 * Permanece 100% isolado do motor clínico oficial (`:core:clinical-engine` e `:core:guidelines`).
 */
const val USER_INDICATOR_ID = "USER-INDICATOR-001"

/**
 * Configuração do Indicador Pessoal de Atenção por variação absoluta consecutiva de PSA.
 *
 * Estado inicial obrigatório: desativado (`enabled = false`) e sem valor padrão (`absoluteDeltaThresholdNgMl = null`).
 * Nenhum alerta pessoal é disparado antes de o usuário configurar explicitamente um valor > 0.
 */
data class PersonalAttentionConfig(
    val enabled: Boolean = false,
    val absoluteDeltaThresholdNgMl: BigDecimal? = null,
) {
    val isActive: Boolean
        get() = enabled &&
            absoluteDeltaThresholdNgMl != null &&
            absoluteDeltaThresholdNgMl.compareTo(BigDecimal.ZERO) > 0
}

/**
 * Erros estruturados de validação do limite de variação absoluta do Indicador Pessoal.
 */
enum class PersonalThresholdValidationError {
    EMPTY,
    INVALID_FORMAT,
    ZERO_OR_NEGATIVE,
    NON_FINITE,
    EXCESSIVE_PRECISION,
}

/**
 * Resultado da validação de entrada textual para o limite do Indicador Pessoal.
 */
sealed interface PersonalThresholdValidationResult {
    data class Valid(val thresholdNgMl: BigDecimal) : PersonalThresholdValidationResult
    data class Invalid(val error: PersonalThresholdValidationError) : PersonalThresholdValidationResult
}

/**
 * Registro de um par consecutivo de exames comparáveis cuja elevação absoluta de PSA
 * atingiu ou superou o limite configurado pelo usuário.
 */
data class PersonalAttentionMatch(
    val examId: String,
    val previousExamId: String,
    val examDate: LocalDate,
    val previousExamDate: LocalDate,
    val deltaNgMl: BigDecimal,
    val configuredThresholdNgMl: BigDecimal,
)

/**
 * Resultado completo da avaliação do Indicador Pessoal (`USER-INDICATOR-001`).
 */
data class PersonalAttentionEvaluation(
    val indicatorId: String = USER_INDICATOR_ID,
    val isActive: Boolean,
    val configuredThresholdNgMl: BigDecimal?,
    val triggeredMatches: List<PersonalAttentionMatch> = emptyList(),
    val latestMatch: PersonalAttentionMatch? = null,
    val triggeredExamIds: Set<String> = emptySet(),
    val skippedIncomparablePairsCount: Int = 0,
)

/**
 * Avaliador puro e determinístico do Indicador Pessoal (`USER-INDICATOR-001`).
 *
 * - Usa exclusivamente `BigDecimal` (zero `Float`/`Double`).
 * - Não altera nem interage com `DefaultClinicalEngine` ou diretrizes oficiais.
 * - Evita falsos alertas quando exames não são comparáveis (indetectáveis, sem valor numérico ou troca WHO vs Hybritech).
 */
object PersonalAttentionEvaluator {

    const val MAX_DECIMAL_PLACES = 4

    private val NON_FINITE_TOKENS = setOf(
        "nan",
        "+nan",
        "-nan",
        "infinity",
        "+infinity",
        "-infinity",
        "inf",
        "+inf",
        "-inf",
    )

    private val DECIMAL_PATTERN = Regex("^-?\\d+([.,]\\d+)?$")
    private val FACTOR_NG_DL = BigDecimal("0.01")
    private val FACTOR_PG_ML = BigDecimal("0.001")

    /**
     * Valida a entrada textual do limite pessoal em `ng/mL`.
     *
     * Regras:
     * - Rejeita vazio ou apenas espaços (`EMPTY`).
     * - Rejeita qualquer espaço interno/externo, letras ou múltiplos separadores (`INVALID_FORMAT`),
     *   evitando ambiguidade com separador de milhar.
     * - Rejeita `NaN`/`Infinity` (`NON_FINITE`).
     * - Aceita `,` ou `.` como separador decimal único.
     * - Rejeita zero ou valores negativos (`ZERO_OR_NEGATIVE`).
     * - Preserva precisão decimal exata em `BigDecimal` até 4 casas decimais (`EXCESSIVE_PRECISION`).
     */
    fun validateThresholdInput(
        raw: String,
        @Suppress("UNUSED_PARAMETER") locale: Locale = Locale.getDefault(),
    ): PersonalThresholdValidationResult {
        if (raw.isEmpty() || raw.isBlank()) {
            return PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.EMPTY)
        }
        if (raw.any { it.isWhitespace() }) {
            return PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.INVALID_FORMAT)
        }
        if (raw.lowercase(Locale.ROOT) in NON_FINITE_TOKENS) {
            return PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.NON_FINITE)
        }
        if (!DECIMAL_PATTERN.matches(raw)) {
            return PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.INVALID_FORMAT)
        }

        val normalized = raw.replace(',', '.')
        val parsed = try {
            BigDecimal(normalized)
        } catch (_: NumberFormatException) {
            return PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.INVALID_FORMAT)
        }

        if (parsed.compareTo(BigDecimal.ZERO) <= 0) {
            return PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.ZERO_OR_NEGATIVE)
        }

        val dotIndex = normalized.indexOf('.')
        if (dotIndex >= 0) {
            val fractionalLength = normalized.length - dotIndex - 1
            if (fractionalLength > MAX_DECIMAL_PLACES) {
                return PersonalThresholdValidationResult.Invalid(PersonalThresholdValidationError.EXCESSIVE_PRECISION)
            }
        }

        return PersonalThresholdValidationResult.Valid(parsed)
    }

    /**
     * Converte um valor de PSA da unidade original para a unidade canônica `ng/mL` em `BigDecimal`.
     */
    fun convertToNgMl(value: BigDecimal, unit: PsaUnit): BigDecimal = when (unit) {
        PsaUnit.NG_ML -> value
        PsaUnit.UG_L -> value
        PsaUnit.NG_DL -> value.multiply(FACTOR_NG_DL)
        PsaUnit.PG_ML -> value.multiply(FACTOR_PG_ML)
    }

    /**
     * Verifica se dois exames consecutivos têm calibração analítica compatível para comparação direta.
     * Troca conhecida entre `WHO_96_670` e `HYBRITECH` invalida a comparação direta (~20% de viés sistemático).
     */
    fun areCalibrationsCompatible(
        previous: CalibrationStandard,
        current: CalibrationStandard,
    ): Boolean {
        val whoToHybritech =
            previous == CalibrationStandard.WHO_96_670 && current == CalibrationStandard.HYBRITECH
        val hybritechToWho =
            previous == CalibrationStandard.HYBRITECH && current == CalibrationStandard.WHO_96_670
        return !(whoToHybritech || hybritechToWho)
    }

    /**
     * Avalia a série de exames sob a configuração do Indicador Pessoal.
     */
    fun evaluate(
        config: PersonalAttentionConfig,
        chronologicalExams: List<PsaExam>,
    ): PersonalAttentionEvaluation {
        val threshold = config.absoluteDeltaThresholdNgMl
        if (!config.enabled || threshold == null || threshold.compareTo(BigDecimal.ZERO) <= 0) {
            return PersonalAttentionEvaluation(
                isActive = false,
                configuredThresholdNgMl = threshold,
                triggeredMatches = emptyList(),
                latestMatch = null,
                triggeredExamIds = emptySet(),
                skippedIncomparablePairsCount = 0,
            )
        }

        val sortedExams = chronologicalExams.sortedWith(
            compareBy<PsaExam> { it.collectionDate }.thenBy { it.id },
        )
        val comparableExams = sortedExams.filter { exam ->
            !exam.isUndetectable && exam.psaTotalOriginal != null
        }

        val matches = mutableListOf<PersonalAttentionMatch>()
        var skippedIncomparablePairs = 0

        for (i in 1 until comparableExams.size) {
            val previous = comparableExams[i - 1]
            val current = comparableExams[i]

            if (!areCalibrationsCompatible(previous.calibrationStandard, current.calibrationStandard)) {
                skippedIncomparablePairs++
                continue
            }

            val previousNgMl = convertToNgMl(previous.psaTotalOriginal!!, previous.originalUnit)
            val currentNgMl = convertToNgMl(current.psaTotalOriginal!!, current.originalUnit)
            val delta = currentNgMl.subtract(previousNgMl).setScale(2, RoundingMode.HALF_UP)

            if (delta.compareTo(threshold) >= 0) {
                matches.add(
                    PersonalAttentionMatch(
                        examId = current.id,
                        previousExamId = previous.id,
                        examDate = current.collectionDate,
                        previousExamDate = previous.collectionDate,
                        deltaNgMl = delta,
                        configuredThresholdNgMl = threshold,
                    ),
                )
            }
        }

        val latestExamId = sortedExams.lastOrNull()?.id
        val latestMatch = matches.lastOrNull()?.takeIf { it.examId == latestExamId }

        return PersonalAttentionEvaluation(
            isActive = true,
            configuredThresholdNgMl = threshold,
            triggeredMatches = matches,
            latestMatch = latestMatch,
            triggeredExamIds = matches.map { it.examId }.toSet(),
            skippedIncomparablePairsCount = skippedIncomparablePairs,
        )
    }
}
