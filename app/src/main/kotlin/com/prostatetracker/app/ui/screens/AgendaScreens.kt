package com.prostatetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prostatetracker.app.R
import com.prostatetracker.app.navigation.Routes
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.components.ConnectedSplitSelector
import com.prostatetracker.core.designsystem.components.PtBannerVariant
import com.prostatetracker.core.designsystem.components.PtCard
import com.prostatetracker.core.designsystem.components.PtCardVariant
import com.prostatetracker.core.designsystem.components.PtClinicalBanner
import com.prostatetracker.core.designsystem.components.PtIconActionButton
import com.prostatetracker.core.designsystem.components.PtPrimaryButton
import com.prostatetracker.core.designsystem.components.PtSecondaryButton
import com.prostatetracker.core.designsystem.components.PtTextActionButton
import com.prostatetracker.core.designsystem.theme.PtMotionTokens
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.rememberReducedMotion
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEvent
import com.prostatetracker.core.model.agenda.AgendaEventAuditEntry
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaPolicyEngine
import com.prostatetracker.core.ui.ClinicalMessageResolver
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.PtDateStyle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

private enum class AgendaOriginFilter {
    ALL,
    GUIDELINE,
    PHYSICIAN,
    PERSONAL,
}

private enum class AgendaHistoryFilter {
    ALL,
    COMPLETED,
    DECLINED,
    CANCELLED,
    SUPERSEDED,
    BLOCKED,
}

/**
 * T18 — Visão Geral da Agenda (D-B1 Opção A).
 * Centraliza sugestões pendentes (opt-in, somente `personal`), próximos acompanhamentos,
 * pendentes/vencidos e CTAs para lembrete manual, data médica e histórico.
 */
@Composable
fun T18AgendaOverviewScreen(
    uiState: MainUiState,
    onOpenSettings: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onCreateManual: () -> Unit,
    onCreatePhysicianDate: () -> Unit,
    onOpenHistory: () -> Unit,
    onSnoozeEvent: (String, Long) -> Unit,
    onRescheduleEvent: (String, LocalDate) -> Unit,
    onCompleteEvent: (String, AgendaCompletionOutcome, String?) -> Unit,
    onCancelEvent: (String) -> Unit,
    onAcknowledgeGuidelineReview: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val today = remember { LocalDate.now() }
    val nowMs = remember { System.currentTimeMillis() }

    var selectedFilter by remember { mutableStateOf(AgendaOriginFilter.ALL) }
    var snoozeTargetEvent by remember { mutableStateOf<AgendaEvent?>(null) }
    var completeTargetEvent by remember { mutableStateOf<AgendaEvent?>(null) }
    var cancelTargetEvent by remember { mutableStateOf<AgendaEvent?>(null) }
    var rescheduleTargetEvent by remember { mutableStateOf<AgendaEvent?>(null) }

    val filterOptions = buildList {
        add(AgendaOriginFilter.ALL to stringResource(R.string.t18_filter_all))
        if (uiState.agendaCapabilities.isClinicalSuggestionsEnabled) {
            add(AgendaOriginFilter.GUIDELINE to stringResource(R.string.t18_filter_guideline))
        }
        add(AgendaOriginFilter.PHYSICIAN to stringResource(R.string.t18_filter_physician))
        add(AgendaOriginFilter.PERSONAL to stringResource(R.string.t18_filter_personal))
    }

    val filteredEvents = remember(uiState.agendaEvents, selectedFilter) {
        uiState.agendaEvents.filter { event ->
            when (selectedFilter) {
                AgendaOriginFilter.ALL -> true
                AgendaOriginFilter.GUIDELINE -> event.origin == AgendaEventOrigin.CLINICAL_SUGGESTION
                AgendaOriginFilter.PHYSICIAN -> event.origin == AgendaEventOrigin.PHYSICIAN_DEFINED_DATE
                AgendaOriginFilter.PERSONAL -> event.origin == AgendaEventOrigin.MANUAL_REMINDER
            }
        }
    }

    val pendingReviewEvents = remember(filteredEvents, uiState.agendaCapabilities, uiState.isOncologyBlocked, today, nowMs) {
        if (!uiState.agendaCapabilities.isClinicalSuggestionsEnabled || uiState.isOncologyBlocked) {
            emptyList()
        } else {
            filteredEvents.filter {
                it.status == AgendaEventStatus.PENDING_REVIEW && !it.isExpired(today, nowMs)
            }
        }
    }

    val overdueEvents = remember(filteredEvents, today, nowMs) {
        filteredEvents.filter {
            (it.status == AgendaEventStatus.SCHEDULED || it.status == AgendaEventStatus.SNOOZED) &&
                it.isExpired(today, nowMs)
        }
    }

    val upcomingEvents = remember(filteredEvents, today, nowMs) {
        filteredEvents.filter {
            (it.status == AgendaEventStatus.SCHEDULED || it.status == AgendaEventStatus.SNOOZED) &&
                !it.isExpired(today, nowMs)
        }
    }

    val activeGuidelineProfile = uiState.profile?.guidelineProfile
        ?: runCatching { GuidelineProfile.valueOf(uiState.preferences.guidelineProfile) }
            .getOrDefault(GuidelineProfile.BR_CONJUNTAS_2026)

    val temporalGuidance = uiState.latestSnapshot?.temporalGuidance
    val showInformationalOnlyBanner = uiState.agendaCapabilities.isClinicalSuggestionsEnabled &&
        !uiState.isOncologyBlocked &&
        uiState.clinicalEvaluationError == null &&
        temporalGuidance?.kind == TemporalGuidanceKind.INFORMATIONAL_ONLY

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        // Cabeçalho com Configurações e botão + (em destaque) à direita
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.t18_agenda_title),
                    style = PtTheme.typography.headlineLarge,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PtIconActionButton(
                        icon = Icons.Outlined.History,
                        contentDescription = stringResource(R.string.t18_cta_view_history),
                        tonal = true,
                        onClick = onOpenHistory,
                    )
                    PtIconActionButton(
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.t18_agenda_settings_cd),
                        tonal = true,
                        onClick = onOpenSettings,
                    )
                    PtIconActionButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = stringResource(R.string.t18_cta_create_manual),
                        accent = true,
                        onClick = onCreateManual,
                    )
                }
            }
        }

        // Banners contextuais de segurança e diretriz
        if (uiState.isOncologyBlocked) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.ONCOLOGY_BLOCKED,
                    title = stringResource(com.prostatetracker.core.ui.R.string.screen_t02_oncology_blocked_title),
                    description = stringResource(R.string.t18_oncology_banner_body),
                )
            }
        } else if (uiState.clinicalEvaluationError != null && uiState.agendaCapabilities.isClinicalSuggestionsEnabled) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.clinical_eval_error_title),
                    description = stringResource(R.string.t18_error_banner_body),
                )
            }
        } else if (showInformationalOnlyBanner) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.INFO,
                    title = stringResource(R.string.t18_informational_banner_title),
                    description = stringResource(R.string.t18_informational_banner_body),
                    actionLabel = stringResource(R.string.t18_informational_banner_cta),
                    onActionClick = onCreatePhysicianDate,
                )
            }
        }

        // Filtros por origem (ConnectedSplitSelector)
        item {
            ConnectedSplitSelector(
                options = filterOptions,
                selected = selectedFilter,
                onSelect = { selectedFilter = it },
            )
        }

        // Seção 1: Aguardando sua revisão (PENDING_REVIEW)
        if (pendingReviewEvents.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.t18_section_pending_review),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
            }
            items(pendingReviewEvents, key = { "pending_${it.id}" }) { event ->
                AgendaPendingSuggestionCard(
                    event = event,
                    locale = locale,
                    onReview = { onOpenDetail(event.id) },
                )
            }
        }

        // Seção 2: Pendentes / Vencidos (sem tom alarmista)
        if (overdueEvents.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.t18_section_overdue),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
            }
            items(overdueEvents, key = { "overdue_${it.id}" }) { event ->
                AgendaActiveEventCard(
                    event = event,
                    activeGuidelineProfile = activeGuidelineProfile,
                    globalNotificationsEnabled = uiState.preferences.agendaNotificationsEnabled,
                    locale = locale,
                    onOpenDetail = { onOpenDetail(event.id) },
                    onComplete = { completeTargetEvent = event },
                    onSnooze = { snoozeTargetEvent = event },
                    onReschedule = { rescheduleTargetEvent = event },
                    onCancel = { cancelTargetEvent = event },
                    onAcknowledgeGuidelineReview = { onAcknowledgeGuidelineReview(event.id) },
                )
            }
        }

        // Seção 3: Próximos acompanhamentos
        if (upcomingEvents.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.t18_section_upcoming),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
            }
            items(upcomingEvents, key = { "upcoming_${it.id}" }) { event ->
                AgendaActiveEventCard(
                    event = event,
                    activeGuidelineProfile = activeGuidelineProfile,
                    globalNotificationsEnabled = uiState.preferences.agendaNotificationsEnabled,
                    locale = locale,
                    onOpenDetail = { onOpenDetail(event.id) },
                    onComplete = { completeTargetEvent = event },
                    onSnooze = { snoozeTargetEvent = event },
                    onReschedule = { rescheduleTargetEvent = event },
                    onCancel = { cancelTargetEvent = event },
                    onAcknowledgeGuidelineReview = { onAcknowledgeGuidelineReview(event.id) },
                )
            }
        }

        // Estado vazio educativo
        if (pendingReviewEvents.isEmpty() && overdueEvents.isEmpty() && upcomingEvents.isEmpty()) {
            item {
                PtCard(variant = PtCardVariant.SECONDARY) {
                    Text(
                        text = stringResource(R.string.t18_empty_title),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Text(
                        text = stringResource(R.string.t18_empty_body),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // Diálogo de Snooze (exclusivamente dentro do app — D-B4 Opção B)
    snoozeTargetEvent?.let { target ->
        AgendaSnoozeDialog(
            onDismiss = { snoozeTargetEvent = null },
            onSelectSnoozeUntil = { untilMs ->
                onSnoozeEvent(target.id, untilMs)
                snoozeTargetEvent = null
            },
            onPickNewDate = {
                snoozeTargetEvent = null
                rescheduleTargetEvent = target
            },
        )
    }

    // Diálogo de Conclusão manual / vinculação
    completeTargetEvent?.let { target ->
        val eligibleLinkExam = uiState.exams.lastOrNull { exam ->
            AgendaPolicyEngine.validateExamLinkAssociation(
                event = target,
                exam = exam,
                allEvents = uiState.agendaEvents,
            ).isSuccess
        }
        AlertDialog(
            onDismissRequest = { completeTargetEvent = null },
            title = { Text(stringResource(R.string.agenda_complete_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm)) {
                    PtPrimaryButton(
                        text = stringResource(R.string.agenda_complete_manual),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onCompleteEvent(target.id, AgendaCompletionOutcome.COMPLETED_MANUAL, null)
                            completeTargetEvent = null
                        },
                    )
                    PtSecondaryButton(
                        text = stringResource(R.string.agenda_complete_outside),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            onCompleteEvent(target.id, AgendaCompletionOutcome.PERFORMED_OUTSIDE_APP, null)
                            completeTargetEvent = null
                        },
                    )
                    if (eligibleLinkExam != null) {
                        PtSecondaryButton(
                            text = stringResource(R.string.agenda_complete_with_exam),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onCompleteEvent(
                                    target.id,
                                    AgendaCompletionOutcome.COMPLETED_EXAM_LINKED,
                                    eligibleLinkExam.id,
                                )
                                completeTargetEvent = null
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { completeTargetEvent = null },
                )
            },
        )
    }

    // Diálogo de Cancelamento (SEM VERMELHO)
    cancelTargetEvent?.let { target ->
        AlertDialog(
            onDismissRequest = { cancelTargetEvent = null },
            title = { Text(stringResource(R.string.agenda_cancel_confirm_title)) },
            text = { Text(stringResource(R.string.agenda_cancel_confirm_body)) },
            confirmButton = {
                PtSecondaryButton(
                    text = stringResource(R.string.t18_action_cancel_event),
                    onClick = {
                        onCancelEvent(target.id)
                        cancelTargetEvent = null
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_back),
                    onClick = { cancelTargetEvent = null },
                )
            },
        )
    }

    // Seletor de nova data para Reagendar
    rescheduleTargetEvent?.let { target ->
        AgendaUtcDatePickerDialog(
            initialDate = target.scheduledDate?.takeIf { !it.isBefore(today) } ?: today,
            onDismiss = { rescheduleTargetEvent = null },
            onDateSelected = { pickedDate ->
                onRescheduleEvent(target.id, pickedDate)
                rescheduleTargetEvent = null
            },
        )
    }
}

@Composable
private fun AgendaPendingSuggestionCard(
    event: AgendaEvent,
    locale: Locale,
    onReview: () -> Unit,
) {
    val colors = PtTheme.colors
    PtCard(
        variant = PtCardVariant.ELEVATED_HIGH,
        onClick = onReview,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AgendaOriginBadge(origin = event.origin)
            event.guidelineProfile?.let { profile ->
                Text(
                    text = stringResource(ClinicalMessageResolver.stringResFor(profile)),
                    style = PtTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
        Text(
            text = eventDisplayTitle(event),
            style = PtTheme.typography.titleLarge,
            color = colors.onSurface,
        )
        val windowLabel = formatClinicalWindowLabel(event, locale)
        if (windowLabel != null) {
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = windowLabel,
                style = PtTheme.typography.bodyMedium,
                color = colors.primary,
            )
        }
        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
        PtPrimaryButton(
            text = stringResource(R.string.t18_action_review_suggestion),
            modifier = Modifier.fillMaxWidth(),
            onClick = onReview,
        )
    }
}

@Composable
private fun AgendaActiveEventCard(
    event: AgendaEvent,
    activeGuidelineProfile: GuidelineProfile,
    globalNotificationsEnabled: Boolean,
    locale: Locale,
    onOpenDetail: () -> Unit,
    onComplete: () -> Unit,
    onSnooze: () -> Unit,
    onReschedule: () -> Unit,
    onCancel: () -> Unit,
    onAcknowledgeGuidelineReview: () -> Unit,
) {
    val colors = PtTheme.colors
    val reminderCd = stringResource(R.string.t18_reminder_active_cd)

    PtCard(onClick = onOpenDetail) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AgendaOriginBadge(origin = event.origin)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
            ) {
                if (globalNotificationsEnabled && event.notificationEnabled) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = reminderCd,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                event.scheduledDate?.let { date ->
                    Text(
                        text = LocaleFormatters.formatDate(date, locale, PtDateStyle.SHORT_NUMERIC),
                        style = PtTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
        Text(
            text = eventDisplayTitle(event),
            style = PtTheme.typography.titleLarge,
            color = colors.onSurface,
        )

        if (!event.notes.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = event.notes!!,
                style = PtTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (event.status == AgendaEventStatus.SNOOZED && event.snoozedUntilEpochMs != null) {
            val snoozedDate = Instant.ofEpochMilli(event.snoozedUntilEpochMs!!)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(
                    R.string.t18_snoozed_until,
                    LocaleFormatters.formatDate(snoozedDate, locale, PtDateStyle.SHORT_NUMERIC),
                ),
                style = PtTheme.typography.labelSmall,
                color = colors.secondary,
            )
        }

        if (event.needsGuidelineReview(activeGuidelineProfile)) {
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PtTheme.shapes.small)
                    .background(colors.secondaryContainer)
                    .padding(horizontal = PtTheme.spacing.sm, vertical = PtTheme.spacing.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.t18_badge_guideline_review),
                    style = PtTheme.typography.labelSmall,
                    color = colors.onSecondaryContainer,
                    modifier = Modifier.weight(1f),
                )
                PtTextActionButton(
                    text = stringResource(R.string.t18_action_keep_event),
                    subtleSurface = true,
                    onClick = onAcknowledgeGuidelineReview,
                )
            }
        }

        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
        HorizontalDivider(thickness = PtTheme.spacing.borderWidth, color = colors.outlineVariant)
        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
        ) {
            PtSecondaryButton(
                text = stringResource(R.string.t18_action_complete),
                leadingIcon = Icons.Outlined.CheckCircleOutline,
                modifier = Modifier.weight(1f),
                onClick = onComplete,
            )
            PtSecondaryButton(
                text = stringResource(R.string.t18_action_snooze),
                leadingIcon = Icons.Outlined.Schedule,
                modifier = Modifier.weight(1f),
                onClick = onSnooze,
            )
        }
        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
        ) {
            PtTextActionButton(
                text = stringResource(R.string.t18_action_reschedule),
                subtleSurface = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                onClick = onReschedule,
            )
            // Botão neutro sem vermelho conforme decisão do proprietário
            PtTextActionButton(
                text = stringResource(R.string.t18_action_cancel_event),
                subtleSurface = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                onClick = onCancel,
            )
        }
    }
}

/**
 * T19 — Detalhes da Sugestão Clínica ou Evento da Agenda com explicabilidade completa,
 * escolha de data preservando janela clínica original e recusa neutra (sem vermelho).
 */
@Composable
fun T19AgendaDetailScreen(
    event: AgendaEvent?,
    auditEntries: List<AgendaEventAuditEntry>,
    onLoadAudit: (String) -> Unit,
    onBack: () -> Unit,
    onAcceptSuggestion: (String, LocalDate, Boolean) -> Unit,
    onDeclineSuggestion: (String) -> Unit,
    onCreatePhysicianDate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val today = remember { LocalDate.now() }

    LaunchedEffect(event?.id) {
        if (event != null) {
            onLoadAudit(event.id)
        }
    }

    if (event == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(colors.surface)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
        ) {
            PtIconActionButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.app_action_back),
                onClick = onBack,
            )
            Text(
                text = stringResource(R.string.t19_detail_title),
                style = PtTheme.typography.headlineLarge,
                color = colors.onSurface,
            )
        }
        return
    }

    val isWindowEntirelyPast = event.clinicalWindowMaxDate != null &&
        event.clinicalWindowMaxDate!!.isBefore(today)
    val defaultPickDate = remember(event.id, event.clinicalWindowMinDate, today) {
        val minDate = event.clinicalWindowMinDate
        when {
            minDate != null && !minDate.isBefore(today) -> minDate
            else -> today
        }
    }
    var chosenDate by remember(event.id) { mutableStateOf(event.scheduledDate ?: defaultPickDate) }
    var notificationEnabled by remember(event.id) { mutableStateOf(event.notificationEnabled) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeclineConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
        ) {
            PtIconActionButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.app_action_back),
                onClick = onBack,
            )
            Text(
                text = stringResource(R.string.t19_detail_title),
                style = PtTheme.typography.headlineLarge,
                color = colors.onSurface,
            )
        }

        // Resumo do evento
        PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AgendaOriginBadge(origin = event.origin)
                AgendaStatusChip(status = event.status)
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = eventDisplayTitle(event),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            val windowText = formatClinicalWindowLabel(event, locale)
            if (windowText != null) {
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = windowText,
                    style = PtTheme.typography.bodyMedium,
                    color = colors.primary,
                )
            }
            event.scheduledDate?.let { sched ->
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = "${stringResource(R.string.t20_field_date)}: ${LocaleFormatters.formatDate(sched, locale, PtDateStyle.MEDIUM)}",
                    style = PtTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
            }
            if (!event.notes.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = event.notes!!,
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Explicabilidade clínica completa (para CLINICAL_SUGGESTION)
        if (event.origin == AgendaEventOrigin.CLINICAL_SUGGESTION) {
            PtCard {
                Text(
                    text = stringResource(R.string.t19_explainability_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                event.justificationKey?.let { key ->
                    Text(
                        text = stringResource(ClinicalMessageResolver.stringResFor(key)),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                }
                event.sourceRuleId?.let { ruleId ->
                    Text(
                        text = stringResource(R.string.t19_rule_id_label, ruleId),
                        style = PtTheme.typography.monoSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (event.guidelineProfile != null) {
                    Text(
                        text = stringResource(
                            R.string.t19_guideline_label,
                            stringResource(ClinicalMessageResolver.stringResFor(event.guidelineProfile!!)),
                            event.guidelineVersion.orEmpty(),
                        ),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                event.evaluationDate?.let { evalDate ->
                    Text(
                        text = stringResource(
                            R.string.t19_eval_date_label,
                            LocaleFormatters.formatDate(evalDate, locale, PtDateStyle.SHORT_NUMERIC),
                        ),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                if (event.conditionsSummary.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    Text(
                        text = stringResource(R.string.t19_conditions_title),
                        style = PtTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                    event.conditionsSummary.forEach { cond ->
                        Text(
                            text = "• $cond",
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                if (event.referenceIds.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    Text(
                        text = stringResource(R.string.t19_references_title),
                        style = PtTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = event.referenceIds.joinToString(", "),
                        style = PtTheme.typography.monoSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        // Fluxo de Aceite / Recusa para PENDING_REVIEW
        if (event.status == AgendaEventStatus.PENDING_REVIEW) {
            if (isWindowEntirelyPast) {
                PtClinicalBanner(
                    variant = PtBannerVariant.INFO,
                    title = stringResource(R.string.t19_choose_date_title),
                    description = stringResource(R.string.t19_expired_window_notice),
                    actionLabel = stringResource(R.string.t18_cta_create_physician),
                    onActionClick = onCreatePhysicianDate,
                )
            } else {
                PtCard {
                    Text(
                        text = stringResource(R.string.t19_choose_date_title),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Text(
                        text = stringResource(R.string.t19_choose_date_clarity),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = LocaleFormatters.formatDate(chosenDate, locale, PtDateStyle.MEDIUM),
                        leadingIcon = Icons.Outlined.CalendarMonth,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showDatePicker = true },
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    val outsideWindow = (event.clinicalWindowMinDate != null && chosenDate.isBefore(event.clinicalWindowMinDate)) ||
                        (event.clinicalWindowMaxDate != null && chosenDate.isAfter(event.clinicalWindowMaxDate))
                    Text(
                        text = stringResource(
                            if (outsideWindow) R.string.t19_date_outside_window else R.string.t19_date_inside_window,
                        ),
                        style = PtTheme.typography.bodySmall,
                        color = if (outsideWindow) colors.caution else colors.secondary,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.t19_enable_reminder_toggle),
                            style = PtTheme.typography.bodyMedium,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = notificationEnabled,
                            onCheckedChange = { notificationEnabled = it },
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                    PtPrimaryButton(
                        text = stringResource(R.string.t19_action_accept_schedule),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onAcceptSuggestion(event.id, chosenDate, notificationEnabled) },
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = stringResource(R.string.t18_cta_create_physician),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onCreatePhysicianDate,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    // Botão neutro (sem vermelho) para recusa
                    PtSecondaryButton(
                        text = stringResource(R.string.t19_action_decline),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showDeclineConfirm = true },
                    )
                }
            }
        }

        // Linha do tempo de auditoria
        if (auditEntries.isNotEmpty()) {
            PtCard(variant = PtCardVariant.SECONDARY) {
                Text(
                    text = stringResource(R.string.t19_audit_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                AgendaAuditTimelineList(entries = auditEntries, locale = locale)
            }
        }
    }

    if (showDatePicker) {
        AgendaUtcDatePickerDialog(
            initialDate = chosenDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                chosenDate = it
                showDatePicker = false
            },
        )
    }

    if (showDeclineConfirm) {
        AlertDialog(
            onDismissRequest = { showDeclineConfirm = false },
            title = { Text(stringResource(R.string.t19_decline_confirm_title)) },
            text = { Text(stringResource(R.string.t19_decline_confirm_body)) },
            confirmButton = {
                PtSecondaryButton(
                    text = stringResource(R.string.t19_action_decline),
                    onClick = {
                        showDeclineConfirm = false
                        onDeclineSuggestion(event.id)
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { showDeclineConfirm = false },
                )
            },
        )
    }
}

/**
 * T20 — Criar Lembrete Manual (`MANUAL_REMINDER`) ou Registrar Data Definida pelo Médico
 * (`PHYSICIAN_DEFINED_DATE`), com `DatePicker` regional e rótulos transparentes.
 */
@Composable
fun T20AgendaFormScreen(
    mode: String,
    onBack: () -> Unit,
    onSave: (
        isPhysicianDate: Boolean,
        category: AgendaEventCategory,
        scheduledDate: LocalDate,
        title: String?,
        notes: String?,
        notificationEnabled: Boolean,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var isPhysicianDate by remember(mode) { mutableStateOf(mode == Routes.AGENDA_MODE_PHYSICIAN) }

    var selectedCategory by remember(mode) {
        mutableStateOf(
            if (isPhysicianDate) AgendaEventCategory.UROLOGY_CONSULTATION else AgendaEventCategory.OTHER_PERSONAL,
        )
    }
    var titleText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var scheduledDate by remember { mutableStateOf(LocalDate.now().plusDays(7)) }
    var notificationEnabled by remember { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTitleError by remember { mutableStateOf(false) }

    val categoryOptions = listOf(
        AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP to stringResource(R.string.agenda_category_psa_routine),
        AgendaEventCategory.UROLOGY_CONSULTATION to stringResource(R.string.agenda_category_urology),
        AgendaEventCategory.LAB_RESULT_CHECK to stringResource(R.string.agenda_category_lab_check),
        AgendaEventCategory.OTHER_PERSONAL to stringResource(R.string.agenda_category_other),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
        ) {
            PtIconActionButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.app_action_back),
                onClick = onBack,
            )
            Text(
                text = stringResource(if (isPhysicianDate) R.string.t20_title_physician else R.string.t20_title_manual),
                style = PtTheme.typography.headlineLarge,
                color = colors.onSurface,
            )
        }

        ConnectedSplitSelector(
            options = listOf(
                false to stringResource(R.string.t20_title_manual),
                true to stringResource(R.string.t20_title_physician),
            ),
            selected = isPhysicianDate,
            onSelect = { selectedPhysician ->
                if (isPhysicianDate != selectedPhysician) {
                    isPhysicianDate = selectedPhysician
                    showTitleError = false
                    selectedCategory = if (selectedPhysician) {
                        AgendaEventCategory.UROLOGY_CONSULTATION
                    } else {
                        AgendaEventCategory.OTHER_PERSONAL
                    }
                }
            },
        )

        PtClinicalBanner(
            variant = PtBannerVariant.INFO,
            title = stringResource(if (isPhysicianDate) R.string.t18_badge_origin_physician else R.string.t18_badge_origin_personal),
            description = stringResource(
                if (isPhysicianDate) R.string.t20_origin_physician_label else R.string.t20_origin_manual_label,
            ),
        )

        PtCard {
            Text(
                text = stringResource(R.string.t20_field_category),
                style = PtTheme.typography.labelLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            ConnectedSplitSelector(
                options = categoryOptions,
                selected = selectedCategory,
                onSelect = { selectedCategory = it },
                columnsPerRow = 2,
            )

            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            OutlinedTextField(
                value = titleText,
                onValueChange = {
                    if (it.length <= 100) {
                        titleText = it
                        showTitleError = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = showTitleError,
                label = { Text(stringResource(R.string.t20_field_title)) },
                supportingText = if (showTitleError) {
                    { Text(stringResource(R.string.t20_field_title_required), color = colors.error) }
                } else {
                    null
                },
            )

            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            Text(
                text = stringResource(R.string.t20_field_date),
                style = PtTheme.typography.labelLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            PtSecondaryButton(
                text = LocaleFormatters.formatDate(scheduledDate, locale, PtDateStyle.MEDIUM),
                leadingIcon = Icons.Outlined.CalendarMonth,
                modifier = Modifier.fillMaxWidth(),
                onClick = { showDatePicker = true },
            )

            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            OutlinedTextField(
                value = notesText,
                onValueChange = { if (it.length <= 240) notesText = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
                label = { Text(stringResource(R.string.t20_field_notes)) },
            )

            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.t20_field_notify),
                    style = PtTheme.typography.bodyLarge,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = notificationEnabled,
                    onCheckedChange = { notificationEnabled = it },
                )
            }

            Spacer(modifier = Modifier.height(PtTheme.spacing.lg))
            PtPrimaryButton(
                text = stringResource(R.string.t20_action_save),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (!isPhysicianDate && titleText.trim().isEmpty()) {
                        showTitleError = true
                        return@PtPrimaryButton
                    }
                    onSave(
                        isPhysicianDate,
                        selectedCategory,
                        scheduledDate,
                        titleText.trim().takeIf { it.isNotEmpty() },
                        notesText.trim().takeIf { it.isNotEmpty() },
                        notificationEnabled,
                    )
                },
            )
        }
    }

    if (showDatePicker) {
        AgendaUtcDatePickerDialog(
            initialDate = scheduledDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                scheduledDate = it
                showDatePicker = false
            },
        )
    }
}

/**
 * T21 — Histórico Imutável da Agenda (eventos terminais + linha do tempo de auditoria).
 */
@Composable
fun T21AgendaHistoryScreen(
    uiState: MainUiState,
    onLoadAudit: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var filter by remember { mutableStateOf(AgendaHistoryFilter.ALL) }
    var expandedEventIds by remember { mutableStateOf(setOf<String>()) }

    val terminalEvents = remember(uiState.agendaEvents, filter) {
        uiState.agendaEvents
            .filter { it.status.isTerminal }
            .filter { event ->
                when (filter) {
                    AgendaHistoryFilter.ALL -> true
                    AgendaHistoryFilter.COMPLETED -> event.status == AgendaEventStatus.COMPLETED
                    AgendaHistoryFilter.DECLINED -> event.status == AgendaEventStatus.DECLINED
                    AgendaHistoryFilter.CANCELLED -> event.status == AgendaEventStatus.CANCELLED
                    AgendaHistoryFilter.SUPERSEDED -> event.status == AgendaEventStatus.SUPERSEDED
                    AgendaHistoryFilter.BLOCKED -> event.status == AgendaEventStatus.BLOCKED
                }
            }
            .sortedByDescending { it.updatedAtEpochMs }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
            ) {
                PtIconActionButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(R.string.app_action_back),
                    onClick = onBack,
                )
                Text(
                    text = stringResource(R.string.t21_history_title),
                    style = PtTheme.typography.headlineLarge,
                    color = colors.onSurface,
                )
            }
        }

        item {
            ConnectedSplitSelector(
                options = listOf(
                    AgendaHistoryFilter.ALL to stringResource(R.string.t21_history_filter_all),
                    AgendaHistoryFilter.COMPLETED to stringResource(R.string.agenda_status_completed),
                    AgendaHistoryFilter.CANCELLED to stringResource(R.string.agenda_status_cancelled),
                    AgendaHistoryFilter.DECLINED to stringResource(R.string.agenda_status_declined),
                ),
                selected = filter,
                onSelect = { filter = it },
            )
        }

        if (terminalEvents.isEmpty()) {
            item {
                PtCard(variant = PtCardVariant.SECONDARY) {
                    Text(
                        text = stringResource(R.string.t21_history_empty),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(terminalEvents, key = { it.id }) { event ->
                val isExpanded = event.id in expandedEventIds
                val auditList = uiState.agendaAuditByEventId[event.id].orEmpty()
                val isReducedMotion = rememberReducedMotion()

                PtCard(
                    modifier = Modifier.animateItem(),
                    animateSize = true,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AgendaOriginBadge(origin = event.origin)
                        AgendaStatusChip(status = event.status)
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Text(
                        text = eventDisplayTitle(event),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    event.scheduledDate?.let { date ->
                        Text(
                            text = LocaleFormatters.formatDate(date, locale, PtDateStyle.SHORT_NUMERIC),
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    event.guidelineVersion?.let { gv ->
                        Text(
                            text = "${event.guidelineProfile?.name.orEmpty()} ($gv)",
                            style = PtTheme.typography.monoSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    PtTextActionButton(
                        text = stringResource(
                            if (isExpanded) R.string.t21_history_hide_audit else R.string.t21_history_show_audit,
                        ),
                        subtleSurface = true,
                        onClick = {
                            if (isExpanded) {
                                expandedEventIds = expandedEventIds - event.id
                            } else {
                                expandedEventIds = expandedEventIds + event.id
                                onLoadAudit(event.id)
                            }
                        },
                    )
                    AnimatedVisibility(
                        visible = isExpanded && auditList.isNotEmpty(),
                        enter = PtMotionTokens.expandFadeEnter(isReducedMotion),
                        exit = PtMotionTokens.shrinkFadeExit(isReducedMotion),
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                            AgendaAuditTimelineList(entries = auditList, locale = locale)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaSnoozeDialog(
    onDismiss: () -> Unit,
    onSelectSnoozeUntil: (Long) -> Unit,
    onPickNewDate: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val dayMs = 24L * 60L * 60L * 1000L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.agenda_snooze_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm)) {
                PtSecondaryButton(
                    text = stringResource(R.string.agenda_snooze_1d),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectSnoozeUntil(now + dayMs) },
                )
                PtSecondaryButton(
                    text = stringResource(R.string.agenda_snooze_3d),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectSnoozeUntil(now + 3L * dayMs) },
                )
                PtSecondaryButton(
                    text = stringResource(R.string.agenda_snooze_7d),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSelectSnoozeUntil(now + 7L * dayMs) },
                )
                PtSecondaryButton(
                    text = stringResource(R.string.t18_action_reschedule),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onPickNewDate,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            PtTextActionButton(
                text = stringResource(R.string.app_action_cancel),
                onClick = onDismiss,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AgendaUtcDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val initialMillis = remember(initialDate) {
        initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            PtTextActionButton(
                text = stringResource(R.string.app_action_ok),
                onClick = {
                    val picked = state.selectedDateMillis?.let { millis ->
                        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    } ?: initialDate
                    onDateSelected(picked)
                },
            )
        },
        dismissButton = {
            PtTextActionButton(
                text = stringResource(R.string.app_action_cancel),
                onClick = onDismiss,
            )
        },
    ) {
        DatePicker(state = state)
    }
}

@Composable
internal fun AgendaOriginBadge(
    origin: AgendaEventOrigin,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val label = when (origin) {
        AgendaEventOrigin.CLINICAL_SUGGESTION -> stringResource(R.string.t18_badge_origin_guideline)
        AgendaEventOrigin.PHYSICIAN_DEFINED_DATE -> stringResource(R.string.t18_badge_origin_physician)
        AgendaEventOrigin.MANUAL_REMINDER -> stringResource(R.string.t18_badge_origin_personal)
    }
    val (bg, fg) = when (origin) {
        AgendaEventOrigin.CLINICAL_SUGGESTION -> colors.primaryContainer to colors.onPrimaryContainer
        AgendaEventOrigin.PHYSICIAN_DEFINED_DATE -> colors.secondaryContainer to colors.onSecondaryContainer
        AgendaEventOrigin.MANUAL_REMINDER -> colors.surfaceContainerHigh to colors.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(PtTheme.spacing.borderWidth, colors.outlineVariant, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Text(
            text = label,
            style = PtTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
internal fun AgendaStatusChip(
    status: AgendaEventStatus,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val label = stringResource(
        when (status) {
            AgendaEventStatus.PENDING_REVIEW -> R.string.agenda_status_pending_review
            AgendaEventStatus.SCHEDULED -> R.string.agenda_status_scheduled
            AgendaEventStatus.SNOOZED -> R.string.agenda_status_snoozed
            AgendaEventStatus.COMPLETED -> R.string.agenda_status_completed
            AgendaEventStatus.DECLINED -> R.string.agenda_status_declined
            AgendaEventStatus.CANCELLED -> R.string.agenda_status_cancelled
            AgendaEventStatus.SUPERSEDED -> R.string.agenda_status_superseded
            AgendaEventStatus.BLOCKED -> R.string.agenda_status_blocked
        },
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceContainerLow)
            .border(PtTheme.spacing.borderWidth, colors.outlineVariant, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Text(
            text = label,
            style = PtTheme.typography.monoSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun AgendaAuditTimelineList(
    entries: List<AgendaEventAuditEntry>,
    locale: Locale,
) {
    val colors = PtTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs)) {
        entries.forEach { entry ->
            val date = Instant.ofEpochMilli(entry.occurredAtEpochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            val formattedDate = LocaleFormatters.formatDate(date, locale, PtDateStyle.SHORT_NUMERIC)
            val from = entry.fromStatus
            val transition = if (from != null) {
                "${from.name} → ${entry.toStatus.name}"
            } else {
                entry.toStatus.name
            }
            Text(
                text = "• $formattedDate — $transition (${entry.reason.name})",
                style = PtTheme.typography.monoSmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun eventDisplayTitle(event: AgendaEvent): String {
    val custom = event.title?.trim()?.takeIf { it.isNotEmpty() }
    if (custom != null) return custom
    return stringResource(
        when (event.category) {
            AgendaEventCategory.PSA_REPEAT_CONFIRMATORY -> R.string.agenda_category_psa_confirmatory
            AgendaEventCategory.PSA_ROUTINE_FOLLOW_UP -> R.string.agenda_category_psa_routine
            AgendaEventCategory.UROLOGY_CONSULTATION -> R.string.agenda_category_urology
            AgendaEventCategory.LAB_RESULT_CHECK -> R.string.agenda_category_lab_check
            AgendaEventCategory.OTHER_PERSONAL -> R.string.agenda_category_other
        },
    )
}

@Composable
private fun formatClinicalWindowLabel(event: AgendaEvent, locale: Locale): String? {
    val minDate = event.clinicalWindowMinDate
    val maxDate = event.clinicalWindowMaxDate
    return when {
        minDate != null && maxDate != null -> stringResource(
            R.string.t18_window_range,
            LocaleFormatters.formatDate(minDate, locale, PtDateStyle.SHORT_NUMERIC),
            LocaleFormatters.formatDate(maxDate, locale, PtDateStyle.SHORT_NUMERIC),
        )
        minDate != null -> stringResource(
            R.string.t18_window_from,
            LocaleFormatters.formatDate(minDate, locale, PtDateStyle.SHORT_NUMERIC),
        )
        maxDate != null -> stringResource(
            R.string.t18_window_until,
            LocaleFormatters.formatDate(maxDate, locale, PtDateStyle.SHORT_NUMERIC),
        )
        else -> null
    }
}
