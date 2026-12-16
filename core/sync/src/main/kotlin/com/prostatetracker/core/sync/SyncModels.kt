package com.prostatetracker.core.sync

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.prostatetracker.core.security.SecurePreferencesStore
import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.ClinicalConditionEntity
import com.prostatetracker.core.database.entity.ComplementaryExamEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.MedicationRecordEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PreAnalyticalInterferenceEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.database.entity.SyncConflictLogEntity
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.agenda.AgendaCompletionOutcome
import com.prostatetracker.core.model.agenda.AgendaEventCategory
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import com.prostatetracker.core.model.agenda.VersionVector
import com.prostatetracker.core.model.validation.DomainInputValidator
import com.prostatetracker.core.model.validation.ImportedExamValidationResult
import com.prostatetracker.core.model.validation.ImportedProfileValidationResult
import com.prostatetracker.core.model.validation.ValidationErrorCode
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.coroutines.resume

/**
 * Estados oficiais do motor de sincronização E2EE (`sincronizacao-google.md` §4.2).
 */
enum class SyncStatus {
    DISABLED,
    IDLE_SYNCED,
    SYNCING,
    OFFLINE_PENDING,
    ERROR_TRANSIENT,
    ERROR_AUTH_REQUIRED,
    ERROR_PERMANENT,
    CONFLICT_PENDING,
}

/**
 * Estado de autorização OAuth 2.0 com escopo exclusivo `drive.appdata`.
 * Nunca expõe o `accessToken` em `toString()`.
 */
sealed interface DriveAuthState {
    data object NotConfigured : DriveAuthState

    data class Unauthorized(val reason: String? = null) : DriveAuthState

    data class ResolutionRequired(val pendingIntent: PendingIntent?) : DriveAuthState {
        override fun toString(): String = "ResolutionRequired(hasPendingIntent=${pendingIntent != null})"
    }

    data class Authorized(
        val accessToken: String,
        val accountHash: String? = null,
    ) : DriveAuthState {
        override fun toString(): String = "Authorized(token=***, hasAccountHash=${accountHash != null})"
    }
}

/**
 * Metadado de arquivo armazenado no `appDataFolder` da Google Drive REST API v3.
 * Nomes são 100% opacos (zero PHI/PII).
 */
@Serializable
data class DriveAppDataFile(
    val id: String,
    val name: String,
    val modifiedTime: String? = null,
)

/**
 * Envelope criptográfico serializado para os blobs `.enc` no `appDataFolder`.
 * O campo `fileRole` NÃO é lido do envelope para construir o AAD de verificação:
 * o chamador sempre injeta o `fileRole` esperado, impedindo ataques de substituição de arquivo.
 */
@Serializable
data class EncryptedVaultEnvelope(
    val formatVersion: Int = 1,
    val profileUuid: String,
    val keyVersion: Int = 1,
    val uploadTimestamp: Long,
    val ivBase64: String,
    val ciphertextBase64: String,
) {
    override fun toString(): String =
        "EncryptedVaultEnvelope(formatVersion=$formatVersion, keyVersion=$keyVersion, ts=$uploadTimestamp)"
}

/**
 * Manifesto central cifrado (`sync_manifest.json.enc`) que aponta para o snapshot ativo.
 * Atualizado somente na fase Commit-Last após HTTP 200 do snapshot Write-Ahead (`TC-059`).
 */
@Serializable
data class SyncManifest(
    val formatVersion: Int = 1,
    val schemaVersion: Int = 1,
    val keyVersion: Int = 1,
    val profileUuid: String,
    val manifestRevision: Long,
    val snapshotFileId: String,
    val snapshotFileName: String,
    val snapshotSha256: String,
    val snapshotUploadTimestamp: Long,
    val updatedAt: Long,
    val deviceId: String,
    val obsoleteFileIds: List<String> = emptyList(),
) {
    override fun toString(): String =
        "SyncManifest(rev=$manifestRevision, snapshotFileName=$snapshotFileName, schema=$schemaVersion)"
}

/**
 * Registro serializável do perfil do paciente (sem vazar PHI em `toString()`).
 */
@Serializable
data class SyncPatientProfileRecord(
    val id: String,
    val displayName: String? = null,
    val birthDateIso: String,
    val guidelineProfile: String = GuidelineProfile.BR_CONJUNTAS_2026.name,
    val familyHistoryFirstDegree: String = "NONE",
    val familyHistoryMinAgeAtDx: Int? = null,
    val hereditaryMutationsJson: String = "[]",
    val highPolygenicRiskScore: Boolean? = null,
    val ancestryRiskFactor: String = "NOT_DECLARED",
    val hasLuts: Boolean? = null,
    val hasVisibleHematuria: Boolean? = null,
    val hasSuspiciousDre: Boolean? = null,
    val hasPriorNegativeBiopsy: Boolean = false,
    val uses5AriStatus: Boolean? = null,
    val hasPriorProstateCancerDiagnosis: Boolean = false,
    val onActiveSurveillance: Boolean = false,
    val hasPriorRadicalProstatectomy: Boolean = false,
    val hasPriorProstateRadiotherapy: Boolean = false,
    val onAndrogenDeprivationTherapy: Boolean = false,
    val priorCancerDiagnosisDateIso: String? = null,
    val lgpdConsentVersion: String = "1.0.0",
    val lgpdConsentAcceptedAt: Long = 0L,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
) {
    override fun toString(): String = "SyncPatientProfileRecord(id=***)"

    fun validateForImport(today: LocalDate = LocalDate.now()): ImportedProfileValidationResult {
        val base = DomainInputValidator.validateImportedProfileRecord(
            id = id,
            birthDateIso = birthDateIso,
            displayName = displayName,
            today = today,
        )
        val extraErrors = mutableListOf<ValidationErrorCode>()
        if (!priorCancerDiagnosisDateIso.isNullOrBlank()) {
            val parsedPrior = runCatching { LocalDate.parse(priorCancerDiagnosisDateIso) }.getOrNull()
            if (parsedPrior == null) {
                extraErrors.add(ValidationErrorCode.INVALID_DATE_FORMAT)
            } else if (parsedPrior.isAfter(today.plusDays(1))) {
                extraErrors.add(ValidationErrorCode.FUTURE_DATE)
            }
        }
        val allErrors = (base.errors + extraErrors).distinct()
        return ImportedProfileValidationResult(
            isValid = allErrors.isEmpty(),
            errors = allErrors,
        )
    }

    fun toEntity(): PatientProfileEntity = PatientProfileEntity(
        id = id,
        displayName = displayName,
        birthDate = LocalDate.parse(birthDateIso),
        guidelineProfile = runCatching { GuidelineProfile.valueOf(guidelineProfile) }
            .getOrDefault(GuidelineProfile.BR_CONJUNTAS_2026),
        familyHistoryFirstDegree = familyHistoryFirstDegree,
        familyHistoryMinAgeAtDx = familyHistoryMinAgeAtDx,
        hereditaryMutationsJson = hereditaryMutationsJson,
        highPolygenicRiskScore = highPolygenicRiskScore,
        ancestryRiskFactor = ancestryRiskFactor,
        hasLuts = hasLuts,
        hasVisibleHematuria = hasVisibleHematuria,
        hasSuspiciousDre = hasSuspiciousDre,
        hasPriorNegativeBiopsy = hasPriorNegativeBiopsy,
        uses5AriStatus = uses5AriStatus,
        hasPriorProstateCancerDiagnosis = hasPriorProstateCancerDiagnosis,
        onActiveSurveillance = onActiveSurveillance,
        hasPriorRadicalProstatectomy = hasPriorRadicalProstatectomy,
        hasPriorProstateRadiotherapy = hasPriorProstateRadiotherapy,
        onAndrogenDeprivationTherapy = onAndrogenDeprivationTherapy,
        priorCancerDiagnosisDate = priorCancerDiagnosisDateIso?.let { LocalDate.parse(it) },
        lgpdConsentVersion = lgpdConsentVersion,
        lgpdConsentAcceptedAt = lgpdConsentAcceptedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
    )
}

/**
 * Registro serializável de exame de PSA preservando precisão exata de `BigDecimal` como String.
 */
@Serializable
data class SyncPsaExamRecord(
    val id: String,
    val patientId: String,
    val laboratoryId: String? = null,
    val collectionDateIso: String,
    val originalUnit: String = PsaUnit.NG_ML.name,
    val isUndetectable: Boolean = false,
    val detectionLimitNgMl: String? = null,
    val psaTotalOriginal: String? = null,
    val psaTotalNgMl: String? = null,
    val psaFreeOriginal: String? = null,
    val psaFreeNgMl: String? = null,
    val psaFreeUnit: String? = null,
    val assayMethodSnapshot: String = "UNKNOWN",
    val calibrationStandard: String = CalibrationStandard.UNKNOWN.name,
    val labRefRangeMinNgMl: String? = null,
    val labRefRangeMaxNgMl: String? = null,
    val labProtocolCode: String? = null,
    val clinicalEventTag: String? = null,
    val notes: String? = null,
    val attachmentRefId: String? = null,
    val attachmentSha256: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
) {
    override fun toString(): String = "SyncPsaExamRecord(id=***)"

    fun validateForImport(today: LocalDate = LocalDate.now()): ImportedExamValidationResult =
        DomainInputValidator.validateImportedExamRecord(
            id = id,
            patientId = patientId,
            collectionDateIso = collectionDateIso,
            originalUnitName = originalUnit,
            isUndetectable = isUndetectable,
            detectionLimitNgMl = detectionLimitNgMl,
            psaTotalOriginal = psaTotalOriginal,
            psaTotalNgMl = psaTotalNgMl,
            psaFreeOriginal = psaFreeOriginal,
            psaFreeNgMl = psaFreeNgMl,
            psaFreeUnitName = psaFreeUnit,
            notes = notes,
            today = today,
        )

    fun toEntity(): PsaExamEntity = PsaExamEntity(
        id = id,
        patientId = patientId,
        laboratoryId = laboratoryId,
        collectionDate = LocalDate.parse(collectionDateIso),
        originalUnit = runCatching { PsaUnit.valueOf(originalUnit) }.getOrDefault(PsaUnit.NG_ML),
        isUndetectable = isUndetectable,
        detectionLimitNgMl = detectionLimitNgMl?.let(::BigDecimal),
        psaTotalOriginal = psaTotalOriginal?.let(::BigDecimal),
        psaTotalNgMl = psaTotalNgMl?.let(::BigDecimal),
        psaFreeOriginal = psaFreeOriginal?.let(::BigDecimal),
        psaFreeNgMl = psaFreeNgMl?.let(::BigDecimal),
        psaFreeUnit = psaFreeUnit?.let { unit -> runCatching { PsaUnit.valueOf(unit) }.getOrNull() },
        assayMethodSnapshot = assayMethodSnapshot,
        calibrationStandard = runCatching { CalibrationStandard.valueOf(calibrationStandard) }
            .getOrDefault(CalibrationStandard.UNKNOWN),
        labRefRangeMinNgMl = labRefRangeMinNgMl?.let(::BigDecimal),
        labRefRangeMaxNgMl = labRefRangeMaxNgMl?.let(::BigDecimal),
        labProtocolCode = labProtocolCode,
        clinicalEventTag = clinicalEventTag,
        notes = notes,
        attachmentRefId = attachmentRefId,
        attachmentSha256 = attachmentSha256,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
    )
}

fun PatientProfileEntity.toSyncRecord(): SyncPatientProfileRecord = SyncPatientProfileRecord(
    id = id,
    displayName = displayName,
    birthDateIso = birthDate.toString(),
    guidelineProfile = guidelineProfile.name,
    familyHistoryFirstDegree = familyHistoryFirstDegree,
    familyHistoryMinAgeAtDx = familyHistoryMinAgeAtDx,
    hereditaryMutationsJson = hereditaryMutationsJson,
    highPolygenicRiskScore = highPolygenicRiskScore,
    ancestryRiskFactor = ancestryRiskFactor,
    hasLuts = hasLuts,
    hasVisibleHematuria = hasVisibleHematuria,
    hasSuspiciousDre = hasSuspiciousDre,
    hasPriorNegativeBiopsy = hasPriorNegativeBiopsy,
    uses5AriStatus = uses5AriStatus,
    hasPriorProstateCancerDiagnosis = hasPriorProstateCancerDiagnosis,
    onActiveSurveillance = onActiveSurveillance,
    hasPriorRadicalProstatectomy = hasPriorRadicalProstatectomy,
    hasPriorProstateRadiotherapy = hasPriorProstateRadiotherapy,
    onAndrogenDeprivationTherapy = onAndrogenDeprivationTherapy,
    priorCancerDiagnosisDateIso = priorCancerDiagnosisDate?.toString(),
    lgpdConsentVersion = lgpdConsentVersion,
    lgpdConsentAcceptedAt = lgpdConsentAcceptedAt,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
)

fun PsaExamEntity.toSyncRecord(): SyncPsaExamRecord = SyncPsaExamRecord(
    id = id,
    patientId = patientId,
    laboratoryId = laboratoryId,
    collectionDateIso = collectionDate.toString(),
    originalUnit = originalUnit.name,
    isUndetectable = isUndetectable,
    detectionLimitNgMl = detectionLimitNgMl?.toPlainString(),
    psaTotalOriginal = psaTotalOriginal?.toPlainString(),
    psaTotalNgMl = psaTotalNgMl?.toPlainString(),
    psaFreeOriginal = psaFreeOriginal?.toPlainString(),
    psaFreeNgMl = psaFreeNgMl?.toPlainString(),
    psaFreeUnit = psaFreeUnit?.name,
    assayMethodSnapshot = assayMethodSnapshot,
    calibrationStandard = calibrationStandard.name,
    labRefRangeMinNgMl = labRefRangeMinNgMl?.toPlainString(),
    labRefRangeMaxNgMl = labRefRangeMaxNgMl?.toPlainString(),
    labProtocolCode = labProtocolCode,
    clinicalEventTag = clinicalEventTag,
    notes = notes,
    attachmentRefId = attachmentRefId,
    attachmentSha256 = attachmentSha256,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
)

/**
 * Registro serializável de laboratório (`LaboratoryEntity`).
 */
@Serializable
data class SyncLaboratoryRecord(
    val id: String,
    val name: String,
    val normalizedName: String,
    val defaultAssayMethod: String = "UNKNOWN",
    val calibrationStandard: String = CalibrationStandard.UNKNOWN.name,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
) {
    override fun toString(): String = "SyncLaboratoryRecord(id=***)"

    fun toEntity(): LaboratoryEntity = LaboratoryEntity(
        id = id,
        name = name,
        normalizedName = normalizedName,
        defaultAssayMethod = defaultAssayMethod,
        calibrationStandard = runCatching { CalibrationStandard.valueOf(calibrationStandard) }
            .getOrDefault(CalibrationStandard.UNKNOWN),
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
    )
}

/**
 * Registro serializável de medicação (`MedicationRecordEntity`).
 */
@Serializable
data class SyncMedicationRecord(
    val id: String,
    val patientId: String,
    val medicationClass: String,
    val medicationName: String,
    val dosageCode: String? = null,
    val doseMg: String? = null,
    val startDateIso: String,
    val endDateIso: String? = null,
    val status: String = "ACTIVE",
    val isContinuousUse: Boolean = true,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
) {
    override fun toString(): String = "SyncMedicationRecord(id=***)"

    fun toEntity(): MedicationRecordEntity = MedicationRecordEntity(
        id = id,
        patientId = patientId,
        medicationClass = medicationClass,
        medicationName = medicationName,
        dosageCode = dosageCode,
        doseMg = doseMg?.let(::BigDecimal),
        startDate = LocalDate.parse(startDateIso),
        endDate = endDateIso?.let { LocalDate.parse(it) },
        status = status,
        isContinuousUse = isContinuousUse,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
    )
}

/**
 * Registro serializável de condição clínica benigna (`ClinicalConditionEntity`).
 */
@Serializable
data class SyncClinicalConditionRecord(
    val id: String,
    val patientId: String,
    val conditionType: String,
    val onsetDateIso: String,
    val resolutionDateIso: String? = null,
    val isActive: Boolean = true,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
) {
    override fun toString(): String = "SyncClinicalConditionRecord(id=***)"

    fun toEntity(): ClinicalConditionEntity = ClinicalConditionEntity(
        id = id,
        patientId = patientId,
        conditionType = conditionType,
        onsetDate = LocalDate.parse(onsetDateIso),
        resolutionDate = resolutionDateIso?.let { LocalDate.parse(it) },
        isActive = isActive,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
    )
}

/**
 * Registro serializável de evento de interferência pré-analítica (`PreAnalyticalInterferenceEntity`).
 */
@Serializable
data class SyncPreAnalyticalInterferenceRecord(
    val id: String,
    val examId: String,
    val interferenceType: String,
    val eventDateIso: String? = null,
    val resolvedDateIso: String? = null,
    val hoursBeforeCollection: Int? = null,
    val notes: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
) {
    override fun toString(): String = "SyncPreAnalyticalInterferenceRecord(id=***)"

    fun toEntity(today: LocalDate = LocalDate.now()): PreAnalyticalInterferenceEntity {
        val parsedEvent = eventDateIso?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val parsedResolved = resolvedDateIso?.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // A-03: Descarta resolvedDate fisicamente inconsistente (futura ou anterior ao evento) na importação.
        val validResolved = when (DomainInputValidator.validateInterferenceResolutionDate(parsedEvent, parsedResolved, today)) {
            is com.prostatetracker.core.model.validation.ValidationResult.Valid -> parsedResolved
            is com.prostatetracker.core.model.validation.ValidationResult.Invalid -> null
        }
        return PreAnalyticalInterferenceEntity(
            id = id,
            examId = examId,
            interferenceType = runCatching { InterferenceType.valueOf(interferenceType) }
                .getOrDefault(InterferenceType.VIGOROUS_CYCLING_LT_48H),
            eventDate = parsedEvent,
            resolvedDate = validResolved,
            hoursBeforeCollection = hoursBeforeCollection,
            notes = notes,
            createdAt = createdAt,
            updatedAt = updatedAt,
            deletedAt = deletedAt,
            revision = revision,
            hlcTimestamp = hlcTimestamp,
            originDeviceId = originDeviceId,
        )
    }
}

/**
 * Registro serializável de exame complementar urológico (`ComplementaryExamEntity`).
 */
@Serializable
data class SyncComplementaryExamRecord(
    val id: String,
    val patientId: String,
    val examType: String,
    val examDateIso: String,
    val prostateVolumeCc: String? = null,
    val lengthCm: String? = null,
    val widthCm: String? = null,
    val heightCm: String? = null,
    val volumeMethod: String? = null,
    val piradsScore: Int? = null,
    val biopsyResultCategory: String? = null,
    val summaryNotes: String? = null,
    val attachmentRefId: String? = null,
    val attachmentSha256: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
) {
    override fun toString(): String = "SyncComplementaryExamRecord(id=***)"

    fun toEntity(): ComplementaryExamEntity = ComplementaryExamEntity(
        id = id,
        patientId = patientId,
        examType = examType,
        examDate = LocalDate.parse(examDateIso),
        prostateVolumeCc = prostateVolumeCc?.let(::BigDecimal),
        lengthCm = lengthCm?.let(::BigDecimal),
        widthCm = widthCm?.let(::BigDecimal),
        heightCm = heightCm?.let(::BigDecimal),
        volumeMethod = volumeMethod,
        piradsScore = piradsScore,
        biopsyResultCategory = biopsyResultCategory,
        summaryNotes = summaryNotes,
        attachmentRefId = attachmentRefId,
        attachmentSha256 = attachmentSha256,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
    )
}

fun LaboratoryEntity.toSyncRecord(): SyncLaboratoryRecord = SyncLaboratoryRecord(
    id = id,
    name = name,
    normalizedName = normalizedName,
    defaultAssayMethod = defaultAssayMethod,
    calibrationStandard = calibrationStandard.name,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
)

fun MedicationRecordEntity.toSyncRecord(): SyncMedicationRecord = SyncMedicationRecord(
    id = id,
    patientId = patientId,
    medicationClass = medicationClass,
    medicationName = medicationName,
    dosageCode = dosageCode,
    doseMg = doseMg?.toPlainString(),
    startDateIso = startDate.toString(),
    endDateIso = endDate?.toString(),
    status = status,
    isContinuousUse = isContinuousUse,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
)

fun ClinicalConditionEntity.toSyncRecord(): SyncClinicalConditionRecord = SyncClinicalConditionRecord(
    id = id,
    patientId = patientId,
    conditionType = conditionType,
    onsetDateIso = onsetDate.toString(),
    resolutionDateIso = resolutionDate?.toString(),
    isActive = isActive,
    notes = notes,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
)

fun PreAnalyticalInterferenceEntity.toSyncRecord(): SyncPreAnalyticalInterferenceRecord =
    SyncPreAnalyticalInterferenceRecord(
        id = id,
        examId = examId,
        interferenceType = interferenceType.name,
        eventDateIso = eventDate?.toString(),
        resolvedDateIso = resolvedDate?.toString(),
        hoursBeforeCollection = hoursBeforeCollection,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
    )

fun ComplementaryExamEntity.toSyncRecord(): SyncComplementaryExamRecord = SyncComplementaryExamRecord(
    id = id,
    patientId = patientId,
    examType = examType,
    examDateIso = examDate.toString(),
    prostateVolumeCc = prostateVolumeCc?.toPlainString(),
    lengthCm = lengthCm?.toPlainString(),
    widthCm = widthCm?.toPlainString(),
    heightCm = heightCm?.toPlainString(),
    volumeMethod = volumeMethod,
    piradsScore = piradsScore,
    biopsyResultCategory = biopsyResultCategory,
    summaryNotes = summaryNotes,
    attachmentRefId = attachmentRefId,
    attachmentSha256 = attachmentSha256,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
)

/**
 * Registro serializável de evento da Agenda (`AgendaEventEntity`, schemaVersion >= 2).
 * `toString()` é redactado para impedir exposição de notas/títulos em logs.
 */
@Serializable
data class SyncAgendaEventRecord(
    val id: String,
    val patientId: String,
    val origin: String,
    val category: String,
    val status: String,
    val clinicalPriority: String? = null,
    val clinicalWindowMinDateIso: String? = null,
    val clinicalWindowMaxDateIso: String? = null,
    val clinicalWindowMinAmount: Int? = null,
    val clinicalWindowMaxAmount: Int? = null,
    val clinicalWindowUnit: String? = null,
    val clinicalAnchorType: String? = null,
    val clinicalAnchorDateIso: String? = null,
    val scheduledDateIso: String? = null,
    val snoozedUntilEpochMs: Long? = null,
    val completedAtEpochMs: Long? = null,
    val completionOutcome: String? = null,
    val sourceRuleId: String? = null,
    val guidelineProfile: String? = null,
    val guidelineVersion: String? = null,
    val ruleCatalogVersion: String? = null,
    val evaluationSnapshotId: String? = null,
    val evaluationDateIso: String? = null,
    val justificationKey: String? = null,
    val conditionsSummaryJson: String = "[]",
    val referenceIdsJson: String = "[]",
    val suggestionFingerprintSha256: String? = null,
    val guidelineReviewAcknowledgedAtEpochMs: Long? = null,
    val title: String? = null,
    val notes: String? = null,
    val linkedExamId: String? = null,
    val supersededBySnapshotId: String? = null,
    val supersededByEventId: String? = null,
    val statusChangeReason: String? = null,
    val notificationEnabled: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val revision: Long = 1L,
    val hlcTimestamp: String = "",
    val originDeviceId: String = "",
    val versionVector: Map<String, Long> = emptyMap(),
) {
    override fun toString(): String = "SyncAgendaEventRecord(id=***, origin=$origin, status=$status)"

    /**
     * Valida integridade estrutural antes de importar no Room (`TB-037`):
     * - `id` e `patientId` não-vazios;
     * - enums obrigatórios (`origin`, `category`, `status`) conhecidos;
     * - `SCHEDULED` e `SNOOZED` exigem `scheduledDateIso` válida;
     * - todas as datas ISO preenchidas são parseáveis como `LocalDate`;
     * - enums opcionais preenchidos são válidos.
     */
    fun validateForImport(): Boolean {
        if (id.isBlank() || patientId.isBlank()) return false
        val parsedOrigin = runCatching { AgendaEventOrigin.valueOf(origin) }.getOrNull() ?: return false
        runCatching { AgendaEventCategory.valueOf(category) }.getOrNull() ?: return false
        val parsedStatus = runCatching { AgendaEventStatus.valueOf(status) }.getOrNull() ?: return false

        if (parsedStatus == AgendaEventStatus.SCHEDULED || parsedStatus == AgendaEventStatus.SNOOZED) {
            if (scheduledDateIso.isNullOrBlank()) return false
        }
        val dateFields = listOf(
            clinicalWindowMinDateIso,
            clinicalWindowMaxDateIso,
            clinicalAnchorDateIso,
            scheduledDateIso,
            evaluationDateIso,
        )
        for (dateText in dateFields) {
            if (!dateText.isNullOrBlank() && runCatching { LocalDate.parse(dateText) }.isFailure) {
                return false
            }
        }
        clinicalPriority?.let { v ->
            if (runCatching { TemporalPriority.valueOf(v) }.isFailure) return false
        }
        clinicalWindowUnit?.let { v ->
            if (runCatching { TemporalUnit.valueOf(v) }.isFailure) return false
        }
        clinicalAnchorType?.let { v ->
            if (runCatching { TemporalAnchorType.valueOf(v) }.isFailure) return false
        }
        completionOutcome?.let { v ->
            if (runCatching { AgendaCompletionOutcome.valueOf(v) }.isFailure) return false
        }
        guidelineProfile?.let { v ->
            if (runCatching { GuidelineProfile.valueOf(v) }.isFailure) return false
        }
        justificationKey?.let { v ->
            if (runCatching { RuleMessageKey.valueOf(v) }.isFailure) return false
        }
        statusChangeReason?.let { v ->
            if (runCatching { AgendaStatusReason.valueOf(v) }.isFailure) return false
        }
        if ((parsedOrigin == AgendaEventOrigin.MANUAL_REMINDER || parsedOrigin == AgendaEventOrigin.PHYSICIAN_DEFINED_DATE) &&
            sourceRuleId != null
        ) {
            return false
        }
        if (versionVector.size > VersionVector.MAX_ENTRIES) {
            return false
        }
        for ((deviceKey, counter) in versionVector) {
            if (deviceKey.isBlank() || counter <= 0L) {
                return false
            }
        }
        return true
    }

    fun toEntity(): AgendaEventEntity = AgendaEventEntity(
        id = id,
        patientId = patientId,
        origin = origin,
        category = category,
        status = status,
        clinicalPriority = clinicalPriority,
        clinicalWindowMinDate = clinicalWindowMinDateIso?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        clinicalWindowMaxDate = clinicalWindowMaxDateIso?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        clinicalWindowMinAmount = clinicalWindowMinAmount,
        clinicalWindowMaxAmount = clinicalWindowMaxAmount,
        clinicalWindowUnit = clinicalWindowUnit,
        clinicalAnchorType = clinicalAnchorType,
        clinicalAnchorDate = clinicalAnchorDateIso?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        scheduledDate = scheduledDateIso?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        snoozedUntilEpochMs = snoozedUntilEpochMs,
        completedAtEpochMs = completedAtEpochMs,
        completionOutcome = completionOutcome,
        sourceRuleId = sourceRuleId,
        guidelineProfile = guidelineProfile,
        guidelineVersion = guidelineVersion,
        ruleCatalogVersion = ruleCatalogVersion,
        evaluationSnapshotId = evaluationSnapshotId,
        evaluationDate = evaluationDateIso?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        justificationKey = justificationKey,
        conditionsSummaryJson = conditionsSummaryJson,
        referenceIdsJson = referenceIdsJson,
        suggestionFingerprintSha256 = suggestionFingerprintSha256,
        guidelineReviewAcknowledgedAtEpochMs = guidelineReviewAcknowledgedAtEpochMs,
        title = title,
        notes = notes,
        linkedExamId = linkedExamId,
        supersededBySnapshotId = supersededBySnapshotId,
        supersededByEventId = supersededByEventId,
        statusChangeReason = statusChangeReason,
        notificationEnabled = notificationEnabled,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        revision = revision,
        hlcTimestamp = hlcTimestamp,
        originDeviceId = originDeviceId,
        versionVectorJson = VersionVector.of(versionVector).toCanonicalJson(),
    )
}

/**
 * Registro serializável append-only de auditoria da Agenda (`AgendaEventAuditEntity`, schemaVersion >= 2).
 */
@Serializable
data class SyncAgendaAuditRecord(
    val id: String,
    val eventId: String,
    val fromStatus: String? = null,
    val toStatus: String,
    val reason: String,
    val actor: String,
    val relatedSnapshotId: String? = null,
    val relatedExamId: String? = null,
    val previousScheduledDateIso: String? = null,
    val newScheduledDateIso: String? = null,
    val occurredAtMs: Long,
) {
    override fun toString(): String = "SyncAgendaAuditRecord(id=***, to=$toStatus, reason=$reason)"

    fun validateForImport(): Boolean {
        if (id.isBlank() || eventId.isBlank()) return false
        fromStatus?.let { v ->
            if (runCatching { AgendaEventStatus.valueOf(v) }.isFailure) return false
        }
        if (runCatching { AgendaEventStatus.valueOf(toStatus) }.isFailure) return false
        if (runCatching { AgendaStatusReason.valueOf(reason) }.isFailure) return false
        if (runCatching { AgendaTransitionActor.valueOf(actor) }.isFailure) return false
        if (!previousScheduledDateIso.isNullOrBlank() &&
            runCatching { LocalDate.parse(previousScheduledDateIso) }.isFailure
        ) {
            return false
        }
        if (!newScheduledDateIso.isNullOrBlank() &&
            runCatching { LocalDate.parse(newScheduledDateIso) }.isFailure
        ) {
            return false
        }
        return true
    }

    fun toEntity(): AgendaEventAuditEntity = AgendaEventAuditEntity(
        id = id,
        eventId = eventId,
        fromStatus = fromStatus,
        toStatus = toStatus,
        reason = reason,
        actor = actor,
        relatedSnapshotId = relatedSnapshotId,
        relatedExamId = relatedExamId,
        previousScheduledDate = previousScheduledDateIso?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        newScheduledDate = newScheduledDateIso?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        occurredAtMs = occurredAtMs,
    )
}

fun AgendaEventEntity.toSyncRecord(): SyncAgendaEventRecord = SyncAgendaEventRecord(
    id = id,
    patientId = patientId,
    origin = origin,
    category = category,
    status = status,
    clinicalPriority = clinicalPriority,
    clinicalWindowMinDateIso = clinicalWindowMinDate?.toString(),
    clinicalWindowMaxDateIso = clinicalWindowMaxDate?.toString(),
    clinicalWindowMinAmount = clinicalWindowMinAmount,
    clinicalWindowMaxAmount = clinicalWindowMaxAmount,
    clinicalWindowUnit = clinicalWindowUnit,
    clinicalAnchorType = clinicalAnchorType,
    clinicalAnchorDateIso = clinicalAnchorDate?.toString(),
    scheduledDateIso = scheduledDate?.toString(),
    snoozedUntilEpochMs = snoozedUntilEpochMs,
    completedAtEpochMs = completedAtEpochMs,
    completionOutcome = completionOutcome,
    sourceRuleId = sourceRuleId,
    guidelineProfile = guidelineProfile,
    guidelineVersion = guidelineVersion,
    ruleCatalogVersion = ruleCatalogVersion,
    evaluationSnapshotId = evaluationSnapshotId,
    evaluationDateIso = evaluationDate?.toString(),
    justificationKey = justificationKey,
    conditionsSummaryJson = conditionsSummaryJson,
    referenceIdsJson = referenceIdsJson,
    suggestionFingerprintSha256 = suggestionFingerprintSha256,
    guidelineReviewAcknowledgedAtEpochMs = guidelineReviewAcknowledgedAtEpochMs,
    title = title,
    notes = notes,
    linkedExamId = linkedExamId,
    supersededBySnapshotId = supersededBySnapshotId,
    supersededByEventId = supersededByEventId,
    statusChangeReason = statusChangeReason,
    notificationEnabled = notificationEnabled,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deletedAt = deletedAt,
    revision = revision,
    hlcTimestamp = hlcTimestamp,
    originDeviceId = originDeviceId,
    versionVector = VersionVector.fromJson(versionVectorJson).entries,
)

fun AgendaEventAuditEntity.toSyncRecord(): SyncAgendaAuditRecord = SyncAgendaAuditRecord(
    id = id,
    eventId = eventId,
    fromStatus = fromStatus,
    toStatus = toStatus,
    reason = reason,
    actor = actor,
    relatedSnapshotId = relatedSnapshotId,
    relatedExamId = relatedExamId,
    previousScheduledDateIso = previousScheduledDate?.toString(),
    newScheduledDateIso = newScheduledDate?.toString(),
    occurredAtMs = occurredAtMs,
)

/**
 * Pacote canônico completo cifrado em `vault_snapshot_v{rev}.enc`.
 * Evoluído retrocompatível de `schemaVersion = 1` -> `2` (Agenda + Audit) -> `3` (Version Vector causal).
 * NUNCA inclui `localInstallationDeviceId` nas preferências sincronizadas (Garantia G1).
 */
@Serializable
data class VaultBackupBundle(
    val schemaVersion: Int = 3,
    val profileUuid: String,
    val exportedAt: Long,
    val deviceId: String,
    val profile: SyncPatientProfileRecord? = null,
    val psaExams: List<SyncPsaExamRecord> = emptyList(),
    val laboratories: List<SyncLaboratoryRecord> = emptyList(),
    val medications: List<SyncMedicationRecord> = emptyList(),
    val conditions: List<SyncClinicalConditionRecord> = emptyList(),
    val interferences: List<SyncPreAnalyticalInterferenceRecord> = emptyList(),
    val complementaryExams: List<SyncComplementaryExamRecord> = emptyList(),
    val agendaEvents: List<SyncAgendaEventRecord> = emptyList(),
    val agendaAuditEntries: List<SyncAgendaAuditRecord> = emptyList(),
) {
    override fun toString(): String =
        "VaultBackupBundle(schemaVersion=$schemaVersion, examsCount=${psaExams.size}, " +
            "labsCount=${laboratories.size}, medsCount=${medications.size}, " +
            "conditionsCount=${conditions.size}, interferencesCount=${interferences.size}, " +
            "complementaryCount=${complementaryExams.size}, agendaEventsCount=${agendaEvents.size}, " +
            "agendaAuditCount=${agendaAuditEntries.size}, hasProfile=${profile != null})"
}

/**
 * Resultado consolidado de uma execução do orquestrador de sincronização.
 */
sealed interface SyncResult {
    data class Success(
        val manifestRevision: Long,
        val uploadedSnapshotFileId: String? = null,
        val downloadedSnapshotFileId: String? = null,
        val mergedExamsCount: Int = 0,
        val conflictsDetected: Int = 0,
    ) : SyncResult

    data class OfflineSkipped(val reason: String) : SyncResult

    data class AuthRequired(
        val httpCode: Int? = null,
        val message: String,
    ) : SyncResult

    data class TransientFailure(
        val message: String,
        val retryable: Boolean = true,
    ) : SyncResult

    data class PermanentFailure(
        val code: String,
        val message: String,
    ) : SyncResult
}

/**
 * Resultado de download e decifragem E2EE do snapshot mais recente do Drive.
 */
sealed interface PullSnapshotResult {
    data object EmptyVault : PullSnapshotResult

    data class Loaded(
        val manifest: SyncManifest,
        val bundle: VaultBackupBundle,
    ) : PullSnapshotResult

    data class AuthRequired(
        val httpCode: Int,
        val message: String,
    ) : PullSnapshotResult

    data class TransientError(val message: String) : PullSnapshotResult

    data class PermanentError(
        val code: String,
        val message: String,
    ) : PullSnapshotResult
}

/**
 * Decisões determinísticas produzidas pelo `SyncConflictResolver`.
 */
sealed interface SyncConflictDecision {
    data class ProfileMergeResult(
        val mergedProfile: PatientProfileEntity,
        val oncologyFailSafeTriggered: Boolean,
    ) : SyncConflictDecision

    sealed interface PsaExamMergeDecision : SyncConflictDecision {
        data class KeepLocal(val exam: PsaExamEntity) : PsaExamMergeDecision

        data class ApplyRemote(val exam: PsaExamEntity) : PsaExamMergeDecision

        data class PreserveLocalAndLogConflict(
            val localExam: PsaExamEntity,
            val conflictLog: SyncConflictLogEntity,
        ) : PsaExamMergeDecision
    }

    data class AgendaEventMergeResult(
        val resolvedEvents: List<AgendaEventEntity>,
        val conflicts: List<SyncConflictLogEntity>,
        val deduplicationAudits: List<AgendaEventAuditEntity> = emptyList(),
        val conflictAudits: List<AgendaEventAuditEntity> = emptyList(),
    ) : SyncConflictDecision

    data class BatchMergeResult(
        val mergedProfile: PatientProfileEntity?,
        val oncologyFailSafeTriggered: Boolean,
        val resolvedExams: List<PsaExamEntity>,
        val conflicts: List<SyncConflictLogEntity>,
        val resolvedLaboratories: List<LaboratoryEntity> = emptyList(),
        val resolvedMedications: List<MedicationRecordEntity> = emptyList(),
        val resolvedConditions: List<ClinicalConditionEntity> = emptyList(),
        val resolvedInterferences: List<PreAnalyticalInterferenceEntity> = emptyList(),
        val resolvedComplementaryExams: List<ComplementaryExamEntity> = emptyList(),
        val resolvedAgendaEvents: List<AgendaEventEntity> = emptyList(),
        val resolvedAgendaAuditEntries: List<AgendaEventAuditEntity> = emptyList(),
    ) : SyncConflictDecision
}

/**
 * Provedor abstrato de autorização OAuth para o Google Drive `appDataFolder`.
 */
interface DriveAuthorizationProvider {
    fun getRequestedScope(): String = DRIVE_APPDATA_SCOPE

    suspend fun getAuthorizationState(): DriveAuthState

    fun cacheSessionAccessToken(
        accessToken: String,
        ttlMillis: Long = DEFAULT_SESSION_TOKEN_TTL_MS,
    ) {}

    fun clearSessionAccessToken() {}

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val DEFAULT_SESSION_TOKEN_TTL_MS = 45 * 60_000L
    }
}

/**
 * Provedor de `SYNC_DEK` mantida apenas em memória enquanto a sessão de sync está ativa.
 * Retorna `null` quando a sincronização não está configurada ou o cofre está bloqueado.
 */
interface SyncKeySessionProvider {
    suspend fun getActiveSyncDek(): ByteArray?
}

/**
 * Ponte oficial para Google Identity Services (`Identity.getAuthorizationClient(context)`)
 * usando exclusivamente o escopo `https://www.googleapis.com/auth/drive.appdata`.
 *
 * - NUNCA utiliza credenciais OAuth nem client IDs fictícios.
 * - Mantém cache estritamente em memória (nunca em disco) do token de sessão recém-autorizado
 *   e vincula `setAccount(Account(email, "com.google"))` quando há e-mail salvo, evitando
 *   `AUTH_RESOLUTION_REQUIRED` em aparelhos com múltiplas contas Google.
 * - Quando sem credencial/token ou sem Google Play Services, retorna `DriveAuthState.NotConfigured`
 *   ou `DriveAuthState.Unauthorized` sem quebrar a operação 100% offline.
 */
class GoogleDriveAuthorizationBridge(
    private val context: Context,
    private val securePreferencesStore: SecurePreferencesStore? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : DriveAuthorizationProvider {

    @Volatile
    private var cachedAccessToken: String? = null

    @Volatile
    private var cachedTokenExpiresAtMs: Long = 0L

    override fun cacheSessionAccessToken(accessToken: String, ttlMillis: Long) {
        if (accessToken.isBlank()) return
        cachedAccessToken = accessToken
        cachedTokenExpiresAtMs = clock() + ttlMillis.coerceAtLeast(60_000L)
    }

    override fun clearSessionAccessToken() {
        cachedAccessToken = null
        cachedTokenExpiresAtMs = 0L
    }

    override suspend fun getAuthorizationState(): DriveAuthState {
        val sessionToken = cachedAccessToken
        if (!sessionToken.isNullOrBlank() && clock() < cachedTokenExpiresAtMs) {
            return DriveAuthState.Authorized(accessToken = sessionToken)
        }

        val savedAccountEmail = runCatching {
            securePreferencesStore?.currentPreferences()?.googleAccountEmail?.trim()
        }.getOrNull()?.takeIf { it.contains("@") && !it.contains(" ") }

        return try {
            val requestBuilder = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DriveAuthorizationProvider.DRIVE_APPDATA_SCOPE)))
            if (savedAccountEmail != null) {
                requestBuilder.setAccount(Account(savedAccountEmail, "com.google"))
            }
            val request = requestBuilder.build()

            val client = Identity.getAuthorizationClient(context)
            suspendCancellableCoroutine { continuation ->
                client.authorize(request)
                    .addOnSuccessListener { result ->
                        val state = when {
                            result.hasResolution() -> DriveAuthState.ResolutionRequired(result.pendingIntent)
                            !result.accessToken.isNullOrBlank() -> {
                                cacheSessionAccessToken(result.accessToken!!)
                                DriveAuthState.Authorized(
                                    accessToken = result.accessToken!!,
                                )
                            }
                            else -> DriveAuthState.Unauthorized("Google Drive access token unavailable")
                        }
                        if (continuation.isActive) {
                            continuation.resume(state)
                        }
                    }
                    .addOnFailureListener { error ->
                        val state = when (error) {
                            is ApiException -> DriveAuthState.Unauthorized("GIS error code=${error.statusCode}")
                            else -> DriveAuthState.NotConfigured
                        }
                        if (continuation.isActive) {
                            continuation.resume(state)
                        }
                    }
                    .addOnCanceledListener {
                        if (continuation.isActive) {
                            continuation.resume(DriveAuthState.Unauthorized("Authorization canceled"))
                        }
                    }
            }
        } catch (_: Throwable) {
            DriveAuthState.NotConfigured
        }
    }
}
