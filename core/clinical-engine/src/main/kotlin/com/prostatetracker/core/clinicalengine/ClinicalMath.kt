package com.prostatetracker.core.clinicalengine

import com.prostatetracker.core.model.CalculatedMetric
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.NormalizedPsaExam
import com.prostatetracker.core.model.PsaUnit
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Núcleo matemático determinístico da Camada 2 (`CALCULATED`).
 * Todos os cálculos usam estritamente `BigDecimal` com precisão intermediária >= 12 casas
 * e arredondamento final `RoundingMode.HALF_UP`.
 *
 * Invariantes:
 * - Zero `NaN`, zero `Infinity`, zero `ArithmeticException` por divisão por zero.
 * - Valores indetectáveis nunca são substituídos silenciosamente por zero em divisões.
 * - Nenhuma multiplicação cega ×2 para 5-ARIs.
 * - PSADT explicitamente ausente na v1.
 */
object ClinicalMath {
    private const val INTERNAL_SCALE = 12
    private val DAYS_PER_YEAR = BigDecimal("365.25")
    private val HUNDRED = BigDecimal("100")
    private val ELLIPSOID_FACTOR = BigDecimal("0.52")
    private val FACTOR_NG_DL = BigDecimal("0.01")
    private val FACTOR_PG_ML = BigDecimal("0.001")

    const val MIN_PSAV_MEASUREMENTS = 3
    const val MIN_PSAV_SPAN_DAYS = 548L
    const val MIN_FIVE_ARI_STABILIZATION_DAYS = 180L

    data class DeltaCalculationResult(
        val deltaAbs: CalculatedMetric,
        val deltaPct: CalculatedMetric,
        val deltaDays: Long?,
    )

    data class PsavPoint(
        val date: LocalDate,
        val psaNgMl: BigDecimal,
    )

    data class PsavCalculationResult(
        val metric: CalculatedMetric,
        val measurementCount: Int,
        val spanDays: Long?,
    )

    data class PsadCalculationResult(
        val metric: CalculatedMetric,
        val volumeCcExact: BigDecimal?,
        val volumeCcDisplay: BigDecimal?,
    )

    data class FiveAriNadirResult(
        val nadirMetric: CalculatedMetric,
        val nadirDate: LocalDate?,
        val deltaFromNadirMetric: CalculatedMetric,
        val isConfirmedRiseAboveNadir: Boolean,
        val isIsolatedRiseAboveNadir: Boolean = false,
        val stableExamCount: Int,
    )

    /**
     * FORMULA-UNIT-001: Normalização canônica para ng/mL (sem perda intermediária de precisão).
     */
    fun normalizeToNgMl(value: BigDecimal, unit: PsaUnit): BigDecimal = when (unit) {
        PsaUnit.NG_ML -> value
        PsaUnit.UG_L -> value
        PsaUnit.NG_DL -> value.multiply(FACTOR_NG_DL)
        PsaUnit.PG_ML -> value.multiply(FACTOR_PG_ML)
    }

    /**
     * Arredondamento de exibição para PSA em ng/mL (2 casas decimais HALF_UP).
     */
    fun roundPsaDisplay(valueNgMl: BigDecimal): BigDecimal =
        valueNgMl.setScale(2, RoundingMode.HALF_UP)

    /**
     * FORMULA-DELTA-001: Variação absoluta (ng/mL) e percentual (%) entre dois exames consecutivos.
     */
    fun calculateDelta(
        current: NormalizedPsaExam,
        previous: NormalizedPsaExam,
        labChanged: Boolean = false,
    ): DeltaCalculationResult {
        val deltaDays = ChronoUnit.DAYS.between(previous.collectionDate, current.collectionDate)
        val flags = if (labChanged) setOf("LAB_CHANGED_CAUTION") else emptySet()

        if (deltaDays <= 0L) {
            return DeltaCalculationResult(
                deltaAbs = CalculatedMetric(
                    status = MetricStatus.INSUFFICIENT_DATA,
                    unit = "ng/mL",
                    formulaId = "FORMULA-DELTA-001",
                    flags = flags,
                ),
                deltaPct = CalculatedMetric(
                    status = MetricStatus.INSUFFICIENT_DATA,
                    unit = "%",
                    formulaId = "FORMULA-DELTA-001",
                    flags = flags,
                ),
                deltaDays = deltaDays,
            )
        }

        val rawDeltaAbs = current.psaTotalNgMl.subtract(previous.psaTotalNgMl)
        val roundedDeltaAbs = rawDeltaAbs.setScale(2, RoundingMode.HALF_UP)

        val absFlags = buildSet {
            addAll(flags)
            if (previous.isUndetectable || current.isUndetectable) {
                add("UNDETECTABLE_CAUTION")
            }
        }

        val deltaAbsMetric = CalculatedMetric(
            status = MetricStatus.APPLICABLE,
            value = rawDeltaAbs,
            displayValue = roundedDeltaAbs,
            unit = "ng/mL",
            formulaId = "FORMULA-DELTA-001",
            flags = absFlags,
        )

        if (previous.isUndetectable || previous.psaTotalNgMl.compareTo(BigDecimal.ZERO) == 0) {
            return DeltaCalculationResult(
                deltaAbs = deltaAbsMetric,
                deltaPct = CalculatedMetric(
                    status = MetricStatus.NOT_APPLICABLE_ZERO_BASELINE,
                    value = null,
                    displayValue = null,
                    unit = "%",
                    formulaId = "FORMULA-DELTA-001",
                    flags = absFlags,
                ),
                deltaDays = deltaDays,
            )
        }

        val rawPct = rawDeltaAbs
            .divide(previous.psaTotalNgMl, INTERNAL_SCALE, RoundingMode.HALF_UP)
            .multiply(HUNDRED)
        val roundedPct = rawPct.setScale(1, RoundingMode.HALF_UP)

        return DeltaCalculationResult(
            deltaAbs = deltaAbsMetric,
            deltaPct = CalculatedMetric(
                status = MetricStatus.APPLICABLE,
                value = roundedPct,
                displayValue = roundedPct,
                unit = "%",
                formulaId = "FORMULA-DELTA-001",
                flags = flags,
            ),
            deltaDays = deltaDays,
        )
    }

    /**
     * FORMULA-FPSA-001: Relação PSA Livre / PSA Total (%fPSA), com validação física rigorosa.
     */
    fun calculateFreeToTotalRatioPercent(
        psaFreeNgMl: BigDecimal?,
        psaTotalNgMl: BigDecimal,
        isTotalUndetectable: Boolean = false,
    ): CalculatedMetric {
        if (psaFreeNgMl == null) {
            return CalculatedMetric(
                status = MetricStatus.INSUFFICIENT_DATA,
                unit = "%",
                formulaId = "FORMULA-FPSA-001",
            )
        }
        if (psaFreeNgMl < BigDecimal.ZERO || psaFreeNgMl > psaTotalNgMl) {
            return CalculatedMetric(
                status = MetricStatus.INVALID_INPUT,
                unit = "%",
                formulaId = "FORMULA-FPSA-001",
                flags = setOf("PSA_FREE_EXCEEDS_TOTAL"),
            )
        }
        if (isTotalUndetectable || psaTotalNgMl.compareTo(BigDecimal.ZERO) == 0) {
            return CalculatedMetric(
                status = MetricStatus.NOT_APPLICABLE_ZERO_TOTAL,
                unit = "%",
                formulaId = "FORMULA-FPSA-001",
            )
        }

        val ratio = psaFreeNgMl
            .divide(psaTotalNgMl, INTERNAL_SCALE, RoundingMode.HALF_UP)
            .multiply(HUNDRED)
            .setScale(1, RoundingMode.HALF_UP)

        val flags = if (psaTotalNgMl < BigDecimal("2.50") || psaTotalNgMl > BigDecimal("10.00")) {
            setOf("OUTSIDE_CLINICAL_UTILITY_ZONE")
        } else {
            emptySet()
        }

        return CalculatedMetric(
            status = MetricStatus.APPLICABLE,
            value = ratio,
            displayValue = ratio,
            unit = "%",
            formulaId = "FORMULA-FPSA-001",
            flags = flags,
        )
    }

    /**
     * FORMULA-PSAD-001 (parte 1): Volume prostático exato pelo método do elipsoide (L × W × H × 0,52).
     * Retorna o valor sem arredondamento intermediário para evitar erro cumulativo na PSAD.
     */
    fun calculateEllipsoidVolumeCc(
        lengthCm: BigDecimal,
        widthCm: BigDecimal,
        heightCm: BigDecimal,
    ): BigDecimal {
        require(lengthCm > BigDecimal.ZERO && widthCm > BigDecimal.ZERO && heightCm > BigDecimal.ZERO) {
            "Ellipsoid dimensions must be strictly positive"
        }
        return lengthCm.multiply(widthCm).multiply(heightCm).multiply(ELLIPSOID_FACTOR)
    }

    /**
     * Arredondamento de exibição do volume prostático (1 casa decimal HALF_UP).
     */
    fun roundVolumeDisplayCc(volumeCcExact: BigDecimal): BigDecimal =
        volumeCcExact.setScale(1, RoundingMode.HALF_UP)

    /**
     * FORMULA-PSAD-001 (parte 2): Densidade do PSA (ng/mL/cm³).
     * Armazena 3 casas decimais (`value`) e exibe 2 casas decimais (`displayValue`), ambos HALF_UP.
     */
    fun calculatePsad(
        psaTotalNgMl: BigDecimal,
        volumeCcExact: BigDecimal?,
        extraFlags: Set<String> = emptySet(),
    ): PsadCalculationResult {
        if (volumeCcExact == null) {
            return PsadCalculationResult(
                metric = CalculatedMetric(
                    status = MetricStatus.INSUFFICIENT_DATA,
                    unit = "ng/mL/cm3",
                    formulaId = "FORMULA-PSAD-001",
                    flags = extraFlags,
                ),
                volumeCcExact = null,
                volumeCcDisplay = null,
            )
        }
        if (volumeCcExact <= BigDecimal.ZERO || psaTotalNgMl < BigDecimal.ZERO) {
            return PsadCalculationResult(
                metric = CalculatedMetric(
                    status = MetricStatus.INVALID_INPUT,
                    unit = "ng/mL/cm3",
                    formulaId = "FORMULA-PSAD-001",
                    flags = extraFlags,
                ),
                volumeCcExact = volumeCcExact,
                volumeCcDisplay = null,
            )
        }

        val rawPsad = psaTotalNgMl.divide(volumeCcExact, INTERNAL_SCALE, RoundingMode.HALF_UP)
        val storedPsad = rawPsad.setScale(3, RoundingMode.HALF_UP)
        val displayPsad = rawPsad.setScale(2, RoundingMode.HALF_UP)

        return PsadCalculationResult(
            metric = CalculatedMetric(
                status = MetricStatus.APPLICABLE,
                value = storedPsad,
                displayValue = displayPsad,
                unit = "ng/mL/cm3",
                formulaId = "FORMULA-PSAD-001",
                flags = extraFlags,
            ),
            volumeCcExact = volumeCcExact,
            volumeCcDisplay = roundVolumeDisplayCc(volumeCcExact),
        )
    }

    /**
     * FORMULA-PSAV-001: Velocidade do PSA por Regressão Linear OLS (ng/mL/ano).
     * Exige >= 3 medições válidas (sem interferência aguda), janela >= 548 dias (18 meses)
     * e ausência de transição de 5-ARI dentro da janela.
     */
    fun calculatePsavOls(
        points: List<PsavPoint>,
        hasFiveAriTransitionInWindow: Boolean = false,
        hasLabChangeInSeries: Boolean = false,
    ): PsavCalculationResult {
        if (hasFiveAriTransitionInWindow) {
            return PsavCalculationResult(
                metric = CalculatedMetric(
                    status = MetricStatus.NOT_APPLICABLE_5ARI_TRANSITION,
                    unit = "ng/mL/year",
                    formulaId = "FORMULA-PSAV-001",
                ),
                measurementCount = points.size,
                spanDays = if (points.size >= 2) ChronoUnit.DAYS.between(points.first().date, points.last().date) else null,
            )
        }

        if (points.size < MIN_PSAV_MEASUREMENTS) {
            val span = if (points.size >= 2) ChronoUnit.DAYS.between(points.first().date, points.last().date) else null
            return PsavCalculationResult(
                metric = CalculatedMetric(
                    status = MetricStatus.INSUFFICIENT_DATA,
                    unit = "ng/mL/year",
                    formulaId = "FORMULA-PSAV-001",
                ),
                measurementCount = points.size,
                spanDays = span,
            )
        }

        val sorted = points.sortedBy { it.date }
        val firstDate = sorted.first().date
        val spanDays = ChronoUnit.DAYS.between(firstDate, sorted.last().date)

        if (spanDays < MIN_PSAV_SPAN_DAYS) {
            return PsavCalculationResult(
                metric = CalculatedMetric(
                    status = MetricStatus.INSUFFICIENT_DATA,
                    unit = "ng/mL/year",
                    formulaId = "FORMULA-PSAV-001",
                ),
                measurementCount = sorted.size,
                spanDays = spanDays,
            )
        }

        val n = BigDecimal(sorted.size)
        val xs = sorted.map { point ->
            BigDecimal(ChronoUnit.DAYS.between(firstDate, point.date))
                .divide(DAYS_PER_YEAR, INTERNAL_SCALE, RoundingMode.HALF_UP)
        }
        val ys = sorted.map { it.psaNgMl }

        val meanX = xs.fold(BigDecimal.ZERO) { acc, v -> acc.add(v) }
            .divide(n, INTERNAL_SCALE, RoundingMode.HALF_UP)
        val meanY = ys.fold(BigDecimal.ZERO) { acc, v -> acc.add(v) }
            .divide(n, INTERNAL_SCALE, RoundingMode.HALF_UP)

        var numerator = BigDecimal.ZERO
        var denominator = BigDecimal.ZERO
        for (i in sorted.indices) {
            val dx = xs[i].subtract(meanX)
            val dy = ys[i].subtract(meanY)
            numerator = numerator.add(dx.multiply(dy))
            denominator = denominator.add(dx.multiply(dx))
        }

        if (denominator.compareTo(BigDecimal.ZERO) == 0) {
            return PsavCalculationResult(
                metric = CalculatedMetric(
                    status = MetricStatus.INSUFFICIENT_DATA,
                    unit = "ng/mL/year",
                    formulaId = "FORMULA-PSAV-001",
                ),
                measurementCount = sorted.size,
                spanDays = spanDays,
            )
        }

        val slope = numerator
            .divide(denominator, INTERNAL_SCALE, RoundingMode.HALF_UP)
            .setScale(2, RoundingMode.HALF_UP)

        val flags = if (hasLabChangeInSeries) setOf("CAUTION_LAB_CHANGE_IN_SERIES") else emptySet()

        return PsavCalculationResult(
            metric = CalculatedMetric(
                status = MetricStatus.APPLICABLE,
                value = slope,
                displayValue = slope,
                unit = "ng/mL/year",
                formulaId = "FORMULA-PSAV-001",
                flags = flags,
            ),
            measurementCount = sorted.size,
            spanDays = spanDays,
        )
    }

    /**
     * FORMULA-5ARI-001: Avaliação do nadir pós-estabilização (>= 180 dias de uso contínuo)
     * e detecção de elevação confirmada sobre o nadir (NUNCA multiplicação cega ×2).
     */
    fun evaluateFiveAriNadir(
        normalizedExams: List<NormalizedPsaExam>,
        fiveAriStartDate: LocalDate?,
    ): FiveAriNadirResult {
        if (fiveAriStartDate == null) {
            return FiveAriNadirResult(
                nadirMetric = CalculatedMetric(status = MetricStatus.INSUFFICIENT_DATA, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
                nadirDate = null,
                deltaFromNadirMetric = CalculatedMetric(status = MetricStatus.INSUFFICIENT_DATA, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
                isConfirmedRiseAboveNadir = false,
                stableExamCount = 0,
            )
        }

        val stableExams = normalizedExams
            .filter { exam ->
                !exam.isConfoundedPreAnalytical &&
                    ChronoUnit.DAYS.between(fiveAriStartDate, exam.collectionDate) >= MIN_FIVE_ARI_STABILIZATION_DAYS
            }
            .sortedWith(compareBy<NormalizedPsaExam> { it.collectionDate }.thenBy { it.examId })

        if (stableExams.isEmpty()) {
            return FiveAriNadirResult(
                nadirMetric = CalculatedMetric(status = MetricStatus.INSUFFICIENT_DATA, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
                nadirDate = null,
                deltaFromNadirMetric = CalculatedMetric(status = MetricStatus.INSUFFICIENT_DATA, unit = "ng/mL", formulaId = "FORMULA-5ARI-001"),
                isConfirmedRiseAboveNadir = false,
                stableExamCount = 0,
            )
        }

        // Menor PSA observado na fase estável (em empate, preserva a data mais antiga de nadir)
        var nadirExam = stableExams.first()
        for (exam in stableExams) {
            if (exam.psaTotalNgMl < nadirExam.psaTotalNgMl) {
                nadirExam = exam
            }
        }

        val latestStable = stableExams.last()
        val deltaFromNadir = latestStable.psaTotalNgMl
            .subtract(nadirExam.psaTotalNgMl)
            .setScale(2, RoundingMode.HALF_UP)

        // Elevação confirmada sobre o nadir: >= 2 exames válidos consecutivos pós-nadir com PSA > nadir
        val postNadirExams = stableExams.filter { it.collectionDate.isAfter(nadirExam.collectionDate) }
        val latestGlobal = normalizedExams.lastOrNull()
        val isLatestUnconfounded = latestGlobal != null && !latestGlobal.isConfoundedPreAnalytical
        val isConfirmedRise = isLatestUnconfounded &&
            postNadirExams.size >= 2 &&
            postNadirExams.takeLast(2).all { it.psaTotalNgMl > nadirExam.psaTotalNgMl }

        // D6: Primeira elevação isolada acima do nadir (ainda não confirmada por 2 exames consecutivos)
        val isIsolatedRise = isLatestUnconfounded &&
            !isConfirmedRise &&
            postNadirExams.isNotEmpty() &&
            postNadirExams.last().psaTotalNgMl > nadirExam.psaTotalNgMl

        return FiveAriNadirResult(
            nadirMetric = CalculatedMetric(
                status = MetricStatus.APPLICABLE,
                value = nadirExam.psaTotalNgMl.setScale(2, RoundingMode.HALF_UP),
                displayValue = nadirExam.psaTotalDisplayNgMl,
                unit = "ng/mL",
                formulaId = "FORMULA-5ARI-001",
            ),
            nadirDate = nadirExam.collectionDate,
            deltaFromNadirMetric = CalculatedMetric(
                status = MetricStatus.APPLICABLE,
                value = deltaFromNadir,
                displayValue = deltaFromNadir,
                unit = "ng/mL",
                formulaId = "FORMULA-5ARI-001",
            ),
            isConfirmedRiseAboveNadir = isConfirmedRise,
            isIsolatedRiseAboveNadir = isIsolatedRise,
            stableExamCount = stableExams.size,
        )
    }
}
