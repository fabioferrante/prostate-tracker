package com.prostatetracker.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prostatetracker.app.flavor.DefaultDistributionCapabilities
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.screens.T04DashboardScreen
import com.prostatetracker.app.ui.screens.T07HistoryScreen
import com.prostatetracker.app.ui.screens.T08ExamFormScreen
import com.prostatetracker.app.ui.screens.T09ExamDetailScreen
import com.prostatetracker.app.ui.screens.T15SettingsScreen
import com.prostatetracker.app.ui.screens.T17AboutTransparencyScreen
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.ThemeMode
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.personal.PersonalAttentionConfig
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluator
import com.prostatetracker.core.security.AppPreferences
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Gera evidências visuais oficiais (PNG) das telas da Etapa 2.2 em Tema Escuro e Tema Claro
 * usando dados 100% sintéticos e `captureToImage()` do Compose Test, preservando integralmente
 * a proteção `FLAG_SECURE` na `MainActivity` de produção.
 */
@RunWith(AndroidJUnit4::class)
class Stage22VisualEvidenceInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun captureStage22VisualEvidencesDarkAndLight() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val outDir = File(context.getExternalFilesDir(null), "evidencias_etapa_2_2").apply { mkdirs() }
        val state = buildSyntheticState()

        val scenarios = listOf(
            "01_dashboard_dark.png" to Pair(ThemeMode.DARK, "T04"),
            "02_dashboard_light.png" to Pair(ThemeMode.LIGHT, "T04"),
            "03_history_timeline_dark.png" to Pair(ThemeMode.DARK, "T07"),
            "04_history_timeline_light.png" to Pair(ThemeMode.LIGHT, "T07"),
            "05_exam_form_dark.png" to Pair(ThemeMode.DARK, "T08"),
            "06_exam_form_light.png" to Pair(ThemeMode.LIGHT, "T08"),
            "07_settings_personal_indicator_dark.png" to Pair(ThemeMode.DARK, "T15"),
            "08_settings_personal_indicator_light.png" to Pair(ThemeMode.LIGHT, "T15"),
            "09_about_transparency_dark.png" to Pair(ThemeMode.DARK, "T17"),
            "10_about_transparency_light.png" to Pair(ThemeMode.LIGHT, "T17"),
            "11_exam_detail_dark.png" to Pair(ThemeMode.DARK, "T09"),
            "12_exam_detail_light.png" to Pair(ThemeMode.LIGHT, "T09"),
        )

        var currentTheme by mutableStateOf(ThemeMode.DARK)
        var currentScreen by mutableStateOf("T04")

        composeRule.setContent {
            PtTheme(themeMode = currentTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = PtTheme.colors.surface,
                ) {
                    when (currentScreen) {
                        "T04" -> T04DashboardScreen(
                            uiState = state,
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
                        "T07" -> T07HistoryScreen(
                            uiState = state,
                            onRegisterExam = {},
                            onOpenExamDetail = {},
                            onCompareExams = { _, _ -> },
                        )
                        "T08" -> T08ExamFormScreen(
                            existingExam = null,
                            onClose = {},
                            onOpenFactorsGuide = {},
                            onSaveExam = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                        )
                        "T15" -> T15SettingsScreen(
                            uiState = state,
                            onSetThemeMode = {},
                            onSetLanguageTag = {},
                            onSetGuidelineProfile = {},
                            onSetBiometricEnabled = {},
                            onSetLockTimeoutSeconds = {},
                            onLockNow = {},
                            onConnectGoogleAccount = {},
                            onDisconnectGoogleAccount = {},
                            onToggleSync = {},
                            onManualSync = {},
                            onSavePersonalIndicator = { _, _, _ -> null },
                            onDisablePersonalIndicator = {},
                            onOpenProfile = {},
                            onOpenExport = {},
                            onOpenFactors = {},
                            onOpenReferences = {},
                            onOpenAboutTransparency = {},
                            onWipeAllData = {},
                        )
                        "T17" -> T17AboutTransparencyScreen(
                            uiState = state,
                            onBack = {},
                        )
                        "T09" -> T09ExamDetailScreen(
                            exam = state.exams.last(),
                            uiState = state,
                            onBack = {},
                            onEdit = {},
                            onCompare = {},
                            onExport = {},
                            onDelete = {},
                        )
                    }
                }
            }
        }

        for ((fileName, spec) in scenarios) {
            val (themeMode, screenKey) = spec
            composeRule.runOnIdle {
                currentTheme = themeMode
                currentScreen = screenKey
            }
            composeRule.waitForIdle()
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            val targetFile = File(outDir, fileName)
            FileOutputStream(targetFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            assertTrue("Screenshot $fileName deve ser salvo com bytes > 0", targetFile.exists() && targetFile.length() > 1_000L)
        }
    }

    private fun buildSyntheticState(): MainUiState {
        val profile = PatientProfile(
            id = "patient-evidence-2-2",
            birthDate = LocalDate.of(1966, 5, 18),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        )
        val exams = listOf(
            PsaExam(
                id = "ev-1",
                psaTotalOriginal = BigDecimal("2.10"),
                psaFreeOriginal = BigDecimal("0.48"),
                collectionDate = LocalDate.of(2024, 11, 10),
                laboratoryName = "Lab Sintetico Central",
                assayMethod = "Quimioluminescencia",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
            PsaExam(
                id = "ev-2",
                psaTotalOriginal = BigDecimal("2.45"),
                psaFreeOriginal = BigDecimal("0.52"),
                collectionDate = LocalDate.of(2025, 11, 12),
                laboratoryName = "Lab Sintetico Central",
                assayMethod = "Quimioluminescencia",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
            PsaExam(
                id = "ev-3",
                psaTotalOriginal = BigDecimal("3.05"),
                psaFreeOriginal = BigDecimal("0.64"),
                collectionDate = LocalDate.of(2026, 11, 18),
                laboratoryName = "Lab Sintetico Central",
                assayMethod = "Quimioluminescencia",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )
        val personalConfig = PersonalAttentionConfig(
            enabled = true,
            absoluteDeltaThresholdNgMl = BigDecimal("0.50"),
        )
        val personalEval = PersonalAttentionEvaluator.evaluate(personalConfig, exams)
        return MainUiState(
            isLoading = false,
            preferencesLoaded = true,
            preferences = AppPreferences(
                personalIndicatorEnabled = true,
                personalIndicatorThresholdNgMl = "0.50",
            ),
            capabilities = DefaultDistributionCapabilities(
                isClinicalInterpretationEnabled = BuildConfig.CLINICAL_ENGINE_ENABLED,
                flavorLabel = BuildConfig.DISTRIBUTION_FLAVOR_LABEL,
            ),
            profile = profile,
            exams = exams,
            personalAttentionEvaluation = personalEval,
        )
    }
}
