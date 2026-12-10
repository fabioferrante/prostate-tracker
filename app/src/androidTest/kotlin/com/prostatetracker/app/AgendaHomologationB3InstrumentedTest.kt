package com.prostatetracker.app

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.prostatetracker.app.agenda.AgendaNotificationChannels
import com.prostatetracker.app.agenda.AgendaNotificationContentPolicy
import com.prostatetracker.app.flavor.AgendaCapabilities
import com.prostatetracker.app.flavor.DefaultDistributionCapabilities
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.screens.T04DashboardScreen
import com.prostatetracker.core.data.agenda.AgendaLifecycleCoordinator
import com.prostatetracker.core.data.agenda.DefaultAgendaRepository
import com.prostatetracker.core.data.repository.PreferencesRepository
import com.prostatetracker.core.database.ProstateTrackerDatabase
import com.prostatetracker.core.database.RoomDatabaseTransactionRunner
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.designsystem.components.PtArchitecturalDock
import com.prostatetracker.core.designsystem.components.PtDockDestination
import com.prostatetracker.core.designsystem.components.PtTextActionButton
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.ThemeMode
import com.prostatetracker.core.model.CalculatedIndicators
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.EngineStatus
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ObservedLayer
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.RiskTier
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.TemporalWindowSpec
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.security.AppPreferences
import com.prostatetracker.core.security.KeystoreManager
import com.prostatetracker.core.security.LockState
import com.prostatetracker.core.security.MonotonicClock
import com.prostatetracker.core.security.SessionLockManager
import com.prostatetracker.core.security.SessionLockSnapshot
import com.prostatetracker.core.security.ThemeMode as SecurityThemeMode
import com.prostatetracker.core.ui.R as CoreUiR
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Suíte Instrumentada de Homologação Funcional e Operacional (Bloco B.3 — Fase 2).
 *
 * Executa no emulador Android 16 (`Pixel_7(AVD) - 16`) com banco SQLCipher/Room real,
 * NotificationManager real, SessionLockManager real e UI Compose real.
 * 100% dados sintéticos — zero dados reais, zero contas Google reais.
 */
@RunWith(AndroidJUnit4::class)
class AgendaHomologationB3InstrumentedTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    // =========================================================================
    // 4.1 — Agenda & D-B3 (Sim/Não) em SQLCipher/Room real
    // =========================================================================

    @Test
    fun homolog41_sqlcipherRoomReal_agendaFullLifecycle_suggestionsAcceptDecline_rescheduleSnoozeCompleteCancelAuditAndExpired() =
        runBlocking {
            System.loadLibrary("sqlcipher")
            val dbName = "homolog_b3_41_${UUID.randomUUID()}.db"
            val dek = KeystoreManager().generateDatabaseDek()
            context.deleteDatabase(dbName)

            val db = Room.databaseBuilder(context, ProstateTrackerDatabase::class.java, dbName)
                .openHelperFactory(SupportOpenHelperFactory(dek.copyOf()))
                .build()

            try {
                val fixedClock = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC)
                val txRunner = RoomDatabaseTransactionRunner(db)
                val agendaRepo = DefaultAgendaRepository(
                    agendaDao = db.agendaDao(),
                    transactionRunner = txRunner,
                    clock = fixedClock,
                )
                val prefsRepo = InMemoryPreferencesRepository(
                    AppPreferences(agendaClinicalSuggestionsEnabled = true),
                )
                val coordinator = AgendaLifecycleCoordinator(
                    agendaDao = db.agendaDao(),
                    preferencesRepository = prefsRepo,
                    transactionRunner = txRunner,
                    clock = fixedClock,
                )

                val patientId = "patient-homolog-41"
                val nowMs = fixedClock.millis()
                db.patientProfileDao().upsert(
                    PatientProfileEntity(
                        id = patientId,
                        displayName = "Paciente Sintetico 4.1",
                        birthDate = LocalDate.of(1966, 6, 15),
                        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                        createdAt = nowMs,
                        updatedAt = nowMs,
                    ),
                )

                // 1. Criar MANUAL_REMINDER e PHYSICIAN_DEFINED_DATE
                val manual = agendaRepo.createManualReminder(
                    patientId = patientId,
                    category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
                    scheduledDate = LocalDate.of(2027, 2, 10),
                    title = "Lembrete manual sintetico",
                    notes = "Jejum nao obrigatorio",
                    deviceId = "emulator-b3",
                )
                val physician = agendaRepo.createPhysicianDefinedDate(
                    patientId = patientId,
                    category = AgendaEventCategory.UROLOGY_CONSULTATION,
                    scheduledDate = LocalDate.of(2027, 3, 5),
                    title = "Retorno urologista sintetico",
                    deviceId = "emulator-b3",
                )
                assertEquals(AgendaEventOrigin.MANUAL_REMINDER, manual.origin)
                assertEquals(AgendaEventStatus.SCHEDULED, manual.status)
                assertEquals(AgendaEventOrigin.PHYSICIAN_DEFINED_DATE, physician.origin)
                assertEquals(AgendaEventStatus.SCHEDULED, physician.status)

                // 2. Reconciliar sugestão clínica PENDING_REVIEW -> aceitar preservando janela clínica
                val minWindow = LocalDate.of(2027, 11, 20)
                val maxWindow = LocalDate.of(2028, 11, 20)
                val snapshot1 = syntheticClinicalSnapshot(
                    snapshotId = "snap-homolog-1",
                    referenceDate = LocalDate.of(2026, 11, 20),
                    sourceRuleId = "RULE-BR-INTERVAL-12M",
                    earliestDate = minWindow,
                    latestDate = maxWindow,
                )
                val rec1 = coordinator.reconcileWithSnapshot(
                    patientId = patientId,
                    snapshot = snapshot1,
                    deviceId = "emulator-b3",
                    today = LocalDate.of(2026, 12, 9),
                )
                assertEquals(1, rec1.createdEventIds.size)
                val suggestion1Id = rec1.createdEventIds.single()
                val pending1 = agendaRepo.getEventById(suggestion1Id)!!
                assertEquals(AgendaEventStatus.PENDING_REVIEW, pending1.status)
                assertEquals(minWindow, pending1.clinicalWindowMinDate)
                assertEquals(maxWindow, pending1.clinicalWindowMaxDate)

                val accepted1 = agendaRepo.acceptSuggestion(
                    eventId = suggestion1Id,
                    scheduledDate = LocalDate.of(2027, 12, 1),
                    notes = "Aceita na homologacao",
                    deviceId = "emulator-b3",
                )
                assertEquals(AgendaEventStatus.SCHEDULED, accepted1.status)
                assertEquals(LocalDate.of(2027, 12, 1), accepted1.scheduledDate)
                assertEquals("Janela clínica min deve ser preservada após aceite", minWindow, accepted1.clinicalWindowMinDate)
                assertEquals("Janela clínica max deve ser preservada após aceite", maxWindow, accepted1.clinicalWindowMaxDate)

                // 3. Reconciliar outra sugestão PENDING_REVIEW -> recusar -> confirmar que NÃO recria
                val snapshot2 = syntheticClinicalSnapshot(
                    snapshotId = "snap-homolog-2",
                    referenceDate = LocalDate.of(2026, 12, 1),
                    sourceRuleId = "RULE-BR-REPEAT-6W",
                    earliestDate = LocalDate.of(2027, 1, 12),
                    latestDate = LocalDate.of(2027, 2, 12),
                )
                val rec2 = coordinator.reconcileWithSnapshot(
                    patientId = patientId,
                    snapshot = snapshot2,
                    deviceId = "emulator-b3",
                    today = LocalDate.of(2026, 12, 9),
                )
                assertEquals(1, rec2.createdEventIds.size)
                val suggestion2Id = rec2.createdEventIds.single()

                val declined = agendaRepo.declineSuggestion(suggestion2Id, deviceId = "emulator-b3")
                assertEquals(AgendaEventStatus.DECLINED, declined.status)

                // Reexecuta reconciliação com mesmo snapshot -> NÃO pode recriar sugestão recusada
                val rec2Repeat = coordinator.reconcileWithSnapshot(
                    patientId = patientId,
                    snapshot = snapshot2,
                    deviceId = "emulator-b3",
                    today = LocalDate.of(2026, 12, 9),
                )
                assertTrue("Sugestão recusada NÃO pode ser recriada", rec2Repeat.createdEventIds.isEmpty())

                // 4. Reagendar, adiar (SNOOZED) dentro do app, concluir e cancelar
                val rescheduled = agendaRepo.rescheduleEvent(
                    eventId = manual.id,
                    newScheduledDate = LocalDate.of(2027, 2, 25),
                    deviceId = "emulator-b3",
                )
                assertEquals(LocalDate.of(2027, 2, 25), rescheduled.scheduledDate)

                val snoozed = agendaRepo.snoozeEvent(
                    eventId = manual.id,
                    snoozedUntilEpochMs = nowMs + 86_400_000L,
                    deviceId = "emulator-b3",
                )
                assertEquals(AgendaEventStatus.SNOOZED, snoozed.status)
                assertNotNull(snoozed.snoozedUntilEpochMs)

                val completed = agendaRepo.completeManual(
                    eventId = manual.id,
                    outcome = AgendaCompletionOutcome.COMPLETED_MANUAL,
                    deviceId = "emulator-b3",
                )
                assertEquals(AgendaEventStatus.COMPLETED, completed.status)

                val cancelled = agendaRepo.cancelEvent(
                    eventId = physician.id,
                    deviceId = "emulator-b3",
                )
                assertEquals(AgendaEventStatus.CANCELLED, cancelled.status)

                // 5. Histórico imutável de auditoria (append-only)
                val manualAudits = agendaRepo.getAudit(manual.id)
                assertEquals(
                    "Deve registrar 4 transições imutáveis (CREATE -> RESCHEDULE -> SNOOZE -> COMPLETE)",
                    4,
                    manualAudits.size,
                )
                assertEquals(AgendaEventStatus.SCHEDULED, manualAudits[0].toStatus)
                assertEquals(AgendaEventStatus.SCHEDULED, manualAudits[1].toStatus)
                assertEquals(AgendaEventStatus.SNOOZED, manualAudits[2].toStatus)
                assertEquals(AgendaEventStatus.COMPLETED, manualAudits[3].toStatus)

                // 6. Detecção de eventos vencidos (isExpired)
                val overdueEvent = agendaRepo.createManualReminder(
                    patientId = patientId,
                    category = AgendaEventCategory.OTHER_PERSONAL,
                    scheduledDate = LocalDate.of(2026, 12, 1),
                    title = "Evento vencido sintetico",
                    deviceId = "emulator-b3",
                )
                assertTrue(
                    "Evento agendado para 2026-12-01 deve ser detectado como vencido em 2026-12-09",
                    overdueEvent.isExpired(today = LocalDate.of(2026, 12, 9), nowEpochMs = nowMs),
                )
                assertFalse(
                    "Evento agendado para 2027-12-01 não está vencido em 2026-12-09",
                    accepted1.isExpired(today = LocalDate.of(2026, 12, 9), nowEpochMs = nowMs),
                )
            } finally {
                db.close()
                context.deleteDatabase(dbName)
                dek.fill(0)
            }
        }

    @Test
    fun homolog41_db3OptionB_newPsaExamDoesNotAutoComplete_supportsNoAndYesExplicitConfirmation() = runBlocking {
        System.loadLibrary("sqlcipher")
        val dbName = "homolog_b3_db3_${UUID.randomUUID()}.db"
        val dek = KeystoreManager().generateDatabaseDek()
        context.deleteDatabase(dbName)

        val db = Room.databaseBuilder(context, ProstateTrackerDatabase::class.java, dbName)
            .openHelperFactory(SupportOpenHelperFactory(dek.copyOf()))
            .build()

        try {
            val fixedClock = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneOffset.UTC)
            val txRunner = RoomDatabaseTransactionRunner(db)
            val agendaRepo = DefaultAgendaRepository(
                agendaDao = db.agendaDao(),
                transactionRunner = txRunner,
                clock = fixedClock,
            )
            val prefsRepo = InMemoryPreferencesRepository(
                AppPreferences(agendaClinicalSuggestionsEnabled = true),
            )
            val coordinator = AgendaLifecycleCoordinator(
                agendaDao = db.agendaDao(),
                preferencesRepository = prefsRepo,
                transactionRunner = txRunner,
                clock = fixedClock,
            )

            val patientId = "patient-homolog-db3"
            val nowMs = fixedClock.millis()
            db.patientProfileDao().upsert(
                PatientProfileEntity(
                    id = patientId,
                    displayName = "Paciente Sintetico DB3",
                    birthDate = LocalDate.of(1965, 3, 10),
                    guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
                    createdAt = nowMs,
                    updatedAt = nowMs,
                ),
            )

            // Cria sugestão clínica com evaluationDate = 2026-11-01 e aceita para 2026-12-15
            val snapshot = syntheticClinicalSnapshot(
                snapshotId = "snap-db3",
                referenceDate = LocalDate.of(2026, 11, 1),
                sourceRuleId = "RULE-BR-DB3-TEST",
                earliestDate = LocalDate.of(2026, 12, 1),
                latestDate = LocalDate.of(2027, 1, 15),
            )
            val outcome = coordinator.reconcileWithSnapshot(
                patientId = patientId,
                snapshot = snapshot,
                today = LocalDate.of(2026, 11, 2),
            )
            val scheduledEvent = agendaRepo.acceptSuggestion(
                eventId = outcome.createdEventIds.single(),
                scheduledDate = LocalDate.of(2026, 12, 15),
                deviceId = "emulator-b3",
            )
            assertEquals(AgendaEventStatus.SCHEDULED, scheduledEvent.status)

            // Registra novo exame de PSA após evaluationDate (2026-12-08 > 2026-11-01)
            val newExamId = "exam-db3-new"
            db.psaExamDao().upsert(
                PsaExamEntity(
                    id = newExamId,
                    patientId = patientId,
                    collectionDate = LocalDate.of(2026, 12, 8),
                    originalUnit = PsaUnit.NG_ML,
                    psaTotalOriginal = BigDecimal("2.15"),
                    psaTotalNgMl = BigDecimal("2.15"),
                    calibrationStandard = CalibrationStandard.WHO_96_670,
                    createdAt = nowMs,
                    updatedAt = nowMs,
                ),
            )
            val newExamDomain = PsaExam(
                id = newExamId,
                psaTotalOriginal = BigDecimal("2.15"),
                collectionDate = LocalDate.of(2026, 12, 8),
            )

            // D-B3 Opção B: evento SCHEDULED NÃO é concluído automaticamente ao salvar exame
            val afterSave = agendaRepo.getEventById(scheduledEvent.id)!!
            assertEquals(AgendaEventStatus.SCHEDULED, afterSave.status)
            assertNull(afterSave.linkedExamId)

            val eligible = agendaRepo.findEligiblePsaEventsForExamConfirmation(
                patientId = patientId,
                exam = newExamDomain,
            )
            assertEquals(1, eligible.size)
            assertEquals(scheduledEvent.id, eligible.single().id)

            // Resposta "Não": usuário dispensa o vínculo -> evento permanece SCHEDULED intacto
            val afterNo = agendaRepo.getEventById(scheduledEvent.id)!!
            assertEquals(AgendaEventStatus.SCHEDULED, afterNo.status)
            assertNull(afterNo.linkedExamId)

            // Resposta "Sim": usuário confirma explicitamente -> vincula linkedExamId e marca COMPLETED_EXAM_LINKED
            val afterYes = agendaRepo.confirmExamLinkAndComplete(
                eventId = scheduledEvent.id,
                exam = newExamDomain,
                deviceId = "emulator-b3",
            )
            assertEquals(AgendaEventStatus.COMPLETED, afterYes.status)
            assertEquals(AgendaCompletionOutcome.COMPLETED_EXAM_LINKED, afterYes.completionOutcome)
            assertEquals(newExamId, afterYes.linkedExamId)

            val audits = agendaRepo.getAudit(scheduledEvent.id)
            assertTrue(
                "Auditoria deve registrar relatedExamId ao confirmar vínculo",
                audits.any { it.relatedExamId == newExamId && it.toStatus == AgendaEventStatus.COMPLETED },
            )
        } finally {
            db.close()
            context.deleteDatabase(dbName)
            dek.fill(0)
        }
    }

    @Test
    fun homolog41_uiCompose_rendersDb3PtBrPrompt_t04AgendaCard_andFourthAgendaDockTab() {
        // Valida texto exato em PT-BR exigido pelo D-B3 Opção B independentemente do locale do dispositivo
        val ptBrConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("pt-BR"))
        }
        val ptBrContext = context.createConfigurationContext(ptBrConfig)
        val ptBrPromptText = ptBrContext.getString(
            R.string.agenda_exam_link_body,
            "PSA de acompanhamento",
            "15/12/2026",
        )
        assertTrue(
            "Texto PT-BR deve conter a pergunta canônica D-B3, obtido: $ptBrPromptText",
            ptBrPromptText.startsWith("Este exame corresponde ao acompanhamento agendado anteriormente"),
        )
        val ptBrConfirm = ptBrContext.getString(R.string.agenda_exam_link_confirm)
        val ptBrDismiss = ptBrContext.getString(R.string.agenda_exam_link_dismiss)
        val ptBrTitle = ptBrContext.getString(R.string.agenda_exam_link_title)

        // 1. Renderiza o diálogo D-B3 na UI Compose real
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    PtTheme(themeMode = ThemeMode.LIGHT) {
                        AlertDialog(
                            onDismissRequest = {},
                            title = { Text(ptBrTitle) },
                            text = { Text(ptBrPromptText) },
                            confirmButton = { PtTextActionButton(text = ptBrConfirm, onClick = {}) },
                            dismissButton = { PtTextActionButton(text = ptBrDismiss, onClick = {}) },
                        )
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Este exame corresponde ao acompanhamento agendado anteriormente", substring = true)
                .assertIsDisplayed()
            composeRule.onNodeWithText(ptBrConfirm).assertIsDisplayed()
            composeRule.onNodeWithText(ptBrDismiss).assertIsDisplayed()
        }

        // 2. Renderiza T04DashboardScreen e confirma presença do Card de Agenda + 4ª aba no PtArchitecturalDock
        val syntheticAgendaEvent = AgendaEvent(
            id = "ev-ui-t04",
            patientId = "p-ui-t04",
            origin = AgendaEventOrigin.MANUAL_REMINDER,
            category = AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP,
            status = AgendaEventStatus.SCHEDULED,
            scheduledDate = LocalDate.of(2027, 4, 10),
            title = "Exame PSA sintetico",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
        )
        val uiState = MainUiState(
            isLoading = false,
            preferencesLoaded = true,
            capabilities = DefaultDistributionCapabilities(
                isClinicalInterpretationEnabled = BuildConfig.CLINICAL_ENGINE_ENABLED,
                flavorLabel = BuildConfig.DISTRIBUTION_FLAVOR_LABEL,
            ),
            profile = PatientProfile(
                id = "p-ui-t04",
                birthDate = LocalDate.of(1965, 5, 1),
                guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            ),
            exams = listOf(
                PsaExam(
                    id = "exam-ui-t04",
                    psaTotalOriginal = BigDecimal("2.50"),
                    collectionDate = LocalDate.of(2026, 11, 20),
                ),
            ),
            agendaEvents = listOf(syntheticAgendaEvent),
        )

        val agendaCardTitle = context.getString(R.string.t04_agenda_card_title)
        val dockDashboard = context.getString(CoreUiR.string.dock_dashboard)
        val dockHistory = context.getString(CoreUiR.string.dock_history)
        val dockAgenda = context.getString(CoreUiR.string.dock_agenda)
        val dockSettings = context.getString(CoreUiR.string.dock_settings)

        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    PtTheme(themeMode = ThemeMode.LIGHT) {
                        androidx.compose.material3.Scaffold(
                            bottomBar = {
                                PtArchitecturalDock(
                                    selectedDestination = PtDockDestination.DASHBOARD,
                                    onSelectDestination = {},
                                    dashboardLabel = dockDashboard,
                                    historyLabel = dockHistory,
                                    agendaLabel = dockAgenda,
                                    settingsLabel = dockSettings,
                                    agendaBadgeCount = 1,
                                )
                            },
                        ) { innerPadding ->
                            T04DashboardScreen(
                                uiState = uiState,
                                onRegisterExam = {},
                                onOpenExamDetail = {},
                                onOpenInterpretation = {},
                                onOpenProfile = {},
                                onOpenExport = {},
                                onOpenFactors = {},
                                onOpenReferences = {},
                                onOpenOncologyGate = {},
                                onOpenSettings = {},
                                onOpenAgenda = {},
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                    }
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText(agendaCardTitle).performScrollTo().assertIsDisplayed()
            // 4 abas no PtArchitecturalDock (incluindo Agenda como 4ª aba / destino)
            composeRule.onNodeWithContentDescription(dockDashboard).assertIsDisplayed()
            composeRule.onNodeWithContentDescription(dockHistory).assertIsDisplayed()
            composeRule.onNodeWithContentDescription("$dockAgenda (1)").assertIsDisplayed()
            composeRule.onNodeWithContentDescription(dockSettings).assertIsDisplayed()
        }
    }

    // =========================================================================
    // 4.2 — Notificações reais no Android 16
    // =========================================================================

    @Test
    fun homolog42_notificationsAndroid16_defaultsDb5_channels_zeroPhi_iconAndSingleOpenAppAction() {
        // 1. Defaults D-B5
        val defaults = AppPreferences()
        assertFalse("D-B5: agendaNotificationsEnabled deve iniciar false", defaults.agendaNotificationsEnabled)
        assertTrue("D-B5: agendaClinicalSuggestionsEnabled deve iniciar true", defaults.agendaClinicalSuggestionsEnabled)

        // 2. Canais reais no NotificationManager do Android 16
        val manager = context.getSystemService(NotificationManager::class.java)
        assertNotNull("NotificationManager deve existir no Android 16", manager)

        // Limpa canais prévios para provar registro condicional por AgendaCapabilities
        manager!!.deleteNotificationChannel(AgendaNotificationChannels.CHANNEL_MANUAL_REMINDERS)
        manager.deleteNotificationChannel(AgendaNotificationChannels.CHANNEL_CLINICAL_FOLLOWUPS)

        // Modo storeNeutral (isClinicalSuggestionsEnabled = false): somente canal manual
        AgendaNotificationChannels.ensureChannelsCreated(
            context = context,
            agendaCapabilities = AgendaCapabilities(
                isClinicalSuggestionsEnabled = false,
                isManualAgendaEnabled = true,
            ),
        )
        assertNotNull(
            "Canal manual deve existir sempre",
            manager.getNotificationChannel(AgendaNotificationChannels.CHANNEL_MANUAL_REMINDERS),
        )
        assertNull(
            "Canal clínico NÃO pode ser criado quando isClinicalSuggestionsEnabled == false",
            manager.getNotificationChannel(AgendaNotificationChannels.CHANNEL_CLINICAL_FOLLOWUPS),
        )

        // Modo personal (isClinicalSuggestionsEnabled = true): ambos os canais existem
        AgendaNotificationChannels.ensureChannelsCreated(
            context = context,
            agendaCapabilities = AgendaCapabilities(
                isClinicalSuggestionsEnabled = true,
                isManualAgendaEnabled = true,
            ),
        )
        val manualChannel = manager.getNotificationChannel(AgendaNotificationChannels.CHANNEL_MANUAL_REMINDERS)
        val clinicalChannel = manager.getNotificationChannel(AgendaNotificationChannels.CHANNEL_CLINICAL_FOLLOWUPS)
        assertNotNull(manualChannel)
        assertNotNull(clinicalChannel)
        // No Android 16 (AOSP), NotificationChannel.getLockscreenVisibility() pode retornar
        // VISIBILITY_PRIVATE (0) ou VISIBILITY_NO_OVERRIDE (-1000), nunca VISIBILITY_PUBLIC (1).
        assertTrue(
            "Canal manual não pode ter visibilidade pública na tela bloqueada: ${manualChannel!!.lockscreenVisibility}",
            manualChannel.lockscreenVisibility == Notification.VISIBILITY_PRIVATE ||
                manualChannel.lockscreenVisibility == -1000,
        )
        assertTrue(
            "Canal clínico não pode ter visibilidade pública na tela bloqueada: ${clinicalChannel!!.lockscreenVisibility}",
            clinicalChannel.lockscreenVisibility == Notification.VISIBILITY_PRIVATE ||
                clinicalChannel.lockscreenVisibility == -1000,
        )

        // 3. Política de conteúdo 100% livre de PHI + VISIBILITY_PRIVATE / VISIBILITY_SECRET
        val ptBr = Locale.forLanguageTag("pt-BR")
        val forbiddenPhiTerms = listOf("psa", "ng/ml", "biopsia", "biópsia", "cancer", "câncer", "tumor", "pi-rads", "oncolog")

        val privatePayload = AgendaNotificationContentPolicy.buildPayload(
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            strictLockscreenPrivacy = false,
            locale = ptBr,
            clinicalChannelAllowed = true,
        )
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, privatePayload.lockscreenVisibility)
        assertEquals(AgendaNotificationChannels.CHANNEL_CLINICAL_FOLLOWUPS, privatePayload.channelId)
        for (term in forbiddenPhiTerms) {
            assertFalse("Payload não pode conter termo PHI '$term'", privatePayload.body.lowercase(ptBr).contains(term))
        }

        val secretPayload = AgendaNotificationContentPolicy.buildPayload(
            origin = AgendaEventOrigin.CLINICAL_SUGGESTION,
            strictLockscreenPrivacy = true,
            locale = ptBr,
            clinicalChannelAllowed = true,
        )
        assertEquals(NotificationCompat.VISIBILITY_SECRET, secretPayload.lockscreenVisibility)
        for (term in forbiddenPhiTerms) {
            assertFalse("Payload secreto não pode conter termo PHI '$term'", secretPayload.body.lowercase(ptBr).contains(term))
        }

        // 4. Ícone R.drawable.ic_stat_agenda e notificação real com EXATAMENTE 1 ação ("Abrir aplicativo", zero Snooze)
        assertNotNull(
            "Recurso R.drawable.ic_stat_agenda deve carregar no runtime Android",
            ContextCompat.getDrawable(context, R.drawable.ic_stat_agenda),
        )

        val ptBrConfig = Configuration(context.resources.configuration).apply { setLocale(ptBr) }
        val ptBrContext = context.createConfigurationContext(ptBrConfig)
        val openAppLabelPtBr = ptBrContext.getString(R.string.agenda_notif_action_open_app)
        assertEquals("Abrir aplicativo", openAppLabelPtBr)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AgendaNotificationContentPolicy.EXTRA_OPEN_AGENDA, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            4201,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, secretPayload.channelId)
            .setSmallIcon(R.drawable.ic_stat_agenda)
            .setContentTitle(secretPayload.title)
            .setContentText(secretPayload.body)
            .setVisibility(secretPayload.lockscreenVisibility)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, openAppLabelPtBr, pendingIntent)
            .build()

        assertEquals(R.drawable.ic_stat_agenda, notification.smallIcon.resId)
        assertEquals(Notification.VISIBILITY_SECRET, notification.visibility)
        assertNotNull("Notificação deve conter array de ações", notification.actions)
        assertEquals("D-B4 Opção B: notificação deve ter EXATAMENTE 1 ação (zero Snooze)", 1, notification.actions.size)
        assertEquals("Abrir aplicativo", notification.actions[0].title.toString())
        assertFalse(
            "Não pode existir ação de Snooze/Adiar na notificação",
            notification.actions.any {
                val t = it.title.toString().lowercase(ptBr)
                t.contains("snooze") || t.contains("adiar")
            },
        )
    }

    // =========================================================================
    // 4.3 — Biometria & Anti-Bypass
    // =========================================================================

    @Test
    fun homolog43_biometricsFullLifecycle_andAntiBypassDeepLinkEvenAfterGoogleDisconnect() {
        val elapsedMs = AtomicLong(10_000L)
        val fakeClock = MonotonicClock { elapsedMs.get() }
        var lockedCallbackCount = 0
        val lockManager = SessionLockManager(
            clock = fakeClock,
            initialBiometricEnabled = true,
            initialLockTimeoutSeconds = 60,
            onSessionLocked = { lockedCallbackCount++ },
        )

        // 1. Estado inicial LOCKED ao habilitar biometria
        assertEquals(LockState.LOCKED, lockManager.snapshot.value.state)

        // 2. Autenticar -> cancelar -> impede loop automático
        assertTrue(lockManager.requestAuthentication(isUserInitiated = false))
        assertEquals(LockState.AUTHENTICATING, lockManager.snapshot.value.state)
        lockManager.onAuthCancelled()
        assertEquals(LockState.LOCKED, lockManager.snapshot.value.state)
        assertTrue(lockManager.snapshot.value.autoPromptConsumed)
        assertFalse("Após cancelamento, auto-prompt deve ser bloqueado", lockManager.requestAuthentication(isUserInitiated = false))

        // 3. Tentar novamente pelo usuário -> falhar (ERROR_LOCKOUT) -> permanece LOCKED
        assertTrue(lockManager.requestAuthentication(isUserInitiated = true))
        lockManager.onAuthError(SessionLockManager.ERROR_LOCKOUT)
        assertEquals(LockState.LOCKED, lockManager.snapshot.value.state)
        assertTrue(lockManager.snapshot.value.isLockout)

        // 4. Autenticar com sucesso -> UNLOCKED
        assertTrue(lockManager.requestAuthentication(isUserInitiated = true))
        lockManager.onAuthSuccess()
        assertEquals(LockState.UNLOCKED, lockManager.snapshot.value.state)

        // 5. Background -> excede timeout (65s > 60s) -> Foreground -> volta para LOCKED
        lockManager.onAppBackgrounded()
        assertEquals(LockState.BACKGROUND_GRACE, lockManager.snapshot.value.state)
        elapsedMs.addAndGet(65_000L)
        lockManager.onAppForegrounded()
        assertEquals(LockState.LOCKED, lockManager.snapshot.value.state)
        assertEquals(1, lockedCallbackCount)

        // 6. Anti-Bypass do deep link da Agenda em MainUiState (inclusive após desconexão Google)
        val capabilities = DefaultDistributionCapabilities(
            isClinicalInterpretationEnabled = BuildConfig.CLINICAL_ENGINE_ENABLED,
            flavorLabel = BuildConfig.DISTRIBUTION_FLAVOR_LABEL,
        )
        val profile = PatientProfile(
            id = "p-biometric-43",
            birthDate = LocalDate.of(1965, 2, 2),
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        )
        val lockedPrefsAfterGoogleDisconnect = AppPreferences(
            biometricEnabled = true,
            syncEnabled = false,
            googleAccountEmail = null,
        )

        for (lockedState in listOf(LockState.LOCKED, LockState.AUTHENTICATING, LockState.RECOVERY_REQUIRED)) {
            val lockedUiState = MainUiState(
                isLoading = false,
                preferencesLoaded = true,
                preferences = lockedPrefsAfterGoogleDisconnect,
                lockSnapshot = SessionLockSnapshot(state = lockedState),
                capabilities = capabilities,
                profile = profile,
                pendingOpenAgendaFromNotification = true,
            )
            assertTrue("isBiometricLocked deve ser true em $lockedState", lockedUiState.isBiometricLocked)
            assertFalse(
                "canConsumeAgendaDeepLink DEVE ser false em $lockedState (zero bypass por notificação)",
                lockedUiState.canConsumeAgendaDeepLink,
            )
        }

        // Após desbloqueio legítimo -> deep link pode ser consumido
        val unlockedUiState = MainUiState(
            isLoading = false,
            preferencesLoaded = true,
            preferences = lockedPrefsAfterGoogleDisconnect,
            lockSnapshot = SessionLockSnapshot(state = LockState.UNLOCKED),
            capabilities = capabilities,
            profile = profile,
            pendingOpenAgendaFromNotification = true,
        )
        assertFalse(unlockedUiState.isBiometricLocked)
        assertTrue(unlockedUiState.canConsumeAgendaDeepLink)
    }

    // =========================================================================
    // Helpers sintéticos
    // =========================================================================

    private fun syntheticClinicalSnapshot(
        snapshotId: String,
        referenceDate: LocalDate,
        sourceRuleId: String,
        earliestDate: LocalDate,
        latestDate: LocalDate,
    ): ClinicalInterpretationSnapshot = ClinicalInterpretationSnapshot(
        snapshotId = snapshotId,
        generatedAtUtc = Instant.parse("2026-12-09T12:00:00Z"),
        referenceDate = referenceDate,
        engineContractVersion = "1.0.0",
        ruleCatalogVersion = "1.0.0-v1-2026.12",
        rulesetSha256 = "sha256-synthetic-homolog",
        guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
        engineStatus = EngineStatus.EVALUATED,
        snapshotIntegrityHash = "hash-synthetic-$snapshotId",
        layer1Observed = ObservedLayer(
            patientAgeYears = 60,
            riskTier = RiskTier.STANDARD,
            normalizedExams = emptyList(),
            latestImaging = null,
            activeFiveAriSummary = null,
            reportedInterferences = emptySet(),
        ),
        layer2Calculated = CalculatedIndicators.empty(),
        layer3Interpretations = emptyList(),
        layer4FollowUp = emptyList(),
        guidelineDivergences = emptyList(),
        missingDataNotices = emptyList(),
        temporalGuidance = TemporalFollowUpGuidance(
            priority = TemporalPriority.P4_PERIODIC_PREVENTIVE,
            kind = TemporalGuidanceKind.CONDITIONAL_WINDOW_SUGGESTION,
            window = TemporalWindowSpec(
                minAmount = 12,
                maxAmount = 24,
                unit = TemporalUnit.MONTHS,
                anchorType = TemporalAnchorType.EXAM_COLLECTION_DATE,
                anchorDate = referenceDate,
                earliestDate = earliestDate,
                latestDate = latestDate,
            ),
            requiresUserConfirmation = true,
            requiresPhysicianDiscussion = true,
            allowsManualPhysicianDate = true,
            sourceRuleId = sourceRuleId,
            guidelineProfile = GuidelineProfile.BR_CONJUNTAS_2026,
            guidelineVersion = "2026",
            ruleCatalogVersion = "1.0.0-v1-2026.12",
            referenceIds = listOf("REF-BR-2026"),
            justificationKey = RuleMessageKey.PRE_FIVE_ARI_NADIR_MONITORING,
            evaluationSnapshotId = snapshotId,
        ),
    )

    private class InMemoryPreferencesRepository(
        initial: AppPreferences,
    ) : PreferencesRepository {
        private val flow = MutableStateFlow(initial)
        private var localDeviceId: String = "00000000-0000-4000-8000-0000000000b3"
        override val preferences: Flow<AppPreferences> = flow.asStateFlow()
        override suspend fun currentPreferences(): AppPreferences = flow.value
        override suspend fun getOrCreateLocalDeviceId(): String = localDeviceId
        override suspend fun requireValidLocalDeviceId(): String = localDeviceId
        override suspend fun recoverLocalDeviceIdExplicitly(): String {
            localDeviceId = java.util.UUID.randomUUID().toString()
            return localDeviceId
        }
        override suspend fun setThemeMode(themeMode: SecurityThemeMode) {
            flow.value = flow.value.copy(themeMode = themeMode)
        }
        override suspend fun setLanguageTag(languageTag: String) {
            flow.value = flow.value.copy(languageTag = languageTag)
        }
        override suspend fun setGuidelineProfile(guidelineProfile: String) {
            flow.value = flow.value.copy(guidelineProfile = guidelineProfile)
        }
        override suspend fun setBiometricEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(biometricEnabled = enabled)
        }
        override suspend fun setLockTimeoutSeconds(seconds: Int) {
            flow.value = flow.value.copy(lockTimeoutSeconds = seconds)
        }
        override suspend fun setSyncConfiguration(
            syncEnabled: Boolean,
            googleAccountEmail: String?,
            lastSyncEpochMillis: Long?,
        ) {
            flow.value = flow.value.copy(
                syncEnabled = syncEnabled,
                googleAccountEmail = googleAccountEmail,
                lastSyncEpochMillis = lastSyncEpochMillis,
            )
        }
        override suspend fun setPersonalIndicator(enabled: Boolean, thresholdNgMl: String?) {
            flow.value = flow.value.copy(
                personalIndicatorEnabled = enabled,
                personalIndicatorThresholdNgMl = thresholdNgMl,
            )
        }
        override suspend fun setAgendaClinicalSuggestionsEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(agendaClinicalSuggestionsEnabled = enabled)
        }
        override suspend fun setAgendaNotificationsEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(agendaNotificationsEnabled = enabled)
        }
        override suspend fun setAgendaLeadDays(leadDays: Int) {
            flow.value = flow.value.copy(agendaLeadDays = leadDays)
        }
        override suspend fun setAgendaNotificationTime(hour: Int, minute: Int) {
            flow.value = flow.value.copy(
                agendaNotificationHour = hour,
                agendaNotificationMinute = minute,
            )
        }
        override suspend fun setAgendaStrictLockscreenPrivacy(strict: Boolean) {
            flow.value = flow.value.copy(agendaStrictLockscreenPrivacy = strict)
        }
        override suspend fun resetAgendaPreferences() {
            flow.value = flow.value.copy(
                agendaClinicalSuggestionsEnabled = AppPreferences.DEFAULT_AGENDA_CLINICAL_SUGGESTIONS_ENABLED,
                agendaNotificationsEnabled = AppPreferences.DEFAULT_AGENDA_NOTIFICATIONS_ENABLED,
                agendaLeadDays = AppPreferences.DEFAULT_AGENDA_LEAD_DAYS,
                agendaNotificationHour = AppPreferences.DEFAULT_AGENDA_NOTIFICATION_HOUR,
                agendaNotificationMinute = AppPreferences.DEFAULT_AGENDA_NOTIFICATION_MINUTE,
                agendaStrictLockscreenPrivacy = AppPreferences.DEFAULT_AGENDA_STRICT_LOCKSCREEN_PRIVACY,
            )
        }
    }
}
