package com.prostatetracker.core.model.validation

import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.personal.PersonalAttentionEvaluator
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * Códigos estruturados de erro de validação de domínio.
 * Independentes de idioma (mapeados na camada de UI para strings PT-BR / EN).
 */
enum class ValidationErrorCode {
    REQUIRED_VALUE,
    INVALID_NUMBER_FORMAT,
    NON_FINITE_NUMBER,
    NEGATIVE_VALUE,
    NON_POSITIVE_VALUE,
    EXCESSIVE_PRECISION,
    PSA_FREE_EXCEEDS_TOTAL,
    REQUIRED_DATE,
    INVALID_DATE_FORMAT,
    FUTURE_DATE,
    DATE_BEFORE_1900,
    RESOLVED_BEFORE_EVENT,
    INCOMPLETE_DIMENSIONS,
    PIRADS_OUT_OF_RANGE,
    TEXT_TOO_LONG,
    MISSING_IDENTIFIER,
}

/**
 * Resultado genérico de validação de entrada de domínio.
 */
sealed interface ValidationResult<out T> {
    data class Valid<T>(val value: T) : ValidationResult<T>
    data class Invalid(
        val code: ValidationErrorCode,
        val details: String? = null,
    ) : ValidationResult<Nothing>
}

data class ValidatedPsaTotal(
    val psaTotalOriginal: BigDecimal?,
    val psaTotalNgMl: BigDecimal?,
    val isUndetectable: Boolean,
    val detectionLimitNgMl: BigDecimal?,
)

data class ValidatedPsaFree(
    val psaFreeOriginal: BigDecimal?,
    val psaFreeNgMl: BigDecimal?,
)

data class ValidatedProstateDimensions(
    val lengthCm: BigDecimal?,
    val widthCm: BigDecimal?,
    val heightCm: BigDecimal?,
    val calculatedEllipsoidCc: BigDecimal?,
    val volumeDivergenceWarning: Boolean,
)

data class ImportedExamValidationResult(
    val isValid: Boolean,
    val errors: List<ValidationErrorCode> = emptyList(),
)

data class ImportedProfileValidationResult(
    val isValid: Boolean,
    val errors: List<ValidationErrorCode> = emptyList(),
)

/**
 * Validador central de domínio reutilizável em UI, ViewModel, Repositório e Sync/Restauração.
 *
 * Princípios:
 * - Usa exclusivamente `BigDecimal` e `LocalDate` (zero `Float`/`Double`).
 * - Campo vazio nunca é convertido silenciosamente em zero (`0`).
 * - Inconsistências clínicas (ex.: `PSA livre > PSA total`) são rejeitadas explicitamente sem autocorreção silenciosa.
 * - Preserva Unicode/acentos em campos textuais com limite máximo determinístico.
 */
object DomainInputValidator {

    const val MAX_DECIMAL_PLACES = 4
    const val MIN_VALID_YEAR = 1900
    const val DEFAULT_MAX_NOTES_LENGTH = 2_000
    const val DEFAULT_MAX_NAME_LENGTH = 160

    /** Coeficiente clássico do elipsoide prolato (pi / 6 ≈ 0.52) utilizado em ultrassom e RM de próstata. */
    private val ELLIPSOID_FACTOR = BigDecimal("0.52")

    /** Limiar relativo (20%) acima do qual se emite aviso não-destrutivo de divergência entre volume informado e elipsoide. */
    private val VOLUME_DIVERGENCE_WARNING_RATIO = BigDecimal("0.20")

    private val NON_FINITE_TOKENS = setOf(
        "nan",
        "+nan",
        "-nan",
        "infinity",
        "+infinity",
        "-infinity",
        "inf",
        "+inf",
        "-inf",
    )

    private val DECIMAL_PATTERN = Regex("^-?\\d+([.,]\\d+)?$")

    /**
     * Valida PSA total e limite de detecção (para exames indetectáveis).
     * Rejeita negativo, não-finito, texto e vazio (vazio != zero quando não indetectável).
     */
    fun validatePsaTotal(
        raw: String?,
        isUndetectable: Boolean,
        detectionLimitRaw: String?,
        unit: PsaUnit,
        @Suppress("UNUSED_PARAMETER") locale: Locale = Locale.getDefault(),
    ): ValidationResult<ValidatedPsaTotal> {
        if (isUndetectable) {
            val detectionLimit = if (detectionLimitRaw.isNullOrBlank()) {
                null
            } else {
                when (val parsedLimit = parseDecimal(detectionLimitRaw)) {
                    is ValidationResult.Invalid -> return parsedLimit
                    is ValidationResult.Valid -> {
                        if (parsedLimit.value.compareTo(BigDecimal.ZERO) <= 0) {
                            return ValidationResult.Invalid(ValidationErrorCode.NON_POSITIVE_VALUE)
                        }
                        PersonalAttentionEvaluator.convertToNgMl(parsedLimit.value, unit)
                    }
                }
            }
            return ValidationResult.Valid(
                ValidatedPsaTotal(
                    psaTotalOriginal = null,
                    psaTotalNgMl = null,
                    isUndetectable = true,
                    detectionLimitNgMl = detectionLimit,
                ),
            )
        }

        if (raw.isNullOrBlank()) {
            return ValidationResult.Invalid(ValidationErrorCode.REQUIRED_VALUE)
        }

        return when (val parsed = parseDecimal(raw)) {
            is ValidationResult.Invalid -> parsed
            is ValidationResult.Valid -> {
                if (parsed.value.compareTo(BigDecimal.ZERO) < 0) {
                    ValidationResult.Invalid(ValidationErrorCode.NEGATIVE_VALUE)
                } else {
                    val ngMl = PersonalAttentionEvaluator.convertToNgMl(parsed.value, unit)
                    ValidationResult.Valid(
                        ValidatedPsaTotal(
                            psaTotalOriginal = parsed.value,
                            psaTotalNgMl = ngMl,
                            isUndetectable = false,
                            detectionLimitNgMl = null,
                        ),
                    )
                }
            }
        }
    }

    /**
     * Valida PSA livre (campo opcional).
     * Rejeita negativo, não-finito, texto e `psaFree > psaTotal` sem corrigir silenciosamente.
     */
    fun validatePsaFree(
        raw: String?,
        psaTotalNgMl: BigDecimal?,
        unit: PsaUnit,
        @Suppress("UNUSED_PARAMETER") locale: Locale = Locale.getDefault(),
    ): ValidationResult<ValidatedPsaFree> {
        if (raw.isNullOrBlank()) {
            return ValidationResult.Valid(ValidatedPsaFree(psaFreeOriginal = null, psaFreeNgMl = null))
        }

        return when (val parsed = parseDecimal(raw)) {
            is ValidationResult.Invalid -> parsed
            is ValidationResult.Valid -> {
                if (parsed.value.compareTo(BigDecimal.ZERO) < 0) {
                    return ValidationResult.Invalid(ValidationErrorCode.NEGATIVE_VALUE)
                }
                val freeNgMl = PersonalAttentionEvaluator.convertToNgMl(parsed.value, unit)
                if (psaTotalNgMl != null && freeNgMl.compareTo(psaTotalNgMl) > 0) {
                    return ValidationResult.Invalid(ValidationErrorCode.PSA_FREE_EXCEEDS_TOTAL)
                }
                ValidationResult.Valid(
                    ValidatedPsaFree(
                        psaFreeOriginal = parsed.value,
                        psaFreeNgMl = freeNgMl,
                    ),
                )
            }
        }
    }

    /**
     * Valida a data de coleta do exame. Rejeita nula, futura e anterior a 1900.
     */
    fun validateCollectionDate(
        date: LocalDate?,
        today: LocalDate = LocalDate.now(),
    ): ValidationResult<LocalDate> {
        if (date == null) {
            return ValidationResult.Invalid(ValidationErrorCode.REQUIRED_DATE)
        }
        if (date.isAfter(today)) {
            return ValidationResult.Invalid(ValidationErrorCode.FUTURE_DATE)
        }
        if (date.year < MIN_VALID_YEAR) {
            return ValidationResult.Invalid(ValidationErrorCode.DATE_BEFORE_1900)
        }
        return ValidationResult.Valid(date)
    }

    /**
     * Valida a data de nascimento do paciente. Rejeita nula, futura e ano < 1900.
     */
    fun validateBirthDate(
        date: LocalDate?,
        today: LocalDate = LocalDate.now(),
    ): ValidationResult<LocalDate> {
        if (date == null) {
            return ValidationResult.Invalid(ValidationErrorCode.REQUIRED_DATE)
        }
        if (date.isAfter(today)) {
            return ValidationResult.Invalid(ValidationErrorCode.FUTURE_DATE)
        }
        if (date.year < MIN_VALID_YEAR) {
            return ValidationResult.Invalid(ValidationErrorCode.DATE_BEFORE_1900)
        }
        return ValidationResult.Valid(date)
    }

    /**
     * Valida volume prostático em cc/mL (opcional: vazio = `null`, nunca zero; se informado, deve ser `> 0`).
     */
    fun validateProstateVolume(
        raw: String?,
        @Suppress("UNUSED_PARAMETER") locale: Locale = Locale.getDefault(),
    ): ValidationResult<BigDecimal?> {
        if (raw.isNullOrBlank()) {
            return ValidationResult.Valid(null)
        }

        return when (val parsed = parseDecimal(raw)) {
            is ValidationResult.Invalid -> parsed
            is ValidationResult.Valid -> {
                if (parsed.value.compareTo(BigDecimal.ZERO) <= 0) {
                    ValidationResult.Invalid(ValidationErrorCode.NON_POSITIVE_VALUE)
                } else {
                    ValidationResult.Valid(parsed.value)
                }
            }
        }
    }

    /**
     * Valida dimensões prostáticas (comprimento, largura e altura em cm).
     * - Todas devem ser `> 0` se preenchidas.
     * - Se volume informado divergir mais de 20% do elipsoide (`L * W * H * 0.52`),
     *   retorna `volumeDivergenceWarning = true` de forma não-destrutiva (sem substituir o volume informado).
     */
    fun validateProstateDimensions(
        lRaw: String?,
        wRaw: String?,
        hRaw: String?,
        volumeInformedCc: BigDecimal?,
        @Suppress("UNUSED_PARAMETER") locale: Locale = Locale.getDefault(),
    ): ValidationResult<ValidatedProstateDimensions> {
        val lBlank = lRaw.isNullOrBlank()
        val wBlank = wRaw.isNullOrBlank()
        val hBlank = hRaw.isNullOrBlank()

        if (lBlank && wBlank && hBlank) {
            return ValidationResult.Valid(
                ValidatedProstateDimensions(
                    lengthCm = null,
                    widthCm = null,
                    heightCm = null,
                    calculatedEllipsoidCc = null,
                    volumeDivergenceWarning = false,
                ),
            )
        }

        // Valida primeiro quaisquer valores efetivamente preenchidos para reportar erro específico
        val parsedL = if (!lBlank) parsePositiveDimension(lRaw!!) else null
        if (parsedL is ValidationResult.Invalid) return parsedL
        val parsedW = if (!wBlank) parsePositiveDimension(wRaw!!) else null
        if (parsedW is ValidationResult.Invalid) return parsedW
        val parsedH = if (!hBlank) parsePositiveDimension(hRaw!!) else null
        if (parsedH is ValidationResult.Invalid) return parsedH

        if (lBlank || wBlank || hBlank) {
            return ValidationResult.Invalid(ValidationErrorCode.INCOMPLETE_DIMENSIONS)
        }

        val l = (parsedL as ValidationResult.Valid).value
        val w = (parsedW as ValidationResult.Valid).value
        val h = (parsedH as ValidationResult.Valid).value

        val ellipsoidCc = l.multiply(w)
            .multiply(h)
            .multiply(ELLIPSOID_FACTOR)
            .setScale(2, RoundingMode.HALF_UP)

        val divergenceWarning = if (volumeInformedCc != null &&
            volumeInformedCc.compareTo(BigDecimal.ZERO) > 0 &&
            ellipsoidCc.compareTo(BigDecimal.ZERO) > 0
        ) {
            val relativeDiff = volumeInformedCc.subtract(ellipsoidCc)
                .abs()
                .divide(ellipsoidCc, 4, RoundingMode.HALF_UP)
            relativeDiff.compareTo(VOLUME_DIVERGENCE_WARNING_RATIO) > 0
        } else {
            false
        }

        return ValidationResult.Valid(
            ValidatedProstateDimensions(
                lengthCm = l,
                widthCm = w,
                heightCm = h,
                calculatedEllipsoidCc = ellipsoidCc,
                volumeDivergenceWarning = divergenceWarning,
            ),
        )
    }

    /**
     * Valida escore PI-RADS v2.1: exclusivamente `null` ou `1..5`.
     */
    fun validatePirads(score: Int?): ValidationResult<Int?> {
        if (score == null) {
            return ValidationResult.Valid(null)
        }
        return if (score in 1..5) {
            ValidationResult.Valid(score)
        } else {
            ValidationResult.Invalid(ValidationErrorCode.PIRADS_OUT_OF_RANGE)
        }
    }

    /**
     * Valida campo textual livre preservando acentos e caracteres Unicode dentro do limite máximo.
     */
    fun validateTextField(
        text: String?,
        maxLength: Int,
    ): ValidationResult<String?> {
        require(maxLength > 0) { "maxLength must be positive" }
        if (text == null) {
            return ValidationResult.Valid(null)
        }
        return if (text.length > maxLength) {
            ValidationResult.Invalid(ValidationErrorCode.TEXT_TOO_LONG)
        } else {
            ValidationResult.Valid(text)
        }
    }

    /**
     * Valida um registro de exame recebido de sincronização/restauração antes de entrar no domínio local.
     */
    fun validateImportedExamRecord(
        id: String,
        patientId: String,
        collectionDateIso: String,
        originalUnitName: String,
        isUndetectable: Boolean,
        detectionLimitNgMl: String?,
        psaTotalOriginal: String?,
        psaTotalNgMl: String?,
        psaFreeOriginal: String?,
        psaFreeNgMl: String?,
        psaFreeUnitName: String? = null,
        notes: String? = null,
        today: LocalDate = LocalDate.now(),
        maxFutureDaysTolerance: Long = 1L,
    ): ImportedExamValidationResult {
        val errors = mutableListOf<ValidationErrorCode>()

        if (id.isBlank() || patientId.isBlank()) {
            errors.add(ValidationErrorCode.MISSING_IDENTIFIER)
        }

        val parsedDate = try {
            LocalDate.parse(collectionDateIso)
        } catch (_: DateTimeParseException) {
            errors.add(ValidationErrorCode.INVALID_DATE_FORMAT)
            null
        }
        if (parsedDate != null) {
            val dateResult = validateCollectionDate(
                date = parsedDate,
                today = today.plusDays(maxFutureDaysTolerance.coerceAtLeast(0L)),
            )
            if (dateResult is ValidationResult.Invalid) {
                errors.add(dateResult.code)
            }
        }

        val unit = runCatching { PsaUnit.valueOf(originalUnitName) }.getOrDefault(PsaUnit.NG_ML)
        val freeUnit = psaFreeUnitName?.let { name -> runCatching { PsaUnit.valueOf(name) }.getOrNull() } ?: unit

        val effectiveTotalNgMl: BigDecimal? = if (isUndetectable) {
            if (!detectionLimitNgMl.isNullOrBlank()) {
                when (val limitParsed = parseDecimal(detectionLimitNgMl, enforceMaxPrecision = false)) {
                    is ValidationResult.Invalid -> errors.add(limitParsed.code)
                    is ValidationResult.Valid -> {
                        if (limitParsed.value.compareTo(BigDecimal.ZERO) <= 0) {
                            errors.add(ValidationErrorCode.NON_POSITIVE_VALUE)
                        }
                    }
                }
            }
            null
        } else {
            val totalOrig = if (!psaTotalOriginal.isNullOrBlank()) {
                when (val p = parseDecimal(psaTotalOriginal, enforceMaxPrecision = false)) {
                    is ValidationResult.Invalid -> {
                        errors.add(p.code)
                        null
                    }
                    is ValidationResult.Valid -> {
                        if (p.value.compareTo(BigDecimal.ZERO) < 0) {
                            errors.add(ValidationErrorCode.NEGATIVE_VALUE)
                            null
                        } else {
                            p.value
                        }
                    }
                }
            } else {
                null
            }

            val totalNg = if (!psaTotalNgMl.isNullOrBlank()) {
                when (val p = parseDecimal(psaTotalNgMl, enforceMaxPrecision = false)) {
                    is ValidationResult.Invalid -> {
                        errors.add(p.code)
                        null
                    }
                    is ValidationResult.Valid -> {
                        if (p.value.compareTo(BigDecimal.ZERO) < 0) {
                            errors.add(ValidationErrorCode.NEGATIVE_VALUE)
                            null
                        } else {
                            p.value
                        }
                    }
                }
            } else {
                null
            }

            if (totalOrig == null && totalNg == null && errors.none {
                    it == ValidationErrorCode.NEGATIVE_VALUE ||
                        it == ValidationErrorCode.INVALID_NUMBER_FORMAT ||
                        it == ValidationErrorCode.NON_FINITE_NUMBER
                }
            ) {
                errors.add(ValidationErrorCode.REQUIRED_VALUE)
            }

            totalNg ?: totalOrig?.let { PersonalAttentionEvaluator.convertToNgMl(it, unit) }
        }

        val freeOrig = if (!psaFreeOriginal.isNullOrBlank()) {
            when (val p = parseDecimal(psaFreeOriginal, enforceMaxPrecision = false)) {
                is ValidationResult.Invalid -> {
                    errors.add(p.code)
                    null
                }
                is ValidationResult.Valid -> {
                    if (p.value.compareTo(BigDecimal.ZERO) < 0) {
                        errors.add(ValidationErrorCode.NEGATIVE_VALUE)
                        null
                    } else {
                        p.value
                    }
                }
            }
        } else {
            null
        }

        val freeNg = if (!psaFreeNgMl.isNullOrBlank()) {
            when (val p = parseDecimal(psaFreeNgMl, enforceMaxPrecision = false)) {
                is ValidationResult.Invalid -> {
                    errors.add(p.code)
                    null
                }
                is ValidationResult.Valid -> {
                    if (p.value.compareTo(BigDecimal.ZERO) < 0) {
                        errors.add(ValidationErrorCode.NEGATIVE_VALUE)
                        null
                    } else {
                        p.value
                    }
                }
            }
        } else {
            null
        }

        val effectiveFreeNgMl = freeNg ?: freeOrig?.let { PersonalAttentionEvaluator.convertToNgMl(it, freeUnit) }
        if (effectiveFreeNgMl != null && effectiveTotalNgMl != null &&
            effectiveFreeNgMl.compareTo(effectiveTotalNgMl) > 0
        ) {
            errors.add(ValidationErrorCode.PSA_FREE_EXCEEDS_TOTAL)
        }

        val notesResult = validateTextField(notes, DEFAULT_MAX_NOTES_LENGTH)
        if (notesResult is ValidationResult.Invalid) {
            errors.add(notesResult.code)
        }

        return ImportedExamValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.distinct(),
        )
    }

    /**
     * Valida um registro de perfil do paciente recebido de sincronização/restauração antes de aplicar no banco local.
     */
    fun validateImportedProfileRecord(
        id: String,
        birthDateIso: String,
        displayName: String? = null,
        today: LocalDate = LocalDate.now(),
        maxFutureDaysTolerance: Long = 1L,
    ): ImportedProfileValidationResult {
        val errors = mutableListOf<ValidationErrorCode>()

        if (id.isBlank()) {
            errors.add(ValidationErrorCode.MISSING_IDENTIFIER)
        }

        val parsedBirthDate = try {
            LocalDate.parse(birthDateIso)
        } catch (_: DateTimeParseException) {
            errors.add(ValidationErrorCode.INVALID_DATE_FORMAT)
            null
        }
        if (parsedBirthDate != null) {
            val birthResult = validateBirthDate(
                date = parsedBirthDate,
                today = today.plusDays(maxFutureDaysTolerance.coerceAtLeast(0L)),
            )
            if (birthResult is ValidationResult.Invalid) {
                errors.add(birthResult.code)
            }
        }

        val nameResult = validateTextField(displayName, DEFAULT_MAX_NAME_LENGTH)
        if (nameResult is ValidationResult.Invalid) {
            errors.add(nameResult.code)
        }

        return ImportedProfileValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.distinct(),
        )
    }

    /**
     * Valida a data opcional de resolução clínica de uma interferência pré-analítica (D7):
     * - `null` é válido (significa não informada/não resolvida; jamais presumir resolução).
     * - Não pode ser futura (`> today`).
     * - Não pode ser anterior à data do evento (`resolvedDate < eventDate`), quando `eventDate` existir.
     */
    fun validateInterferenceResolutionDate(
        eventDate: LocalDate?,
        resolvedDate: LocalDate?,
        today: LocalDate = LocalDate.now(),
    ): ValidationResult<LocalDate?> {
        if (resolvedDate == null) return ValidationResult.Valid(null)
        if (resolvedDate.isAfter(today)) {
            return ValidationResult.Invalid(ValidationErrorCode.FUTURE_DATE)
        }
        if (eventDate != null && resolvedDate.isBefore(eventDate)) {
            return ValidationResult.Invalid(ValidationErrorCode.RESOLVED_BEFORE_EVENT)
        }
        return ValidationResult.Valid(resolvedDate)
    }

    private fun parsePositiveDimension(raw: String): ValidationResult<BigDecimal> {
        return when (val parsed = parseDecimal(raw)) {
            is ValidationResult.Invalid -> parsed
            is ValidationResult.Valid -> {
                if (parsed.value.compareTo(BigDecimal.ZERO) <= 0) {
                    ValidationResult.Invalid(ValidationErrorCode.NON_POSITIVE_VALUE)
                } else {
                    parsed
                }
            }
        }
    }

    private fun parseDecimal(
        raw: String,
        enforceMaxPrecision: Boolean = true,
    ): ValidationResult<BigDecimal> {
        if (raw.isEmpty() || raw.isBlank()) {
            return ValidationResult.Invalid(ValidationErrorCode.REQUIRED_VALUE)
        }
        if (raw.any { it.isWhitespace() }) {
            return ValidationResult.Invalid(ValidationErrorCode.INVALID_NUMBER_FORMAT)
        }
        if (raw.lowercase(Locale.ROOT) in NON_FINITE_TOKENS) {
            return ValidationResult.Invalid(ValidationErrorCode.NON_FINITE_NUMBER)
        }
        if (!DECIMAL_PATTERN.matches(raw)) {
            return ValidationResult.Invalid(ValidationErrorCode.INVALID_NUMBER_FORMAT)
        }

        val normalized = raw.replace(',', '.')
        val parsed = try {
            BigDecimal(normalized)
        } catch (_: NumberFormatException) {
            return ValidationResult.Invalid(ValidationErrorCode.INVALID_NUMBER_FORMAT)
        }

        if (enforceMaxPrecision) {
            val dotIndex = normalized.indexOf('.')
            if (dotIndex >= 0 && (normalized.length - dotIndex - 1) > MAX_DECIMAL_PLACES) {
                return ValidationResult.Invalid(ValidationErrorCode.EXCESSIVE_PRECISION)
            }
        }

        return ValidationResult.Valid(parsed)
    }
}
