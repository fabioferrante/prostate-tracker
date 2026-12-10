package com.prostatetracker.app

import com.prostatetracker.app.export.PdfReportContentBuilder
import com.prostatetracker.app.flavor.FlavorModule
import com.prostatetracker.app.navigation.Routes
import com.prostatetracker.app.ui.screens.ExamComparisonCalculator
import com.prostatetracker.app.ui.screens.TwoExamComparisonResult
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.personal.PersonalAttentionConfig
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

class AppArchitectureAndFlavorTest {

    @Test
    fun `FlavorModule capabilities match BuildConfig for active flavor`() {
        val capabilities = FlavorModule.provideDistributionCapabilities()
        assertEquals(BuildConfig.CLINICAL_ENGINE_ENABLED, capabilities.isClinicalInterpretationEnabled)
        assertTrue(capabilities.flavorLabel.isNotBlank())
    }

    @Test
    fun `Routes contract covers all 21 screens including T18-T21 and exactly 4 dock destinations`() {
        assertEquals(21, Routes.allScreenIds.size)
        assertEquals("T01", Routes.allScreenIds.first())
        assertEquals("T21", Routes.allScreenIds.last())
        assertEquals("about/transparency", Routes.T17_ABOUT_TRANSPARENCY)
        assertEquals("main/agenda", Routes.T18_AGENDA)
        assertEquals(
            setOf(Routes.T04_DASHBOARD, Routes.T07_HISTORY, Routes.T18_AGENDA, Routes.T15_SETTINGS),
            Routes.dockRoutes,
        )
        assertEquals("exam/form", Routes.examForm())
        assertEquals("exam/form?examId=ex-1", Routes.examForm("ex-1"))
        assertEquals("exam/detail/ex-1", Routes.examDetail("ex-1"))
        assertEquals("exam/compare?a=ex-1&b=ex-2", Routes.examCompare("ex-1", "ex-2"))
        assertEquals("agenda/detail/ev-1", Routes.agendaDetail("ev-1"))
        assertEquals("agenda/form?mode=MANUAL", Routes.agendaForm())
        assertEquals("agenda/form?mode=PHYSICIAN", Routes.agendaForm(Routes.AGENDA_MODE_PHYSICIAN))
    }

    @Test
    fun `T10 ExamComparisonCalculator computes delta and interval WITHOUT annualized rate`() {
        val examA = PsaExam(
            id = "e1",
            psaTotalOriginal = BigDecimal("2.00"),
            originalUnit = PsaUnit.NG_ML,
            collectionDate = LocalDate.of(2025, 1, 1),
            laboratoryName = "Lab A",
            calibrationStandard = CalibrationStandard.WHO_96_670,
        )
        val examB = PsaExam(
            id = "e2",
            psaTotalOriginal = BigDecimal("2.50"),
            originalUnit = PsaUnit.NG_ML,
            collectionDate = LocalDate.of(2025, 7, 2),
            laboratoryName = "Lab B",
            calibrationStandard = CalibrationStandard.HYBRITECH,
        )

        val result = ExamComparisonCalculator.compare(examA, examB)

        assertEquals(182L, result.intervalDays)
        assertEquals(BigDecimal("0.50"), result.deltaAbsoluteNgMl)
        assertEquals(BigDecimal("25.0"), result.deltaPercent)
        assertNull(result.deltaPercentGuardReason)
        assertTrue(result.methodOrLabChanged)

        // Garantia estrutural: T10 NUNCA expõe taxa anualizada entre 2 pontos
        val fieldNames = TwoExamComparisonResult::class.java.declaredFields.map { it.name.lowercase() }
        assertFalse(fieldNames.any { it.contains("annual") || it.contains("velocity") || it.contains("peryear") })
    }

    @Test
    fun `T10 ExamComparisonCalculator guards against zero or undetectable baseline`() {
        val undetectable = PsaExam(
            id = "u1",
            psaTotalOriginal = null,
            isUndetectable = true,
            detectionLimitNgMl = BigDecimal("0.01"),
            originalUnit = PsaUnit.NG_ML,
            collectionDate = LocalDate.of(2025, 1, 1),
        )
        val later = PsaExam(
            id = "u2",
            psaTotalOriginal = BigDecimal("0.05"),
            originalUnit = PsaUnit.NG_ML,
            collectionDate = LocalDate.of(2025, 6, 1),
        )

        val result = ExamComparisonCalculator.compare(undetectable, later)
        assertNull(result.deltaPercent)
        assertEquals(
            com.prostatetracker.app.ui.screens.DeltaPercentGuardReason.UNDETECTABLE_EXAM,
            result.deltaPercentGuardReason,
        )
    }

    @Test
    fun `PdfReportContentBuilder suppresses interpretive indicators in storeNeutral and oncology blocked modes`() {
        val standardProfile = PatientProfile(
            id = "p1",
            birthDate = LocalDate.of(1968, 4, 10),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        )
        val oncologyProfile = standardProfile.copy(hasPriorProstateCancerDiagnosis = true)
        val exams = listOf(
            PsaExam(
                id = "e1",
                psaTotalOriginal = BigDecimal("3.20"),
                psaFreeOriginal = BigDecimal("0.70"),
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2026, 2, 10),
                laboratoryName = "Lab Central",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )

        val neutralReport = PdfReportContentBuilder.build(
            profile = standardProfile,
            exams = exams,
            snapshot = null,
            isClinicalInterpretationEnabled = false,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale("pt", "BR"),
        )
        assertTrue(neutralReport.modeLabel.contains("Store Neutral"))
        assertEquals(1, neutralReport.examRows.size)
        assertTrue(neutralReport.calculatedIndicatorLines.first().contains("suprimidos", ignoreCase = true))
        assertTrue(neutralReport.guidelineAppliedLine.contains("1.0.0-v1-2026.12"))

        val oncologyReport = PdfReportContentBuilder.build(
            profile = oncologyProfile,
            exams = exams,
            snapshot = null,
            isClinicalInterpretationEnabled = true,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale("pt", "BR"),
        )
        assertTrue(oncologyReport.modeLabel.contains("RULE-GATE-001"))
        assertEquals(1, oncologyReport.examRows.size)
        assertTrue(oncologyReport.calculatedIndicatorLines.first().contains("suprimidos", ignoreCase = true))
    }

    @Test
    fun `PdfReportContentBuilder includes personal indicator block when active and omits when inactive`() {
        val profile = PatientProfile(
            id = "p1",
            birthDate = LocalDate.of(1968, 4, 10),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        )
        val exams = listOf(
            PsaExam(
                id = "e1",
                psaTotalOriginal = BigDecimal("2.00"),
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2025, 10, 10),
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
            PsaExam(
                id = "e2",
                psaTotalOriginal = BigDecimal("2.50"),
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2026, 4, 10),
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )

        val activeEval = PersonalAttentionEvaluator.evaluate(
            config = PersonalAttentionConfig(
                enabled = true,
                absoluteDeltaThresholdNgMl = BigDecimal("0.40"),
            ),
            chronologicalExams = exams,
        )
        val inactiveEval = PersonalAttentionEvaluator.evaluate(
            config = PersonalAttentionConfig(enabled = false, absoluteDeltaThresholdNgMl = null),
            chronologicalExams = exams,
        )

        val ptWithIndicator = PdfReportContentBuilder.build(
            profile = profile,
            exams = exams,
            snapshot = null,
            isClinicalInterpretationEnabled = true,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale("pt", "BR"),
            personalAttentionEvaluation = activeEval,
        )
        assertEquals("Indicador pessoal — critério configurado pelo usuário", ptWithIndicator.personalAttentionHeader)
        assertTrue(ptWithIndicator.personalAttentionLines.any { it.contains("+0,50 ng/mL") })

        val enWithIndicator = PdfReportContentBuilder.build(
            profile = profile,
            exams = exams,
            snapshot = null,
            isClinicalInterpretationEnabled = true,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale.US,
            personalAttentionEvaluation = activeEval,
        )
        assertEquals("Personal indicator — user-configured criterion", enWithIndicator.personalAttentionHeader)
        assertTrue(enWithIndicator.personalAttentionLines.any { it.contains("+0.50 ng/mL") })

        val withoutIndicator = PdfReportContentBuilder.build(
            profile = profile,
            exams = exams,
            snapshot = null,
            isClinicalInterpretationEnabled = true,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale.US,
            personalAttentionEvaluation = inactiveEval,
        )
        assertNull(withoutIndicator.personalAttentionHeader)
        assertTrue(withoutIndicator.personalAttentionLines.isEmpty())
    }

    @Test
    fun `PdfReportContentBuilder formats undetectable fallback limit according to locale`() {
        val undetectableNoLimit = listOf(
            PsaExam(
                id = "u1",
                psaTotalOriginal = null,
                isUndetectable = true,
                detectionLimitNgMl = null,
                originalUnit = PsaUnit.NG_ML,
                collectionDate = LocalDate.of(2026, 3, 15),
            ),
        )

        val enReport = PdfReportContentBuilder.build(
            profile = null,
            exams = undetectableNoLimit,
            snapshot = null,
            isClinicalInterpretationEnabled = false,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale.US,
        )
        assertEquals("< 0.01 ng/mL", enReport.examRows.first().psaTotalLabel)

        val ptReport = PdfReportContentBuilder.build(
            profile = null,
            exams = undetectableNoLimit,
            snapshot = null,
            isClinicalInterpretationEnabled = false,
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            locale = Locale("pt", "BR"),
        )
        assertEquals("< 0,01 ng/mL", ptReport.examRows.first().psaTotalLabel)
    }
}
