package com.prostatetracker.app.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prostatetracker.app.R
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.components.ConnectedSplitSelector
import com.prostatetracker.core.designsystem.components.PtBannerVariant
import com.prostatetracker.core.designsystem.components.PtCard
import com.prostatetracker.core.designsystem.components.PtCardVariant
import com.prostatetracker.core.designsystem.components.PtChartClinicalEvent
import com.prostatetracker.core.designsystem.components.PtChartPersonalMarker
import com.prostatetracker.core.designsystem.components.PtChartPoint
import com.prostatetracker.core.designsystem.components.PtClinicalBanner
import com.prostatetracker.core.designsystem.components.PtDataOrigin
import com.prostatetracker.core.designsystem.components.PtDataOriginBadge
import com.prostatetracker.core.designsystem.components.PtIconActionButton
import com.prostatetracker.core.designsystem.components.PtLongitudinalChart
import com.prostatetracker.core.designsystem.components.PtPrimaryButton
import com.prostatetracker.core.designsystem.components.PtSecondaryButton
import com.prostatetracker.core.designsystem.components.PtSkeletonBlock
import com.prostatetracker.core.designsystem.components.PtTextActionButton
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluator
import com.prostatetracker.core.ui.ClinicalMessageResolver
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.PtDateStyle
import com.prostatetracker.core.ui.R as CoreUiR
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale

private enum class HistoryPeriodFilter(val labelRes: Int, val years: Long?) {
    ONE_YEAR(R.string.t07_filter_1y, 1L),
    TWO_YEARS(R.string.t07_filter_2y, 2L),
    FIVE_YEARS(R.string.t07_filter_5y, 5L),
    ALL(R.string.t07_filter_all, null),
}

/**
 * T04 — Dashboard (Resumo Clínico), incluindo estados:
 * - T05 (Estado Vazio Primeiro Acesso)
 * - T06 (Carregamento Skeleton / Erro de Sync inline)
 */
@Composable
fun T04DashboardScreen(
    uiState: MainUiState,
    onRegisterExam: () -> Unit,
    onOpenExamDetail: (String) -> Unit,
    onOpenInterpretation: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenFactors: () -> Unit,
    onOpenReferences: () -> Unit,
    onOpenOncologyGate: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAgenda: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        // Cabeçalho com botão de adicionar exame em destaque no canto superior direito
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(CoreUiR.string.screen_t04_dashboard_title),
                    style = PtTheme.typography.headlineLarge,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                PtIconActionButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = stringResource(CoreUiR.string.screen_t04_register_exam),
                    accent = true,
                    onClick = onRegisterExam,
                )
            }
        }

        // Banner persistente de Bloqueio Oncológico (RULE-GATE-001) ou Flavor Neutro
        if (uiState.isOncologyBlocked) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.ONCOLOGY_BLOCKED,
                    title = stringResource(CoreUiR.string.screen_t02_oncology_blocked_title),
                    description = stringResource(R.string.t04_oncology_banner_body),
                    actionLabel = stringResource(R.string.t04_oncology_banner_action),
                    onActionClick = onOpenOncologyGate,
                )
            }
        } else if (!uiState.capabilities.isClinicalInterpretationEnabled) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.INFO,
                    title = stringResource(R.string.app_neutral_mode_banner_title),
                    description = stringResource(R.string.app_neutral_mode_banner_body),
                )
            }
        } else if (uiState.clinicalEvaluationError != null) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.clinical_eval_error_title),
                    description = stringResource(R.string.clinical_eval_error_body),
                )
            }
        }

        // T06 — Carregamento Skeleton
        if (uiState.isLoading) {
            item {
                T06SkeletonContent()
            }
            return@LazyColumn
        }

        // T05 — Estado Vazio (Primeiro Acesso)
        if (uiState.exams.isEmpty()) {
            item {
                T05EmptyStateContent(
                    onRegisterFirstExam = onRegisterExam,
                    onRestoreFromGoogle = onOpenSettings,
                )
            }
            return@LazyColumn
        }

        // T04 — Hero Card: Último PSA Observado + PSA Livre + Relação L/T Calculada
        val latestExam = uiState.exams.last()
        val previousExam = uiState.exams.dropLast(1).lastOrNull()
        item {
            PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PtDataOriginBadge(
                        origin = PtDataOrigin.OBSERVED,
                        label = stringResource(CoreUiR.string.badge_observed),
                    )
                    Text(
                        text = LocaleFormatters.formatDate(latestExam.collectionDate, locale, PtDateStyle.MEDIUM),
                        style = PtTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(PtTheme.spacing.md))

                Text(
                    text = formatExamPsaTotal(latestExam, locale),
                    style = PtTheme.typography.displayLarge.copy(
                        fontSize = 38.sp,
                        lineHeight = 44.sp,
                    ),
                    color = colors.onSurface,
                )

                val deltaFormatted = computeSimpleDeltaFormatted(previousExam, latestExam, locale)
                if (deltaFormatted != null) {
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    val deltaBadgeShape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier
                            .clip(deltaBadgeShape)
                            .background(colors.surfaceContainerLow)
                            .border(PtTheme.spacing.borderWidth, colors.outlineVariant, deltaBadgeShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.t04_delta_vs_previous, deltaFormatted),
                            style = PtTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(PtTheme.spacing.base))
                HorizontalDivider(
                    thickness = PtTheme.spacing.borderWidth,
                    color = colors.outlineVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.base))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.t04_psa_free_label),
                            style = PtTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                        Text(
                            text = formatExamPsaFree(latestExam, locale),
                            style = PtTheme.typography.metricMedium,
                            color = colors.onSurface,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
                        ) {
                            Text(
                                text = stringResource(R.string.t04_ratio_lt_label),
                                style = PtTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            PtDataOriginBadge(
                                origin = PtDataOrigin.CALCULATED,
                                label = stringResource(CoreUiR.string.badge_calculated),
                            )
                        }
                        val ratio = computeExamFreeToTotalRatio(latestExam)
                        Text(
                            text = ratio?.let { LocaleFormatters.formatPercent(it, locale, 1) } ?: "—",
                            style = PtTheme.typography.metricMedium,
                            color = colors.secondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                HorizontalDivider(
                    thickness = PtTheme.spacing.borderWidth,
                    color = colors.outlineVariant.copy(alpha = 0.7f),
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!latestExam.laboratoryName.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.t04_laboratory_prefix, latestExam.laboratoryName!!),
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = PtTheme.spacing.sm),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    PtTextActionButton(
                        text = stringResource(R.string.t04_view_exam_details),
                        leadingIcon = Icons.Outlined.Description,
                        subtleSurface = true,
                        onClick = { onOpenExamDetail(latestExam.id) },
                    )
                }
            }
        }

        // Indicador Pessoal de Atenção (USER-INDICATOR-001) — independente das diretrizes oficiais
        val latestPersonalMatch = uiState.personalAttentionEvaluation.latestMatch
        if (uiState.personalAttentionEvaluation.isActive && latestPersonalMatch != null) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.personal_attention_title),
                    description = stringResource(
                        R.string.personal_attention_banner_body,
                        LocaleFormatters.formatSignedPsaDelta(latestPersonalMatch.deltaNgMl, locale, 2),
                        LocaleFormatters.formatPsaValue(latestPersonalMatch.configuredThresholdNgMl, locale, 2),
                    ),
                )
            }
        }

        // Gráfico Longitudinal Amplo (PtLongitudinalChart)
        item {
            val interferenceLabel = stringResource(R.string.t07_event_interference)
            val labChangedLabel = stringResource(R.string.t07_event_lab_changed)
            val personalMarkerTitle = stringResource(R.string.personal_attention_title)
            val personalMarkerCriterion = stringResource(R.string.personal_attention_chart_criterion_label)
            val chartPoints = remember(uiState.exams, locale) {
                buildChartPoints(uiState.exams, locale)
            }
            val chartEvents = remember(uiState.exams, interferenceLabel, labChangedLabel) {
                buildChartEvents(uiState.exams, interferenceLabel, labChangedLabel)
            }
            val personalMarkers = uiState.personalAttentionEvaluation.triggeredMatches.map { match ->
                PtChartPersonalMarker(
                    examId = match.examId,
                    title = personalMarkerTitle,
                    variationDetail = stringResource(
                        R.string.personal_attention_chart_variation,
                        LocaleFormatters.formatSignedPsaDelta(match.deltaNgMl, locale, 2),
                        LocaleFormatters.formatPsaValue(match.configuredThresholdNgMl, locale, 2),
                    ),
                    criterionLabel = personalMarkerCriterion,
                )
            }
            PtCard(animateSize = true) {
                Text(
                    text = stringResource(R.string.t04_chart_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                PtLongitudinalChart(
                    points = chartPoints,
                    events = chartEvents,
                    accessibleSummary = stringResource(
                        R.string.t04_chart_accessible_summary,
                        chartPoints.size,
                        formatExamPsaTotal(latestExam, locale),
                    ),
                    showDerivedSeries = uiState.isClinicalInterpretationAvailable,
                    observedSeriesLabel = stringResource(CoreUiR.string.badge_observed),
                    derivedSeriesLabel = stringResource(CoreUiR.string.badge_calculated),
                    isOncologyBlockedMode = !uiState.isClinicalInterpretationAvailable,
                    chartHeight = 204.dp,
                    personalAttentionPointIds = uiState.personalAttentionEvaluation.triggeredExamIds,
                    personalAttentionMarkers = personalMarkers,
                )
            }
        }

        // Card-resumo compacto da Agenda (3ª posição — abaixo de Evolução longitudinal do PSA)
        item {
            val today = remember { LocalDate.now() }
            val nowMs = remember { System.currentTimeMillis() }
            val pendingCount = if (uiState.agendaCapabilities.isClinicalSuggestionsEnabled && !uiState.isOncologyBlocked) {
                uiState.agendaEvents.count {
                    it.status == AgendaEventStatus.PENDING_REVIEW && !it.isExpired(today, nowMs)
                }
            } else {
                0
            }
            val overdueCount = uiState.agendaEvents.count {
                (it.status == AgendaEventStatus.SCHEDULED || it.status == AgendaEventStatus.SNOOZED) &&
                    it.isExpired(today, nowMs)
            }
            val nextEvent = uiState.agendaEvents
                .filter {
                    (it.status == AgendaEventStatus.SCHEDULED || it.status == AgendaEventStatus.SNOOZED) &&
                        !it.isExpired(today, nowMs) &&
                        it.scheduledDate != null
                }
                .minByOrNull { it.scheduledDate!! }

            PtCard(onClick = onOpenAgenda) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.t04_agenda_card_title),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    PtTextActionButton(
                        text = stringResource(R.string.t04_agenda_card_cta),
                        leadingIcon = Icons.Outlined.CalendarMonth,
                        subtleSurface = true,
                        onClick = onOpenAgenda,
                    )
                }
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                if (pendingCount > 0) {
                    Text(
                        text = stringResource(R.string.t04_agenda_card_pending_review, pendingCount),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.primary,
                    )
                }
                if (overdueCount > 0) {
                    Text(
                        text = stringResource(R.string.t04_agenda_card_overdue, overdueCount),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.caution,
                    )
                }
                if (nextEvent != null) {
                    Text(
                        text = stringResource(
                            R.string.t04_agenda_card_next_event,
                            LocaleFormatters.formatDate(nextEvent.scheduledDate!!, locale, PtDateStyle.SHORT_NUMERIC),
                            eventDisplayTitle(nextEvent),
                        ),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                } else if (pendingCount == 0 && overdueCount == 0) {
                    Text(
                        text = stringResource(R.string.t04_agenda_card_empty),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        // Resumo de Acompanhamento & Atalhos
        item {
            PtCard {
                Text(
                    text = stringResource(R.string.t04_tracking_docs_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))

                if (uiState.isClinicalInterpretationAvailable) {
                    val snapshot = uiState.latestSnapshot
                    val guidelineLabel = uiState.profile?.guidelineProfile?.let {
                        stringResource(ClinicalMessageResolver.stringResFor(it))
                    }.orEmpty()
                    val findingsCount = snapshot?.allFindings?.size ?: 0
                    Text(
                        text = stringResource(R.string.t04_active_guideline_summary, guidelineLabel, findingsCount),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtPrimaryButton(
                        text = stringResource(R.string.app_action_view_interpretation),
                        leadingIcon = Icons.Outlined.Info,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenInterpretation,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
                ) {
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_export_pdf),
                        leadingIcon = Icons.Outlined.PictureAsPdf,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onOpenExport,
                    )
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_edit_profile),
                        leadingIcon = Icons.Outlined.Person,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onOpenProfile,
                    )
                }
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
                ) {
                    PtTextActionButton(
                        text = stringResource(R.string.app_action_view_factors),
                        leadingIcon = Icons.Outlined.Science,
                        subtleSurface = true,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onOpenFactors,
                    )
                    PtTextActionButton(
                        text = stringResource(R.string.app_action_view_references),
                        leadingIcon = Icons.AutoMirrored.Outlined.MenuBook,
                        subtleSurface = true,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onOpenReferences,
                    )
                }
            }
        }
    }
}

/**
 * T05 — Estado Vazio (Primeiro Acesso).
 */
@Composable
private fun T05EmptyStateContent(
    onRegisterFirstExam: () -> Unit,
    onRestoreFromGoogle: () -> Unit,
) {
    val colors = PtTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base)) {
        PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
            Text(
                text = stringResource(CoreUiR.string.screen_t05_empty_title),
                style = PtTheme.typography.headlineMedium,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(CoreUiR.string.screen_t05_empty_description),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.base))
            PtPrimaryButton(
                text = stringResource(CoreUiR.string.screen_t05_empty_primary_cta),
                leadingIcon = Icons.Outlined.Add,
                modifier = Modifier.fillMaxWidth(),
                onClick = onRegisterFirstExam,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            PtSecondaryButton(
                text = stringResource(CoreUiR.string.screen_t05_empty_secondary_cta),
                modifier = Modifier.fillMaxWidth(),
                onClick = onRestoreFromGoogle,
            )
        }

        PtCard(variant = PtCardVariant.SECONDARY) {
            Text(
                text = stringResource(R.string.t05_history_placeholder_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t05_history_placeholder_body),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * T06 — Skeleton estrutural alinhado ao grid.
 */
@Composable
private fun T06SkeletonContent() {
    Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base)) {
        PtCard {
            PtSkeletonBlock(modifier = Modifier.fillMaxWidth(0.35f), height = 22.dp)
            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            PtSkeletonBlock(modifier = Modifier.fillMaxWidth(0.55f), height = 42.dp)
            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            PtSkeletonBlock(modifier = Modifier.fillMaxWidth(), height = 20.dp)
        }
        PtCard {
            PtSkeletonBlock(modifier = Modifier.fillMaxWidth(0.45f), height = 22.dp)
            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            PtSkeletonBlock(modifier = Modifier.fillMaxWidth(), height = 180.dp)
        }
    }
}

/**
 * T07 — Histórico Cronológico e Gráfico Longitudinal.
 */
@Composable
fun T07HistoryScreen(
    uiState: MainUiState,
    onOpenExamDetail: (String) -> Unit,
    onCompareExams: (String?, String?) -> Unit,
    onRegisterExam: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var selectedFilter by remember { mutableStateOf(HistoryPeriodFilter.ALL) }

    val filteredExams = remember(uiState.exams, selectedFilter) {
        val years = selectedFilter.years ?: return@remember uiState.exams
        val cutoff = LocalDate.now().minusYears(years)
        uiState.exams.filter { !it.collectionDate.isBefore(cutoff) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(CoreUiR.string.screen_t07_history_title),
                        style = PtTheme.typography.headlineLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.t07_exams_count, uiState.exams.size),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PtIconActionButton(
                        icon = Icons.AutoMirrored.Outlined.CompareArrows,
                        contentDescription = stringResource(CoreUiR.string.screen_t07_compare_exams),
                        enabled = uiState.exams.size >= 2,
                        tonal = true,
                        onClick = {
                            val b = uiState.exams.lastOrNull()?.id
                            val a = uiState.exams.dropLast(1).lastOrNull()?.id
                            onCompareExams(a, b)
                        },
                    )
                    PtIconActionButton(
                        icon = Icons.Outlined.Add,
                        contentDescription = stringResource(CoreUiR.string.screen_t08_new_exam_title),
                        accent = true,
                        onClick = onRegisterExam,
                    )
                }
            }
        }

        if (uiState.clinicalEvaluationError != null &&
            uiState.capabilities.isClinicalInterpretationEnabled &&
            !uiState.isOncologyBlocked
        ) {
            item {
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.clinical_eval_error_title),
                    description = stringResource(R.string.clinical_eval_error_body),
                )
            }
        }

        // Filtros de período (1A / 2A / 5A / Tudo — alvos >= 48dp)
        item {
            ConnectedSplitSelector(
                options = HistoryPeriodFilter.entries.map { filter ->
                    filter to stringResource(filter.labelRes)
                },
                selected = selectedFilter,
                onSelect = { selectedFilter = it },
            )
        }

        // Gráfico da série filtrada
        if (filteredExams.isNotEmpty()) {
            item {
                val interferenceLabel = stringResource(R.string.t07_event_interference)
                val labChangedLabel = stringResource(R.string.t07_event_lab_changed)
                val filterLabel = stringResource(selectedFilter.labelRes)
                val personalMarkerTitle = stringResource(R.string.personal_attention_title)
                val personalMarkerCriterion = stringResource(R.string.personal_attention_chart_criterion_label)
                val points = remember(filteredExams, locale) { buildChartPoints(filteredExams, locale) }
                val events = remember(filteredExams, interferenceLabel, labChangedLabel) {
                    buildChartEvents(filteredExams, interferenceLabel, labChangedLabel)
                }
                val personalMarkers = uiState.personalAttentionEvaluation.triggeredMatches.map { match ->
                    PtChartPersonalMarker(
                        examId = match.examId,
                        title = personalMarkerTitle,
                        variationDetail = stringResource(
                            R.string.personal_attention_chart_variation,
                            LocaleFormatters.formatSignedPsaDelta(match.deltaNgMl, locale, 2),
                            LocaleFormatters.formatPsaValue(match.configuredThresholdNgMl, locale, 2),
                        ),
                        criterionLabel = personalMarkerCriterion,
                    )
                }
                PtCard(animateSize = true) {
                    PtLongitudinalChart(
                        points = points,
                        events = events,
                        accessibleSummary = stringResource(R.string.t07_chart_accessible_summary, points.size, filterLabel),
                        showDerivedSeries = uiState.isClinicalInterpretationAvailable,
                        observedSeriesLabel = stringResource(CoreUiR.string.badge_observed),
                        derivedSeriesLabel = stringResource(CoreUiR.string.badge_calculated),
                        isOncologyBlockedMode = !uiState.isClinicalInterpretationAvailable,
                        chartHeight = 196.dp,
                        personalAttentionPointIds = uiState.personalAttentionEvaluation.triggeredExamIds,
                        personalAttentionMarkers = personalMarkers,
                    )
                }
            }
        }

        // Linha do tempo vertical (mais recente para mais antigo)
        val reversedExams = filteredExams.reversed()
        val deltaByExamId = computeComparableDeltaByExamId(uiState.exams)
        val triggeredIds = uiState.personalAttentionEvaluation.triggeredExamIds

        itemsIndexed(reversedExams, key = { _, exam -> exam.id }) { index, exam ->
            val isLatest = index == 0
            val isLast = index == reversedExams.lastIndex
            val deltaFromPrevious = deltaByExamId[exam.id]
            val hasPersonalAttention = exam.id in triggeredIds

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .animateItem(),
            ) {
                // Trilho vertical + nó circular da linha do tempo
                Column(
                    modifier = Modifier
                        .width(24.dp)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(16.dp)
                            .background(if (index > 0) colors.outlineVariant else colors.surface),
                    )
                    if (isLatest) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.outline),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(if (!isLast) colors.outlineVariant else colors.surface),
                    )
                }

                Spacer(modifier = Modifier.width(PtTheme.spacing.sm))

                PtCard(
                    onClick = { onOpenExamDetail(exam.id) },
                    variant = if (isLatest) PtCardVariant.ELEVATED_HIGH else PtCardVariant.PRIMARY,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = LocaleFormatters.formatDate(exam.collectionDate, locale, PtDateStyle.MEDIUM),
                            style = PtTheme.typography.titleLarge,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        PtDataOriginBadge(
                            origin = PtDataOrigin.OBSERVED,
                            label = stringResource(CoreUiR.string.badge_observed),
                        )
                    }

                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Text(
                            text = formatExamPsaTotal(exam, locale),
                            style = PtTheme.typography.metricMedium,
                            color = colors.primary,
                        )
                        if (exam.psaFreeOriginal != null) {
                            Text(
                                text = stringResource(R.string.t07_free_prefix, formatExamPsaFree(exam, locale)),
                                style = PtTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }

                    if (deltaFromPrevious != null) {
                        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.t07_timeline_delta_label,
                                    LocaleFormatters.formatSignedPsaDelta(deltaFromPrevious, locale, 2),
                                ),
                                style = PtTheme.typography.labelMedium,
                                color = colors.secondary,
                                modifier = Modifier.weight(1f),
                            )
                            PtDataOriginBadge(
                                origin = PtDataOrigin.CALCULATED,
                                label = stringResource(CoreUiR.string.badge_calculated),
                            )
                        }
                    }

                    if (hasPersonalAttention) {
                        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                        val badgeShape = RoundedCornerShape(6.dp)
                        Box(
                            modifier = Modifier
                                .clip(badgeShape)
                                .background(colors.cautionContainer)
                                .border(
                                    PtTheme.spacing.borderWidth,
                                    colors.caution.copy(alpha = 0.40f),
                                    badgeShape,
                                )
                                .padding(horizontal = PtTheme.spacing.sm, vertical = PtTheme.spacing.xs),
                        ) {
                            Text(
                                text = stringResource(R.string.personal_attention_badge),
                                style = PtTheme.typography.labelSmall,
                                color = colors.onCautionContainer,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    val labAndMethod = buildString {
                        append(exam.laboratoryName ?: stringResource(R.string.t07_lab_not_reported))
                        if (!exam.assayMethod.isNullOrBlank()) {
                            append(" · ")
                            append(exam.assayMethod)
                        }
                    }
                    Text(
                        text = labAndMethod,
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (exam.interferences.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                        Text(
                            text = stringResource(R.string.t07_interference_count, exam.interferences.size),
                            style = PtTheme.typography.labelSmall,
                            color = colors.caution,
                        )
                    }
                }
            }
        }
    }
}

internal fun normalizeExamTotalNgMl(exam: PsaExam): BigDecimal? {
    if (exam.isUndetectable) return exam.detectionLimitNgMl ?: BigDecimal.ZERO
    val raw = exam.psaTotalOriginal ?: return null
    return normalizeToNgMl(raw, exam.originalUnit)
}

internal fun normalizeToNgMl(value: BigDecimal, unit: PsaUnit): BigDecimal = when (unit) {
    PsaUnit.NG_ML, PsaUnit.UG_L -> value
    PsaUnit.NG_DL -> value.multiply(BigDecimal("0.01"))
    PsaUnit.PG_ML -> value.multiply(BigDecimal("0.001"))
}

internal fun formatUnitLabel(unit: PsaUnit): String = when (unit) {
    PsaUnit.NG_ML -> "ng/mL"
    PsaUnit.UG_L -> "µg/L"
    PsaUnit.NG_DL -> "ng/dL"
    PsaUnit.PG_ML -> "pg/mL"
}

internal fun formatExamPsaTotal(exam: PsaExam, locale: Locale): String = when {
    exam.isUndetectable -> {
        val lim = exam.detectionLimitNgMl?.let { LocaleFormatters.formatPsaValue(it, locale, 2) }
            ?: LocaleFormatters.formatPsaValue(BigDecimal("0.01"), locale, 2)
        "< $lim ng/mL"
    }
    exam.psaTotalOriginal != null -> {
        "${LocaleFormatters.formatPsaValue(exam.psaTotalOriginal!!, locale, 2)} ${formatUnitLabel(exam.originalUnit)}"
    }
    else -> "—"
}

internal fun formatExamPsaFree(exam: PsaExam, locale: Locale): String {
    val free = exam.psaFreeOriginal ?: return "—"
    val unit = exam.psaFreeUnit ?: exam.originalUnit
    return "${LocaleFormatters.formatPsaValue(free, locale, 2)} ${formatUnitLabel(unit)}"
}

internal fun computeExamFreeToTotalRatio(exam: PsaExam): BigDecimal? {
    if (exam.isUndetectable) return null
    val total = normalizeExamTotalNgMl(exam) ?: return null
    if (total.compareTo(BigDecimal.ZERO) <= 0) return null
    val freeOriginal = exam.psaFreeOriginal ?: return null
    val free = normalizeToNgMl(freeOriginal, exam.psaFreeUnit ?: exam.originalUnit)
    return free.multiply(BigDecimal("100")).divide(total, 1, RoundingMode.HALF_UP)
}

private fun computeSimpleDeltaFormatted(previous: PsaExam?, current: PsaExam, locale: Locale): String? {
    if (previous == null) return null
    val prevVal = normalizeExamTotalNgMl(previous) ?: return null
    val currVal = normalizeExamTotalNgMl(current) ?: return null
    val delta = currVal.subtract(prevVal)
    return LocaleFormatters.formatSignedPsaDelta(delta, locale, 2)
}

/**
 * Calcula a variação absoluta em `ng/mL` em relação ao exame anterior comparável
 * (ambos detectáveis com valor numérico e calibrações compatíveis).
 * Nunca confunde ausência de exame anterior ou exame incomparável com zero (`0`).
 */
private fun computeComparableDeltaByExamId(chronologicalExams: List<PsaExam>): Map<String, BigDecimal> {
    val comparable = chronologicalExams
        .sortedWith(compareBy<PsaExam> { it.collectionDate }.thenBy { it.id })
        .filter { !it.isUndetectable && it.psaTotalOriginal != null }
    val result = mutableMapOf<String, BigDecimal>()
    for (i in 1 until comparable.size) {
        val prev = comparable[i - 1]
        val curr = comparable[i]
        if (!PersonalAttentionEvaluator.areCalibrationsCompatible(prev.calibrationStandard, curr.calibrationStandard)) {
            continue
        }
        val prevNgMl = normalizeToNgMl(prev.psaTotalOriginal!!, prev.originalUnit)
        val currNgMl = normalizeToNgMl(curr.psaTotalOriginal!!, curr.originalUnit)
        result[curr.id] = currNgMl.subtract(prevNgMl).setScale(2, RoundingMode.HALF_UP)
    }
    return result
}

internal fun buildChartPoints(exams: List<PsaExam>, locale: Locale): List<PtChartPoint> =
    exams.mapNotNull { exam ->
        val totalNgMl = normalizeExamTotalNgMl(exam) ?: return@mapNotNull null
        val ratio = computeExamFreeToTotalRatio(exam)
        PtChartPoint(
            id = exam.id,
            xLabel = LocaleFormatters.formatDate(exam.collectionDate, locale, PtDateStyle.MONTH_YEAR),
            observedValue = totalNgMl.toFloat(),
            observedFormatted = formatExamPsaTotal(exam, locale),
            derivedValue = ratio?.toFloat(),
            derivedFormatted = ratio?.let { "%fPSA ${LocaleFormatters.formatPercent(it, locale, 1)}" },
            subtitle = exam.laboratoryName,
        )
    }

internal fun buildChartEvents(
    exams: List<PsaExam>,
    interferenceLabel: String,
    labChangedLabel: String,
): List<PtChartClinicalEvent> = buildList {
    exams.forEachIndexed { index, exam ->
        if (exam.interferences.isNotEmpty()) {
            add(
                PtChartClinicalEvent(
                    id = "int-${exam.id}",
                    pointIndex = index,
                    label = interferenceLabel,
                    isMethodologicalCaution = true,
                ),
            )
        } else if (index > 0) {
            val prev = exams[index - 1]
            val labChanged = !prev.laboratoryName.isNullOrBlank() &&
                !exam.laboratoryName.isNullOrBlank() &&
                !prev.laboratoryName.equals(exam.laboratoryName, ignoreCase = true)
            if (labChanged) {
                add(
                    PtChartClinicalEvent(
                        id = "lab-${exam.id}",
                        pointIndex = index,
                        label = labChangedLabel,
                        isMethodologicalCaution = true,
                    ),
                )
            }
        }
    }
}
