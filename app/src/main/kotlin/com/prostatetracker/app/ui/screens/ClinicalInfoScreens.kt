package com.prostatetracker.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.prostatetracker.app.R
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.components.BirthDateOutlinedField
import com.prostatetracker.app.ui.components.ConnectedSplitSelector
import com.prostatetracker.app.ui.components.DateMaskVisualTransformation
import com.prostatetracker.app.ui.components.filterDateDigits
import com.prostatetracker.app.ui.components.formatLocalDateToDigits
import com.prostatetracker.app.ui.components.parseMaskedDate
import com.prostatetracker.core.designsystem.components.PtBannerVariant
import com.prostatetracker.core.designsystem.components.PtCard
import com.prostatetracker.core.designsystem.components.PtCardVariant
import com.prostatetracker.core.designsystem.components.PtClinicalBanner
import com.prostatetracker.core.designsystem.components.PtDataOrigin
import com.prostatetracker.core.designsystem.components.PtDataOriginBadge
import com.prostatetracker.core.designsystem.components.PtPrimaryButton
import com.prostatetracker.core.designsystem.components.PtSecondaryButton
import com.prostatetracker.core.designsystem.components.PtTextActionButton
import com.prostatetracker.core.designsystem.theme.PtMotionTokens
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.designsystem.theme.rememberReducedMotion
import com.prostatetracker.core.model.ClinicalFinding
import com.prostatetracker.core.model.FindingSeverity
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.GermlineMutation
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.OncologyTrigger
import com.prostatetracker.core.model.validation.DomainInputValidator
import com.prostatetracker.core.model.validation.ValidationResult
import com.prostatetracker.core.ui.ClinicalMessageResolver
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.R as CoreUiR
import java.time.LocalDate
import java.util.Locale

/**
 * T11 — Painel de Interpretação, Explicabilidade e Alertas (4 camadas + ExplainabilityRecord).
 * Bloqueado automaticamente em `storeNeutral` ou quando `RULE-GATE-001` (`ONCOLOGY_BLOCKED`) está ativo.
 */
@Composable
fun T11InterpretationScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenReferences: () -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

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
            title = stringResource(CoreUiR.string.screen_t11_interpretation_title),
            onBack = onBack,
        )

        if (!uiState.isClinicalInterpretationAvailable) {
            PtClinicalBanner(
                variant = if (uiState.isOncologyBlocked) PtBannerVariant.ONCOLOGY_BLOCKED else PtBannerVariant.INFO,
                title = if (uiState.isOncologyBlocked) {
                    stringResource(CoreUiR.string.screen_t02_oncology_blocked_title)
                } else {
                    stringResource(R.string.app_neutral_mode_banner_title)
                },
                description = if (uiState.isOncologyBlocked) {
                    stringResource(CoreUiR.string.clinical_gate_oncology_blocked)
                } else {
                    stringResource(R.string.app_neutral_mode_banner_body)
                },
            )
            PtSecondaryButton(
                text = stringResource(R.string.app_action_export_pdf),
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenExport,
            )
            PtSecondaryButton(
                text = stringResource(R.string.app_action_view_references),
                modifier = Modifier.fillMaxWidth(),
                onClick = onOpenReferences,
            )
            return
        }

        val snapshot = uiState.latestSnapshot
        if (snapshot == null) {
            PtCard {
                Text(
                    text = stringResource(R.string.t11_empty_snapshot),
                    style = PtTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            return
        }

        // Camada 1 — Dados Observados
        PtCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.t11_layer1_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                PtDataOriginBadge(PtDataOrigin.OBSERVED, label = stringResource(CoreUiR.string.badge_observed))
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(
                    R.string.t11_layer1_age_risk,
                    snapshot.layer1Observed.patientAgeYears,
                    snapshot.layer1Observed.riskTier.name,
                ),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.t11_layer1_exams_guideline,
                    snapshot.layer1Observed.normalizedExams.size,
                    stringResource(ClinicalMessageResolver.stringResFor(snapshot.guidelineProfile)),
                ),
                style = PtTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.t11_catalog_version, snapshot.ruleCatalogVersion),
                style = PtTheme.typography.monoSmall,
                color = colors.onSurfaceVariant,
            )
        }

        // Camada 2 — Indicadores Calculados
        snapshot.layer2Calculated?.let { calc ->
            PtCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.t11_layer2_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                    PtDataOriginBadge(PtDataOrigin.CALCULATED, label = stringResource(CoreUiR.string.badge_calculated))
                }
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                MetricSummaryRow(
                    label = stringResource(R.string.t11_metric_ratio),
                    value = if (calc.freeToTotalRatioPct.status == MetricStatus.APPLICABLE && calc.freeToTotalRatioPct.displayValue != null) {
                        LocaleFormatters.formatPercent(calc.freeToTotalRatioPct.displayValue!!, locale, 1)
                    } else {
                        calc.freeToTotalRatioPct.status.name
                    },
                )
                MetricSummaryRow(
                    label = stringResource(R.string.t11_metric_psav, calc.psavMeasurementCount),
                    value = if (calc.psav.status == MetricStatus.APPLICABLE && calc.psav.displayValue != null) {
                        stringResource(
                            R.string.t11_metric_psav_unit,
                            LocaleFormatters.formatPsaValue(calc.psav.displayValue!!, locale, 2),
                        )
                    } else {
                        calc.psav.status.name
                    },
                )
                MetricSummaryRow(
                    label = stringResource(R.string.t11_metric_psad),
                    value = if (calc.psad.status == MetricStatus.APPLICABLE && calc.psad.displayValue != null) {
                        "${LocaleFormatters.formatPsaValue(calc.psad.displayValue!!, locale, 2)} ng/mL/cm³"
                    } else {
                        calc.psad.status.name
                    },
                )
                if (calc.fiveAriNadir.status == MetricStatus.APPLICABLE && calc.fiveAriNadir.displayValue != null) {
                    MetricSummaryRow(
                        label = stringResource(R.string.t11_metric_nadir),
                        value = "${LocaleFormatters.formatPsaValue(calc.fiveAriNadir.displayValue!!, locale, 2)} ng/mL",
                    )
                }
            }
        }

        // Camada 3 — Interpretação Clínica + ExplainabilityRecord
        Text(
            text = stringResource(R.string.t11_layer3_title, snapshot.layer3Interpretations.size),
            style = PtTheme.typography.headlineMedium,
            color = colors.onSurface,
        )
        snapshot.layer3Interpretations.forEach { finding ->
            FindingExplainabilityCard(
                finding = finding,
                resolvedMessage = ClinicalMessageResolver.resolveMessage(
                    context = context,
                    key = finding.messageKey,
                    params = finding.messageParams,
                    locale = locale,
                ),
                severityLabel = stringResource(ClinicalMessageResolver.stringResFor(finding.severity)),
            )
        }

        // Camada 4 — Acompanhamento e Discussão Médica
        Text(
            text = stringResource(R.string.t11_layer4_title, snapshot.layer4FollowUp.size),
            style = PtTheme.typography.headlineMedium,
            color = colors.onSurface,
        )
        snapshot.layer4FollowUp.forEach { finding ->
            FindingExplainabilityCard(
                finding = finding,
                resolvedMessage = ClinicalMessageResolver.resolveMessage(
                    context = context,
                    key = finding.messageKey,
                    params = finding.messageParams,
                    locale = locale,
                ),
                severityLabel = stringResource(ClinicalMessageResolver.stringResFor(finding.severity)),
            )
        }

        // Divergências entre Diretrizes
        if (snapshot.guidelineDivergences.isNotEmpty()) {
            PtCard(variant = PtCardVariant.SECONDARY) {
                Text(stringResource(R.string.t11_divergences_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                snapshot.guidelineDivergences.forEach { div ->
                    Text(
                        text = "• [${div.ruleId}] ${div.topic}: ${ClinicalMessageResolver.resolveMessage(context, div.messageKey, div.messageParams, locale)} (${div.referenceIds.joinToString(", ")})",
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = PtTheme.spacing.xs),
                    )
                }
            }
        }

        // Dados Faltantes (RULE-DATA-002)
        if (snapshot.missingDataNotices.isNotEmpty()) {
            PtCard(variant = PtCardVariant.SECONDARY) {
                Text(stringResource(R.string.t11_missing_data_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                snapshot.missingDataNotices.forEach { notice ->
                    Text(
                        text = "• ${stringResource(ClinicalMessageResolver.stringResFor(notice.field))}",
                        style = PtTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }

        PtClinicalBanner(
            variant = PtBannerVariant.INFO,
            title = stringResource(R.string.t11_limitations_banner_title),
            description = stringResource(CoreUiR.string.clinical_followup_non_diagnostic_medical_discussion),
            actionLabel = stringResource(R.string.app_action_view_references),
            onActionClick = onOpenReferences,
        )
    }
}

@Composable
private fun FindingExplainabilityCard(
    finding: ClinicalFinding,
    resolvedMessage: String,
    severityLabel: String,
) {
    val colors = PtTheme.colors
    val accent = when (finding.severity) {
        FindingSeverity.ATTENTION -> colors.caution
        FindingSeverity.PRIORITY_EVALUATION -> colors.primary
        else -> colors.secondary
    }
    PtCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = severityLabel,
                style = PtTheme.typography.labelLarge,
                color = accent,
            )
            Text(
                text = finding.ruleId,
                style = PtTheme.typography.monoSmall,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
        Text(
            text = resolvedMessage,
            style = PtTheme.typography.bodyMedium,
            color = colors.onSurface,
        )
        Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
        HorizontalDivider(color = colors.outlineVariant)
        Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
        val exp = finding.explainability
        Text(
            text = stringResource(R.string.t11_explain_guideline, exp.guidelineNameAndVersion, exp.ruleCatalogVersion),
            style = PtTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        if (exp.referenceIds.isNotEmpty()) {
            Text(
                text = stringResource(R.string.t11_explain_refs, exp.referenceIds.joinToString(", ")),
                style = PtTheme.typography.monoSmall,
                color = colors.secondary,
            )
        }
        if (exp.interferenceFactors.isNotEmpty()) {
            Text(
                text = stringResource(R.string.t11_explain_interferences, exp.interferenceFactors.joinToString(", ")),
                style = PtTheme.typography.bodySmall,
                color = colors.caution,
            )
        }
        if (exp.missingData.isNotEmpty()) {
            Text(
                text = stringResource(R.string.t11_explain_missing, exp.missingData.joinToString(", ")),
                style = PtTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MetricSummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = PtTheme.spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = PtTheme.typography.bodyMedium, color = PtTheme.colors.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(text = value, style = PtTheme.typography.monoSmall, color = PtTheme.colors.onSurface)
    }
}

/**
 * T12 — Cadastro / Edição de Perfil Clínico (com dupla confirmação para flags oncológicas).
 */
@Composable
fun T12ProfileEditScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSaveProfile: (
        birthDate: LocalDate,
        guidelineProfile: GuidelineProfile,
        hasPriorDiagnosis: Boolean,
        onActiveSurveillance: Boolean,
        hasPriorProstatectomy: Boolean,
        hasPriorRadiotherapy: Boolean,
        onAdt: Boolean,
        hasFamilyHistory: Boolean?,
        hasFirstDegreeUnder65: Boolean?,
        hasMultipleFirstDegree: Boolean?,
        isBlackOrAfricanAncestry: Boolean?,
        germlineMutations: Set<GermlineMutation>,
        hasHighPolygenicRiskScore: Boolean,
        hasLuts: Boolean,
        hasVisibleHematuria: Boolean,
        hasSuspiciousDre: Boolean,
        uses5AriStatus: Boolean?,
        fiveAriType: MedicationType?,
        fiveAriDosage: FiveAriDosage?,
        fiveAriStartDate: LocalDate?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val monthFirst = LocaleFormatters.isMonthFirstDateLocale(locale)
    val datePattern = LocaleFormatters.dateInputPattern(locale)
    val sampleBirthPlaceholder = if (monthFirst) "04/15/1968" else "15/04/1968"
    val sampleFiveAriPlaceholder = if (monthFirst) "04/15/2025" else "15/04/2025"
    val existing = uiState.profile

    var birthDateDigits by remember(existing, monthFirst) {
        mutableStateOf(formatLocalDateToDigits(existing?.birthDate ?: LocalDate.of(1970, 1, 1), monthFirst))
    }
    val dateMask = remember { DateMaskVisualTransformation() }
    var selectedGuideline by remember(existing) { mutableStateOf(existing?.guidelineProfile ?: GuidelineProfile.BR_CONJUNTAS_2026) }

    // 5 flags oncológicas
    var hasPriorDiagnosis by remember(existing) { mutableStateOf(existing?.hasPriorProstateCancerDiagnosis ?: false) }
    var onActiveSurveillance by remember(existing) { mutableStateOf(existing?.onActiveSurveillance ?: false) }
    var hasPriorProstatectomy by remember(existing) { mutableStateOf(existing?.hasPriorRadicalProstatectomy ?: false) }
    var hasPriorRadiotherapy by remember(existing) { mutableStateOf(existing?.hasPriorProstateRadiotherapy ?: false) }
    var onAdt by remember(existing) { mutableStateOf(existing?.onAndrogenDeprivationTherapy ?: false) }

    // Fatores de risco e sintomas
    var hasFamilyHistory by remember(existing) { mutableStateOf(existing?.hasFamilyHistoryProstateCancer) }
    var hasFirstDegreeUnder65 by remember(existing) { mutableStateOf(existing?.hasFirstDegreeRelativeDiagnosedUnder65) }
    var hasMultipleFirstDegree by remember(existing) { mutableStateOf(existing?.hasMultipleFirstDegreeRelatives) }
    var isBlackOrAfricanAncestry by remember(existing) { mutableStateOf(existing?.isBlackOrAfricanAncestry) }
    var germlineMutations by remember(existing) { mutableStateOf(existing?.germlineMutations ?: emptySet()) }
    var hasHighPrs by remember(existing) { mutableStateOf(existing?.hasHighPolygenicRiskScore ?: false) }
    var hasLuts by remember(existing) { mutableStateOf(existing?.hasLuts ?: false) }
    var hasHematuria by remember(existing) { mutableStateOf(existing?.hasVisibleHematuria ?: false) }
    var hasSuspiciousDre by remember(existing) { mutableStateOf(existing?.hasSuspiciousDre ?: false) }

    // 5-ARI
    var uses5Ari by remember(existing) { mutableStateOf(existing?.uses5AriStatus) }
    var fiveAriType by remember { mutableStateOf(MedicationType.FINASTERIDE) }
    var fiveAriDosage by remember { mutableStateOf(FiveAriDosage.FINASTERIDE_5MG) }
    var fiveAriStartDateDigits by remember(monthFirst) {
        mutableStateOf(formatLocalDateToDigits(LocalDate.now().minusMonths(12), monthFirst))
    }

    var validationError by remember { mutableStateOf<String?>(null) }
    var showOncologyDoubleConfirm by remember { mutableStateOf(false) }

    val previousOncologyState = existing?.hasAnyOncologyTrigger ?: false
    val nextOncologyState = hasPriorDiagnosis || onActiveSurveillance || hasPriorProstatectomy || hasPriorRadiotherapy || onAdt

    fun commitSave() {
        val parsedBirth = parseMaskedDate(birthDateDigits, monthFirst)
        val birthValidation = DomainInputValidator.validateBirthDate(parsedBirth)
        if (birthValidation is ValidationResult.Invalid) {
            validationError = context.getString(R.string.t12_err_birth_date)
            return
        }
        val validBirth = (birthValidation as ValidationResult.Valid).value

        val validFiveAriDate: LocalDate? = if (uses5Ari == true) {
            val parsed5Ari = parseMaskedDate(fiveAriStartDateDigits, monthFirst)
            val fiveAriValidation = DomainInputValidator.validateCollectionDate(parsed5Ari)
            if (fiveAriValidation is ValidationResult.Invalid) {
                validationError = context.getString(R.string.t12_err_five_ari_date)
                return
            }
            (fiveAriValidation as ValidationResult.Valid).value
        } else {
            null
        }

        onSaveProfile(
            validBirth,
            selectedGuideline,
            hasPriorDiagnosis,
            onActiveSurveillance,
            hasPriorProstatectomy,
            hasPriorRadiotherapy,
            onAdt,
            hasFamilyHistory,
            hasFirstDegreeUnder65,
            hasMultipleFirstDegree,
            isBlackOrAfricanAncestry,
            germlineMutations,
            hasHighPrs,
            hasLuts,
            hasHematuria,
            hasSuspiciousDre,
            uses5Ari,
            if (uses5Ari == true) fiveAriType else null,
            if (uses5Ari == true) fiveAriDosage else null,
            validFiveAriDate,
        )
        onBack()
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
            title = stringResource(CoreUiR.string.screen_t12_profile_title),
            onBack = onBack,
        )

        if (validationError != null) {
            PtClinicalBanner(
                variant = PtBannerVariant.ERROR,
                title = stringResource(R.string.t12_validation_title),
                description = validationError!!,
            )
        }

        // Dados básicos
        PtCard {
            Text(stringResource(R.string.t12_demographics_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            BirthDateOutlinedField(
                digitsValue = birthDateDigits,
                onDigitsChange = {
                    birthDateDigits = it
                    validationError = null
                },
                monthFirst = monthFirst,
                label = stringResource(R.string.t12_birth_date_label_pattern, datePattern),
                placeholder = sampleBirthPlaceholder,
                isError = false,
                supportingText = null,
            )
        }

        // Fatores de risco e sintomas
        PtCard {
            Text(stringResource(R.string.t12_risk_symptoms_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(stringResource(R.string.t12_family_history), hasFamilyHistory) { hasFamilyHistory = it }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(stringResource(R.string.t12_first_degree_under65), hasFirstDegreeUnder65) { hasFirstDegreeUnder65 = it }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(stringResource(R.string.t12_multiple_first_degree), hasMultipleFirstDegree) { hasMultipleFirstDegree = it }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(stringResource(R.string.t01_ancestry_label), isBlackOrAfricanAncestry) { isBlackOrAfricanAncestry = it }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(stringResource(R.string.t12_hereditary_variants), style = PtTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            GermlineMutation.entries.forEach { mut ->
                AccessibleCheckboxRow(
                    label = mut.name,
                    checked = mut in germlineMutations,
                    onCheckedChange = { checked ->
                        germlineMutations = if (checked) germlineMutations + mut else germlineMutations - mut
                    },
                )
            }
            AccessibleCheckboxRow(stringResource(R.string.t12_high_prs), hasHighPrs, onCheckedChange = { hasHighPrs = it })
            AccessibleCheckboxRow(stringResource(R.string.t12_luts), hasLuts, onCheckedChange = { hasLuts = it })
            AccessibleCheckboxRow(stringResource(R.string.t12_hematuria), hasHematuria, onCheckedChange = { hasHematuria = it })
            AccessibleCheckboxRow(stringResource(R.string.t12_suspicious_dre), hasSuspiciousDre, onCheckedChange = { hasSuspiciousDre = it })
        }

        // Medicações 5-ARI
        val isReducedMotion = rememberReducedMotion()
        PtCard(animateSize = true) {
            Text(stringResource(R.string.t12_five_ari_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(stringResource(R.string.t12_five_ari_question), uses5Ari) { uses5Ari = it }
            AnimatedVisibility(
                visible = uses5Ari == true,
                enter = PtMotionTokens.expandFadeEnter(isReducedMotion),
                exit = PtMotionTokens.shrinkFadeExit(isReducedMotion),
            ) {
                Column {
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    ConnectedSplitSelector(
                        options = listOf(
                            MedicationType.FINASTERIDE to stringResource(ClinicalMessageResolver.stringResFor(MedicationType.FINASTERIDE)),
                            MedicationType.DUTASTERIDE to stringResource(ClinicalMessageResolver.stringResFor(MedicationType.DUTASTERIDE)),
                        ),
                        selected = fiveAriType,
                        onSelect = { selectedType ->
                            fiveAriType = selectedType
                            fiveAriDosage = if (selectedType == MedicationType.FINASTERIDE) {
                                FiveAriDosage.FINASTERIDE_5MG
                            } else {
                                FiveAriDosage.DUTASTERIDE_0_5MG
                            }
                        },
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                    OutlinedTextField(
                        value = fiveAriStartDateDigits,
                        onValueChange = { fiveAriStartDateDigits = filterDateDigits(it); validationError = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        visualTransformation = dateMask,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        placeholder = { Text(sampleFiveAriPlaceholder) },
                        label = { Text(stringResource(R.string.t12_five_ari_start_date_pattern, datePattern)) },
                    )
                }
            }
        }

        // Flags Oncológicas (RULE-GATE-001) com dupla confirmação
        PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
            Text(stringResource(R.string.t12_oncology_section_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t12_oncology_section_desc),
                style = PtTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            AccessibleCheckboxRow(
                label = stringResource(ClinicalMessageResolver.stringResFor(OncologyTrigger.PRIOR_PROSTATE_CANCER_DIAGNOSIS)),
                checked = hasPriorDiagnosis,
                onCheckedChange = { hasPriorDiagnosis = it },
            )
            AccessibleCheckboxRow(
                label = stringResource(ClinicalMessageResolver.stringResFor(OncologyTrigger.ACTIVE_SURVEILLANCE)),
                checked = onActiveSurveillance,
                onCheckedChange = { onActiveSurveillance = it },
            )
            AccessibleCheckboxRow(
                label = stringResource(ClinicalMessageResolver.stringResFor(OncologyTrigger.PRIOR_RADICAL_PROSTATECTOMY)),
                checked = hasPriorProstatectomy,
                onCheckedChange = { hasPriorProstatectomy = it },
            )
            AccessibleCheckboxRow(
                label = stringResource(ClinicalMessageResolver.stringResFor(OncologyTrigger.PRIOR_PROSTATE_RADIOTHERAPY)),
                checked = hasPriorRadiotherapy,
                onCheckedChange = { hasPriorRadiotherapy = it },
            )
            AccessibleCheckboxRow(
                label = stringResource(ClinicalMessageResolver.stringResFor(OncologyTrigger.ANDROGEN_DEPRIVATION_THERAPY)),
                checked = onAdt,
                onCheckedChange = { onAdt = it },
            )
        }

        PtPrimaryButton(
            text = stringResource(R.string.app_action_save),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (previousOncologyState != nextOncologyState) {
                    showOncologyDoubleConfirm = true
                } else {
                    commitSave()
                }
            },
        )
    }

    if (showOncologyDoubleConfirm) {
        AlertDialog(
            onDismissRequest = { showOncologyDoubleConfirm = false },
            title = { Text(stringResource(R.string.t12_oncology_confirm_title)) },
            text = {
                Text(
                    if (nextOncologyState) {
                        stringResource(R.string.t12_oncology_confirm_enable)
                    } else {
                        stringResource(R.string.t12_oncology_confirm_disable)
                    },
                )
            },
            confirmButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_confirm),
                    onClick = {
                        showOncologyDoubleConfirm = false
                        commitSave()
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { showOncologyDoubleConfirm = false },
                )
            },
        )
    }
}

/**
 * T13 — Fatores de Risco, Interferência Pré-Analítica e Guia de Preparo Pré-Exame.
 */
@Composable
fun T13FactorsAndPrepScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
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
            title = stringResource(CoreUiR.string.screen_t13_factors_title),
            onBack = onBack,
        )

        PtClinicalBanner(
            variant = PtBannerVariant.CAUTION,
            title = stringResource(R.string.t13_prep_banner_title),
            description = stringResource(R.string.t13_prep_banner_body),
        )

        PtCard {
            Text(stringResource(R.string.t13_interferences_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            InterferenceType.entries.forEach { factor ->
                val impact = if (factor.isMajorClinicalOrTrauma) {
                    stringResource(R.string.t13_impact_major)
                } else {
                    stringResource(R.string.t13_impact_transient)
                }
                Text(
                    text = "• ${stringResource(ClinicalMessageResolver.stringResFor(factor))}",
                    style = PtTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
                Text(
                    text = "  $impact",
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = PtTheme.spacing.sm),
                )
            }
        }

        PtCard(variant = PtCardVariant.SECONDARY) {
            Text(stringResource(R.string.t13_five_ari_card_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t13_five_ari_card_body),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * T16 — Referências Médicas (REF-01–REF-33), Versão do Catálogo e Limitações Clínicas.
 */
@Composable
fun T16ReferencesScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    var query by remember { mutableStateOf("") }
    val filteredRefs = remember(uiState.references, query) {
        if (query.isBlank()) {
            uiState.references
        } else {
            val q = query.trim().lowercase()
            uiState.references.filter {
                it.id.lowercase().contains(q) ||
                    it.institutionOrAuthors.lowercase().contains(q) ||
                    it.title.lowercase().contains(q)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(PtTheme.spacing.base),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        item {
            ContextualTopBar(
                title = stringResource(CoreUiR.string.screen_t16_references_title),
                onBack = onBack,
            )
        }

        item {
            PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
                Text(stringResource(R.string.t16_catalog_title), style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = stringResource(R.string.t11_catalog_version, uiState.ruleCatalogVersion),
                    style = PtTheme.typography.monoSmall,
                    color = colors.primary,
                )
                Text(
                    text = stringResource(R.string.t16_flavor_refs_summary, uiState.capabilities.flavorLabel, uiState.references.size),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Text(
                    text = stringResource(CoreUiR.string.clinical_followup_non_diagnostic_medical_discussion),
                    style = PtTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.t16_filter_label)) },
            )
        }

        items(filteredRefs, key = { it.id }) { ref ->
            PtCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = ref.id, style = PtTheme.typography.monoSmall, color = colors.primary)
                    Text(text = "${ref.yearOrVersion} · ${ref.evidenceLevel}", style = PtTheme.typography.labelSmall, color = colors.secondary)
                }
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(text = ref.title, style = PtTheme.typography.titleLarge, color = colors.onSurface)
                Text(text = ref.institutionOrAuthors, style = PtTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(text = ref.urlOrDoi, style = PtTheme.typography.monoSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ContextualTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.defaultMinSize(PtTheme.spacing.minTouchTarget, PtTheme.spacing.minTouchTarget),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = stringResource(R.string.app_action_back),
                tint = PtTheme.colors.onSurface,
            )
        }
        Text(
            text = title,
            style = PtTheme.typography.headlineMedium,
            color = PtTheme.colors.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}
