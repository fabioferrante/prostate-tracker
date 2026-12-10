package com.prostatetracker.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.prostatetracker.app.flavor.DefaultDistributionCapabilities
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.screens.T04DashboardScreen
import com.prostatetracker.app.ui.screens.T07HistoryScreen
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Valida na UI Compose real que T04 (Resumo) e T07 (Histórico) exibem o banner
 * `PtClinicalBanner(CAUTION)` quando `clinicalEvaluationError != null` (M-01).
 */
@RunWith(AndroidJUnit4::class)
class ClinicalEvaluationErrorUiInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun errorUiState(): MainUiState = MainUiState(
        isLoading = false,
        preferencesLoaded = true,
        capabilities = DefaultDistributionCapabilities(
            isClinicalInterpretationEnabled = true,
            flavorLabel = "Personal",
        ),
        profile = PatientProfile(
            id = "p-ui",
            birthDate = LocalDate.of(1966, 1, 1),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        ),
        exams = listOf(
            PsaExam(
                id = "e-1",
                psaTotalOriginal = BigDecimal("2.40"),
                collectionDate = LocalDate.of(2026, 11, 20),
            ),
        ),
        latestSnapshot = null,
        clinicalEvaluationError = "Evaluation failed",
    )

    @Test
    fun t04DashboardDisplaysClinicalEvaluationErrorBanner() {
        val expectedTitle = context.getString(R.string.clinical_eval_error_title)
        composeRule.setContent {
            PtTheme {
                T04DashboardScreen(
                    uiState = errorUiState(),
                    onRegisterExam = {},
                    onOpenExamDetail = {},
                    onOpenInterpretation = {},
                    onOpenProfile = {},
                    onOpenExport = {},
                    onOpenFactors = {},
                    onOpenReferences = {},
                    onOpenOncologyGate = {},
                    onOpenSettings = {},
                )
            }
        }
        composeRule.onNodeWithText(expectedTitle).assertIsDisplayed()
    }

    @Test
    fun t07HistoryDisplaysClinicalEvaluationErrorBanner() {
        val expectedTitle = context.getString(R.string.clinical_eval_error_title)
        composeRule.setContent {
            PtTheme {
                T07HistoryScreen(
                    uiState = errorUiState(),
                    onOpenExamDetail = {},
                    onCompareExams = { _, _ -> },
                    onRegisterExam = {},
                )
            }
        }
        composeRule.onNodeWithText(expectedTitle).assertIsDisplayed()
    }
}
