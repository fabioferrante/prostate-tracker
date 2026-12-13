package com.prostatetracker.app.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.Image
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.prostatetracker.app.BuildConfig
import com.prostatetracker.app.R
import com.prostatetracker.app.export.PdfReportContentBuilder
import com.prostatetracker.app.export.PdfReportGenerator
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.state.VaultPassphrasePromptState
import com.prostatetracker.app.ui.components.ConnectedSplitSelector
import com.prostatetracker.app.ui.components.filterDecimalInput
import com.prostatetracker.core.sync.DriveAppDataClient
import com.prostatetracker.core.sync.SyncAgendaEventRecord
import com.prostatetracker.core.designsystem.components.PtBannerVariant
import com.prostatetracker.core.designsystem.components.PtCard
import com.prostatetracker.core.designsystem.components.PtCardVariant
import com.prostatetracker.core.designsystem.components.PtClinicalBanner
import com.prostatetracker.core.designsystem.components.PtPrimaryButton
import com.prostatetracker.core.designsystem.components.PtSecondaryButton
import com.prostatetracker.core.designsystem.components.PtSyncBadge
import com.prostatetracker.core.designsystem.components.PtSyncState
import com.prostatetracker.core.designsystem.components.PtTextActionButton
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.personal.PersonalThresholdValidationError
import com.prostatetracker.core.security.ThemeMode as SecurityThemeMode
import com.prostatetracker.core.ui.ClinicalMessageResolver
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.PtDateStyle
import com.prostatetracker.core.ui.R as CoreUiR
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

/**
 * T14 — Exportação de Relatório para Consulta Médica (Prévia + Diálogo Consciente + PDF Vetorial + Share Sheet).
 */
@Composable
fun T14ExportReportScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onExportTriggered: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

    val reportContent = remember(
        uiState.profile,
        uiState.exams,
        uiState.latestSnapshot,
        uiState.personalAttentionEvaluation,
        uiState.capabilities.isClinicalInterpretationEnabled,
        uiState.ruleCatalogVersion,
        locale,
    ) {
        PdfReportContentBuilder.build(
            profile = uiState.profile,
            exams = uiState.exams,
            snapshot = uiState.latestSnapshot,
            isClinicalInterpretationEnabled = uiState.capabilities.isClinicalInterpretationEnabled,
            ruleCatalogVersion = uiState.ruleCatalogVersion,
            locale = locale,
            personalAttentionEvaluation = uiState.personalAttentionEvaluation,
        )
    }

    var showConsciousExportDialog by remember { mutableStateOf(false) }
    var exportFeedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(PtTheme.spacing.base),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        ContextualTopBar(
            title = stringResource(CoreUiR.string.screen_t14_export_title),
            onBack = onBack,
        )

        if (exportFeedback != null) {
            PtClinicalBanner(
                variant = PtBannerVariant.INFO,
                title = stringResource(R.string.t14_export_status_title),
                description = exportFeedback!!,
            )
        }

        // Prévia do PDF
        PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
            Text(text = reportContent.title, style = PtTheme.typography.titleLarge, color = colors.onSurface)
            Text(text = reportContent.generatedAtLabel, style = PtTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(text = reportContent.modeLabel, style = PtTheme.typography.labelSmall, color = colors.primary)
            Spacer(modifier = Modifier.height(PtTheme.spacing.md))

            Text(stringResource(R.string.t14_preview_section_1), style = PtTheme.typography.labelLarge, color = colors.onSurface)
            reportContent.patientSummaryLines.forEach { line ->
                Text("• $line", style = PtTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }

            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            Text(stringResource(R.string.t14_preview_section_2, reportContent.examRows.size), style = PtTheme.typography.labelLarge, color = colors.onSurface)
            if (reportContent.examRows.isEmpty()) {
                Text(stringResource(R.string.pdf_empty_exams), style = PtTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            } else {
                reportContent.examRows.forEach { row ->
                    Text(
                        text = stringResource(
                            R.string.t14_preview_exam_row,
                            row.dateLabel,
                            row.psaTotalLabel,
                            row.psaFreeLabel,
                            row.laboratoryLabel,
                        ),
                        style = PtTheme.typography.monoSmall,
                        color = colors.onSurface,
                        modifier = Modifier.padding(vertical = PtTheme.spacing.xs),
                    )
                }
            }

            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            Text(stringResource(R.string.t14_preview_section_3), style = PtTheme.typography.labelLarge, color = colors.onSurface)
            reportContent.calculatedIndicatorLines.forEach { line ->
                Text("• $line", style = PtTheme.typography.bodySmall, color = colors.secondary)
            }

            if (!reportContent.personalAttentionHeader.isNullOrBlank() && reportContent.personalAttentionLines.isNotEmpty()) {
                Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                Text(reportContent.personalAttentionHeader, style = PtTheme.typography.labelLarge, color = colors.caution)
                reportContent.personalAttentionLines.forEach { line ->
                    Text("• $line", style = PtTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            Text(reportContent.guidelineAppliedLine, style = PtTheme.typography.monoSmall, color = colors.onSurfaceVariant)
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(reportContent.limitationsDisclaimer, style = PtTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }

        PtPrimaryButton(
            text = stringResource(CoreUiR.string.screen_t14_export_cta),
            leadingIcon = Icons.Outlined.PictureAsPdf,
            modifier = Modifier.fillMaxWidth(),
            onClick = { showConsciousExportDialog = true },
        )
    }

    if (showConsciousExportDialog) {
        AlertDialog(
            onDismissRequest = { showConsciousExportDialog = false },
            title = { Text(stringResource(R.string.app_pdf_export_warning_title)) },
            text = { Text(stringResource(R.string.app_pdf_export_warning_body)) },
            confirmButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_confirm),
                    onClick = {
                        showConsciousExportDialog = false
                        runCatching {
                            val pdfFile = PdfReportGenerator.generateVectorPdf(context, reportContent)
                            val shareIntent = PdfReportGenerator.createShareIntent(context, pdfFile)
                            context.startActivity(shareIntent)
                            pdfFile.name
                        }.onSuccess { fileName ->
                            onExportTriggered()
                            exportFeedback = context.getString(R.string.t14_export_success, fileName)
                        }.onFailure { err ->
                            exportFeedback = context.getString(R.string.t14_export_failure, err.message ?: "internal error")
                        }
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { showConsciousExportDialog = false },
                )
            },
        )
    }
}

/**
 * T15 — Configurações (Ajustes): Aparência, Idioma, Diretriz (8 perfis), Biometria + Timeout,
 * Google Drive Sync, Referências e Exclusão Definitiva.
 */
@Composable
fun T15SettingsScreen(
    uiState: MainUiState,
    onSetThemeMode: (SecurityThemeMode) -> Unit,
    onSetLanguageTag: (String) -> Unit,
    onSetGuidelineProfile: (GuidelineProfile) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetLockTimeoutSeconds: (Int) -> Unit,
    onLockNow: () -> Unit,
    onConnectGoogleAccount: () -> Unit,
    onDisconnectGoogleAccount: () -> Unit,
    onToggleSync: (Boolean) -> Unit,
    onManualSync: () -> Unit,
    onResetRemoteVault: () -> Unit = {},
    onRequestUnlockOrSetupVault: () -> Unit = {},
    onCreatePassphraseVault: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onUnlockExistingVault: (String, Boolean) -> Unit = { _, _ -> },
    onDismissVaultPrompt: () -> Unit = {},
    onOpenProfile: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenFactors: () -> Unit,
    onOpenReferences: () -> Unit,
    onOpenAboutTransparency: () -> Unit,
    onSavePersonalIndicator: (Boolean, String, Locale) -> PersonalThresholdValidationError?,
    onDisablePersonalIndicator: () -> Unit,
    onSetAgendaClinicalSuggestionsEnabled: (Boolean) -> Unit = {},
    onSetAgendaNotificationsEnabled: (Boolean) -> Unit = {},
    onSetAgendaLeadDays: (Int) -> Unit = {},
    onSetAgendaNotificationTime: (Int, Int) -> Unit = { _, _ -> },
    onSetAgendaStrictLockscreenPrivacy: (Boolean) -> Unit = {},
    onSetAnalyticsOptInEnabled: (Boolean) -> Unit = {},
    onResolveAgendaConflict: (String, Boolean) -> Unit = { _, _ -> },
    onWipeAllData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showResetRemoteVaultConfirm by remember { mutableStateOf(false) }

    val savedThresholdFormatted = remember(uiState.preferences.personalIndicatorThresholdNgMl, locale) {
        uiState.preferences.personalIndicatorThresholdNgMl
            ?.let { runCatching { BigDecimal(it) }.getOrNull() }
            ?.let { bd ->
                val scale = bd.scale().coerceIn(0, 4)
                LocaleFormatters.formatPsaValue(bd, locale, scale)
            }
            .orEmpty()
    }
    var personalEnabledDraft by remember(uiState.preferences.personalIndicatorEnabled) {
        mutableStateOf(uiState.preferences.personalIndicatorEnabled)
    }
    var personalThresholdDraft by remember(savedThresholdFormatted) {
        mutableStateOf(savedThresholdFormatted)
    }
    var personalIndicatorError by remember { mutableStateOf<String?>(null) }
    var personalIndicatorSavedFeedback by remember { mutableStateOf<String?>(null) }
    val sampleThresholdExample = remember(locale) {
        LocaleFormatters.formatPsaValue(BigDecimal("0.40"), locale, 2)
    }

    var notificationPermissionDenied by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED,
        )
    }
    val requestNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationPermissionDenied = !granted
        onSetAgendaNotificationsEnabled(granted)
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
                Text(
                    text = stringResource(CoreUiR.string.screen_t15_settings_title),
                    style = PtTheme.typography.headlineLarge,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                PtSyncBadge(
                    state = uiState.syncState,
                    syncedLabel = stringResource(CoreUiR.string.sync_synced),
                    syncingLabel = stringResource(CoreUiR.string.sync_syncing),
                    offlineLabel = stringResource(CoreUiR.string.sync_offline),
                    errorLabel = stringResource(CoreUiR.string.sync_error),
                    onClick = {
                        val isConnected = !uiState.preferences.googleAccountEmail.isNullOrBlank() ||
                            uiState.preferences.syncEnabled
                        if (isConnected) onManualSync() else onConnectGoogleAccount()
                    },
                )
            }
        }

        // Aparência e Idioma
        item {
            PtCard {
                Text(stringResource(R.string.t15_appearance_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Text(stringResource(R.string.t15_theme_label), style = PtTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                ThemeSplitSelector(
                    selectedMode = uiState.preferences.themeMode,
                    onSelectMode = onSetThemeMode,
                )

                Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                Text(stringResource(R.string.t15_language_label), style = PtTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
                ) {
                    SelectableSegmentButton(
                        label = stringResource(R.string.app_language_pt_br),
                        selected = uiState.preferences.languageTag.startsWith("pt", ignoreCase = true),
                        onClick = { onSetLanguageTag("pt-BR") },
                        modifier = Modifier.weight(1f),
                    )
                    SelectableSegmentButton(
                        label = stringResource(R.string.app_language_en),
                        selected = uiState.preferences.languageTag.startsWith("en", ignoreCase = true),
                        onClick = { onSetLanguageTag("en") },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Diretriz Clínica (8 perfis oficiais)
        item {
            val activeGuideline = uiState.profile?.guidelineProfile
                ?: runCatching { GuidelineProfile.valueOf(uiState.preferences.guidelineProfile) }
                    .getOrDefault(GuidelineProfile.BR_CONJUNTAS_2026)

            PtCard {
                Text(stringResource(R.string.t15_guideline_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = stringResource(R.string.t15_guideline_desc),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs)) {
                    GuidelineProfile.entries.forEach { profile ->
                        SelectableSegmentButton(
                            label = stringResource(ClinicalMessageResolver.stringResFor(profile)),
                            selected = activeGuideline == profile,
                            onClick = { onSetGuidelineProfile(profile) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Indicador Pessoal de Atenção (USER-INDICATOR-001) — independente das diretrizes oficiais
        item {
            PtCard {
                Text(
                    text = stringResource(R.string.t15_personal_indicator_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = stringResource(R.string.t15_personal_indicator_desc),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.t15_personal_indicator_toggle),
                        style = PtTheme.typography.bodyLarge,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = personalEnabledDraft,
                        onCheckedChange = { checked ->
                            personalEnabledDraft = checked
                            personalIndicatorError = null
                            personalIndicatorSavedFeedback = null
                            if (!checked) {
                                onDisablePersonalIndicator()
                            }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                OutlinedTextField(
                    value = personalThresholdDraft,
                    onValueChange = {
                        personalThresholdDraft = filterDecimalInput(it, maxFractionDigits = 4)
                        personalIndicatorError = null
                        personalIndicatorSavedFeedback = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = personalIndicatorError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = {
                        Text(stringResource(R.string.t15_personal_indicator_threshold_label, sampleThresholdExample))
                    },
                    supportingText = if (personalIndicatorError != null) {
                        { Text(personalIndicatorError!!, color = colors.error) }
                    } else if (personalIndicatorSavedFeedback != null) {
                        { Text(personalIndicatorSavedFeedback!!, color = colors.secondary) }
                    } else {
                        null
                    },
                )

                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                val showDisableButton = uiState.preferences.personalIndicatorEnabled || personalEnabledDraft
                val reducedMotion = remember(context) {
                    runCatching {
                        Settings.Global.getFloat(
                            context.contentResolver,
                            Settings.Global.ANIMATOR_DURATION_SCALE,
                            1f,
                        ) == 0f
                    }.getOrDefault(false)
                }
                val splitProgress by animateFloatAsState(
                    targetValue = if (showDisableButton) 1f else 0f,
                    animationSpec = if (reducedMotion) {
                        snap()
                    } else {
                        tween(
                            durationMillis = 280,
                            easing = FastOutSlowInEasing,
                        )
                    },
                    label = "personalIndicatorSplitProgress",
                )
                val gap = PtTheme.spacing.sm
                val minTouchTarget = PtTheme.spacing.minTouchTarget
                Layout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clipToBounds(),
                    content = {
                        PtPrimaryButton(
                            text = stringResource(R.string.t15_personal_indicator_save),
                            onClick = {
                                val err = onSavePersonalIndicator(
                                    personalEnabledDraft,
                                    personalThresholdDraft,
                                    locale,
                                )
                                if (err != null) {
                                    personalIndicatorError = when (err) {
                                        PersonalThresholdValidationError.EMPTY ->
                                            context.getString(R.string.t15_personal_indicator_err_empty)
                                        PersonalThresholdValidationError.INVALID_FORMAT ->
                                            context.getString(R.string.t15_personal_indicator_err_invalid)
                                        PersonalThresholdValidationError.ZERO_OR_NEGATIVE ->
                                            context.getString(R.string.t15_personal_indicator_err_non_positive)
                                        PersonalThresholdValidationError.NON_FINITE ->
                                            context.getString(R.string.t15_personal_indicator_err_non_finite)
                                        PersonalThresholdValidationError.EXCESSIVE_PRECISION ->
                                            context.getString(R.string.t15_personal_indicator_err_precision)
                                    }
                                    personalIndicatorSavedFeedback = null
                                } else {
                                    personalIndicatorError = null
                                    personalIndicatorSavedFeedback = context.getString(R.string.t15_personal_indicator_saved)
                                }
                            },
                        )
                        if (splitProgress > 0.001f) {
                            PtSecondaryButton(
                                text = stringResource(R.string.t15_personal_indicator_disable),
                                onClick = {
                                    if (showDisableButton) {
                                        personalEnabledDraft = false
                                        personalThresholdDraft = ""
                                        personalIndicatorError = null
                                        personalIndicatorSavedFeedback = context.getString(R.string.t15_personal_indicator_saved)
                                        onDisablePersonalIndicator()
                                    }
                                },
                            )
                        }
                    },
                ) { measurables, constraints ->
                    val totalWidthPx = constraints.maxWidth
                    val gapPx = gap.roundToPx()
                    val minTouchPx = minTouchTarget.roundToPx()
                    val halfWidthPx = ((totalWidthPx - gapPx) / 2).coerceAtLeast(minTouchPx)
                    val saveWidthPx = (totalWidthPx - (totalWidthPx - halfWidthPx) * splitProgress)
                        .roundToInt()
                        .coerceIn(halfWidthPx, totalWidthPx)
                    val gapWidthPx = (gapPx * splitProgress).roundToInt()

                    val saveMeasurable = measurables[0]
                    val disableMeasurable = measurables.getOrNull(1)

                    // Mede a altura intrínseca sempre na largura final real (nunca numa fenda estreita),
                    // evitando que o botão "Desativar indicador" infle verticalmente durante a transição.
                    val saveIntrinsicH = saveMeasurable.maxIntrinsicHeight(halfWidthPx)
                    val disableIntrinsicH = disableMeasurable?.maxIntrinsicHeight(halfWidthPx) ?: 0
                    val rowHeightPx = maxOf(minTouchPx, saveIntrinsicH, disableIntrinsicH)

                    val savePlaceable = saveMeasurable.measure(
                        Constraints.fixed(width = saveWidthPx, height = rowHeightPx),
                    )
                    val disablePlaceable = disableMeasurable?.measure(
                        Constraints.fixed(width = halfWidthPx, height = rowHeightPx),
                    )

                    layout(width = totalWidthPx, height = rowHeightPx) {
                        savePlaceable.placeRelative(x = 0, y = 0)
                        if (disablePlaceable != null) {
                            val disableAlpha = ((splitProgress - 0.15f) / 0.85f).coerceIn(0f, 1f)
                            disablePlaceable.placeRelativeWithLayer(
                                x = saveWidthPx + gapWidthPx,
                                y = 0,
                            ) {
                                alpha = disableAlpha
                            }
                        }
                    }
                }
            }
        }

        // Agenda e Notificações (Bloco B.2)
        item {
            val prefs = uiState.preferences
            val formattedTime = String.format(
                Locale.US,
                "%02d:%02d",
                prefs.agendaNotificationHour.coerceIn(0, 23),
                prefs.agendaNotificationMinute.coerceIn(0, 59),
            )
            PtCard {
                Text(
                    text = stringResource(R.string.t15_agenda_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))

                if (uiState.agendaCapabilities.isClinicalSuggestionsEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.t15_agenda_clinical_suggestions_label),
                                style = PtTheme.typography.bodyLarge,
                                color = colors.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.t15_agenda_clinical_suggestions_desc),
                                style = PtTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = prefs.agendaClinicalSuggestionsEnabled,
                            onCheckedChange = onSetAgendaClinicalSuggestionsEnabled,
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.t15_agenda_notifications_label),
                            style = PtTheme.typography.bodyLarge,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.t15_agenda_notifications_desc),
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.agendaNotificationsEnabled,
                        onCheckedChange = { checked ->
                            if (!checked) {
                                onSetAgendaNotificationsEnabled(false)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                notificationPermissionDenied = false
                                onSetAgendaNotificationsEnabled(true)
                            }
                        },
                    )
                }

                if (notificationPermissionDenied && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtClinicalBanner(
                        variant = PtBannerVariant.INFO,
                        title = stringResource(R.string.t15_agenda_notifications_label),
                        description = stringResource(R.string.t15_agenda_permission_denied),
                        actionLabel = stringResource(R.string.t15_agenda_open_system_settings),
                        onActionClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                Text(
                    text = stringResource(R.string.t15_agenda_lead_days_label),
                    style = PtTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                ConnectedSplitSelector(
                    options = listOf(
                        0 to stringResource(R.string.t15_agenda_lead_0),
                        1 to stringResource(R.string.t15_agenda_lead_1),
                        3 to stringResource(R.string.t15_agenda_lead_3),
                        7 to stringResource(R.string.t15_agenda_lead_7),
                        14 to stringResource(R.string.t15_agenda_lead_14),
                    ),
                    selected = prefs.agendaLeadDays,
                    onSelect = onSetAgendaLeadDays,
                )

                Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                Text(
                    text = stringResource(R.string.t15_agenda_time_label),
                    style = PtTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                PtSecondaryButton(
                    text = formattedTime,
                    leadingIcon = Icons.Outlined.Schedule,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, hourOfDay, minute ->
                                onSetAgendaNotificationTime(hourOfDay, minute)
                            },
                            prefs.agendaNotificationHour.coerceIn(0, 23),
                            prefs.agendaNotificationMinute.coerceIn(0, 59),
                            true,
                        ).show()
                    },
                )

                Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.t15_agenda_strict_privacy_label),
                            style = PtTheme.typography.bodyLarge,
                            color = colors.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.t15_agenda_strict_privacy_desc),
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.agendaStrictLockscreenPrivacy,
                        onCheckedChange = onSetAgendaStrictLockscreenPrivacy,
                    )
                }
            }
        }

        // Privacidade e Biometria
        item {
            PtCard {
                Text(stringResource(R.string.t15_privacy_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.t15_biometric_label), style = PtTheme.typography.bodyLarge, color = colors.onSurface)
                        Text(
                            text = stringResource(R.string.t15_biometric_desc),
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.preferences.biometricEnabled,
                        onCheckedChange = onSetBiometricEnabled,
                    )
                }

                if (uiState.preferences.biometricEnabled) {
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    Text(stringResource(R.string.t15_lock_timeout_label), style = PtTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
                    ) {
                        listOf(0 to "0s", 30 to "30s", 60 to "60s", 300 to "5m").forEach { (sec, label) ->
                            SelectableSegmentButton(
                                label = label,
                                selected = uiState.preferences.lockTimeoutSeconds == sec,
                                onClick = { onSetLockTimeoutSeconds(sec) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_lock_now),
                        leadingIcon = Icons.Outlined.Lock,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onLockNow,
                    )
                }
            }
        }

        // Google Drive Sync (Opt-in)
        item {
            val connectedAccount = uiState.preferences.googleAccountEmail?.takeIf { it.isNotBlank() }
            val isConnected = connectedAccount != null || uiState.preferences.syncEnabled
            val hasSyncError = uiState.syncState == PtSyncState.Error || !uiState.syncErrorMessage.isNullOrBlank()

            PtCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.t15_sync_title),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    PtSyncBadge(
                        state = uiState.syncState,
                        syncedLabel = stringResource(CoreUiR.string.sync_synced),
                        syncingLabel = stringResource(CoreUiR.string.sync_syncing),
                        offlineLabel = stringResource(CoreUiR.string.sync_offline),
                        errorLabel = stringResource(CoreUiR.string.sync_error),
                        onClick = if (isConnected) onManualSync else onConnectGoogleAccount,
                    )
                }

                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))

                if (hasSyncError) {
                    val isAeadBadTag = uiState.syncErrorMessage?.contains("AEAD_BAD_TAG", ignoreCase = true) == true
                    PtClinicalBanner(
                        variant = PtBannerVariant.ERROR,
                        title = stringResource(R.string.sync_auth_error_title),
                        description = if (isAeadBadTag) {
                            stringResource(R.string.sync_aead_bad_tag_explanation)
                        } else {
                            uiState.syncErrorMessage
                                ?: uiState.statusMessage
                                ?: stringResource(CoreUiR.string.sync_error_description)
                        },
                        actionLabel = stringResource(CoreUiR.string.sync_retry),
                        onActionClick = if (isConnected) onManualSync else onConnectGoogleAccount,
                    )
                    if (isAeadBadTag) {
                        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                        PtPrimaryButton(
                            text = stringResource(R.string.sync_unlock_with_passphrase_action),
                            leadingIcon = Icons.Outlined.Key,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onRequestUnlockOrSetupVault,
                        )
                        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                        PtSecondaryButton(
                            text = stringResource(R.string.sync_reset_remote_action),
                            leadingIcon = Icons.Outlined.CloudSync,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showResetRemoteVaultConfirm = true },
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                }

                if (!isConnected) {
                    Text(
                        text = stringResource(R.string.sync_offline_no_account),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Text(
                        text = stringResource(R.string.t15_sync_connect_hint),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    if (!hasSyncError && !uiState.statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                        Text(
                            text = uiState.statusMessage,
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                    PtPrimaryButton(
                        text = stringResource(R.string.app_action_connect_google),
                        leadingIcon = Icons.Outlined.AccountCircle,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onConnectGoogleAccount,
                    )
                } else {
                    Text(
                        text = stringResource(
                            R.string.t15_sync_connected_account,
                            connectedAccount ?: stringResource(R.string.sync_account_connected_fallback),
                        ),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurface,
                    )
                    if (!hasSyncError && !uiState.statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                        Text(
                            text = uiState.statusMessage,
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.t15_sync_label),
                            style = PtTheme.typography.bodyLarge,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = uiState.preferences.syncEnabled,
                            onCheckedChange = onToggleSync,
                        )
                    }
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_sync_now),
                        leadingIcon = Icons.Outlined.CloudSync,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onManualSync,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_disconnect_google),
                        leadingIcon = Icons.Outlined.CloudOff,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onDisconnectGoogleAccount,
                    )
                }

                // Resolução explícita de conflitos de Agenda (lado a lado — sem LWW silencioso)
                if (uiState.pendingAgendaConflicts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(PtTheme.spacing.md))
                    Text(
                        text = stringResource(
                            R.string.t15_sync_agenda_conflicts_title,
                            uiState.pendingAgendaConflicts.size,
                        ),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Text(
                        text = stringResource(R.string.t15_sync_agenda_conflicts_desc),
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm)) {
                        uiState.pendingAgendaConflicts.forEach { conflict ->
                            val localRec = remember(conflict.localPayloadJson) {
                                runCatching {
                                    DriveAppDataClient.defaultJson.decodeFromString<SyncAgendaEventRecord>(
                                        conflict.localPayloadJson,
                                    )
                                }.getOrNull()
                            }
                            val remoteRec = remember(conflict.remotePayloadJson) {
                                runCatching {
                                    DriveAppDataClient.defaultJson.decodeFromString<SyncAgendaEventRecord>(
                                        conflict.remotePayloadJson,
                                    )
                                }.getOrNull()
                            }
                            PtCard(variant = PtCardVariant.SECONDARY) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.t15_sync_conflict_local),
                                            style = PtTheme.typography.labelLarge,
                                            color = colors.onSurface,
                                        )
                                        Text(
                                            text = formatConflictSummary(localRec, locale),
                                            style = PtTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        PtSecondaryButton(
                                            text = stringResource(R.string.t15_sync_conflict_keep_local),
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { onResolveAgendaConflict(conflict.id, true) },
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.t15_sync_conflict_remote),
                                            style = PtTheme.typography.labelLarge,
                                            color = colors.onSurface,
                                        )
                                        Text(
                                            text = formatConflictSummary(remoteRec, locale),
                                            style = PtTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                        PtSecondaryButton(
                                            text = stringResource(R.string.t15_sync_conflict_keep_remote),
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { onResolveAgendaConflict(conflict.id, false) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Atalhos de Perfil, Exportação, Guia e Referências
        item {
            PtCard {
                Text(stringResource(R.string.t15_docs_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm)) {
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_edit_profile),
                        leadingIcon = Icons.Outlined.Person,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenProfile,
                    )
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_export_pdf),
                        leadingIcon = Icons.Outlined.PictureAsPdf,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenExport,
                    )
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_view_factors),
                        leadingIcon = Icons.Outlined.Science,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenFactors,
                    )
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_view_references),
                        leadingIcon = Icons.AutoMirrored.Outlined.MenuBook,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenReferences,
                    )
                    PtSecondaryButton(
                        text = stringResource(R.string.app_action_about_transparency),
                        leadingIcon = Icons.Outlined.Info,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenAboutTransparency,
                    )
                }
            }
        }

        // Métricas agregadas voluntárias (Firebase Analytics — opt-in desativado por padrão)
        item {
            PtCard {
                Text(
                    text = stringResource(R.string.t15_analytics_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = stringResource(R.string.t15_analytics_desc),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.t15_analytics_toggle_label),
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurface,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = PtTheme.spacing.sm),
                    )
                    Switch(
                        checked = uiState.preferences.analyticsOptInEnabled,
                        onCheckedChange = onSetAnalyticsOptInEnabled,
                    )
                }
            }
        }

        // Exclusão definitiva de dados
        item {
            PtCard(variant = PtCardVariant.SECONDARY) {
                Text(stringResource(R.string.t15_vault_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = stringResource(R.string.t15_vault_meta, uiState.capabilities.flavorLabel, uiState.ruleCatalogVersion),
                    style = PtTheme.typography.monoSmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                PtSecondaryButton(
                    text = stringResource(R.string.app_action_wipe_local),
                    leadingIcon = Icons.Outlined.DeleteForever,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { showWipeConfirm = true },
                )
            }
        }
    }

    if (showResetRemoteVaultConfirm) {
        AlertDialog(
            onDismissRequest = { showResetRemoteVaultConfirm = false },
            title = { Text(stringResource(R.string.sync_reset_remote_confirm_title)) },
            text = { Text(stringResource(R.string.sync_reset_remote_confirm_body)) },
            confirmButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_confirm),
                    onClick = {
                        showResetRemoteVaultConfirm = false
                        onResetRemoteVault()
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { showResetRemoteVaultConfirm = false },
                )
            },
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text(stringResource(R.string.app_wipe_confirm_title)) },
            text = { Text(stringResource(R.string.app_wipe_confirm_body)) },
            confirmButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_confirm),
                    onClick = {
                        showWipeConfirm = false
                        onWipeAllData()
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { showWipeConfirm = false },
                )
            },
        )
    }

    when (val prompt = uiState.vaultPassphrasePrompt) {
        is VaultPassphrasePromptState.CreateNewVault -> {
            CreateVaultPassphraseDialog(
                state = prompt,
                onConfirm = { passphrase, confirmPassphrase ->
                    onCreatePassphraseVault(passphrase, confirmPassphrase, prompt.isReplacingLegacy)
                },
                onDismiss = onDismissVaultPrompt,
            )
        }
        is VaultPassphrasePromptState.UnlockExistingVault -> {
            UnlockExistingVaultDialog(
                state = prompt,
                onUnlock = { secret, useRecoveryKey ->
                    onUnlockExistingVault(secret, useRecoveryKey)
                },
                onDismiss = onDismissVaultPrompt,
            )
        }
        is VaultPassphrasePromptState.ShowRecoveryKeyOnce -> {
            ShowRecoveryKeyOnceDialog(
                recoveryKey = prompt.recoveryKey,
                onDismiss = onDismissVaultPrompt,
            )
        }
        null -> Unit
    }
}

@Composable
private fun CreateVaultPassphraseDialog(
    state: VaultPassphrasePromptState.CreateNewVault,
    onConfirm: (passphrase: String, confirmPassphrase: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PtTheme.colors
    var passphrase by remember(state.isReplacingLegacy) { mutableStateOf("") }
    var confirmPassphrase by remember(state.isReplacingLegacy) { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!state.isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !state.isBusy,
            dismissOnClickOutside = !state.isBusy,
        ),
        containerColor = colors.surfaceContainerHigh,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(
                    if (state.isReplacingLegacy) R.string.vault_create_legacy_title else R.string.vault_create_title,
                ),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.vault_create_desc),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                if (state.isReplacingLegacy) {
                    PtClinicalBanner(
                        variant = PtBannerVariant.CAUTION,
                        title = stringResource(R.string.vault_create_legacy_title),
                        description = stringResource(R.string.vault_create_legacy_warning),
                    )
                }
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    enabled = !state.isBusy,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.vault_passphrase_label)) },
                    visualTransformation = if (showPassphrase) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassphrase = !showPassphrase },
                            enabled = !state.isBusy,
                        ) {
                            Icon(
                                imageVector = if (showPassphrase) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(
                                    if (showPassphrase) {
                                        R.string.vault_toggle_visibility_hide
                                    } else {
                                        R.string.vault_toggle_visibility_show
                                    },
                                ),
                            )
                        }
                    },
                )
                OutlinedTextField(
                    value = confirmPassphrase,
                    onValueChange = { confirmPassphrase = it },
                    enabled = !state.isBusy,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.vault_confirm_passphrase_label)) },
                    visualTransformation = if (showPassphrase) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        style = PtTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }
                if (state.isBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                        Text(
                            text = stringResource(R.string.vault_create_busy),
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            PtPrimaryButton(
                text = stringResource(R.string.vault_create_confirm_action),
                isLoading = state.isBusy,
                enabled = !state.isBusy,
                onClick = { onConfirm(passphrase, confirmPassphrase) },
            )
        },
        dismissButton = {
            PtTextActionButton(
                text = stringResource(R.string.app_action_cancel),
                enabled = !state.isBusy,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun UnlockExistingVaultDialog(
    state: VaultPassphrasePromptState.UnlockExistingVault,
    onUnlock: (secret: String, useRecoveryKey: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = PtTheme.colors
    var useRecoveryKey by remember { mutableStateOf(false) }
    var secret by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!state.isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !state.isBusy,
            dismissOnClickOutside = !state.isBusy,
        ),
        containerColor = colors.surfaceContainerHigh,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.vault_unlock_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.vault_unlock_desc),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                ConnectedSplitSelector(
                    options = listOf(
                        false to stringResource(R.string.vault_unlock_mode_passphrase),
                        true to stringResource(R.string.vault_unlock_mode_recovery),
                    ),
                    selected = useRecoveryKey,
                    onSelect = { selectedRecovery ->
                        if (!state.isBusy && useRecoveryKey != selectedRecovery) {
                            useRecoveryKey = selectedRecovery
                            secret = ""
                        }
                    },
                )
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    enabled = !state.isBusy,
                    singleLine = !useRecoveryKey,
                    maxLines = if (useRecoveryKey) 3 else 1,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = if (useRecoveryKey) {
                        PtTheme.typography.monoSmall.copy(fontFamily = FontFamily.Monospace)
                    } else {
                        PtTheme.typography.bodyMedium
                    },
                    label = {
                        Text(
                            stringResource(
                                if (useRecoveryKey) {
                                    R.string.vault_unlock_recovery_label
                                } else {
                                    R.string.vault_passphrase_label
                                },
                            ),
                        )
                    },
                    visualTransformation = if (useRecoveryKey || showSecret) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (useRecoveryKey) KeyboardType.Ascii else KeyboardType.Password,
                    ),
                    trailingIcon = if (!useRecoveryKey) {
                        {
                            IconButton(
                                onClick = { showSecret = !showSecret },
                                enabled = !state.isBusy,
                            ) {
                                Icon(
                                    imageVector = if (showSecret) {
                                        Icons.Outlined.VisibilityOff
                                    } else {
                                        Icons.Outlined.Visibility
                                    },
                                    contentDescription = stringResource(
                                        if (showSecret) {
                                            R.string.vault_toggle_visibility_hide
                                        } else {
                                            R.string.vault_toggle_visibility_show
                                        },
                                    ),
                                )
                            }
                        }
                    } else {
                        null
                    },
                )
                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        style = PtTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }
                if (state.isBusy) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary,
                        )
                        Text(
                            text = stringResource(R.string.vault_unlock_busy),
                            style = PtTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            PtPrimaryButton(
                text = stringResource(R.string.vault_unlock_confirm_action),
                isLoading = state.isBusy,
                enabled = !state.isBusy,
                onClick = { onUnlock(secret, useRecoveryKey) },
            )
        },
        dismissButton = {
            PtTextActionButton(
                text = stringResource(R.string.app_action_cancel),
                enabled = !state.isBusy,
                onClick = onDismiss,
            )
        },
    )
}

@Composable
private fun ShowRecoveryKeyOnceDialog(
    recoveryKey: String,
    onDismiss: () -> Unit,
) {
    val colors = PtTheme.colors
    val clipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        containerColor = colors.surfaceContainerHigh,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.vault_recovery_key_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.vault_recovery_key_desc),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                PtCard(variant = PtCardVariant.SECONDARY) {
                    Text(
                        text = recoveryKey,
                        style = PtTheme.typography.monoSmall.copy(fontFamily = FontFamily.Monospace),
                        color = colors.primary,
                    )
                }
                PtSecondaryButton(
                    text = stringResource(R.string.vault_recovery_key_copy),
                    leadingIcon = Icons.Outlined.ContentCopy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        clipboardManager.setText(AnnotatedString(recoveryKey))
                        copied = true
                    },
                )
                if (copied) {
                    Text(
                        text = stringResource(R.string.vault_recovery_key_copied),
                        style = PtTheme.typography.bodySmall,
                        color = colors.secondary,
                    )
                }
            }
        },
        confirmButton = {
            PtPrimaryButton(
                text = stringResource(R.string.vault_recovery_key_confirm),
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss,
            )
        },
    )
}

/**
 * T17 — Sobre e Transparência: exibe apenas dados reais do aplicativo, flavor, versão do catálogo,
 * diretriz selecionada, arquitetura offline/E2EE, finalidade e limitações clínicas sem certificações fictícias.
 */
@Composable
fun T17AboutTransparencyScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val clipboardManager = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    var emailCopied by remember { mutableStateOf(false) }
    val appLauncherBitmap = remember(context) {
        runCatching {
            ContextCompat.getDrawable(context, R.mipmap.ic_launcher)?.toBitmap(144, 144)?.asImageBitmap()
        }.getOrNull()
    }
    val openExternalUrl: (String) -> Unit = { url ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching { uriHandler.openUri(url) }
        }
    }
    val activeGuideline = uiState.profile?.guidelineProfile
        ?: runCatching { GuidelineProfile.valueOf(uiState.preferences.guidelineProfile) }
            .getOrDefault(GuidelineProfile.BR_CONJUNTAS_2026)
    val referencesDateFormatted = remember(locale) {
        LocaleFormatters.formatDate(LocalDate.of(2026, 12, 5), locale, PtDateStyle.SHORT_NUMERIC)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(PtTheme.spacing.base),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        ContextualTopBar(
            title = stringResource(R.string.t17_title),
            onBack = onBack,
        )

        PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (appLauncherBitmap != null) {
                    Image(
                        bitmap = appLauncherBitmap,
                        contentDescription = stringResource(CoreUiR.string.app_name),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(CoreUiR.string.app_name),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.t17_version_row, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                        style = PtTheme.typography.monoSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t17_author_row),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
            ) {
                T17SocialLinkButton(
                    iconRes = R.drawable.ic_social_x,
                    label = stringResource(R.string.t17_link_x_label),
                    contentDescription = stringResource(R.string.t17_link_x_cd),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { openExternalUrl("https://x.com/fabioferrante") },
                )
                T17SocialLinkButton(
                    iconRes = R.drawable.ic_social_github,
                    label = stringResource(R.string.t17_link_github_label),
                    contentDescription = stringResource(R.string.t17_link_github_cd),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { openExternalUrl("https://github.com/fabioferrante/prostate-tracker") },
                )
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t17_flavor_row, BuildConfig.DISTRIBUTION_FLAVOR_LABEL),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.t17_catalog_row, uiState.ruleCatalogVersion),
                style = PtTheme.typography.monoSmall,
                color = colors.primary,
            )
            Text(
                text = stringResource(
                    R.string.t17_guideline_row,
                    stringResource(ClinicalMessageResolver.stringResFor(activeGuideline)),
                ),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.t17_references_date_row, referencesDateFormatted),
                style = PtTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }

        PtCard {
            Text(
                text = stringResource(R.string.t17_purpose_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t17_purpose_body),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        PtCard {
            Text(
                text = stringResource(R.string.t17_architecture_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t17_architecture_body),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        PtCard(variant = PtCardVariant.SECONDARY) {
            Text(
                text = stringResource(R.string.t17_legal_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(
                    if (uiState.preferences.analyticsOptInEnabled) {
                        R.string.t17_analytics_status_enabled
                    } else {
                        R.string.t17_analytics_status_disabled
                    },
                ),
                style = PtTheme.typography.labelMedium,
                color = colors.primary,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t17_legal_body),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        // Licenciamento (PolyForm Noncommercial 1.0.0, licença comercial separada e terceiros)
        PtCard {
            Text(
                text = stringResource(R.string.t17_licensing_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t17_licensing_body),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            PtTextActionButton(
                text = stringResource(R.string.t17_licensing_polyform_link),
                leadingIcon = Icons.AutoMirrored.Outlined.OpenInNew,
                subtleSurface = true,
                onClick = { openExternalUrl("https://polyformproject.org/licenses/noncommercial/1.0.0") },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t17_commercial_contact_row, "jovemalgoritmo@gmail.com"),
                style = PtTheme.typography.monoSmall,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            PtSecondaryButton(
                text = stringResource(R.string.t17_copy_commercial_email),
                leadingIcon = Icons.Outlined.ContentCopy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    clipboardManager.setText(AnnotatedString("jovemalgoritmo@gmail.com"))
                    emailCopied = true
                },
            )
            if (emailCopied) {
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = stringResource(R.string.t17_commercial_email_copied),
                    style = PtTheme.typography.bodySmall,
                    color = colors.secondary,
                )
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t17_third_party_title),
                style = PtTheme.typography.labelLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t17_third_party_body),
                style = PtTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun T17SocialLinkButton(
    iconRes: Int,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = PtTheme.spacing.minTouchTarget)
            .clip(PtTheme.shapes.small)
            .background(colors.surfaceContainerHigh.copy(alpha = 0.42f))
            .border(
                width = PtTheme.spacing.borderWidth,
                color = colors.outlineVariant.copy(alpha = 0.35f),
                shape = PtTheme.shapes.small,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PtTheme.spacing.md, vertical = PtTheme.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = colors.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            style = PtTheme.typography.labelLarge,
            color = colors.primary,
        )
    }
}

/**
 * Split button conectado e sem borda para seleção de tema (`Sistema`, `Claro`, `Escuro`),
 * com gap de `2dp` entre segmentos, cantos externos `12dp` e internos `4dp`, ícones dedicados
 * e alvos mínimos de `48dp`.
 */
@Composable
private fun ThemeSplitSelector(
    selectedMode: SecurityThemeMode,
    onSelectMode: (SecurityThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val options: List<Triple<SecurityThemeMode, String, ImageVector>> = listOf(
        Triple(SecurityThemeMode.SYSTEM, stringResource(R.string.app_theme_system), Icons.Outlined.BrightnessAuto),
        Triple(SecurityThemeMode.LIGHT, stringResource(R.string.app_theme_light), Icons.Outlined.LightMode),
        Triple(SecurityThemeMode.DARK, stringResource(R.string.app_theme_dark), Icons.Outlined.DarkMode),
    )

    val outerRadius = 12.dp
    val innerRadius = 4.dp
    val unselectedBg = if (colors.isDark) colors.surfaceContainerHigh else colors.surfaceContainerLow

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, (mode, label, icon) ->
            val isSelected = selectedMode == mode
            val segmentShape = when (index) {
                0 -> RoundedCornerShape(
                    topStart = outerRadius,
                    bottomStart = outerRadius,
                    topEnd = innerRadius,
                    bottomEnd = innerRadius,
                )
                options.lastIndex -> RoundedCornerShape(
                    topStart = innerRadius,
                    bottomStart = innerRadius,
                    topEnd = outerRadius,
                    bottomEnd = outerRadius,
                )
                else -> RoundedCornerShape(innerRadius)
            }
            val bgColor = if (isSelected) colors.primaryContainer else unselectedBg
            val contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = PtTheme.spacing.minTouchTarget)
                    .clip(segmentShape)
                    .background(bgColor)
                    .clickable(role = Role.RadioButton, onClick = { onSelectMode(mode) })
                    .semantics(mergeDescendants = true) { selected = isSelected }
                    .padding(horizontal = PtTheme.spacing.sm, vertical = PtTheme.spacing.sm),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) colors.primary else contentColor,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(PtTheme.spacing.xs))
                Text(
                    text = label,
                    style = PtTheme.typography.labelMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun formatConflictSummary(
    record: SyncAgendaEventRecord?,
    locale: Locale,
): String {
    if (record == null) return "—"
    val dateLabel = record.scheduledDateIso
        ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?.let { LocaleFormatters.formatDate(it, locale, PtDateStyle.SHORT_NUMERIC) }
        ?: "—"
    return "${record.origin}\n${record.status}\n$dateLabel"
}
