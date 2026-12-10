package com.prostatetracker.app.ui.screens

import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MedicalInformation
import androidx.compose.material.icons.outlined.Pin
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prostatetracker.app.R
import com.prostatetracker.app.ui.components.BirthDateOutlinedField
import com.prostatetracker.app.ui.components.ConnectedSplitSelector
import com.prostatetracker.app.ui.components.parseMaskedDate
import com.prostatetracker.core.designsystem.components.PtBannerVariant
import com.prostatetracker.core.designsystem.components.PtCard
import com.prostatetracker.core.designsystem.components.PtCardVariant
import com.prostatetracker.core.designsystem.components.PtClinicalBanner
import com.prostatetracker.core.designsystem.components.PtPrimaryButton
import com.prostatetracker.core.designsystem.components.PtSecondaryButton
import com.prostatetracker.core.designsystem.theme.PtTheme
import com.prostatetracker.core.model.GuidelineDefaults
import com.prostatetracker.core.model.OncologyTrigger
import com.prostatetracker.core.security.LockState
import com.prostatetracker.core.security.SessionLockSnapshot
import com.prostatetracker.core.ui.ClinicalMessageResolver
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.R as CoreUiR
import java.time.LocalDate
import java.util.Locale

/**
 * T01 — Onboarding & Triagem de Elegibilidade Clínica (RULE-GATE-001).
 */
@Composable
fun T01OnboardingScreen(
    languageTag: String,
    isClinicalFlavor: Boolean,
    onCompleteOnboarding: (
        birthDate: LocalDate,
        hasPriorDiagnosis: Boolean,
        onActiveSurveillance: Boolean,
        hasPriorProstatectomy: Boolean,
        hasPriorRadiotherapy: Boolean,
        onAdt: Boolean,
        hasFamilyHistory: Boolean?,
        isBlackOrAfricanAncestry: Boolean?,
        uses5Ari: Boolean?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val monthFirst = LocaleFormatters.isMonthFirstDateLocale(locale)
    val datePattern = LocaleFormatters.dateInputPattern(locale)
    val sampleBirthPlaceholder = if (monthFirst) "04/15/1968" else "15/04/1968"
    var birthDateDigits by remember { mutableStateOf("") }
    var birthDateError by remember { mutableStateOf(false) }

    var hasPriorDiagnosis by remember { mutableStateOf(false) }
    var onActiveSurveillance by remember { mutableStateOf(false) }
    var hasPriorProstatectomy by remember { mutableStateOf(false) }
    var hasPriorRadiotherapy by remember { mutableStateOf(false) }
    var onAdt by remember { mutableStateOf(false) }

    var hasFamilyHistory by remember { mutableStateOf<Boolean?>(null) }
    var isBlackOrAfricanAncestry by remember { mutableStateOf<Boolean?>(null) }
    var uses5Ari by remember { mutableStateOf<Boolean?>(null) }

    val defaultGuideline = remember(languageTag) {
        GuidelineDefaults.defaultForLanguageTag(languageTag)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(PtTheme.spacing.base),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        Text(
            text = stringResource(CoreUiR.string.screen_t01_onboarding_title),
            style = PtTheme.typography.headlineLarge,
            color = colors.onSurface,
        )

        if (!isClinicalFlavor) {
            PtClinicalBanner(
                variant = PtBannerVariant.INFO,
                title = stringResource(R.string.app_neutral_mode_banner_title),
                description = stringResource(R.string.app_neutral_mode_banner_body),
            )
        }

        // Data de nascimento
        PtCard {
            Text(
                text = stringResource(R.string.t01_birth_date_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            BirthDateOutlinedField(
                digitsValue = birthDateDigits,
                onDigitsChange = {
                    birthDateDigits = it
                    birthDateError = false
                },
                monthFirst = monthFirst,
                label = datePattern,
                placeholder = sampleBirthPlaceholder,
                isError = birthDateError,
                supportingText = if (birthDateError) stringResource(R.string.t01_birth_date_error) else null,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(
                    R.string.t01_initial_guideline,
                    stringResource(ClinicalMessageResolver.stringResFor(defaultGuideline)),
                ),
                style = PtTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }

        // Pergunta-Gate Obrigatória (5 condições oncológicas — RULE-GATE-001)
        PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
            Text(
                text = stringResource(CoreUiR.string.screen_t01_onboarding_gate_question),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Text(
                text = stringResource(R.string.t01_oncology_gate_instructions),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))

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

        // Contexto inicial opcional
        PtCard(variant = PtCardVariant.SECONDARY) {
            Text(
                text = stringResource(R.string.t01_optional_context_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(
                label = stringResource(R.string.t01_family_history_label),
                value = hasFamilyHistory,
                onChange = { hasFamilyHistory = it },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(
                label = stringResource(R.string.t01_ancestry_label),
                value = isBlackOrAfricanAncestry,
                onChange = { isBlackOrAfricanAncestry = it },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            TriStateOptionRow(
                label = stringResource(R.string.t01_five_ari_label),
                value = uses5Ari,
                onChange = { uses5Ari = it },
            )
        }

        PtClinicalBanner(
            variant = PtBannerVariant.INFO,
            title = stringResource(R.string.t01_privacy_banner_title),
            description = stringResource(CoreUiR.string.clinical_followup_non_diagnostic_medical_discussion),
        )

        PtPrimaryButton(
            text = stringResource(R.string.app_action_continue),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val parsed = parseMaskedDate(birthDateDigits, monthFirst)
                if (parsed == null || !parsed.isBefore(LocalDate.now())) {
                    birthDateError = true
                } else {
                    onCompleteOnboarding(
                        parsed,
                        hasPriorDiagnosis,
                        onActiveSurveillance,
                        hasPriorProstatectomy,
                        hasPriorRadiotherapy,
                        onAdt,
                        hasFamilyHistory,
                        isBlackOrAfricanAncestry,
                        uses5Ari,
                    )
                }
            },
        )
    }
}

/**
 * T02 — Modo Bloqueado — Câncer Previamente Diagnosticado (RULE-GATE-001).
 */
@Composable
fun T02OncologyBlockedScreen(
    activeTriggers: List<OncologyTrigger>,
    onContinueDocumentaryMode: () -> Unit,
    onExportReport: () -> Unit,
    onReviewProfile: () -> Unit,
    applySystemBarsPadding: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .then(
                if (applySystemBarsPadding) {
                    Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                } else {
                    Modifier
                },
            )
            .verticalScroll(rememberScrollState())
            .padding(PtTheme.spacing.base),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.md),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.MedicalInformation,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                )
            }
            Text(
                text = stringResource(CoreUiR.string.screen_t02_oncology_blocked_title),
                style = PtTheme.typography.headlineMedium,
                color = colors.onSurface,
            )
        }

        PtClinicalBanner(
            variant = PtBannerVariant.ONCOLOGY_BLOCKED,
            title = stringResource(R.string.t02_gate_banner_title),
            description = stringResource(CoreUiR.string.clinical_gate_oncology_blocked),
        )

        if (activeTriggers.isNotEmpty()) {
            PtCard {
                Text(
                    text = stringResource(R.string.t02_declared_conditions_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                activeTriggers.forEach { trigger ->
                    Text(
                        text = "• ${stringResource(ClinicalMessageResolver.stringResFor(trigger))}",
                        style = PtTheme.typography.bodyMedium,
                        color = colors.onSurface,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }

        PtCard(variant = PtCardVariant.SECONDARY) {
            Text(
                text = stringResource(R.string.t02_available_features_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t02_available_features_body),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        PtPrimaryButton(
            text = stringResource(CoreUiR.string.screen_t02_oncology_blocked_cta_continue),
            modifier = Modifier.fillMaxWidth(),
            onClick = onContinueDocumentaryMode,
        )
        PtSecondaryButton(
            text = stringResource(CoreUiR.string.screen_t02_oncology_blocked_cta_export),
            modifier = Modifier.fillMaxWidth(),
            onClick = onExportReport,
        )
        PtSecondaryButton(
            text = stringResource(CoreUiR.string.screen_t02_oncology_blocked_cta_review_profile),
            modifier = Modifier.fillMaxWidth(),
            onClick = onReviewProfile,
        )
    }
}

/**
 * T03 — Bloqueio Biométrico (Tela cheia, sem Dock, paridade Claro/Escuro).
 */
@Composable
fun T03BiometricLockScreen(
    lockSnapshot: SessionLockSnapshot,
    onAuthenticateBiometric: () -> Unit,
    onAuthenticatePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(PtTheme.spacing.xl),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(CoreUiR.string.app_name),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Row(
                modifier = Modifier
                    .clip(PtTheme.shapes.full)
                    .background(colors.primaryContainer)
                    .padding(horizontal = PtTheme.spacing.md, vertical = PtTheme.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.biometric_badge_protected),
                    style = PtTheme.typography.labelSmall,
                    color = colors.onPrimaryContainer,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (lockSnapshot.state == LockState.RECOVERY_REQUIRED) {
                        Icons.Outlined.Lock
                    } else {
                        Icons.Outlined.Fingerprint
                    },
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(44.dp),
                )
            }

            Text(
                text = stringResource(CoreUiR.string.screen_t03_biometric_title),
                style = PtTheme.typography.headlineLarge,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
            )

            val isUnavailableError = lockSnapshot.lastAuthErrorCode in setOf(
                BiometricPrompt.ERROR_NO_BIOMETRICS,
                BiometricPrompt.ERROR_HW_NOT_PRESENT,
                BiometricPrompt.ERROR_HW_UNAVAILABLE,
            )
            if (lockSnapshot.isLockout) {
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.biometric_lockout_title),
                    description = stringResource(R.string.biometric_lockout_body),
                )
            } else if (lockSnapshot.state == LockState.RECOVERY_REQUIRED) {
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.biometric_recovery_title),
                    description = stringResource(R.string.biometric_recovery_body),
                )
            } else if (isUnavailableError) {
                PtClinicalBanner(
                    variant = PtBannerVariant.ERROR,
                    title = stringResource(R.string.biometric_unavailable_title),
                    description = stringResource(R.string.biometric_unavailable_body),
                )
            }

            PtPrimaryButton(
                text = stringResource(CoreUiR.string.screen_t03_biometric_cta),
                leadingIcon = Icons.Outlined.Fingerprint,
                modifier = Modifier.fillMaxWidth(),
                onClick = onAuthenticateBiometric,
            )
            PtSecondaryButton(
                text = stringResource(CoreUiR.string.screen_t03_biometric_pin_cta),
                leadingIcon = Icons.Outlined.Pin,
                modifier = Modifier.fillMaxWidth(),
                onClick = onAuthenticatePin,
            )
        }

        Text(
            text = stringResource(CoreUiR.string.screen_t03_biometric_footer),
            style = PtTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun AccessibleCheckboxRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = PtTheme.spacing.minTouchTarget)
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
            .padding(vertical = PtTheme.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
        )
        Text(
            text = label,
            style = PtTheme.typography.bodyMedium,
            color = PtTheme.colors.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun TriStateOptionRow(
    label: String,
    value: Boolean?,
    onChange: (Boolean?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs)) {
        Text(
            text = label,
            style = PtTheme.typography.bodyMedium,
            color = PtTheme.colors.onSurface,
        )
        ConnectedSplitSelector(
            options = listOf(
                true to stringResource(R.string.app_option_yes),
                false to stringResource(R.string.app_option_no),
                null to stringResource(R.string.app_option_unknown),
            ),
            selected = value,
            onSelect = onChange,
        )
    }
}

@Composable
internal fun SelectableSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = PtTheme.spacing.minTouchTarget)
            .clip(PtTheme.shapes.small)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerLow)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = PtTheme.spacing.sm, vertical = PtTheme.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = PtTheme.typography.labelMedium,
            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

internal fun parseIsoOrBrDate(input: String): LocalDate? = parseMaskedDate(input)
