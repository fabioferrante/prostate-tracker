package com.prostatetracker.core.data.mapper

import com.prostatetracker.core.database.UuidV7Generator
import com.prostatetracker.core.database.entity.ClinicalConditionEntity
import com.prostatetracker.core.database.entity.ClinicalInterpretationSnapshotEntity
import com.prostatetracker.core.database.entity.ComplementaryExamEntity
import com.prostatetracker.core.database.entity.LaboratoryEntity
import com.prostatetracker.core.database.entity.MedicationRecordEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PreAnalyticalInterferenceEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.database.entity.RuleCatalogSnapshotEntity
import com.prostatetracker.core.guidelines.RuleCatalogProvider
import com.prostatetracker.core.model.CalculatedIndicators
import com.prostatetracker.core.model.CalculatedMetric
import com.prostatetracker.core.model.CalibrationStandard
import com.prostatetracker.core.model.ClinicalCondition
import com.prostatetracker.core.model.ClinicalEngineInput
import com.prostatetracker.core.model.ClinicalFinding
import com.prostatetracker.core.model.ClinicalInterpretationSnapshot
import com.prostatetracker.core.model.ComplementaryExam
import com.prostatetracker.core.model.ExplainabilityRecord
import com.prostatetracker.core.model.FindingLayer
import com.prostatetracker.core.model.FindingSeverity
import com.prostatetracker.core.model.FiveAriDosage
import com.prostatetracker.core.model.FiveAriObservedSummary
import com.prostatetracker.core.model.GermlineMutation
import com.prostatetracker.core.model.GuidelineDivergenceNote
import com.prostatetracker.core.model.GuidelineProfile
import com.prostatetracker.core.model.ImagingModality
import com.prostatetracker.core.model.InterferenceType
import com.prostatetracker.core.model.MedicationRecord
import com.prostatetracker.core.model.MedicationType
import com.prostatetracker.core.model.MetricStatus
import com.prostatetracker.core.model.MissingDataNotice
import com.prostatetracker.core.model.MissingField
import com.prostatetracker.core.model.NormalizedPsaExam
import com.prostatetracker.core.model.ObservedLayer
import com.prostatetracker.core.model.PatientProfile
import com.prostatetracker.core.model.PreAnalyticalInterferenceEvent
import com.prostatetracker.core.model.PsaExam
import com.prostatetracker.core.model.PsaUnit
import com.prostatetracker.core.model.RiskTier
import com.prostatetracker.core.model.RuleMessageKey
import com.prostatetracker.core.model.TemporalAnchorType
import com.prostatetracker.core.model.TemporalBlockReason
import com.prostatetracker.core.model.TemporalFollowUpGuidance
import com.prostatetracker.core.model.TemporalGuidanceKind
import com.prostatetracker.core.model.TemporalPriority
import com.prostatetracker.core.model.TemporalUnit
import com.prostatetracker.core.model.TemporalWindowSpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate

private val canonicalJson = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

// ============================================================================
// PatientProfileEntity <-> PatientProfile
// ============================================================================

fun PatientProfileEntity.toDomain(): PatientProfile {
    val mutations = runCatching {
        canonicalJson.decodeFromString<List<String>>(hereditaryMutationsJson)
            .mapNotNull { runCatching { GermlineMutation.valueOf(it) }.getOrNull() }
            .toSet()
    }.getOrDefault(emptySet())

    val hasFamilyHistory: Boolean? = when (familyHistoryFirstDegree) {
        "UNKNOWN" -> null
        "NONE" -> false
        else -> true
    }
    val hasMultipleFirstDegree = familyHistoryFirstDegree == "MULTIPLE_FIRST_DEGREE"
    val hasFirstDegreeUnder65 = familyHistoryMinAgeAtDx?.let { it < 65 }
    val isAfricanAncestry: Boolean? = when (ancestryRiskFactor) {
        "AFRICAN_DESCENT_HIGHER_RISK" -> true
        "STANDARD" -> false
        else -> null
    }

    return PatientProfile(
        id = id,
        birthDate = birthDate,
        guidelineProfile = guidelineProfile,
        hasPriorProstateCancerDiagnosis = hasPriorProstateCancerDiagnosis,
        onActiveSurveillance = onActiveSurveillance,
        hasPriorRadicalProstatectomy = hasPriorRadicalProstatectomy,
        hasPriorProstateRadiotherapy = hasPriorProstateRadiotherapy,
        onAndrogenDeprivationTherapy = onAndrogenDeprivationTherapy,
        hasFamilyHistoryProstateCancer = hasFamilyHistory,
        hasFirstDegreeRelativeDiagnosedUnder65 = hasFirstDegreeUnder65,
        hasMultipleFirstDegreeRelatives = hasMultipleFirstDegree,
        isBlackOrAfricanAncestry = isAfricanAncestry,
        hasBrcaOrHereditaryMutation = mutations.isNotEmpty(),
        germlineMutations = mutations,
        hasHighPolygenicRiskScore = highPolygenicRiskScore == true,
        hasLuts = hasLuts == true,
        hasVisibleHematuria = hasVisibleHematuria == true,
        hasSuspiciousDre = hasSuspiciousDre == true,
        uses5AriStatus = uses5AriStatus,
    )
}

fun PatientProfile.toEntity(
    displayName: String? = null,
    familyHistoryMinAgeAtDx: Int? = if (hasFirstDegreeRelativeDiagnosedUnder65 == true) 60 else null,
    hasPriorNegativeBiopsy: Boolean = false,
    priorCancerDiagnosisDate: LocalDate? = null,
    lgpdConsentVersion: String = "1.0.0",
    lgpdConsentAcceptedAt: Long = 0L,
    nowEpochMs: Long = System.currentTimeMillis(),
    existing: PatientProfileEntity? = null,
): PatientProfileEntity {
    val familyCode = when {
        hasMultipleFirstDegreeRelatives == true -> "MULTIPLE_FIRST_DEGREE"
        hasFamilyHistoryProstateCancer == true -> "FATHER"
        hasFamilyHistoryProstateCancer == null -> "UNKNOWN"
        else -> "NONE"
    }
    val ancestryCode = when (isBlackOrAfricanAncestry) {
        true -> "AFRICAN_DESCENT_HIGHER_RISK"
        false -> "STANDARD"
        null -> "NOT_DECLARED"
    }
    val mutationsJson = canonicalJson.encodeToString(germlineMutations.map { it.name }.sorted())

    return PatientProfileEntity(
        id = id.ifBlank { UuidV7Generator.generate(nowEpochMs) },
        displayName = displayName ?: existing?.displayName,
        birthDate = birthDate,
        guidelineProfile = guidelineProfile,
        familyHistoryFirstDegree = familyCode,
        familyHistoryMinAgeAtDx = familyHistoryMinAgeAtDx ?: existing?.familyHistoryMinAgeAtDx,
        hereditaryMutationsJson = mutationsJson,
        highPolygenicRiskScore = hasHighPolygenicRiskScore,
        ancestryRiskFactor = ancestryCode,
        hasLuts = hasLuts,
        hasVisibleHematuria = hasVisibleHematuria,
        hasSuspiciousDre = hasSuspiciousDre,
        hasPriorNegativeBiopsy = existing?.hasPriorNegativeBiopsy ?: hasPriorNegativeBiopsy,
        uses5AriStatus = uses5AriStatus,
        hasPriorProstateCancerDiagnosis = hasPriorProstateCancerDiagnosis,
        onActiveSurveillance = onActiveSurveillance,
        hasPriorRadicalProstatectomy = hasPriorRadicalProstatectomy,
        hasPriorProstateRadiotherapy = hasPriorProstateRadiotherapy,
        onAndrogenDeprivationTherapy = onAndrogenDeprivationTherapy,
        priorCancerDiagnosisDate = priorCancerDiagnosisDate ?: existing?.priorCancerDiagnosisDate,
        lgpdConsentVersion = existing?.lgpdConsentVersion ?: lgpdConsentVersion,
        lgpdConsentAcceptedAt = existing?.lgpdConsentAcceptedAt ?: lgpdConsentAcceptedAt,
        createdAt = existing?.createdAt ?: nowEpochMs,
        updatedAt = nowEpochMs,
        deletedAt = null,
        revision = (existing?.revision ?: 0L) + 1L,
        hlcTimestamp = existing?.hlcTimestamp.orEmpty(),
        originDeviceId = existing?.originDeviceId.orEmpty(),
    )
}

// ============================================================================
// PsaExamEntity <-> PsaExam
// ============================================================================

fun PsaExamEntity.toDomain(
    laboratory: LaboratoryEntity? = null,
    interferences: List<PreAnalyticalInterferenceEntity> = emptyList(),
): PsaExam = PsaExam(
    id = id,
    psaTotalOriginal = psaTotalOriginal,
    psaFreeOriginal = psaFreeOriginal,
    originalUnit = originalUnit,
    psaFreeUnit = psaFreeUnit,
    isUndetectable = isUndetectable,
    detectionLimitNgMl = detectionLimitNgMl,
    collectionDate = collectionDate,
    laboratoryId = laboratoryId,
    laboratoryName = laboratory?.name,
    assayMethod = assayMethodSnapshot.takeUnless { it == "UNKNOWN" },
    calibrationStandard = calibrationStandard,
    interferences = interferences.map { it.interferenceType }.toSet(),
)

fun PsaExam.toEntity(
    patientId: String,
    notes: String? = null,
    labProtocolCode: String? = null,
    nowEpochMs: Long = System.currentTimeMillis(),
    existing: PsaExamEntity? = null,
): PsaExamEntity {
    val normalizedTotal = psaTotalOriginal?.let { normalizeToNgMl(it, originalUnit) }
    val freeUnit = psaFreeUnit ?: originalUnit
    val normalizedFree = psaFreeOriginal?.let { normalizeToNgMl(it, freeUnit) }

    return PsaExamEntity(
        id = id.ifBlank { UuidV7Generator.generate(nowEpochMs) },
        patientId = patientId,
        laboratoryId = laboratoryId,
        collectionDate = collectionDate,
        originalUnit = originalUnit,
        isUndetectable = isUndetectable,
        detectionLimitNgMl = detectionLimitNgMl,
        psaTotalOriginal = psaTotalOriginal,
        psaTotalNgMl = normalizedTotal,
        psaFreeOriginal = psaFreeOriginal,
        psaFreeNgMl = normalizedFree,
        psaFreeUnit = psaFreeUnit,
        assayMethodSnapshot = assayMethod?.takeIf { it.isNotBlank() } ?: "UNKNOWN",
        calibrationStandard = calibrationStandard,
        labRefRangeMinNgMl = existing?.labRefRangeMinNgMl,
        labRefRangeMaxNgMl = existing?.labRefRangeMaxNgMl,
        labProtocolCode = labProtocolCode ?: existing?.labProtocolCode,
        clinicalEventTag = existing?.clinicalEventTag,
        notes = notes ?: existing?.notes,
        attachmentRefId = existing?.attachmentRefId,
        attachmentSha256 = existing?.attachmentSha256,
        createdAt = existing?.createdAt ?: nowEpochMs,
        updatedAt = nowEpochMs,
        deletedAt = null,
        revision = (existing?.revision ?: 0L) + 1L,
        hlcTimestamp = existing?.hlcTimestamp.orEmpty(),
        originDeviceId = existing?.originDeviceId.orEmpty(),
    )
}

private fun normalizeToNgMl(value: BigDecimal, unit: PsaUnit): BigDecimal = when (unit) {
    PsaUnit.NG_ML, PsaUnit.UG_L -> value
    PsaUnit.NG_DL -> value.multiply(BigDecimal("0.01"))
    PsaUnit.PG_ML -> value.multiply(BigDecimal("0.001"))
}

// ============================================================================
// MedicationRecord, ClinicalCondition, PreAnalyticalInterference, ComplementaryExam
// ============================================================================

fun MedicationRecordEntity.toDomain(): MedicationRecord {
    val type = when (medicationClass) {
        "FIVE_ARI_FINASTERIDE", "FINASTERIDE" -> MedicationType.FINASTERIDE
        "FIVE_ARI_DUTASTERIDE", "DUTASTERIDE" -> MedicationType.DUTASTERIDE
        else -> MedicationType.OTHER
    }
    val dosage = dosageCode?.let { runCatching { FiveAriDosage.valueOf(it) }.getOrNull() }
    return MedicationRecord(
        id = id,
        type = type,
        dosage = dosage,
        startDate = startDate,
        endDate = endDate,
        isContinuousUse = isContinuousUse,
        isActive = status == "ACTIVE",
    )
}

fun MedicationRecord.toEntity(
    patientId: String,
    medicationName: String = type.name,
    nowEpochMs: Long = System.currentTimeMillis(),
    existing: MedicationRecordEntity? = null,
): MedicationRecordEntity {
    val medClass = when (type) {
        MedicationType.FINASTERIDE -> "FIVE_ARI_FINASTERIDE"
        MedicationType.DUTASTERIDE -> "FIVE_ARI_DUTASTERIDE"
        MedicationType.OTHER -> "OTHER"
    }
    return MedicationRecordEntity(
        id = id.ifBlank { UuidV7Generator.generate(nowEpochMs) },
        patientId = patientId,
        medicationClass = medClass,
        medicationName = medicationName,
        dosageCode = dosage?.name,
        doseMg = existing?.doseMg,
        startDate = startDate ?: LocalDate.now(),
        endDate = endDate,
        status = if (isActive) "ACTIVE" else "DISCONTINUED",
        isContinuousUse = isContinuousUse,
        notes = existing?.notes,
        createdAt = existing?.createdAt ?: nowEpochMs,
        updatedAt = nowEpochMs,
        deletedAt = null,
        revision = (existing?.revision ?: 0L) + 1L,
    )
}

fun ClinicalConditionEntity.toDomain(): ClinicalCondition = ClinicalCondition(
    id = id,
    code = conditionType,
    onsetDate = onsetDate,
    isActive = isActive,
)

fun ClinicalCondition.toEntity(
    patientId: String,
    nowEpochMs: Long = System.currentTimeMillis(),
    existing: ClinicalConditionEntity? = null,
): ClinicalConditionEntity = ClinicalConditionEntity(
    id = id.ifBlank { UuidV7Generator.generate(nowEpochMs) },
    patientId = patientId,
    conditionType = code,
    onsetDate = onsetDate ?: LocalDate.now(),
    resolutionDate = existing?.resolutionDate,
    isActive = isActive,
    notes = existing?.notes,
    createdAt = existing?.createdAt ?: nowEpochMs,
    updatedAt = nowEpochMs,
    deletedAt = null,
    revision = (existing?.revision ?: 0L) + 1L,
)

fun PreAnalyticalInterferenceEntity.toDomain(): PreAnalyticalInterferenceEvent =
    PreAnalyticalInterferenceEvent(
        id = id,
        examId = examId,
        type = interferenceType,
        eventDate = eventDate,
        resolvedDate = resolvedDate,
        hoursBeforeCollection = hoursBeforeCollection,
    )

fun PreAnalyticalInterferenceEvent.toEntity(
    examId: String,
    nowEpochMs: Long = System.currentTimeMillis(),
): PreAnalyticalInterferenceEntity = PreAnalyticalInterferenceEntity(
    id = id.ifBlank { UuidV7Generator.generate(nowEpochMs) },
    examId = examId,
    interferenceType = type,
    eventDate = eventDate,
    resolvedDate = resolvedDate,
    hoursBeforeCollection = hoursBeforeCollection,
    createdAt = nowEpochMs,
    updatedAt = nowEpochMs,
)

fun ComplementaryExamEntity.toDomain(): ComplementaryExam {
    val modality = when (volumeMethod ?: examType) {
        "MRI_ELLIPSOID", "MRI_PLANIMETRY", "MULTIPARAMETRIC_MRI", "MRI" -> ImagingModality.MRI
        "TRUS" -> ImagingModality.TRUS
        "ABDOMINAL_US", "PROSTATE_ULTRASOUND" -> ImagingModality.ABDOMINAL_US
        else -> ImagingModality.OTHER
    }
    return ComplementaryExam(
        id = id,
        prostateVolumeCc = prostateVolumeCc,
        lengthCm = lengthCm,
        widthCm = widthCm,
        heightCm = heightCm,
        modality = modality,
        examDate = examDate,
        piradsScore = piradsScore,
    )
}

fun ComplementaryExam.toEntity(
    patientId: String,
    nowEpochMs: Long = System.currentTimeMillis(),
    existing: ComplementaryExamEntity? = null,
): ComplementaryExamEntity {
    val examType = when (modality) {
        ImagingModality.MRI -> "MULTIPARAMETRIC_MRI"
        ImagingModality.TRUS, ImagingModality.ABDOMINAL_US -> "PROSTATE_ULTRASOUND"
        ImagingModality.OTHER -> "UROLOGICAL_CONSULTATION"
    }
    val volumeMethod = when (modality) {
        ImagingModality.MRI -> if (hasEllipsoidDimensions) "MRI_ELLIPSOID" else "MRI_PLANIMETRY"
        ImagingModality.TRUS -> "TRUS"
        ImagingModality.ABDOMINAL_US -> "ABDOMINAL_US"
        ImagingModality.OTHER -> "UNKNOWN"
    }
    return ComplementaryExamEntity(
        id = id.ifBlank { UuidV7Generator.generate(nowEpochMs) },
        patientId = patientId,
        examType = examType,
        examDate = examDate,
        prostateVolumeCc = prostateVolumeCc,
        lengthCm = lengthCm,
        widthCm = widthCm,
        heightCm = heightCm,
        volumeMethod = volumeMethod,
        piradsScore = piradsScore,
        biopsyResultCategory = existing?.biopsyResultCategory,
        summaryNotes = existing?.summaryNotes,
        attachmentRefId = existing?.attachmentRefId,
        attachmentSha256 = existing?.attachmentSha256,
        createdAt = existing?.createdAt ?: nowEpochMs,
        updatedAt = nowEpochMs,
        deletedAt = null,
        revision = (existing?.revision ?: 0L) + 1L,
    )
}

// ============================================================================
// Snapshots Append-Only (RuleCatalogSnapshotEntity & ClinicalInterpretationSnapshotEntity)
// ============================================================================

fun RuleCatalogProvider.toSnapshotEntity(createdAtEpochMs: Long): RuleCatalogSnapshotEntity {
    val sources = profileSpecs.sortedBy { it.profile.name }.map { spec ->
        "${spec.profile.name}:${spec.version}"
    }
    return RuleCatalogSnapshotEntity(
        catalogVersionId = catalogVersion,
        engineVersion = contractVersion,
        effectiveDate = effectiveDate,
        guidelineSourcesJson = canonicalJson.encodeToString(sources),
        rulesetSha256 = rulesetSha256,
        createdAt = createdAtEpochMs,
    )
}

/**
 * DA-02: Calcula digest SHA-256 canônico abrangendo TODOS os dados clinicamente relevantes
 * de `ClinicalEngineInput` (perfil completo, sintomas, risco, 5-ARI, todos os exames PSA,
 * PSA livre, laboratório/método/calibração, interferências com eventDate/resolvedDate,
 * medicações, condições e exames complementares com volume/dimensões/PI-RADS).
 */
fun computeClinicalInputDigestSha256(input: ClinicalEngineInput): String {
    val p = input.patientProfile
    val sb = StringBuilder(512)
    sb.append("v2|")
    sb.append("ref=").append(input.referenceDate).append('|')
    sb.append("gl=").append(input.guidelineProfile.name).append('|')
    sb.append("cat=").append(input.ruleCatalogVersion).append('|')
    sb.append("p=").append(p.id).append(',')
        .append(p.birthDate).append(',')
        .append(p.guidelineProfile.name).append(',')
        .append(p.hasPriorProstateCancerDiagnosis).append(',')
        .append(p.onActiveSurveillance).append(',')
        .append(p.hasPriorRadicalProstatectomy).append(',')
        .append(p.hasPriorProstateRadiotherapy).append(',')
        .append(p.onAndrogenDeprivationTherapy).append(',')
        .append(p.hasFamilyHistoryProstateCancer).append(',')
        .append(p.hasFirstDegreeRelativeDiagnosedUnder65).append(',')
        .append(p.hasMultipleFirstDegreeRelatives).append(',')
        .append(p.isBlackOrAfricanAncestry).append(',')
        .append(p.hasBrcaOrHereditaryMutation).append(',')
        .append(p.germlineMutations.map { it.name }.sorted().joinToString(";")).append(',')
        .append(p.hasHighPolygenicRiskScore).append(',')
        .append(p.hasLuts).append(',')
        .append(p.hasVisibleHematuria).append(',')
        .append(p.hasSuspiciousDre).append(',')
        .append(p.uses5AriStatus).append('|')

    val sortedExams = input.psaExams.sortedWith(compareBy<PsaExam> { it.collectionDate }.thenBy { it.id })
    sb.append("exams=")
    for (e in sortedExams) {
        sb.append(e.id).append(',')
            .append(e.collectionDate).append(',')
            .append(e.psaTotalOriginal?.stripTrailingZeros()?.toPlainString()).append(',')
            .append(e.originalUnit.name).append(',')
            .append(e.psaFreeOriginal?.stripTrailingZeros()?.toPlainString()).append(',')
            .append(e.psaFreeUnit?.name).append(',')
            .append(e.isUndetectable).append(',')
            .append(e.detectionLimitNgMl?.stripTrailingZeros()?.toPlainString()).append(',')
            .append(e.laboratoryId).append(',')
            .append(e.assayMethod).append(',')
            .append(e.calibrationStandard.name).append(',')
            .append(e.interferences.map { it.name }.sorted().joinToString(";")).append('|')
    }

    val sortedMeds = input.medications.sortedBy { it.id }
    sb.append("meds=")
    for (m in sortedMeds) {
        sb.append(m.id).append(',')
            .append(m.type.name).append(',')
            .append(m.dosage?.name).append(',')
            .append(m.startDate).append(',')
            .append(m.endDate).append(',')
            .append(m.isContinuousUse).append(',')
            .append(m.isActive).append('|')
    }

    val sortedConds = input.conditions.sortedBy { it.id }
    sb.append("conds=")
    for (c in sortedConds) {
        sb.append(c.id).append(',')
            .append(c.code).append(',')
            .append(c.onsetDate).append(',')
            .append(c.isActive).append('|')
    }

    val sortedEvents = input.interferenceEvents.sortedBy { it.id }
    sb.append("events=")
    for (ev in sortedEvents) {
        sb.append(ev.id).append(',')
            .append(ev.examId).append(',')
            .append(ev.type.name).append(',')
            .append(ev.eventDate).append(',')
            .append(ev.resolvedDate).append(',')
            .append(ev.hoursBeforeCollection).append('|')
    }

    val sortedImaging = input.complementaryExams.sortedWith(compareBy<ComplementaryExam> { it.examDate }.thenBy { it.id })
    sb.append("img=")
    for (im in sortedImaging) {
        sb.append(im.id).append(',')
            .append(im.examDate).append(',')
            .append(im.modality.name).append(',')
            .append(im.prostateVolumeCc?.stripTrailingZeros()?.toPlainString()).append(',')
            .append(im.lengthCm?.stripTrailingZeros()?.toPlainString()).append(',')
            .append(im.widthCm?.stripTrailingZeros()?.toPlainString()).append(',')
            .append(im.heightCm?.stripTrailingZeros()?.toPlainString()).append(',')
            .append(im.piradsScore).append('|')
    }

    return sha256Hex(sb.toString())
}

fun ClinicalInterpretationSnapshot.toEntity(
    patientId: String,
    triggerExamId: String?,
    inputDigestSha256: String? = null,
    persistedRowId: String = UuidV7Generator.generate(generatedAtUtc.toEpochMilli()),
): ClinicalInterpretationSnapshotEntity {
    val observedJson = canonicalJson.encodeToString(layer1Observed.toDto(temporalGuidance))
    val calculatedJson = canonicalJson.encodeToString(layer2Calculated?.toDto())
    val findingsJson = canonicalJson.encodeToString(layer3Interpretations.map { it.toDto() })
    val recommendationsJson = canonicalJson.encodeToString(layer4FollowUp.map { it.toDto() })
    val missingJson = canonicalJson.encodeToString(missingDataNotices.map { it.toDto() })
    val interferencesJson = canonicalJson.encodeToString(layer1Observed.reportedInterferences.map { it.name }.sorted())
    val divergencesJson = canonicalJson.encodeToString(guidelineDivergences.map { it.toDto() })
    val effectiveDigest = inputDigestSha256
        ?: sha256Hex("$observedJson|$ruleCatalogVersion|${guidelineProfile.name}|$referenceDate")

    return ClinicalInterpretationSnapshotEntity(
        // DA-03: Chave primária única (UUID v7) por linha append-only, evitando colisão
        // em cenários A -> B -> A no mesmo dia; o hash determinístico segue em `snapshotHashSha256`.
        id = persistedRowId,
        patientId = patientId,
        triggerExamId = triggerExamId,
        ruleCatalogVersionId = ruleCatalogVersion,
        guidelineProfile = guidelineProfile,
        engineVersion = engineContractVersion,
        evaluatedAt = generatedAtUtc.toEpochMilli(),
        referenceDate = referenceDate,
        engineStatus = engineStatus,
        observedInputsJson = observedJson,
        calculatedIndicatorsJson = calculatedJson,
        findingsJson = findingsJson,
        recommendationsJson = recommendationsJson,
        missingDataCodesJson = missingJson,
        detectedInterferencesJson = interferencesJson,
        guidelineDivergencesJson = divergencesJson,
        snapshotHashSha256 = snapshotIntegrityHash,
        inputDigestSha256 = effectiveDigest,
        isLatestForTrigger = true,
    )
}

/**
 * Desserialização completa de `ClinicalInterpretationSnapshotEntity` de volta ao domínio.
 * Retrocompatível com snapshots persistidos anteriormente na v1.
 */
fun ClinicalInterpretationSnapshotEntity.toDomain(
    rulesetSha256: String = "",
): ClinicalInterpretationSnapshot {
    val observedDto = canonicalJson.decodeFromString<ObservedLayerDto>(observedInputsJson)
    val calculatedDto = if (calculatedIndicatorsJson.isBlank() || calculatedIndicatorsJson == "null") {
        null
    } else {
        canonicalJson.decodeFromString<CalculatedIndicatorsDto>(calculatedIndicatorsJson)
    }
    val findingsDtos = canonicalJson.decodeFromString<List<FindingDto>>(findingsJson)
    val recommendationsDtos = canonicalJson.decodeFromString<List<FindingDto>>(recommendationsJson)
    val missingDtos = canonicalJson.decodeFromString<List<MissingDataDto>>(missingDataCodesJson)
    val divergenceDtos = canonicalJson.decodeFromString<List<DivergenceDto>>(guidelineDivergencesJson)

    return ClinicalInterpretationSnapshot(
        snapshotId = "snap-${snapshotHashSha256.take(16)}",
        generatedAtUtc = Instant.ofEpochMilli(evaluatedAt),
        referenceDate = referenceDate,
        engineContractVersion = engineVersion,
        ruleCatalogVersion = ruleCatalogVersionId,
        rulesetSha256 = rulesetSha256,
        guidelineProfile = guidelineProfile,
        engineStatus = engineStatus,
        snapshotIntegrityHash = snapshotHashSha256,
        layer1Observed = observedDto.toDomain(),
        layer2Calculated = calculatedDto?.toDomain(),
        layer3Interpretations = findingsDtos.map { it.toDomain(ruleCatalogVersionId, guidelineProfile) },
        layer4FollowUp = recommendationsDtos.map { it.toDomain(ruleCatalogVersionId, guidelineProfile) },
        guidelineDivergences = divergenceDtos.map { it.toDomain() },
        missingDataNotices = missingDtos.map { it.toDomain() },
        temporalGuidance = observedDto.temporalGuidance?.toDomain(),
    )
}

private fun sha256Hex(input: String): String =
    MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

// DTOs serializáveis estáveis para persistência imutável e desserialização fiel de snapshots
@Serializable
private data class NormalizedExamDto(
    val examId: String,
    val collectionDate: String,
    val psaTotalOriginal: String? = null,
    val originalUnit: String = PsaUnit.NG_ML.name,
    val psaTotalNgMl: String,
    val psaTotalDisplayNgMl: String,
    val psaFreeNgMl: String? = null,
    val isUndetectable: Boolean = false,
    val detectionLimitNgMl: String? = null,
    val laboratoryId: String? = null,
    val laboratoryName: String? = null,
    val assayMethod: String? = null,
    val calibrationStandard: String = CalibrationStandard.UNKNOWN.name,
    val interferences: List<String> = emptyList(),
    val isConfoundedPreAnalytical: Boolean = false,
)

@Serializable
private data class ComplementaryExamDto(
    val id: String,
    val prostateVolumeCc: String? = null,
    val lengthCm: String? = null,
    val widthCm: String? = null,
    val heightCm: String? = null,
    val modality: String,
    val examDate: String,
    val piradsScore: Int? = null,
)

@Serializable
private data class FiveAriSummaryDto(
    val medicationType: String,
    val dosage: String? = null,
    val startDate: String? = null,
    val durationDays: Long? = null,
    val isContinuousUse: Boolean,
    val isStabilized: Boolean,
)

@Serializable
private data class TemporalWindowDto(
    val minAmount: Int? = null,
    val maxAmount: Int? = null,
    val unit: String,
    val anchorType: String,
    val anchorDate: String? = null,
    val earliestDate: String? = null,
    val latestDate: String? = null,
)

@Serializable
private data class TemporalFollowUpGuidanceDto(
    val priority: String,
    val kind: String,
    val window: TemporalWindowDto? = null,
    val requiresUserConfirmation: Boolean = true,
    val requiresPhysicianDiscussion: Boolean = true,
    val allowsManualPhysicianDate: Boolean = true,
    val blockReason: String? = null,
    val sourceRuleId: String,
    val suppressedRuleIds: List<String> = emptyList(),
    val guidelineProfile: String,
    val guidelineVersion: String,
    val ruleCatalogVersion: String,
    val referenceIds: List<String> = emptyList(),
    val justificationKey: String,
    val conditionsSummary: List<String> = emptyList(),
    val sourceDataRefs: List<String> = emptyList(),
    val evaluationSnapshotId: String,
    val isPersonalIndicatorExcluded: Boolean = true,
)

@Serializable
private data class ObservedLayerDto(
    val patientAgeYears: Int,
    val riskTier: String,
    val examCount: Int,
    val latestExamDate: String?,
    val latestExamPsaNgMl: String?,
    val hasActiveFiveAri: Boolean,
    val reportedInterferences: List<String>,
    val normalizedExams: List<NormalizedExamDto> = emptyList(),
    val latestImaging: ComplementaryExamDto? = null,
    val activeFiveAriSummary: FiveAriSummaryDto? = null,
    val temporalGuidance: TemporalFollowUpGuidanceDto? = null,
)

@Serializable
private data class MetricDto(
    val status: String,
    val value: String?,
    val displayValue: String?,
    val unit: String?,
    val formulaId: String,
    val flags: List<String>,
)

@Serializable
private data class CalculatedIndicatorsDto(
    val deltaPsaAbs: MetricDto,
    val deltaPsaPct: MetricDto,
    val deltaDays: Long?,
    val freeToTotalRatioPct: MetricDto,
    val psav: MetricDto,
    val psavMeasurementCount: Int,
    val psavSpanDays: Long?,
    val psad: MetricDto,
    val psadVolumeCcExact: String? = null,
    val psadVolumeCcDisplay: String?,
    val psadVolumeModality: String? = null,
    val isStaleVolume: Boolean,
    val fiveAriNadir: MetricDto,
    val fiveAriNadirDate: String? = null,
    val deltaFromNadir: MetricDto,
    val isConfirmedRiseAboveNadir: Boolean,
)

@Serializable
private data class ExplainabilityDto(
    val analyzedDataRefs: List<String> = emptyList(),
    val ruleId: String,
    val ruleCatalogVersion: String,
    val guidelineNameAndVersion: String,
    val referenceIds: List<String> = emptyList(),
    val interferenceFactors: List<String> = emptyList(),
    val missingData: List<String> = emptyList(),
    val guidelineDivergenceSummaryKey: String? = null,
    val followUpGuidanceKey: String,
)

@Serializable
private data class FindingDto(
    val id: String,
    val ruleId: String,
    val layer: String,
    val severity: String,
    val messageKey: String,
    val messageParams: Map<String, String>,
    val referenceIds: List<String>,
    val explainability: ExplainabilityDto? = null,
    val isNonDiagnosticDisclaimerRequired: Boolean = true,
)

@Serializable
private data class MissingDataDto(
    val field: String,
    val messageKey: String,
    val affectedAnalyses: List<String>,
)

@Serializable
private data class DivergenceDto(
    val ruleId: String,
    val topic: String,
    val selectedProfile: String,
    val contrastingProfiles: List<String>,
    val messageKey: String,
    val messageParams: Map<String, String> = emptyMap(),
    val referenceIds: List<String>,
)

private fun NormalizedPsaExam.toDto(): NormalizedExamDto = NormalizedExamDto(
    examId = examId,
    collectionDate = collectionDate.toString(),
    psaTotalOriginal = psaTotalOriginal?.toPlainString(),
    originalUnit = originalUnit.name,
    psaTotalNgMl = psaTotalNgMl.toPlainString(),
    psaTotalDisplayNgMl = psaTotalDisplayNgMl.toPlainString(),
    psaFreeNgMl = psaFreeNgMl?.toPlainString(),
    isUndetectable = isUndetectable,
    detectionLimitNgMl = detectionLimitNgMl?.toPlainString(),
    laboratoryId = laboratoryId,
    laboratoryName = laboratoryName,
    assayMethod = assayMethod,
    calibrationStandard = calibrationStandard.name,
    interferences = interferences.map { it.name }.sorted(),
    isConfoundedPreAnalytical = isConfoundedPreAnalytical,
)

private fun NormalizedExamDto.toDomain(): NormalizedPsaExam = NormalizedPsaExam(
    examId = examId,
    collectionDate = LocalDate.parse(collectionDate),
    psaTotalOriginal = psaTotalOriginal?.let(::BigDecimal),
    originalUnit = PsaUnit.valueOf(originalUnit),
    psaTotalNgMl = BigDecimal(psaTotalNgMl),
    psaTotalDisplayNgMl = BigDecimal(psaTotalDisplayNgMl),
    psaFreeNgMl = psaFreeNgMl?.let(::BigDecimal),
    isUndetectable = isUndetectable,
    detectionLimitNgMl = detectionLimitNgMl?.let(::BigDecimal),
    laboratoryId = laboratoryId,
    laboratoryName = laboratoryName,
    assayMethod = assayMethod,
    calibrationStandard = CalibrationStandard.valueOf(calibrationStandard),
    interferences = interferences.mapNotNull { runCatching { InterferenceType.valueOf(it) }.getOrNull() }.toSet(),
    isConfoundedPreAnalytical = isConfoundedPreAnalytical,
)

private fun ComplementaryExam.toDto(): ComplementaryExamDto = ComplementaryExamDto(
    id = id,
    prostateVolumeCc = prostateVolumeCc?.toPlainString(),
    lengthCm = lengthCm?.toPlainString(),
    widthCm = widthCm?.toPlainString(),
    heightCm = heightCm?.toPlainString(),
    modality = modality.name,
    examDate = examDate.toString(),
    piradsScore = piradsScore,
)

private fun ComplementaryExamDto.toDomain(): ComplementaryExam = ComplementaryExam(
    id = id,
    prostateVolumeCc = prostateVolumeCc?.let(::BigDecimal),
    lengthCm = lengthCm?.let(::BigDecimal),
    widthCm = widthCm?.let(::BigDecimal),
    heightCm = heightCm?.let(::BigDecimal),
    modality = ImagingModality.valueOf(modality),
    examDate = LocalDate.parse(examDate),
    piradsScore = piradsScore,
)

private fun FiveAriObservedSummary.toDto(): FiveAriSummaryDto = FiveAriSummaryDto(
    medicationType = medicationType.name,
    dosage = dosage?.name,
    startDate = startDate?.toString(),
    durationDays = durationDays,
    isContinuousUse = isContinuousUse,
    isStabilized = isStabilized,
)

private fun FiveAriSummaryDto.toDomain(): FiveAriObservedSummary = FiveAriObservedSummary(
    medicationType = MedicationType.valueOf(medicationType),
    dosage = dosage?.let { FiveAriDosage.valueOf(it) },
    startDate = startDate?.let { LocalDate.parse(it) },
    durationDays = durationDays,
    isContinuousUse = isContinuousUse,
    isStabilized = isStabilized,
)

private fun TemporalFollowUpGuidance.toDto(): TemporalFollowUpGuidanceDto = TemporalFollowUpGuidanceDto(
    priority = priority.name,
    kind = kind.name,
    window = window?.let {
        TemporalWindowDto(
            minAmount = it.minAmount,
            maxAmount = it.maxAmount,
            unit = it.unit.name,
            anchorType = it.anchorType.name,
            anchorDate = it.anchorDate?.toString(),
            earliestDate = it.earliestDate?.toString(),
            latestDate = it.latestDate?.toString(),
        )
    },
    requiresUserConfirmation = requiresUserConfirmation,
    requiresPhysicianDiscussion = requiresPhysicianDiscussion,
    allowsManualPhysicianDate = allowsManualPhysicianDate,
    blockReason = blockReason?.name,
    sourceRuleId = sourceRuleId,
    suppressedRuleIds = suppressedRuleIds,
    guidelineProfile = guidelineProfile.name,
    guidelineVersion = guidelineVersion,
    ruleCatalogVersion = ruleCatalogVersion,
    referenceIds = referenceIds,
    justificationKey = justificationKey.key,
    conditionsSummary = conditionsSummary,
    sourceDataRefs = sourceDataRefs,
    evaluationSnapshotId = evaluationSnapshotId,
    isPersonalIndicatorExcluded = isPersonalIndicatorExcluded,
)

private fun TemporalFollowUpGuidanceDto.toDomain(): TemporalFollowUpGuidance = TemporalFollowUpGuidance(
    priority = TemporalPriority.valueOf(priority),
    kind = TemporalGuidanceKind.valueOf(kind),
    window = window?.let {
        TemporalWindowSpec(
            minAmount = it.minAmount,
            maxAmount = it.maxAmount,
            unit = TemporalUnit.valueOf(it.unit),
            anchorType = TemporalAnchorType.valueOf(it.anchorType),
            anchorDate = it.anchorDate?.let { d -> LocalDate.parse(d) },
            earliestDate = it.earliestDate?.let { d -> LocalDate.parse(d) },
            latestDate = it.latestDate?.let { d -> LocalDate.parse(d) },
        )
    },
    requiresUserConfirmation = requiresUserConfirmation,
    requiresPhysicianDiscussion = requiresPhysicianDiscussion,
    allowsManualPhysicianDate = allowsManualPhysicianDate,
    blockReason = blockReason?.let { TemporalBlockReason.valueOf(it) },
    sourceRuleId = sourceRuleId,
    suppressedRuleIds = suppressedRuleIds,
    guidelineProfile = GuidelineProfile.valueOf(guidelineProfile),
    guidelineVersion = guidelineVersion,
    ruleCatalogVersion = ruleCatalogVersion,
    referenceIds = referenceIds,
    justificationKey = ruleMessageKeyFromString(justificationKey),
    conditionsSummary = conditionsSummary,
    sourceDataRefs = sourceDataRefs,
    evaluationSnapshotId = evaluationSnapshotId,
    isPersonalIndicatorExcluded = isPersonalIndicatorExcluded,
)

private fun ObservedLayer.toDto(temporalGuidance: TemporalFollowUpGuidance?): ObservedLayerDto = ObservedLayerDto(
    patientAgeYears = patientAgeYears,
    riskTier = riskTier.name,
    examCount = normalizedExams.size,
    latestExamDate = normalizedExams.lastOrNull()?.collectionDate?.toString(),
    latestExamPsaNgMl = normalizedExams.lastOrNull()?.psaTotalNgMl?.toPlainString(),
    hasActiveFiveAri = activeFiveAriSummary != null,
    reportedInterferences = reportedInterferences.map { it.name }.sorted(),
    normalizedExams = normalizedExams.map { it.toDto() },
    latestImaging = latestImaging?.toDto(),
    activeFiveAriSummary = activeFiveAriSummary?.toDto(),
    temporalGuidance = temporalGuidance?.toDto(),
)

private fun ObservedLayerDto.toDomain(): ObservedLayer = ObservedLayer(
    patientAgeYears = patientAgeYears,
    riskTier = RiskTier.valueOf(riskTier),
    normalizedExams = normalizedExams.map { it.toDomain() },
    latestImaging = latestImaging?.toDomain(),
    activeFiveAriSummary = activeFiveAriSummary?.toDomain(),
    reportedInterferences = reportedInterferences.mapNotNull { runCatching { InterferenceType.valueOf(it) }.getOrNull() }.toSet(),
)

private fun CalculatedMetric.toDto(): MetricDto = MetricDto(
    status = status.name,
    value = value?.toPlainString(),
    displayValue = displayValue?.toPlainString(),
    unit = unit,
    formulaId = formulaId,
    flags = flags.sorted(),
)

private fun MetricDto.toDomain(): CalculatedMetric = CalculatedMetric(
    status = MetricStatus.valueOf(status),
    value = value?.let(::BigDecimal),
    displayValue = displayValue?.let(::BigDecimal),
    unit = unit,
    formulaId = formulaId,
    flags = flags.toSet(),
)

private fun CalculatedIndicators.toDto(): CalculatedIndicatorsDto = CalculatedIndicatorsDto(
    deltaPsaAbs = deltaPsaAbs.toDto(),
    deltaPsaPct = deltaPsaPct.toDto(),
    deltaDays = deltaDays,
    freeToTotalRatioPct = freeToTotalRatioPct.toDto(),
    psav = psav.toDto(),
    psavMeasurementCount = psavMeasurementCount,
    psavSpanDays = psavSpanDays,
    psad = psad.toDto(),
    psadVolumeCcExact = psadVolumeCcExact?.toPlainString(),
    psadVolumeCcDisplay = psadVolumeCcDisplay?.toPlainString(),
    psadVolumeModality = psadVolumeModality?.name,
    isStaleVolume = isStaleVolume,
    fiveAriNadir = fiveAriNadir.toDto(),
    fiveAriNadirDate = fiveAriNadirDate?.toString(),
    deltaFromNadir = deltaFromNadir.toDto(),
    isConfirmedRiseAboveNadir = isConfirmedRiseAboveNadir,
)

private fun CalculatedIndicatorsDto.toDomain(): CalculatedIndicators = CalculatedIndicators(
    deltaPsaAbs = deltaPsaAbs.toDomain(),
    deltaPsaPct = deltaPsaPct.toDomain(),
    deltaDays = deltaDays,
    freeToTotalRatioPct = freeToTotalRatioPct.toDomain(),
    psav = psav.toDomain(),
    psavMeasurementCount = psavMeasurementCount,
    psavSpanDays = psavSpanDays,
    psad = psad.toDomain(),
    psadVolumeCcExact = psadVolumeCcExact?.let(::BigDecimal),
    psadVolumeCcDisplay = psadVolumeCcDisplay?.let(::BigDecimal),
    psadVolumeModality = psadVolumeModality?.let { ImagingModality.valueOf(it) },
    isStaleVolume = isStaleVolume,
    fiveAriNadir = fiveAriNadir.toDomain(),
    fiveAriNadirDate = fiveAriNadirDate?.let { LocalDate.parse(it) },
    deltaFromNadir = deltaFromNadir.toDomain(),
    isConfirmedRiseAboveNadir = isConfirmedRiseAboveNadir,
)

private fun ClinicalFinding.toDto(): FindingDto = FindingDto(
    id = id,
    ruleId = ruleId,
    layer = layer.name,
    severity = severity.name,
    messageKey = messageKey.key,
    messageParams = messageParams,
    referenceIds = explainability.referenceIds,
    explainability = ExplainabilityDto(
        analyzedDataRefs = explainability.analyzedDataRefs,
        ruleId = explainability.ruleId,
        ruleCatalogVersion = explainability.ruleCatalogVersion,
        guidelineNameAndVersion = explainability.guidelineNameAndVersion,
        referenceIds = explainability.referenceIds,
        interferenceFactors = explainability.interferenceFactors,
        missingData = explainability.missingData,
        guidelineDivergenceSummaryKey = explainability.guidelineDivergenceSummaryKey?.key,
        followUpGuidanceKey = explainability.followUpGuidanceKey.key,
    ),
    isNonDiagnosticDisclaimerRequired = isNonDiagnosticDisclaimerRequired,
)

private fun FindingDto.toDomain(
    fallbackCatalogVersion: String,
    fallbackGuidelineProfile: GuidelineProfile,
): ClinicalFinding {
    val resolvedKey = ruleMessageKeyFromString(messageKey)
    val exp = explainability?.let {
        ExplainabilityRecord(
            analyzedDataRefs = it.analyzedDataRefs,
            ruleId = it.ruleId,
            ruleCatalogVersion = it.ruleCatalogVersion,
            guidelineNameAndVersion = it.guidelineNameAndVersion,
            referenceIds = it.referenceIds,
            interferenceFactors = it.interferenceFactors,
            missingData = it.missingData,
            guidelineDivergenceSummaryKey = it.guidelineDivergenceSummaryKey?.let(::ruleMessageKeyFromString),
            followUpGuidanceKey = ruleMessageKeyFromString(it.followUpGuidanceKey),
        )
    } ?: ExplainabilityRecord(
        analyzedDataRefs = emptyList(),
        ruleId = ruleId,
        ruleCatalogVersion = fallbackCatalogVersion,
        guidelineNameAndVersion = fallbackGuidelineProfile.name,
        referenceIds = referenceIds,
        interferenceFactors = emptyList(),
        missingData = emptyList(),
        followUpGuidanceKey = resolvedKey,
    )
    return ClinicalFinding(
        id = id,
        ruleId = ruleId,
        layer = FindingLayer.valueOf(layer),
        severity = FindingSeverity.valueOf(severity),
        messageKey = resolvedKey,
        messageParams = messageParams,
        explainability = exp,
        isNonDiagnosticDisclaimerRequired = isNonDiagnosticDisclaimerRequired,
    )
}

private fun MissingDataNotice.toDto(): MissingDataDto = MissingDataDto(
    field = field.name,
    messageKey = messageKey.key,
    affectedAnalyses = affectedAnalyses,
)

private fun MissingDataDto.toDomain(): MissingDataNotice = MissingDataNotice(
    field = MissingField.valueOf(field),
    messageKey = ruleMessageKeyFromString(messageKey),
    affectedAnalyses = affectedAnalyses,
)

private fun GuidelineDivergenceNote.toDto(): DivergenceDto = DivergenceDto(
    ruleId = ruleId,
    topic = topic,
    selectedProfile = selectedProfile.name,
    contrastingProfiles = contrastingProfiles.map { it.name },
    messageKey = messageKey.key,
    messageParams = messageParams,
    referenceIds = referenceIds,
)

private fun DivergenceDto.toDomain(): GuidelineDivergenceNote = GuidelineDivergenceNote(
    ruleId = ruleId,
    topic = topic,
    selectedProfile = GuidelineProfile.valueOf(selectedProfile),
    contrastingProfiles = contrastingProfiles.map { GuidelineProfile.valueOf(it) },
    messageKey = ruleMessageKeyFromString(messageKey),
    messageParams = messageParams,
    referenceIds = referenceIds,
)

private fun ruleMessageKeyFromString(raw: String): RuleMessageKey =
    RuleMessageKey.entries.firstOrNull { it.key == raw || it.name == raw }
        ?: RuleMessageKey.FOLLOWUP_NON_DIAGNOSTIC_MEDICAL_DISCUSSION
