package com.prostatetracker.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.prostatetracker.app.R
import com.prostatetracker.app.state.MainUiState
import com.prostatetracker.app.ui.components.ConnectedSplitSelector
import com.prostatetracker.app.ui.components.DateMaskVisualTransformation
import com.prostatetracker.app.ui.components.filterDateDigits
import com.prostatetracker.app.ui.components.filterDecimalInput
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
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.validation.DomainInputValidator
import com.prostatetracker.core.model.validation.ValidationErrorCode
import com.prostatetracker.core.model.validation.ValidationResult
import com.prostatetracker.core.ui.ClinicalMessageResolver
import com.prostatetracker.core.ui.LocaleFormatters
import com.prostatetracker.core.ui.PtDateStyle
import com.prostatetracker.core.ui.R as CoreUiR
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val MAX_LAB_NAME_LENGTH = 120
private const val MAX_ASSAY_METHOD_LENGTH = 120
private const val MAX_PROTOCOL_CODE_LENGTH = 64
private const val MAX_NOTES_LENGTH = 1_000

enum class DeltaPercentGuardReason {
    UNDETECTABLE_EXAM,
    MISSING_NUMERIC_VALUE,
    ZERO_BASELINE,
}

/**
 * Resultado estrito da comparação lado a lado (T10).
 * REGRA CLÍNICA INEGOCIÁVEL: NUNCA calcula nem expõe taxa anualizada entre 2 pontos!
 */
data class TwoExamComparisonResult(
    val earlierExam: PsaExam,
    val laterExam: PsaExam,
    val intervalDays: Long,
    val intervalMonthsApprox: BigDecimal,
    val deltaAbsoluteNgMl: BigDecimal?,
    val deltaPercent: BigDecimal?,
    val deltaPercentGuardReason: DeltaPercentGuardReason?,
    val methodOrLabChanged: Boolean,
)

object ExamComparisonCalculator {
    private val DAYS_PER_MONTH = BigDecimal("30.4375")

    fun compare(examA: PsaExam, examB: PsaExam): TwoExamComparisonResult {
        val (earlier, later) = if (!examA.collectionDate.isAfter(examB.collectionDate)) {
            examA to examB
        } else {
            examB to examA
        }

        val intervalDays = ChronoUnit.DAYS.between(earlier.collectionDate, later.collectionDate)
        val intervalMonths = BigDecimal.valueOf(intervalDays)
            .divide(DAYS_PER_MONTH, 1, RoundingMode.HALF_UP)

        val earlierVal = normalizeExamTotalNgMl(earlier)
        val laterVal = normalizeExamTotalNgMl(later)

        val deltaAbs = if (earlierVal != null && laterVal != null) {
            laterVal.subtract(earlierVal).setScale(2, RoundingMode.HALF_UP)
        } else {
            null
        }

        val (deltaPct, guardReason) = when {
            earlier.isUndetectable || later.isUndetectable ->
                null to DeltaPercentGuardReason.UNDETECTABLE_EXAM
            earlierVal == null || laterVal == null ->
                null to DeltaPercentGuardReason.MISSING_NUMERIC_VALUE
            earlierVal.compareTo(BigDecimal.ZERO) <= 0 ->
                null to DeltaPercentGuardReason.ZERO_BASELINE
            else -> {
                val pct = laterVal.subtract(earlierVal)
                    .multiply(BigDecimal("100"))
                    .divide(earlierVal, 1, RoundingMode.HALF_UP)
                pct to null
            }
        }

        val labChanged = !earlier.laboratoryName.isNullOrBlank() &&
            !later.laboratoryName.isNullOrBlank() &&
            !earlier.laboratoryName.equals(later.laboratoryName, ignoreCase = true)
        val calChanged = earlier.calibrationStandard != CalibrationStandard.UNKNOWN &&
            later.calibrationStandard != CalibrationStandard.UNKNOWN &&
            earlier.calibrationStandard != later.calibrationStandard

        return TwoExamComparisonResult(
            earlierExam = earlier,
            laterExam = later,
            intervalDays = intervalDays,
            intervalMonthsApprox = intervalMonths,
            deltaAbsoluteNgMl = deltaAbs,
            deltaPercent = deltaPct,
            deltaPercentGuardReason = guardReason,
            methodOrLabChanged = labChanged || calChanged,
        )
    }
}

/**
 * T08 — Formulário Novo / Editar Exame.
 */
@Composable
fun T08ExamFormScreen(
    existingExam: PsaExam?,
    onClose: () -> Unit,
    onOpenFactorsGuide: () -> Unit,
    onSaveExam: (
        existingExamId: String?,
        psaTotalOriginal: BigDecimal?,
        psaFreeOriginal: BigDecimal?,
        originalUnit: PsaUnit,
        isUndetectable: Boolean,
        detectionLimitNgMl: BigDecimal?,
        collectionDate: LocalDate,
        laboratoryName: String?,
        assayMethod: String?,
        calibrationStandard: CalibrationStandard,
        interferences: Set<InterferenceType>,
        notes: String?,
        labProtocolCode: String?,
        prostateVolumeCc: BigDecimal?,
        lengthCm: BigDecimal?,
        widthCm: BigDecimal?,
        heightCm: BigDecimal?,
        imagingModality: ImagingModality,
        piradsScore: Int?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val monthFirst = LocaleFormatters.isMonthFirstDateLocale(locale)
    val datePattern = LocaleFormatters.dateInputPattern(locale)
    val sampleDatePlaceholder = if (monthFirst) "04/15/2026" else "15/04/2026"

    var isUndetectable by remember(existingExam) { mutableStateOf(existingExam?.isUndetectable ?: false) }
    var psaTotalText by remember(existingExam) { mutableStateOf(existingExam?.psaTotalOriginal?.toPlainString().orEmpty()) }
    var detectionLimitText by remember(existingExam) { mutableStateOf(existingExam?.detectionLimitNgMl?.toPlainString() ?: "0.01") }
    var psaFreeText by remember(existingExam) { mutableStateOf(existingExam?.psaFreeOriginal?.toPlainString().orEmpty()) }
    var selectedUnit by remember(existingExam) { mutableStateOf(existingExam?.originalUnit ?: PsaUnit.NG_ML) }
    var dateDigits by remember(existingExam, monthFirst) {
        mutableStateOf(formatLocalDateToDigits(existingExam?.collectionDate ?: LocalDate.now(), monthFirst))
    }
    val dateMask = remember { DateMaskVisualTransformation() }
    var labName by remember(existingExam) { mutableStateOf(existingExam?.laboratoryName.orEmpty()) }
    var assayMethod by remember(existingExam) { mutableStateOf(existingExam?.assayMethod.orEmpty()) }
    var protocolCode by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var selectedCalibration by remember(existingExam) {
        mutableStateOf(existingExam?.calibrationStandard ?: CalibrationStandard.UNKNOWN)
    }
    var selectedInterferences by remember(existingExam) {
        mutableStateOf(existingExam?.interferences ?: emptySet())
    }

    // Imagem prostática / elipsoide / PI-RADS (opcional)
    var volumeText by remember { mutableStateOf("") }
    var lengthText by remember { mutableStateOf("") }
    var widthText by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("") }
    var imagingModality by remember { mutableStateOf(ImagingModality.MRI) }
    var piradsText by remember { mutableStateOf("") }

    var validationError by remember { mutableStateOf<String?>(null) }

    // Aviso não-destrutivo de divergência entre volume informado e elipsoide L*W*H*0.52
    val liveVolumePreview = remember(volumeText, lengthText, widthText, heightText, locale) {
        val volValid = (DomainInputValidator.validateProstateVolume(volumeText, locale) as? ValidationResult.Valid)?.value
        DomainInputValidator.validateProstateDimensions(
            lRaw = lengthText,
            wRaw = widthText,
            hRaw = heightText,
            volumeInformedCc = volValid,
            locale = locale,
        ) as? ValidationResult.Valid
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
        // Header contextual sem Dock
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.defaultMinSize(PtTheme.spacing.minTouchTarget, PtTheme.spacing.minTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.app_action_close),
                    tint = colors.onSurface,
                )
            }
            Text(
                text = if (existingExam == null) {
                    stringResource(CoreUiR.string.screen_t08_new_exam_title)
                } else {
                    stringResource(CoreUiR.string.screen_t08_edit_exam_title)
                },
                style = PtTheme.typography.headlineMedium,
                color = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            PtDataOriginBadge(
                origin = PtDataOrigin.OBSERVED,
                label = formatUnitLabel(selectedUnit),
            )
        }

        if (validationError != null) {
            PtClinicalBanner(
                variant = PtBannerVariant.ERROR,
                title = stringResource(R.string.t08_validation_title),
                description = validationError!!,
            )
        }

        // Card 1: Valores de PSA e Unidade
        PtCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.t08_undetectable_label),
                    style = PtTheme.typography.bodyMedium,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = isUndetectable,
                    onCheckedChange = { isUndetectable = it },
                )
            }

            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))

            val isReducedMotion = rememberReducedMotion()
            AnimatedContent(
                targetState = isUndetectable,
                transitionSpec = {
                    PtMotionTokens.fadeEnter(isReducedMotion) togetherWith PtMotionTokens.fadeExit(isReducedMotion)
                },
                label = "t08_undetectable_field_switch",
            ) { undetectable ->
                if (undetectable) {
                    OutlinedTextField(
                        value = detectionLimitText,
                        onValueChange = { detectionLimitText = filterDecimalInput(it, maxFractionDigits = 4); validationError = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = { Text(stringResource(R.string.t08_detection_limit_label)) },
                    )
                } else {
                    OutlinedTextField(
                        value = psaTotalText,
                        onValueChange = { psaTotalText = filterDecimalInput(it, maxFractionDigits = 4); validationError = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = { Text(stringResource(R.string.t08_psa_total_label, formatUnitLabel(selectedUnit))) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t08_report_unit_label),
                style = PtTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            ConnectedSplitSelector(
                options = PsaUnit.entries.map { unit ->
                    unit to stringResource(ClinicalMessageResolver.stringResFor(unit))
                },
                selected = selectedUnit,
                onSelect = { selectedUnit = it },
            )

            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = psaFreeText,
                onValueChange = { psaFreeText = filterDecimalInput(it, maxFractionDigits = 4); validationError = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text(stringResource(R.string.t08_psa_free_label, formatUnitLabel(selectedUnit))) },
            )

            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = dateDigits,
                onValueChange = { dateDigits = filterDateDigits(it); validationError = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = dateMask,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                placeholder = { Text(sampleDatePlaceholder) },
                label = { Text(stringResource(R.string.t08_collection_date_label_pattern, datePattern)) },
            )
        }

        // Card 2: Laboratório, Método e Calibração
        PtCard {
            Text(
                text = stringResource(R.string.t08_lab_section_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = labName,
                onValueChange = { labName = it.take(MAX_LAB_NAME_LENGTH); validationError = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.t08_lab_name_label)) },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = assayMethod,
                onValueChange = { assayMethod = it.take(MAX_ASSAY_METHOD_LENGTH); validationError = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.t08_assay_method_label)) },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = protocolCode,
                onValueChange = { protocolCode = it.take(MAX_PROTOCOL_CODE_LENGTH); validationError = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.t08_protocol_code_label)) },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t08_calibration_label),
                style = PtTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            ConnectedSplitSelector(
                options = CalibrationStandard.entries.map { cal ->
                    cal to stringResource(ClinicalMessageResolver.stringResFor(cal))
                },
                selected = selectedCalibration,
                onSelect = { selectedCalibration = it },
            )
        }

        // Card 3: Interferências Pré-Analíticas
        PtCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.t08_interferences_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                PtTextActionButton(
                    text = stringResource(R.string.app_action_guide),
                    subtleSurface = true,
                    onClick = onOpenFactorsGuide,
                )
            }
            InterferenceType.entries.forEach { interference ->
                val checked = interference in selectedInterferences
                AccessibleCheckboxRow(
                    label = stringResource(ClinicalMessageResolver.stringResFor(interference)),
                    checked = checked,
                    onCheckedChange = { isChecked ->
                        selectedInterferences = if (isChecked) {
                            selectedInterferences + interference
                        } else {
                            selectedInterferences - interference
                        }
                    },
                )
            }
        }

        // Card 4: Volume Prostático / Elipsoide LxWxH / PI-RADS (Opcional)
        PtCard {
            Text(
                text = stringResource(R.string.t08_imaging_title),
                style = PtTheme.typography.titleLarge,
                color = colors.onSurface,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            ConnectedSplitSelector(
                options = ImagingModality.entries.map { mod ->
                    mod to stringResource(ClinicalMessageResolver.stringResFor(mod))
                },
                selected = imagingModality,
                onSelect = { imagingModality = it },
                columnsPerRow = 2,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = volumeText,
                onValueChange = { volumeText = filterDecimalInput(it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text(stringResource(R.string.t08_direct_volume_label)) },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs),
            ) {
                OutlinedTextField(
                    value = lengthText,
                    onValueChange = { lengthText = filterDecimalInput(it) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("L (cm)") },
                )
                OutlinedTextField(
                    value = widthText,
                    onValueChange = { widthText = filterDecimalInput(it) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("W (cm)") },
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = filterDecimalInput(it) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    label = { Text("H (cm)") },
                )
            }
            if (liveVolumePreview?.value?.volumeDivergenceWarning == true &&
                liveVolumePreview.value.calculatedEllipsoidCc != null
            ) {
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.t08_volume_divergence_title),
                    description = stringResource(
                        R.string.t08_volume_divergence_body,
                        LocaleFormatters.formatPsaValue(liveVolumePreview.value.calculatedEllipsoidCc!!, locale, 1),
                    ),
                )
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = piradsText,
                onValueChange = { piradsText = it.filter { ch -> ch.isDigit() }.take(1); validationError = null },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text(stringResource(R.string.t08_pirads_label)) },
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it.take(MAX_NOTES_LENGTH); validationError = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.t08_notes_label)) },
            )
        }

        PtPrimaryButton(
            text = stringResource(CoreUiR.string.screen_t08_save_exam),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val parsedDate = parseMaskedDate(dateDigits, monthFirst)
                val dateValidation = DomainInputValidator.validateCollectionDate(parsedDate)
                if (dateValidation is ValidationResult.Invalid) {
                    validationError = context.getString(R.string.t08_err_date)
                    return@PtPrimaryButton
                }
                val validDate = (dateValidation as ValidationResult.Valid).value

                val totalValidation = DomainInputValidator.validatePsaTotal(
                    raw = psaTotalText.trim(),
                    isUndetectable = isUndetectable,
                    detectionLimitRaw = detectionLimitText.trim(),
                    unit = selectedUnit,
                    locale = locale,
                )
                if (totalValidation is ValidationResult.Invalid) {
                    validationError = when (totalValidation.code) {
                        ValidationErrorCode.EXCESSIVE_PRECISION -> context.getString(R.string.t08_err_precision)
                        ValidationErrorCode.NON_POSITIVE_VALUE -> context.getString(R.string.t08_err_limit)
                        else -> if (isUndetectable) {
                            context.getString(R.string.t08_err_limit)
                        } else {
                            context.getString(R.string.t08_err_total)
                        }
                    }
                    return@PtPrimaryButton
                }
                val validTotal = (totalValidation as ValidationResult.Valid).value

                val freeValidation = DomainInputValidator.validatePsaFree(
                    raw = psaFreeText.trim().ifEmpty { null },
                    psaTotalNgMl = validTotal.psaTotalNgMl,
                    unit = selectedUnit,
                    locale = locale,
                )
                if (freeValidation is ValidationResult.Invalid) {
                    validationError = when (freeValidation.code) {
                        ValidationErrorCode.PSA_FREE_EXCEEDS_TOTAL -> context.getString(R.string.t08_err_free_gt_total)
                        ValidationErrorCode.EXCESSIVE_PRECISION -> context.getString(R.string.t08_err_precision)
                        else -> context.getString(R.string.t08_err_free)
                    }
                    return@PtPrimaryButton
                }
                val validFree = (freeValidation as ValidationResult.Valid).value

                val volumeValidation = DomainInputValidator.validateProstateVolume(
                    raw = volumeText.trim().ifEmpty { null },
                    locale = locale,
                )
                if (volumeValidation is ValidationResult.Invalid) {
                    validationError = when (volumeValidation.code) {
                        ValidationErrorCode.EXCESSIVE_PRECISION -> context.getString(R.string.t08_err_precision)
                        else -> context.getString(R.string.t08_err_volume)
                    }
                    return@PtPrimaryButton
                }
                val validVolume = (volumeValidation as ValidationResult.Valid).value

                val dimensionsValidation = DomainInputValidator.validateProstateDimensions(
                    lRaw = lengthText.trim().ifEmpty { null },
                    wRaw = widthText.trim().ifEmpty { null },
                    hRaw = heightText.trim().ifEmpty { null },
                    volumeInformedCc = validVolume,
                    locale = locale,
                )
                if (dimensionsValidation is ValidationResult.Invalid) {
                    validationError = when (dimensionsValidation.code) {
                        ValidationErrorCode.INCOMPLETE_DIMENSIONS -> context.getString(R.string.t08_err_dimensions_incomplete)
                        ValidationErrorCode.EXCESSIVE_PRECISION -> context.getString(R.string.t08_err_precision)
                        else -> context.getString(R.string.t08_err_dimensions_invalid)
                    }
                    return@PtPrimaryButton
                }
                val validDimensions = (dimensionsValidation as ValidationResult.Valid).value

                val rawPirads = piradsText.trim()
                val validPirads: Int? = if (rawPirads.isEmpty()) {
                    null
                } else {
                    val parsedPiradsInt = rawPirads.toIntOrNull()
                    if (parsedPiradsInt == null) {
                        validationError = context.getString(R.string.t08_err_pirads)
                        return@PtPrimaryButton
                    }
                    when (val piradsValidation = DomainInputValidator.validatePirads(parsedPiradsInt)) {
                        is ValidationResult.Invalid -> {
                            validationError = context.getString(R.string.t08_err_pirads)
                            return@PtPrimaryButton
                        }
                        is ValidationResult.Valid -> piradsValidation.value
                    }
                }

                if (DomainInputValidator.validateTextField(labName, MAX_LAB_NAME_LENGTH) is ValidationResult.Invalid) {
                    validationError = context.getString(R.string.t08_err_text_too_long, MAX_LAB_NAME_LENGTH)
                    return@PtPrimaryButton
                }
                if (DomainInputValidator.validateTextField(assayMethod, MAX_ASSAY_METHOD_LENGTH) is ValidationResult.Invalid) {
                    validationError = context.getString(R.string.t08_err_text_too_long, MAX_ASSAY_METHOD_LENGTH)
                    return@PtPrimaryButton
                }
                if (DomainInputValidator.validateTextField(protocolCode, MAX_PROTOCOL_CODE_LENGTH) is ValidationResult.Invalid) {
                    validationError = context.getString(R.string.t08_err_text_too_long, MAX_PROTOCOL_CODE_LENGTH)
                    return@PtPrimaryButton
                }
                if (DomainInputValidator.validateTextField(notesText, MAX_NOTES_LENGTH) is ValidationResult.Invalid) {
                    validationError = context.getString(R.string.t08_err_text_too_long, MAX_NOTES_LENGTH)
                    return@PtPrimaryButton
                }

                onSaveExam(
                    existingExam?.id,
                    validTotal.psaTotalOriginal,
                    validFree.psaFreeOriginal,
                    selectedUnit,
                    validTotal.isUndetectable,
                    validTotal.detectionLimitNgMl,
                    validDate,
                    labName,
                    assayMethod,
                    selectedCalibration,
                    selectedInterferences,
                    notesText,
                    protocolCode,
                    validVolume,
                    validDimensions.lengthCm,
                    validDimensions.widthCm,
                    validDimensions.heightCm,
                    imagingModality,
                    validPirads,
                )
            },
        )
    }
}

/**
 * T09 — Detalhes do Exame (separa Observado vs Calculado + ações Editar/Comparar/Excluir/Exportar).
 */
@Composable
fun T09ExamDetailScreen(
    exam: PsaExam?,
    uiState: MainUiState,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onCompare: (String) -> Unit,
    onExport: () -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(PtTheme.spacing.base),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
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
                    tint = colors.onSurface,
                )
            }
            Text(
                text = stringResource(CoreUiR.string.screen_t09_exam_detail_title),
                style = PtTheme.typography.headlineMedium,
                color = colors.onSurface,
            )
        }

        if (exam == null) {
            PtCard {
                Text(
                    text = stringResource(R.string.t09_not_found),
                    style = PtTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
            }
            return
        }

        val notReportedLabel = stringResource(R.string.app_value_not_reported)
        val notApplicableLabel = stringResource(R.string.app_value_not_applicable)

        // Camada 1 — Resultados Observados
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
                    text = LocaleFormatters.formatDate(exam.collectionDate, locale, PtDateStyle.MEDIUM),
                    style = PtTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            Text(
                text = formatExamPsaTotal(exam, locale),
                style = PtTheme.typography.displayLarge,
                color = colors.primary,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            Text(
                text = stringResource(R.string.t09_psa_free_value, formatExamPsaFree(exam, locale)),
                style = PtTheme.typography.bodyLarge,
                color = colors.onSurface,
            )
            Text(
                text = stringResource(R.string.t09_lab_value, exam.laboratoryName ?: notReportedLabel),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.t09_method_value, exam.assayMethod ?: notReportedLabel),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = stringResource(
                    R.string.t09_calibration_value,
                    stringResource(ClinicalMessageResolver.stringResFor(exam.calibrationStandard)),
                ),
                style = PtTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }

        // Interferências registradas neste exame
        if (exam.interferences.isNotEmpty()) {
            PtClinicalBanner(
                variant = PtBannerVariant.CAUTION,
                title = stringResource(R.string.t09_interferences_banner_title),
                description = exam.interferences.joinToString("\n") {
                    "• ${it.name}"
                },
            )
        }

        // Indicador pessoal de atenção (USER-INDICATOR-001) para este exame
        val personalMatch = uiState.personalAttentionEvaluation.triggeredMatches
            .firstOrNull { it.examId == exam.id }
        if (uiState.personalAttentionEvaluation.isActive && personalMatch != null) {
            PtClinicalBanner(
                variant = PtBannerVariant.CAUTION,
                title = stringResource(R.string.personal_attention_title),
                description = stringResource(
                    R.string.personal_attention_banner_body,
                    LocaleFormatters.formatSignedPsaDelta(personalMatch.deltaNgMl, locale, 2),
                    LocaleFormatters.formatPsaValue(personalMatch.configuredThresholdNgMl, locale, 2),
                ),
            )
        }

        // Camada 2 — Indicadores Calculados
        PtCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.t09_calculated_section_title),
                    style = PtTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                PtDataOriginBadge(
                    origin = PtDataOrigin.CALCULATED,
                    label = stringResource(CoreUiR.string.badge_calculated),
                )
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
            val ratio = computeExamFreeToTotalRatio(exam)
            Text(
                text = stringResource(
                    R.string.t09_ratio_value,
                    ratio?.let { LocaleFormatters.formatPercent(it, locale, 1) } ?: notApplicableLabel,
                ),
                style = PtTheme.typography.bodyLarge,
                color = colors.secondary,
            )
            val normalized = normalizeExamTotalNgMl(exam)
            if (normalized != null) {
                Text(
                    text = stringResource(
                        R.string.t09_normalized_value,
                        LocaleFormatters.formatPsaValue(normalized, locale, 2),
                    ),
                    style = PtTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        // Ações
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
        ) {
            PtPrimaryButton(
                text = stringResource(R.string.app_action_edit),
                leadingIcon = Icons.Outlined.Edit,
                modifier = Modifier.weight(1f),
                onClick = { onEdit(exam.id) },
            )
            PtSecondaryButton(
                text = stringResource(R.string.app_action_compare),
                leadingIcon = Icons.AutoMirrored.Outlined.CompareArrows,
                enabled = uiState.exams.size >= 2,
                modifier = Modifier.weight(1f),
                onClick = { onCompare(exam.id) },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
        ) {
            PtSecondaryButton(
                text = stringResource(R.string.app_action_export_pdf),
                leadingIcon = Icons.Outlined.PictureAsPdf,
                modifier = Modifier.weight(1f),
                onClick = onExport,
            )
            PtSecondaryButton(
                text = stringResource(R.string.app_action_delete),
                leadingIcon = Icons.Outlined.Delete,
                modifier = Modifier.weight(1f),
                onClick = { showDeleteConfirm = true },
            )
        }
    }

    if (showDeleteConfirm && exam != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.t09_delete_title)) },
            text = { Text(stringResource(R.string.t09_delete_body)) },
            confirmButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_delete),
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(exam.id)
                    },
                )
            },
            dismissButton = {
                PtTextActionButton(
                    text = stringResource(R.string.app_action_cancel),
                    onClick = { showDeleteConfirm = false },
                )
            },
        )
    }
}

/**
 * T10 — Comparação Lado a Lado (Exame A vs Exame B).
 * NUNCA exibe taxa anualizada entre 2 pontos!
 */
@Composable
fun T10ExamCompareScreen(
    exams: List<PsaExam>,
    initialExamAId: String?,
    initialExamBId: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PtTheme.colors
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()

    var selectedAId by remember(exams, initialExamAId) {
        mutableStateOf(initialExamAId ?: exams.dropLast(1).lastOrNull()?.id ?: exams.firstOrNull()?.id)
    }
    var selectedBId by remember(exams, initialExamBId) {
        mutableStateOf(initialExamBId ?: exams.lastOrNull()?.id)
    }

    val examA = exams.firstOrNull { it.id == selectedAId }
    val examB = exams.firstOrNull { it.id == selectedBId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(PtTheme.spacing.base),
        verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.base),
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
                    tint = colors.onSurface,
                )
            }
            Text(
                text = stringResource(CoreUiR.string.screen_t10_compare_title),
                style = PtTheme.typography.headlineMedium,
                color = colors.onSurface,
            )
        }

        if (exams.size < 2) {
            PtCard {
                Text(
                    text = stringResource(R.string.t10_need_two_exams),
                    style = PtTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
            }
            return
        }

        // Seletores rápidos de Exame A e Exame B
        PtCard {
            Text(
                text = stringResource(R.string.t10_select_exam_a),
                style = PtTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs)) {
                exams.forEach { item ->
                    SelectableSegmentButton(
                        label = "${LocaleFormatters.formatDate(item.collectionDate, locale, PtDateStyle.SHORT_NUMERIC)} — ${formatExamPsaTotal(item, locale)}",
                        selected = item.id == selectedAId,
                        onClick = { selectedAId = item.id },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(PtTheme.spacing.md))
            Text(
                text = stringResource(R.string.t10_select_exam_b),
                style = PtTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
            Column(verticalArrangement = Arrangement.spacedBy(PtTheme.spacing.xs)) {
                exams.forEach { item ->
                    SelectableSegmentButton(
                        label = "${LocaleFormatters.formatDate(item.collectionDate, locale, PtDateStyle.SHORT_NUMERIC)} — ${formatExamPsaTotal(item, locale)}",
                        selected = item.id == selectedBId,
                        onClick = { selectedBId = item.id },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (examA != null && examB != null && examA.id != examB.id) {
            val comparison = remember(examA, examB) { ExamComparisonCalculator.compare(examA, examB) }
            val notApplicableLabel = stringResource(R.string.app_value_not_applicable)

            // Cards lado a lado
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PtTheme.spacing.sm),
            ) {
                PtCard(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.t10_earlier_label), style = PtTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Text(
                        text = LocaleFormatters.formatDate(comparison.earlierExam.collectionDate, locale, PtDateStyle.SHORT_NUMERIC),
                        style = PtTheme.typography.labelMedium,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Text(
                        text = formatExamPsaTotal(comparison.earlierExam, locale),
                        style = PtTheme.typography.metricMedium,
                        color = colors.primary,
                    )
                }
                PtCard(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.t10_later_label), style = PtTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    Text(
                        text = LocaleFormatters.formatDate(comparison.laterExam.collectionDate, locale, PtDateStyle.SHORT_NUMERIC),
                        style = PtTheme.typography.labelMedium,
                        color = colors.onSurface,
                    )
                    Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                    Text(
                        text = formatExamPsaTotal(comparison.laterExam, locale),
                        style = PtTheme.typography.metricMedium,
                        color = colors.primary,
                    )
                }
            }

            if (comparison.methodOrLabChanged) {
                PtClinicalBanner(
                    variant = PtBannerVariant.CAUTION,
                    title = stringResource(R.string.t10_lab_changed_title),
                    description = stringResource(CoreUiR.string.clinical_pre_lab_or_assay_changed),
                )
            }

            // Resultado da comparação (SOMENTE intervalo, delta absoluto e delta % — SEM taxa anualizada!)
            PtCard(variant = PtCardVariant.ELEVATED_HIGH) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.t10_direct_comparison_title),
                        style = PtTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    PtDataOriginBadge(
                        origin = PtDataOrigin.CALCULATED,
                        label = stringResource(CoreUiR.string.badge_calculated),
                    )
                }
                Spacer(modifier = Modifier.height(PtTheme.spacing.sm))
                Text(
                    text = stringResource(
                        R.string.t10_interval_value,
                        comparison.intervalDays,
                        LocaleFormatters.formatPsaValue(comparison.intervalMonthsApprox, locale, 1),
                    ),
                    style = PtTheme.typography.bodyLarge,
                    color = colors.onSurface,
                )
                Text(
                    text = stringResource(
                        R.string.t10_delta_abs_value,
                        comparison.deltaAbsoluteNgMl?.let {
                            "${LocaleFormatters.formatSignedPsaDelta(it, locale, 2)} ng/mL"
                        } ?: notApplicableLabel,
                    ),
                    style = PtTheme.typography.metricMedium,
                    color = colors.secondary,
                )
                Text(
                    text = stringResource(
                        R.string.t10_delta_pct_value,
                        if (comparison.deltaPercent != null) {
                            "${LocaleFormatters.formatSignedPsaDelta(comparison.deltaPercent, locale, 1)}%"
                        } else {
                            notApplicableLabel
                        },
                    ),
                    style = PtTheme.typography.bodyLarge,
                    color = colors.onSurface,
                )
                comparison.deltaPercentGuardReason?.let { reason ->
                    val reasonResId = when (reason) {
                        DeltaPercentGuardReason.UNDETECTABLE_EXAM -> R.string.t10_guard_undetectable
                        DeltaPercentGuardReason.MISSING_NUMERIC_VALUE -> R.string.t10_guard_missing_numeric
                        DeltaPercentGuardReason.ZERO_BASELINE -> R.string.t10_guard_zero_baseline
                    }
                    Text(
                        text = stringResource(reasonResId),
                        style = PtTheme.typography.bodySmall,
                        color = colors.caution,
                    )
                }
                Spacer(modifier = Modifier.height(PtTheme.spacing.xs))
                Text(
                    text = stringResource(R.string.t10_methodology_note),
                    style = PtTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            PtClinicalBanner(
                variant = PtBannerVariant.INFO,
                title = stringResource(R.string.t10_select_two_different_title),
                description = stringResource(R.string.t10_select_two_different_body),
            )
        }
    }
}
