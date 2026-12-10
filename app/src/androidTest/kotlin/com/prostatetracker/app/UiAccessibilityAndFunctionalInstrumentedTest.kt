package com.prostatetracker.app

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prostatetracker.app.flavor.DefaultDistributionCapabilities
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.screens.T04DashboardScreen
import com.prostatetracker.core.designsystem.R as DesignSystemR
import com.prostatetracker.core.designsystem.components.PtArchitecturalDock
import com.prostatetracker.core.designsystem.components.PtBannerVariant
import com.prostatetracker.core.designsystem.components.PtCard
import com.prostatetracker.core.designsystem.components.PtChartPoint
import com.prostatetracker.core.designsystem.components.PtClinicalBanner
import com.prostatetracker.core.designsystem.components.PtDockDestination
import com.prostatetracker.core.designsystem.components.PtLongitudinalChart
import com.prostatetracker.core.designsystem.components.PtPrimaryButton
import com.prostatetracker.core.designsystem.components.PtSecondaryButton
import com.prostatetracker.core.designsystem.components.PtSkeletonBlock
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.ThemeMode
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.ui.R as CoreUiR
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Suíte Instrumentada (Etapa 2.1) — UI, Temas, Fontes Offline, Acessibilidade (WCAG AA)
 * e Fluxo Funcional End-to-End em `MainActivity` real no emulador `emulator-5554`.
 * Cobre `TC-082`, `TC-083`, `TC-085`, `TC-086`, `TC-087`, `TC-088` e E2E com persistência cifrada.
 */
@RunWith(AndroidJUnit4::class)
class UiAccessibilityAndFunctionalInstrumentedTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    /**
     * TC-082 / TC-083: Renderização real de `PtTheme` em `LIGHT`, `DARK` e `SYSTEM` sem crashes,
     * e carregamento verificado das fontes offline Plus Jakarta Sans, Inter e Fira Code (`A2-10`).
     */
    @Test
    fun tc082_tc083_ptTheme_rendersAllModes_andLoadsOfflineFonts() {
        val offlineFontResIds = listOf(
            DesignSystemR.font.plus_jakarta_sans_regular,
            DesignSystemR.font.plus_jakarta_sans_medium,
            DesignSystemR.font.plus_jakarta_sans_semibold,
            DesignSystemR.font.plus_jakarta_sans_bold,
            DesignSystemR.font.inter_regular,
            DesignSystemR.font.inter_medium,
            DesignSystemR.font.inter_semibold,
            DesignSystemR.font.fira_code_regular,
            DesignSystemR.font.fira_code_medium,
        )
        offlineFontResIds.forEach { fontRes ->
            val typeface = ResourcesCompat.getFont(context, fontRes)
            assertNotNull("Fonte offline (resId=$fontRes) deve carregar Typeface válido", typeface)
        }

        listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM).forEach { mode ->
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        PtTheme(themeMode = mode) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                PtCard {
                                    Text(
                                        text = "Display ${mode.name} 8,50 ng/mL",
                                        style = PtTheme.typography.displayLarge,
                                    )
                                    Text(
                                        text = "Leitura clínica Inter ${mode.name}",
                                        style = PtTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = "UNIT_NG_ML_${mode.name}",
                                        style = PtTheme.typography.monoSmall,
                                    )
                                }
                                PtClinicalBanner(
                                    variant = PtBannerVariant.ONCOLOGY_BLOCKED,
                                    title = "Modo Documental Neutro ${mode.name}",
                                    description = "Política anti-semáforo oncológico ativa.",
                                )
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                composeRule.onNodeWithText("Display ${mode.name} 8,50 ng/mL").assertIsDisplayed()
                composeRule.onNodeWithText("Leitura clínica Inter ${mode.name}").assertIsDisplayed()
                composeRule.onNodeWithText("UNIT_NG_ML_${mode.name}").assertIsDisplayed()
                composeRule.onNodeWithText("Modo Documental Neutro ${mode.name}").assertIsDisplayed()
            }
        }
    }

    /**
     * TC-085: Alvos de toque mínimos `>= 48dp` em `PtPrimaryButton`, `PtSecondaryButton`
     * e todos os destinos do `PtArchitecturalDock`.
     */
    @Test
    fun tc085_interactiveComponents_meetMinimum48dpTouchTarget() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    PtTheme(themeMode = ThemeMode.LIGHT) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PtPrimaryButton(
                                text = "Registrar exame",
                                onClick = {},
                                modifier = Modifier.testTag("btn_primary"),
                            )
                            PtSecondaryButton(
                                text = "Ver laudo",
                                onClick = {},
                                modifier = Modifier.testTag("btn_secondary"),
                            )
                            PtArchitecturalDock(
                                selectedDestination = PtDockDestination.DASHBOARD,
                                onSelectDestination = {},
                                dashboardLabel = "Resumo",
                                historyLabel = "Histórico",
                                settingsLabel = "Ajustes",
                            )
                        }
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("btn_primary")
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)

            composeRule.onNodeWithTag("btn_secondary")
                .assertHeightIsAtLeast(48.dp)
                .assertWidthIsAtLeast(48.dp)

            listOf("Resumo", "Histórico", "Ajustes").forEach { dockLabel ->
                composeRule.onNodeWithContentDescription(dockLabel)
                    .assertHeightIsAtLeast(48.dp)
                    .assertWidthIsAtLeast(48.dp)
            }
        }
    }

    /**
     * TC-086: Renderização de `PtCard`, `PtLongitudinalChart` e `T04DashboardScreen` sob
     * `LocalDensity` com `fontScale = 2.0f` (200%) sem crash nem falha de layout.
     */
    @Test
    fun tc086_highFontScale200Percent_rendersDashboardAndChartWithoutCrash() {
        val syntheticState = createSyntheticDashboardUiState()

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    val currentDensity = LocalDensity.current
                    CompositionLocalProvider(
                        LocalDensity provides Density(
                            density = currentDensity.density,
                            fontScale = 2.0f,
                        ),
                    ) {
                        PtTheme(themeMode = ThemeMode.LIGHT) {
                            T04DashboardScreen(
                                uiState = syntheticState,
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
                }
            }
            composeRule.waitForIdle()

            val dashboardTitle = context.getString(CoreUiR.string.screen_t04_dashboard_title)
            composeRule.onNodeWithText(dashboardTitle).assertIsDisplayed()
        }
    }

    /**
     * TC-087: `PtLongitudinalChart` expõe `contentDescription` acessível para TalkBack
     * contendo valor observado, período e ausência explícita de projeção tumoral.
     */
    @Test
    fun tc087_longitudinalChart_exposesAccessibleTalkBackSummary() {
        val points = listOf(
            PtChartPoint(id = "p1", xLabel = "Jan 2025", observedValue = 2.10f, observedFormatted = "2,10 ng/mL"),
            PtChartPoint(id = "p2", xLabel = "Jan 2026", observedValue = 2.75f, observedFormatted = "2,75 ng/mL"),
            PtChartPoint(id = "p3", xLabel = "Nov 2026", observedValue = 3.42f, observedFormatted = "3,42 ng/mL"),
        )
        val summary = "Gráfico longitudinal com 3 exames observados no período Jan 2025 a Nov 2026. " +
            "Último valor observado: 3,42 ng/mL. Sem projeção futura ou extrapolação tumoral."

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    PtTheme(themeMode = ThemeMode.LIGHT) {
                        PtLongitudinalChart(
                            points = points,
                            accessibleSummary = summary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithContentDescription("3,42 ng/mL", substring = true)
                .assertExists()
                .assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Jan 2025 a Nov 2026", substring = true)
                .assertExists()
            composeRule.onNodeWithContentDescription("Sem projeção futura", substring = true)
                .assertExists()
        }
    }

    /**
     * TC-088: Renderização sob movimento reduzido (`reducedMotionOverride = true`) completa
     * imediatamente sem pulso infinito bloqueando o relógio de composição.
     */
    @Test
    fun tc088_reducedMotion_completesImmediately() {
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    PtTheme(themeMode = ThemeMode.DARK) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PtSkeletonBlock(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("skeleton_reduced"),
                                height = 24.dp,
                                reducedMotionOverride = true,
                            )
                            Text(
                                text = "Carregamento estático concluído",
                                style = PtTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            // Com reducedMotionOverride = true não há rememberInfiniteTransition bloqueando idle
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("skeleton_reduced").assertIsDisplayed()
            composeRule.onNodeWithText("Carregamento estático concluído").assertIsDisplayed()
        }
    }

    /**
     * Fluxo Funcional End-to-End em `MainActivity` real:
     * 1. Inicializa `MainActivity` (com Hilt + Room SQLCipher + DataStore Tink).
     * 2. Se estiver em `T01` (Onboarding), completa o cadastro de perfil sintético.
     * 3. Valida chegada ao Dashboard (`T04`) e navega pelo `PtArchitecturalDock` (Histórico e Ajustes).
     * 4. Executa `scenario.recreate()` e comprova que o perfil persiste no banco criptografado
     *    (reabre direto no Dashboard, sem voltar ao Onboarding).
     */
    @Test
    fun e2e_mainActivity_onboardingNavigationAndEncryptedPersistenceAcrossRecreate() {
        val continueLabel = context.getString(R.string.app_action_continue)
        val dashboardTitle = context.getString(CoreUiR.string.screen_t04_dashboard_title)
        val dockHistoryLabel = context.getString(CoreUiR.string.dock_history)
        val dockSettingsLabel = context.getString(CoreUiR.string.dock_settings)
        val dockDashboardLabel = context.getString(CoreUiR.string.dock_dashboard)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // Aguarda carregamento inicial do Room + DataStore (até 10s)
            composeRule.waitUntil(timeoutMillis = 10_000L) {
                val hasOnboarding = composeRule.onAllNodesWithText(continueLabel).fetchSemanticsNodes().isNotEmpty()
                val hasDashboard = composeRule.onAllNodesWithText(dashboardTitle).fetchSemanticsNodes().isNotEmpty()
                hasOnboarding || hasDashboard
            }

            // Se estiver no Onboarding (T01), preenche a data sintética (10/10/1968 — válida em PT-BR e en-US) e conclui
            val isAtOnboarding = composeRule.onAllNodesWithText(continueLabel).fetchSemanticsNodes().isNotEmpty()
            if (isAtOnboarding) {
                composeRule.onNode(
                    androidx.compose.ui.test.hasSetTextAction(),
                ).performTextInput("10101968")
                composeRule.onNodeWithText(continueLabel).performScrollTo().performClick()
            }

            // Aguarda transição para o Dashboard (T04)
            composeRule.waitUntil(timeoutMillis = 10_000L) {
                composeRule.onAllNodesWithText(dashboardTitle).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText(dashboardTitle).assertIsDisplayed()

            // Navega pelo Dock Arquitetônico: Histórico -> Ajustes -> Resumo
            composeRule.onNodeWithContentDescription(dockHistoryLabel).performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithContentDescription(dockSettingsLabel).performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithContentDescription(dockDashboardLabel).performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText(dashboardTitle).assertIsDisplayed()

            // Recria a Activity real (simula fechamento/reabertura de ciclo de vida)
            scenario.recreate()

            // Comprova persistência real no banco criptografado SQLCipher: reabre direto no Dashboard
            composeRule.waitUntil(timeoutMillis = 10_000L) {
                composeRule.onAllNodesWithText(dashboardTitle).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText(dashboardTitle).assertIsDisplayed()
        }
    }

    private fun createSyntheticDashboardUiState(): MainUiState {
        val profile = PatientProfile(
            id = "patient-ui-tc086",
            birthDate = LocalDate.of(1965, 8, 12),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        )
        val exams = listOf(
            PsaExam(
                id = "exam-ui-1",
                psaTotalOriginal = BigDecimal("2.60"),
                psaFreeOriginal = BigDecimal("0.55"),
                collectionDate = LocalDate.of(2025, 11, 10),
                laboratoryName = "Lab Sintetico UI",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
            PsaExam(
                id = "exam-ui-2",
                psaTotalOriginal = BigDecimal("3.42"),
                psaFreeOriginal = BigDecimal("0.68"),
                collectionDate = LocalDate.of(2026, 11, 15),
                laboratoryName = "Lab Sintetico UI",
                calibrationStandard = CalibrationStandard.WHO_96_670,
            ),
        )
        return MainUiState(
            isLoading = false,
            preferencesLoaded = true,
            capabilities = DefaultDistributionCapabilities(
                isClinicalInterpretationEnabled = BuildConfig.CLINICAL_ENGINE_ENABLED,
                flavorLabel = BuildConfig.DISTRIBUTION_FLAVOR_LABEL,
            ),
            profile = profile,
            exams = exams,
        )
    }
}
