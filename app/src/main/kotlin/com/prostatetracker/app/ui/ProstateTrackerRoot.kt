package com.prostatetracker.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.prostatetracker.app.R
import com.prostatetracker.app.analytics.AllowedScreenKey
import com.prostatetracker.app.navigation.Routes
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.state.MainViewModel
import com.prostatetracker.app.ui.screens.T01OnboardingScreen
import com.prostatetracker.app.ui.screens.T02OncologyBlockedScreen
import com.prostatetracker.app.ui.screens.T03BiometricLockScreen
import com.prostatetracker.app.ui.screens.T04DashboardScreen
import com.prostatetracker.app.ui.screens.T07HistoryScreen
import com.prostatetracker.app.ui.screens.T08ExamFormScreen
import com.prostatetracker.app.ui.screens.T09ExamDetailScreen
import com.prostatetracker.app.ui.screens.T10ExamCompareScreen
import com.prostatetracker.app.ui.screens.T11InterpretationScreen
import com.prostatetracker.app.ui.screens.T12ProfileEditScreen
import com.prostatetracker.app.ui.screens.T13FactorsAndPrepScreen
import com.prostatetracker.app.ui.screens.T14ExportReportScreen
import com.prostatetracker.app.ui.screens.T15SettingsScreen
import com.prostatetracker.app.ui.screens.T16ReferencesScreen
import com.prostatetracker.app.ui.screens.T17AboutTransparencyScreen
import com.prostatetracker.app.ui.screens.T18AgendaOverviewScreen
import com.prostatetracker.app.ui.screens.T19AgendaDetailScreen
import com.prostatetracker.app.ui.screens.T20AgendaFormScreen
import com.prostatetracker.app.ui.screens.T21AgendaHistoryScreen
import com.prostatetracker.app.ui.screens.eventDisplayTitle
import com.prostatetracker.core.designsystem.components.PtArchitecturalDock
import com.prostatetracker.core.designsystem.components.PtDockDestination
import com.prostatetracker.core.designsystem.components.PtTextActionButton
import com.prostatetracker.core.designsystem.theme.PtMotionTokens
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.rememberReducedMotion
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.PtDateStyle
import com.prostatetracker.core.ui.R as CoreUiR
import java.util.Locale

/**
 * Raiz de navegação do Prostate Tracker.
 * Prioridade absoluta de segurança e elegibilidade:
 * 1. `T03` (Bloqueio Biométrico) — oculta 100% dos dados clínicos enquanto bloqueado.
 * 2. `T01` (Onboarding & Triagem de Elegibilidade) — obrigatório quando não há perfil.
 * 3. `T02` (Ciência de Modo Bloqueado Oncológico) — exibido ao ativar qualquer flag oncológica.
 * 4. `NavHost` com `PtArchitecturalDock` nos 4 destinos principais (`T04`, `T07`, `T18`, `T15`) e
 *    rotas contextuais sem Dock (`T08`–`T14`, `T16`, `T17`, `T19`–`T21`, `T02`).
 */
@Composable
fun ProstateTrackerRoot(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onRequestBiometricAuth: () -> Unit,
    onConnectGoogleAccount: () -> Unit,
    onApplyLanguageTag: (String) -> Unit,
) {
    // Gate 1: Bloqueio Biométrico (T03) — nunca contornado por deep link de notificação (D-B4)
    if (uiState.isBiometricLocked) {
        T03BiometricLockScreen(
            lockSnapshot = uiState.lockSnapshot,
            onAuthenticateBiometric = onRequestBiometricAuth,
            onAuthenticatePin = onRequestBiometricAuth,
        )
        return
    }

    // Gate 2: Onboarding & Triagem (T01)
    if (uiState.needsOnboarding) {
        T01OnboardingScreen(
            languageTag = uiState.preferences.languageTag,
            isClinicalFlavor = uiState.capabilities.isClinicalInterpretationEnabled,
            onCompleteOnboarding = { birthDate, priorDx, activeSurv, prost, radio, adt, fam, anc, fiveAri ->
                viewModel.completeOnboarding(
                    birthDate = birthDate,
                    hasPriorProstateCancerDiagnosis = priorDx,
                    onActiveSurveillance = activeSurv,
                    hasPriorRadicalProstatectomy = prost,
                    hasPriorProstateRadiotherapy = radio,
                    onAndrogenDeprivationTherapy = adt,
                    hasFamilyHistory = fam,
                    isBlackOrAfricanAncestry = anc,
                    uses5AriStatus = fiveAri,
                )
            },
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    LaunchedEffect(currentRoute) {
        val screenKey = when (currentRoute) {
            Routes.T04_DASHBOARD -> AllowedScreenKey.SUMMARY
            Routes.T07_HISTORY -> AllowedScreenKey.HISTORY
            Routes.T18_AGENDA -> AllowedScreenKey.AGENDA
            Routes.T15_SETTINGS -> AllowedScreenKey.SETTINGS
            Routes.T17_ABOUT_TRANSPARENCY -> AllowedScreenKey.ABOUT
            Routes.T14_EXPORT_REPORT -> AllowedScreenKey.EXPORT
            Routes.T16_REFERENCES -> AllowedScreenKey.REFERENCES
            Routes.T13_FACTORS_GUIDE -> AllowedScreenKey.FACTORS_GUIDE
            else -> null
        }
        if (screenKey != null) {
            viewModel.trackGenericScreenOpen(screenKey)
        }
    }

    // Gate 3: Ciência inicial do Modo Bloqueado Oncológico (T02)
    if (uiState.needsOncologyGateScreen) {
        T02OncologyBlockedScreen(
            activeTriggers = uiState.profile?.activeOncologyTriggers().orEmpty(),
            onContinueDocumentaryMode = { viewModel.acknowledgeOncologyBlockedMode() },
            onExportReport = {
                viewModel.acknowledgeOncologyBlockedMode()
                navController.navigate(Routes.T14_EXPORT_REPORT)
            },
            onReviewProfile = {
                viewModel.acknowledgeOncologyBlockedMode()
                navController.navigate(Routes.T12_PROFILE_EDIT)
            },
        )
        return
    }

    // Deep link de notificação local (D-B4): navega para Agenda SOMENTE após T03/T01/T02 liberarem
    LaunchedEffect(uiState.canConsumeAgendaDeepLink) {
        if (uiState.canConsumeAgendaDeepLink) {
            viewModel.consumeOpenAgendaFromNotification()
            navController.navigate(Routes.T18_AGENDA) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val isReducedMotion = rememberReducedMotion()
    val showDock = currentRoute in Routes.dockRoutes
    val selectedDock = when (currentRoute) {
        Routes.T07_HISTORY -> PtDockDestination.HISTORY
        Routes.T18_AGENDA -> PtDockDestination.AGENDA
        Routes.T15_SETTINGS -> PtDockDestination.SETTINGS
        else -> PtDockDestination.DASHBOARD
    }
    val navigateToDockRoute: (String) -> Unit = { targetRoute ->
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = PtTheme.colors.surface,
        bottomBar = {
            AnimatedVisibility(
                visible = showDock,
                enter = PtMotionTokens.fadeEnter(isReducedMotion),
                exit = PtMotionTokens.fadeExit(isReducedMotion),
            ) {
                PtArchitecturalDock(
                    selectedDestination = selectedDock,
                    dashboardLabel = stringResource(CoreUiR.string.dock_dashboard),
                    historyLabel = stringResource(CoreUiR.string.dock_history),
                    agendaLabel = stringResource(CoreUiR.string.dock_agenda),
                    settingsLabel = stringResource(CoreUiR.string.dock_settings),
                    agendaBadgeCount = uiState.agendaBadgeCount(),
                    onSelectDestination = { destination ->
                        val targetRoute = when (destination) {
                            PtDockDestination.DASHBOARD -> Routes.T04_DASHBOARD
                            PtDockDestination.HISTORY -> Routes.T07_HISTORY
                            PtDockDestination.AGENDA -> Routes.T18_AGENDA
                            PtDockDestination.SETTINGS -> Routes.T15_SETTINGS
                        }
                        navigateToDockRoute(targetRoute)
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.T04_DASHBOARD,
            modifier = Modifier.padding(innerPadding),
            enterTransition = {
                val isDockSwitch = initialState.destination.route in Routes.dockRoutes &&
                    targetState.destination.route in Routes.dockRoutes
                if (isDockSwitch) {
                    PtMotionTokens.navTabEnter(isReducedMotion)
                } else {
                    PtMotionTokens.navDetailEnter(isReducedMotion)
                }
            },
            exitTransition = {
                val isDockSwitch = initialState.destination.route in Routes.dockRoutes &&
                    targetState.destination.route in Routes.dockRoutes
                if (isDockSwitch) {
                    PtMotionTokens.navTabExit(isReducedMotion)
                } else {
                    PtMotionTokens.navDetailExit(isReducedMotion)
                }
            },
            popEnterTransition = {
                val isDockSwitch = initialState.destination.route in Routes.dockRoutes &&
                    targetState.destination.route in Routes.dockRoutes
                if (isDockSwitch) {
                    PtMotionTokens.navTabEnter(isReducedMotion)
                } else {
                    PtMotionTokens.navDetailPopEnter(isReducedMotion)
                }
            },
            popExitTransition = {
                val isDockSwitch = initialState.destination.route in Routes.dockRoutes &&
                    targetState.destination.route in Routes.dockRoutes
                if (isDockSwitch) {
                    PtMotionTokens.navTabExit(isReducedMotion)
                } else {
                    PtMotionTokens.navDetailPopExit(isReducedMotion)
                }
            },
        ) {
            // T04 (+ T05 Estado Vazio + T06 Skeleton)
            composable(Routes.T04_DASHBOARD) {
                T04DashboardScreen(
                    uiState = uiState,
                    onRegisterExam = { navController.navigate(Routes.examForm()) },
                    onOpenExamDetail = { examId -> navController.navigate(Routes.examDetail(examId)) },
                    onOpenInterpretation = { navController.navigate(Routes.T11_INTERPRETATION) },
                    onOpenProfile = { navController.navigate(Routes.T12_PROFILE_EDIT) },
                    onOpenExport = { navController.navigate(Routes.T14_EXPORT_REPORT) },
                    onOpenFactors = { navController.navigate(Routes.T13_FACTORS_GUIDE) },
                    onOpenReferences = { navController.navigate(Routes.T16_REFERENCES) },
                    onOpenOncologyGate = { navController.navigate(Routes.T02_ONCOLOGY_BLOCKED) },
                    onOpenSettings = { navigateToDockRoute(Routes.T15_SETTINGS) },
                    onOpenAgenda = { navigateToDockRoute(Routes.T18_AGENDA) },
                )
            }

            // T02 acessível sob demanda a partir do banner persistente
            composable(Routes.T02_ONCOLOGY_BLOCKED) {
                T02OncologyBlockedScreen(
                    activeTriggers = uiState.profile?.activeOncologyTriggers().orEmpty(),
                    onContinueDocumentaryMode = { navController.popBackStack() },
                    onExportReport = { navController.navigate(Routes.T14_EXPORT_REPORT) },
                    onReviewProfile = { navController.navigate(Routes.T12_PROFILE_EDIT) },
                    applySystemBarsPadding = false,
                )
            }

            // T07 — Histórico Cronológico
            composable(Routes.T07_HISTORY) {
                T07HistoryScreen(
                    uiState = uiState,
                    onOpenExamDetail = { examId -> navController.navigate(Routes.examDetail(examId)) },
                    onCompareExams = { a, b -> navController.navigate(Routes.examCompare(a, b)) },
                    onRegisterExam = { navController.navigate(Routes.examForm()) },
                )
            }

            // T18 — Visão Geral da Agenda
            composable(Routes.T18_AGENDA) {
                T18AgendaOverviewScreen(
                    uiState = uiState,
                    onOpenSettings = { navigateToDockRoute(Routes.T15_SETTINGS) },
                    onOpenDetail = { eventId -> navController.navigate(Routes.agendaDetail(eventId)) },
                    onCreateManual = { navController.navigate(Routes.agendaForm(Routes.AGENDA_MODE_MANUAL)) },
                    onCreatePhysicianDate = { navController.navigate(Routes.agendaForm(Routes.AGENDA_MODE_PHYSICIAN)) },
                    onOpenHistory = { navController.navigate(Routes.T21_AGENDA_HISTORY) },
                    onSnoozeEvent = { id, untilMs -> viewModel.snoozeAgendaEvent(id, untilMs) },
                    onRescheduleEvent = { id, date -> viewModel.rescheduleAgendaEvent(id, date) },
                    onCompleteEvent = { id, outcome, linkedExamId ->
                        viewModel.completeAgendaEventManually(id, outcome, linkedExamId)
                    },
                    onCancelEvent = { id -> viewModel.cancelAgendaEvent(id) },
                    onAcknowledgeGuidelineReview = { id -> viewModel.acknowledgeGuidelineReview(id) },
                )
            }

            // T19 — Detalhes da Sugestão / Evento da Agenda
            composable(
                route = Routes.T19_AGENDA_DETAIL_PATTERN,
                arguments = listOf(navArgument(Routes.ARG_EVENT_ID) { type = NavType.StringType }),
            ) { entry ->
                val eventId = entry.arguments?.getString(Routes.ARG_EVENT_ID)
                val event = uiState.agendaEvents.firstOrNull { it.id == eventId }
                T19AgendaDetailScreen(
                    event = event,
                    auditEntries = eventId?.let { uiState.agendaAuditByEventId[it] }.orEmpty(),
                    onLoadAudit = { viewModel.loadAuditForEvent(it) },
                    onBack = { navController.popBackStack() },
                    onAcceptSuggestion = { id, date, notify ->
                        viewModel.acceptClinicalSuggestion(
                            eventId = id,
                            chosenDate = date,
                            notificationEnabled = notify,
                            onAccepted = { navController.popBackStack() },
                        )
                    },
                    onDeclineSuggestion = { id ->
                        viewModel.declineClinicalSuggestion(
                            eventId = id,
                            onDeclined = { navController.popBackStack() },
                        )
                    },
                    onCreatePhysicianDate = {
                        navController.navigate(Routes.agendaForm(Routes.AGENDA_MODE_PHYSICIAN))
                    },
                )
            }

            // T20 — Criar Lembrete Manual ou Registrar Data Médica
            composable(
                route = Routes.T20_AGENDA_FORM_PATTERN,
                arguments = listOf(
                    navArgument(Routes.ARG_AGENDA_FORM_MODE) {
                        type = NavType.StringType
                        defaultValue = Routes.AGENDA_MODE_MANUAL
                    },
                ),
            ) { entry ->
                val mode = entry.arguments?.getString(Routes.ARG_AGENDA_FORM_MODE) ?: Routes.AGENDA_MODE_MANUAL
                T20AgendaFormScreen(
                    mode = mode,
                    onBack = { navController.popBackStack() },
                    onSave = { isPhysician, category, date, title, notes, notify ->
                        if (isPhysician) {
                            viewModel.createPhysicianDefinedDate(
                                category = category,
                                scheduledDate = date,
                                title = title,
                                notes = notes,
                                notificationEnabled = notify,
                                onCreated = { navController.popBackStack() },
                            )
                        } else {
                            viewModel.createManualReminder(
                                category = category,
                                scheduledDate = date,
                                title = title,
                                notes = notes,
                                notificationEnabled = notify,
                                onCreated = { navController.popBackStack() },
                            )
                        }
                    },
                )
            }

            // T21 — Histórico Imutável da Agenda
            composable(Routes.T21_AGENDA_HISTORY) {
                T21AgendaHistoryScreen(
                    uiState = uiState,
                    onLoadAudit = { viewModel.loadAuditForEvent(it) },
                    onBack = { navController.popBackStack() },
                )
            }

            // T08 — Novo / Editar Exame
            composable(
                route = Routes.T08_EXAM_FORM_PATTERN,
                arguments = listOf(
                    navArgument(Routes.ARG_EXAM_ID) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val examId = entry.arguments?.getString(Routes.ARG_EXAM_ID)
                val existing = examId?.let { id -> uiState.exams.firstOrNull { it.id == id } }
                T08ExamFormScreen(
                    existingExam = existing,
                    onClose = { navController.popBackStack() },
                    onOpenFactorsGuide = { navController.navigate(Routes.T13_FACTORS_GUIDE) },
                    onSaveExam = { id, total, free, unit, undet, limit, date, lab, method, cal, ints, notes, proto, vol, l, w, h, mod, pirads ->
                        viewModel.savePsaExam(
                            existingExamId = id,
                            psaTotalOriginal = total,
                            psaFreeOriginal = free,
                            originalUnit = unit,
                            isUndetectable = undet,
                            detectionLimitNgMl = limit,
                            collectionDate = date,
                            laboratoryName = lab,
                            assayMethod = method,
                            calibrationStandard = cal,
                            interferences = ints,
                            notes = notes,
                            labProtocolCode = proto,
                            prostateVolumeCc = vol,
                            lengthCm = l,
                            widthCm = w,
                            heightCm = h,
                            imagingModality = mod,
                            piradsScore = pirads,
                            onSaved = { navController.popBackStack() },
                        )
                    },
                )
            }

            // T09 — Detalhes do Exame
            composable(
                route = Routes.T09_EXAM_DETAIL_PATTERN,
                arguments = listOf(navArgument(Routes.ARG_EXAM_ID) { type = NavType.StringType }),
            ) { entry ->
                val examId = entry.arguments?.getString(Routes.ARG_EXAM_ID)
                val exam = uiState.exams.firstOrNull { it.id == examId }
                T09ExamDetailScreen(
                    exam = exam,
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.examForm(id)) },
                    onCompare = { id ->
                        val other = uiState.exams.lastOrNull { it.id != id }?.id
                        navController.navigate(Routes.examCompare(other, id))
                    },
                    onExport = { navController.navigate(Routes.T14_EXPORT_REPORT) },
                    onDelete = { id ->
                        viewModel.deletePsaExam(id) {
                            navController.popBackStack()
                        }
                    },
                )
            }

            // T10 — Comparação Lado a Lado (SEM taxa anualizada!)
            composable(
                route = Routes.T10_EXAM_COMPARE_PATTERN,
                arguments = listOf(
                    navArgument(Routes.ARG_EXAM_A_ID) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument(Routes.ARG_EXAM_B_ID) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val examAId = entry.arguments?.getString(Routes.ARG_EXAM_A_ID)
                val examBId = entry.arguments?.getString(Routes.ARG_EXAM_B_ID)
                T10ExamCompareScreen(
                    exams = uiState.exams,
                    initialExamAId = examAId,
                    initialExamBId = examBId,
                    onBack = { navController.popBackStack() },
                )
            }

            // T11 — Painel de Interpretação, Explicabilidade e Alertas
            composable(Routes.T11_INTERPRETATION) {
                T11InterpretationScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onOpenReferences = { navController.navigate(Routes.T16_REFERENCES) },
                    onOpenExport = { navController.navigate(Routes.T14_EXPORT_REPORT) },
                )
            }

            // T12 — Cadastro / Edição de Perfil Clínico
            composable(Routes.T12_PROFILE_EDIT) {
                T12ProfileEditScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onSaveProfile = { birth, guide, priorDx, surv, prost, radio, adt, fam, u65, mult, anc, muts, prs, luts, hem, dre, f5, f5Type, f5Dose, f5Date ->
                        viewModel.saveProfile(
                            birthDate = birth,
                            guidelineProfile = guide,
                            hasPriorProstateCancerDiagnosis = priorDx,
                            onActiveSurveillance = surv,
                            hasPriorRadicalProstatectomy = prost,
                            hasPriorProstateRadiotherapy = radio,
                            onAndrogenDeprivationTherapy = adt,
                            hasFamilyHistory = fam,
                            hasFirstDegreeUnder65 = u65,
                            hasMultipleFirstDegree = mult,
                            isBlackOrAfricanAncestry = anc,
                            germlineMutations = muts,
                            hasHighPolygenicRiskScore = prs,
                            hasLuts = luts,
                            hasVisibleHematuria = hem,
                            hasSuspiciousDre = dre,
                            uses5AriStatus = f5,
                            fiveAriType = f5Type,
                            fiveAriDosage = f5Dose,
                            fiveAriStartDate = f5Date,
                        )
                    },
                )
            }

            // T13 — Fatores de Risco e Interferência + Preparo Pré-Exame
            composable(Routes.T13_FACTORS_GUIDE) {
                T13FactorsAndPrepScreen(onBack = { navController.popBackStack() })
            }

            // T14 — Exportação de Relatório para Consulta (PDF)
            composable(Routes.T14_EXPORT_REPORT) {
                T14ExportReportScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    onExportTriggered = { viewModel.trackExportPdfTriggered() },
                )
            }

            // T15 — Configurações (Ajustes)
            composable(Routes.T15_SETTINGS) {
                T15SettingsScreen(
                    uiState = uiState,
                    onSetThemeMode = { viewModel.setThemeMode(it) },
                    onSetLanguageTag = { tag ->
                        viewModel.setLanguageTag(tag)
                        onApplyLanguageTag(tag)
                    },
                    onSetGuidelineProfile = { viewModel.setGuidelineProfile(it) },
                    onSetBiometricEnabled = { viewModel.setBiometricEnabled(it) },
                    onSetLockTimeoutSeconds = { viewModel.setLockTimeoutSeconds(it) },
                    onLockNow = { viewModel.lockNow() },
                    onConnectGoogleAccount = onConnectGoogleAccount,
                    onDisconnectGoogleAccount = { viewModel.disconnectGoogleAccount() },
                    onToggleSync = { enabled -> viewModel.setSyncEnabled(enabled) },
                    onManualSync = { viewModel.triggerManualSync() },
                    onResetRemoteVault = { viewModel.resetRemoteVaultAndResync() },
                    onRequestUnlockOrSetupVault = { viewModel.requestUnlockOrSetupVault() },
                    onCreatePassphraseVault = { passphrase, confirm, isReplacingLegacy ->
                        viewModel.createPassphraseProtectedVault(
                            passphrase = passphrase,
                            confirmPassphrase = confirm,
                            isReplacingLegacy = isReplacingLegacy,
                        )
                    },
                    onUnlockExistingVault = { secret, useRecoveryKey ->
                        viewModel.unlockExistingVault(
                            secret = secret,
                            useRecoveryKey = useRecoveryKey,
                        )
                    },
                    onDismissVaultPrompt = { viewModel.dismissVaultPassphrasePrompt() },
                    onOpenProfile = { navController.navigate(Routes.T12_PROFILE_EDIT) },
                    onOpenExport = { navController.navigate(Routes.T14_EXPORT_REPORT) },
                    onOpenFactors = { navController.navigate(Routes.T13_FACTORS_GUIDE) },
                    onOpenReferences = { navController.navigate(Routes.T16_REFERENCES) },
                    onOpenAboutTransparency = { navController.navigate(Routes.T17_ABOUT_TRANSPARENCY) },
                    onSavePersonalIndicator = { enabled, rawThreshold, locale ->
                        viewModel.savePersonalAttentionIndicator(enabled, rawThreshold, locale)
                    },
                    onDisablePersonalIndicator = { viewModel.disablePersonalAttentionIndicator() },
                    onSetAgendaClinicalSuggestionsEnabled = { viewModel.updateAgendaClinicalSuggestionsEnabled(it) },
                    onSetAgendaNotificationsEnabled = { viewModel.updateAgendaNotificationsEnabled(it) },
                    onSetAgendaLeadDays = { viewModel.updateAgendaLeadDays(it) },
                    onSetAgendaNotificationTime = { h, m -> viewModel.updateAgendaNotificationTime(h, m) },
                    onSetAgendaStrictLockscreenPrivacy = { viewModel.updateAgendaStrictLockscreenPrivacy(it) },
                    onResolveAgendaConflict = { id, keepLocal -> viewModel.resolveSyncConflict(id, keepLocal) },
                    onWipeAllData = { viewModel.wipeAllLocalData() },
                )
            }

            // T16 — Referências Médicas e Limitações
            composable(Routes.T16_REFERENCES) {
                T16ReferencesScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                )
            }

            // T17 — Sobre e Transparência
            composable(Routes.T17_ABOUT_TRANSPARENCY) {
                val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
                val localContext = LocalContext.current
                T17AboutTransparencyScreen(
                    uiState = uiState,
                    onBack = { navController.popBackStack() },
                    appUpdateSection = {
                        viewModel.appUpdateUiSection.Render(
                            state = appUpdateState,
                            onCheckForUpdates = { viewModel.checkForAppUpdates() },
                            onStartDownload = { viewModel.startAppUpdateDownload() },
                            onCancelDownload = { viewModel.cancelAppUpdateDownload() },
                            onRequestInstall = { viewModel.requestAppUpdateInstall(localContext) },
                            onClearError = { viewModel.clearAppUpdateError() },
                        )
                    },
                )
            }
        }
    }

    // D-B3 Opção B: Diálogo global de confirmação explícita pós-exame PSA
    val pendingLink = uiState.pendingExamLinkConfirmation
    val candidate = pendingLink?.candidateEvents?.firstOrNull()
    if (pendingLink != null && candidate != null) {
        val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
        val candidateDateLabel = candidate.scheduledDate?.let {
            LocaleFormatters.formatDate(it, locale, PtDateStyle.SHORT_NUMERIC)
        } ?: "—"
        AlertDialog(
            onDismissRequest = { viewModel.dismissExamLinkConfirmation() },
            title = { Text(stringResource(R.string.agenda_exam_link_title)) },
            text = {
                Text(
                    text = stringResource(
                        R.string.agenda_exam_link_body,
                        eventDisplayTitle(candidate),
                        candidateDateLabel,
                    ),
                )
            },
            confirmButton = {
                PtTextActionButton(
                    text = stringResource(R.string.agenda_exam_link_confirm),
                    onClick = {
                        viewModel.confirmExamLinkToAgendaEvent(
                            eventId = candidate.id,
                            examId = pendingLink.exam.id,
                        )
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.agenda_exam_link_dismiss),
                    onClick = { viewModel.dismissExamLinkConfirmation() },
                )
            },
        )
    }
}
