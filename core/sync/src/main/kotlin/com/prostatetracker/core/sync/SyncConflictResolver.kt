package com.prostatetracker.core.sync

import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.PatientProfileEntity
import com.prostatetracker.core.database.entity.PsaExamEntity
import com.prostatetracker.core.database.entity.SyncConflictLogEntity
import com.prostatetracker.core.model.agenda.AgendaEventOrigin
import com.prostatetracker.core.model.agenda.AgendaEventStatus
import com.prostatetracker.core.model.agenda.AgendaStatusReason
import com.prostatetracker.core.model.agenda.AgendaTransitionActor
import com.prostatetracker.core.model.agenda.VersionVector
import com.prostatetracker.core.model.agenda.VersionVectorRelation
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.util.UUID

/**
 * Motor determinístico de resolução de conflitos multi-dispositivo (`sincronizacao-google.md` §5):
 *
 * 1. **Regra Fail-Safe Oncológica (`TC-058`):** em qualquer conflito de `PatientProfileEntity`,
 *    para TODAS as 5 flags oncológicas (`RULE-GATE-001`), `true` SEMPRE vence `false` (`local || remote`),
 *    nunca desbloqueando silenciosamente o motor preventivo.
 * 2. **Regra Preserve-on-Conflict (`TC-057`):** edições divergentes no mesmo `PsaExamEntity` (mesmo UUID)
 *    NUNCA sofrem Last-Write-Wins (LWW) silencioso — a versão local é preservada e o conflito é registrado
 *    em `SyncConflictLogEntity` com status `PENDING_USER_REVIEW`, `localPayloadJson` e `remotePayloadJson`.
 * 3. **Tombstones (`deletedAt`):** exclusões lineares propagam deterministicamente sem ressuscitar registros;
 *    porém Tombstone vs. Edição concorrente aplica Preserve-on-Conflict preservando o dado editado.
 */
class SyncConflictResolver(
    private val json: Json = DriveAppDataClient.defaultJson,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {

    fun resolvePatientProfile(
        local: PatientProfileEntity?,
        remote: PatientProfileEntity?,
        preferRemoteDescriptive: Boolean = false,
    ): SyncConflictDecision.ProfileMergeResult? {
        if (local == null && remote == null) return null
        if (local == null) {
            return SyncConflictDecision.ProfileMergeResult(
                mergedProfile = remote!!,
                oncologyFailSafeTriggered = false,
            )
        }
        if (remote == null) {
            return SyncConflictDecision.ProfileMergeResult(
                mergedProfile = local,
                oncologyFailSafeTriggered = false,
            )
        }

        val remoteWinsDescriptive = if (preferRemoteDescriptive) {
            true
        } else {
            compareCausality(
                hlcA = remote.hlcTimestamp,
                revA = remote.revision,
                updatedA = remote.updatedAt,
                hlcB = local.hlcTimestamp,
                revB = local.revision,
                updatedB = local.updatedAt,
            ) > 0
        }

        val winner = if (remoteWinsDescriptive) remote else local
        val other = if (remoteWinsDescriptive) local else remote

        // Regra Fail-Safe Oncológica (TC-058): true SEMPRE vence false em TODAS as 5 flags críticas
        val mergedPriorCancer = local.hasPriorProstateCancerDiagnosis || remote.hasPriorProstateCancerDiagnosis
        val mergedActiveSurveillance = local.onActiveSurveillance || remote.onActiveSurveillance
        val mergedProstatectomy = local.hasPriorRadicalProstatectomy || remote.hasPriorRadicalProstatectomy
        val mergedRadiotherapy = local.hasPriorProstateRadiotherapy || remote.hasPriorProstateRadiotherapy
        val mergedAdt = local.onAndrogenDeprivationTherapy || remote.onAndrogenDeprivationTherapy

        val failSafeTriggered =
            (local.hasPriorProstateCancerDiagnosis != remote.hasPriorProstateCancerDiagnosis) ||
                (local.onActiveSurveillance != remote.onActiveSurveillance) ||
                (local.hasPriorRadicalProstatectomy != remote.hasPriorRadicalProstatectomy) ||
                (local.hasPriorProstateRadiotherapy != remote.hasPriorProstateRadiotherapy) ||
                (local.onAndrogenDeprivationTherapy != remote.onAndrogenDeprivationTherapy)

        val mergedDeletedAt = when {
            local.deletedAt != null && remote.deletedAt != null -> maxOf(local.deletedAt!!, remote.deletedAt!!)
            else -> winner.deletedAt
        }

        val mergedProfile = winner.copy(
            hasPriorProstateCancerDiagnosis = mergedPriorCancer,
            onActiveSurveillance = mergedActiveSurveillance,
            hasPriorRadicalProstatectomy = mergedProstatectomy,
            hasPriorProstateRadiotherapy = mergedRadiotherapy,
            onAndrogenDeprivationTherapy = mergedAdt,
            priorCancerDiagnosisDate = winner.priorCancerDiagnosisDate ?: other.priorCancerDiagnosisDate,
            deletedAt = mergedDeletedAt,
            updatedAt = maxOf(local.updatedAt, remote.updatedAt),
            revision = maxOf(local.revision, remote.revision) + if (failSafeTriggered) 1L else 0L,
            hlcTimestamp = maxOf(local.hlcTimestamp, remote.hlcTimestamp),
        )

        return SyncConflictDecision.ProfileMergeResult(
            mergedProfile = mergedProfile,
            oncologyFailSafeTriggered = failSafeTriggered,
        )
    }

    fun resolvePsaExam(
        local: PsaExamEntity?,
        remote: PsaExamEntity?,
        nowEpochMs: Long = System.currentTimeMillis(),
        sameSourceBundleDevice: Boolean = false,
    ): SyncConflictDecision.PsaExamMergeDecision {
        if (local == null && remote != null) {
            return SyncConflictDecision.PsaExamMergeDecision.ApplyRemote(remote)
        }
        if (local != null && remote == null) {
            return SyncConflictDecision.PsaExamMergeDecision.KeepLocal(local)
        }
        requireNotNull(local)
        requireNotNull(remote)
        require(local.id == remote.id) { "Cannot resolve conflict for different exam UUIDs" }

        val sameClinicalContent = hasSameClinicalContent(local, remote)

        // Caso 1: Ambos possuem tombstone -> nunca ressuscita
        if (local.deletedAt != null && remote.deletedAt != null) {
            val remoteNewer = compareCausality(
                hlcA = remote.hlcTimestamp,
                revA = remote.revision,
                updatedA = remote.deletedAt!!,
                hlcB = local.hlcTimestamp,
                revB = local.revision,
                updatedB = local.deletedAt!!,
            ) > 0
            return if (remoteNewer) {
                SyncConflictDecision.PsaExamMergeDecision.ApplyRemote(remote)
            } else {
                SyncConflictDecision.PsaExamMergeDecision.KeepLocal(local)
            }
        }

        // Caso 2: Tombstone remoto vs. registro ativo local
        if (local.deletedAt == null && remote.deletedAt != null) {
            val linearDelete = sameClinicalContent && (
                remote.deletedAt!! >= local.updatedAt ||
                    remote.revision > local.revision ||
                    remote.hlcTimestamp > local.hlcTimestamp
                )
            return if (linearDelete) {
                // Deleção linear sem edição concorrente -> propaga tombstone sem ressuscitar
                SyncConflictDecision.PsaExamMergeDecision.ApplyRemote(remote)
            } else {
                // Preserve-on-Conflict: preserva registro editado localmente e abre log de conflito
                SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict(
                    localExam = local,
                    conflictLog = buildConflictLog(
                        local = local,
                        remote = remote,
                        reason = REASON_TOMBSTONE_VS_EDIT,
                        detectedAt = nowEpochMs,
                    ),
                )
            }
        }

        // Caso 3: Tombstone local vs. registro ativo remoto
        if (local.deletedAt != null && remote.deletedAt == null) {
            val linearDelete = sameClinicalContent && (
                local.deletedAt!! >= remote.updatedAt ||
                    local.revision > remote.revision ||
                    local.hlcTimestamp > remote.hlcTimestamp
                )
            return if (linearDelete) {
                // Deleção local linear -> tombstone vence sem ressuscitar
                SyncConflictDecision.PsaExamMergeDecision.KeepLocal(local)
            } else {
                // Edição concorrente remota contra deleção local -> Preserve-on-Conflict (mantém registro editado)
                SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict(
                    localExam = remote,
                    conflictLog = buildConflictLog(
                        local = local,
                        remote = remote,
                        reason = REASON_TOMBSTONE_VS_EDIT,
                        detectedAt = nowEpochMs,
                    ),
                )
            }
        }

        // Caso 4: Ambos ativos e conteúdo clínico idêntico -> fast-forward limpo
        if (sameClinicalContent) {
            val remoteNewer = compareCausality(
                hlcA = remote.hlcTimestamp,
                revA = remote.revision,
                updatedA = remote.updatedAt,
                hlcB = local.hlcTimestamp,
                revB = local.revision,
                updatedB = local.updatedAt,
            ) > 0
            return if (remoteNewer) {
                SyncConflictDecision.PsaExamMergeDecision.ApplyRemote(remote)
            } else {
                SyncConflictDecision.PsaExamMergeDecision.KeepLocal(local)
            }
        }

        // Caso 5: Mesmo dispositivo de origem (ou mesmo bundle deviceId) -> evolução linear (fast-forward)
        val sameOriginDevice = sameSourceBundleDevice || (
            local.originDeviceId.isNotBlank() &&
                local.originDeviceId == remote.originDeviceId
            )
        if (sameOriginDevice) {
            val remoteNewer = compareCausality(
                hlcA = remote.hlcTimestamp,
                revA = remote.revision,
                updatedA = remote.updatedAt,
                hlcB = local.hlcTimestamp,
                revB = local.revision,
                updatedB = local.updatedAt,
            ) > 0
            return if (remoteNewer) {
                SyncConflictDecision.PsaExamMergeDecision.ApplyRemote(remote)
            } else {
                SyncConflictDecision.PsaExamMergeDecision.KeepLocal(local)
            }
        }

        // Caso 6 (TC-057): Edição divergente em dois dispositivos no mesmo PsaExamEntity
        // PROIBIDO LWW SILENCIOSO -> preserva versão local e registra conflito PENDING_USER_REVIEW
        return SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict(
            localExam = local,
            conflictLog = buildConflictLog(
                local = local,
                remote = remote,
                reason = REASON_CONCURRENT_CLINICAL_EDIT,
                detectedAt = nowEpochMs,
            ),
        )
    }

    fun mergeBundles(
        localProfile: PatientProfileEntity?,
        remoteProfile: PatientProfileEntity?,
        localExams: List<PsaExamEntity>,
        remoteExams: List<PsaExamEntity>,
        nowEpochMs: Long = System.currentTimeMillis(),
        sameSourceBundleDevice: Boolean = false,
        preferRemoteDescriptiveProfile: Boolean = false,
    ): SyncConflictDecision.BatchMergeResult {
        val profileResult = resolvePatientProfile(
            local = localProfile,
            remote = remoteProfile,
            preferRemoteDescriptive = preferRemoteDescriptiveProfile,
        )

        val localById = localExams.associateBy { it.id }
        val remoteById = remoteExams.associateBy { it.id }
        val allIds = (localById.keys + remoteById.keys).sorted()

        val resolvedExams = ArrayList<PsaExamEntity>(allIds.size)
        val conflicts = ArrayList<SyncConflictLogEntity>()

        for (examId in allIds) {
            when (
                val decision = resolvePsaExam(
                    local = localById[examId],
                    remote = remoteById[examId],
                    nowEpochMs = nowEpochMs,
                    sameSourceBundleDevice = sameSourceBundleDevice,
                )
            ) {
                is SyncConflictDecision.PsaExamMergeDecision.KeepLocal -> resolvedExams.add(decision.exam)
                is SyncConflictDecision.PsaExamMergeDecision.ApplyRemote -> resolvedExams.add(decision.exam)
                is SyncConflictDecision.PsaExamMergeDecision.PreserveLocalAndLogConflict -> {
                    resolvedExams.add(decision.localExam)
                    conflicts.add(decision.conflictLog)
                }
            }
        }

        return SyncConflictDecision.BatchMergeResult(
            mergedProfile = profileResult?.mergedProfile,
            oncologyFailSafeTriggered = profileResult?.oncologyFailSafeTriggered ?: false,
            resolvedExams = resolvedExams,
            conflicts = conflicts,
        )
    }

    /**
     * Mescla eventos da Agenda (`local x remote`) com zero LWW silencioso (`05` §2.2):
     * - Regra anti-apagamento `v1 -> v2` (`B2-INFO-01`): se `remoteSchemaVersion < 2 && remote.isEmpty()`,
     *   preserva integralmente todos os eventos locais.
     * - Fail-safe oncológico (`TB-035`): `BLOCKED (BLOCKED_ONCOLOGY_GATE)` sempre prevalece.
     * - Terminais divergentes e edições concorrentes de usuário geram `SyncConflictLogEntity`
     *   com `resolutionStatus = STATUS_PENDING_USER_REVIEW` (`TB-034`).
     * - Etapa pós-merge de deduplicação por `(patientId, suggestionFingerprintSha256)` para UUIDs distintos
     *   offline (`TB-044`).
     */
    fun mergeAgendaEvents(
        local: List<AgendaEventEntity>,
        remote: List<AgendaEventEntity>,
        remoteSchemaVersion: Int = 3,
        nowEpochMs: Long = System.currentTimeMillis(),
        sameSourceBundleDevice: Boolean = false,
        localDeviceId: String = "",
    ): SyncConflictDecision.AgendaEventMergeResult {
        if (remoteSchemaVersion < 2 && remote.isEmpty()) {
            return SyncConflictDecision.AgendaEventMergeResult(
                resolvedEvents = local,
                conflicts = emptyList(),
            )
        }

        // Valida limite de 64 entradas em todos os vetores antes de mesclar (Garantia G2, sem descarte)
        local.forEach { VersionVector.fromJson(it.versionVectorJson) }
        remote.forEach { VersionVector.fromJson(it.versionVectorJson) }

        val localById = local.associateBy { it.id }
        val remoteById = remote.associateBy { it.id }
        val allIds = (localById.keys + remoteById.keys).sorted()

        val mergedById = LinkedHashMap<String, AgendaEventEntity>(allIds.size)
        val conflicts = ArrayList<SyncConflictLogEntity>()
        val conflictAudits = ArrayList<AgendaEventAuditEntity>()

        for (eventId in allIds) {
            val l = localById[eventId]
            val r = remoteById[eventId]
            when {
                l == null -> mergedById[eventId] = r!!
                r == null -> mergedById[eventId] = l
                else -> {
                    val resolution = resolveSingleAgendaEvent(
                        local = l,
                        remote = r,
                        nowEpochMs = nowEpochMs,
                        sameSourceBundleDevice = sameSourceBundleDevice,
                        localDeviceId = localDeviceId,
                    )
                    mergedById[eventId] = resolution.resolvedEntity
                    if (resolution.conflictLog != null) {
                        conflicts.add(resolution.conflictLog)
                    }
                    if (resolution.conflictAudit != null) {
                        conflictAudits.add(resolution.conflictAudit)
                    }
                }
            }
        }

        // Etapa pós-merge de deduplicação por (patientId, suggestionFingerprintSha256) (TB-044)
        val deduplicationAudits = ArrayList<AgendaEventAuditEntity>()
        val clinicalGroups = mergedById.values
            .filter {
                it.origin == AgendaEventOrigin.CLINICAL_SUGGESTION.name &&
                    it.deletedAt == null &&
                    !it.suggestionFingerprintSha256.isNullOrBlank()
            }
            .groupBy { it.patientId to it.suggestionFingerprintSha256!! }

        for ((_, group) in clinicalGroups) {
            if (group.size <= 1) continue
            val sorted = group.sortedWith(
                compareBy<AgendaEventEntity>(
                    { agendaPrecedenceRank(it.status) },
                    { it.createdAt },
                    { it.id },
                ),
            )
            val winner = sorted.first()
            for (loser in sorted.drop(1)) {
                if (loser.status == AgendaEventStatus.SUPERSEDED.name &&
                    loser.supersededByEventId == winner.id
                ) {
                    continue
                }
                val loserVector = VersionVector.fromJson(loser.versionVectorJson)
                val updatedVector = if (localDeviceId.isNotBlank()) {
                    loserVector.increment(localDeviceId)
                } else {
                    loserVector
                }
                val superseded = loser.copy(
                    status = AgendaEventStatus.SUPERSEDED.name,
                    scheduledDate = null,
                    snoozedUntilEpochMs = null,
                    supersededByEventId = winner.id,
                    statusChangeReason = AgendaStatusReason.DUPLICATE_FINGERPRINT_MERGED.name,
                    updatedAt = nowEpochMs,
                    revision = loser.revision + 1L,
                    originDeviceId = localDeviceId.ifBlank { loser.originDeviceId },
                    versionVectorJson = updatedVector.toCanonicalJson(),
                )
                mergedById[loser.id] = superseded
                deduplicationAudits.add(
                    AgendaEventAuditEntity(
                        id = idGenerator(),
                        eventId = loser.id,
                        fromStatus = loser.status,
                        toStatus = AgendaEventStatus.SUPERSEDED.name,
                        reason = AgendaStatusReason.DUPLICATE_FINGERPRINT_MERGED.name,
                        actor = AgendaTransitionActor.SYNC_MERGE.name,
                        previousScheduledDate = loser.scheduledDate,
                        newScheduledDate = null,
                        occurredAtMs = nowEpochMs,
                    ),
                )
            }
        }

        return SyncConflictDecision.AgendaEventMergeResult(
            resolvedEvents = mergedById.values.toList(),
            conflicts = conflicts,
            deduplicationAudits = deduplicationAudits,
            conflictAudits = conflictAudits,
        )
    }

    /**
     * União pura (*set-union*) por `id` do log append-only `agenda_event_audit`.
     */
    fun mergeAgendaAuditEntries(
        local: List<AgendaEventAuditEntity>,
        remote: List<AgendaEventAuditEntity>,
    ): List<AgendaEventAuditEntity> {
        val byId = LinkedHashMap<String, AgendaEventAuditEntity>(local.size + remote.size)
        local.forEach { byId[it.id] = it }
        remote.forEach { byId.putIfAbsent(it.id, it) }
        return byId.values.sortedWith(compareBy<AgendaEventAuditEntity>({ it.occurredAtMs }, { it.id }))
    }

    /**
     * Decodifica a escolha explícita do usuário em `T15` para um conflito de `AGENDA_EVENT` (Garantia G3).
     * Calcula `resolvedVector = localVector.join(remoteVector).increment(localDeviceId)` para garantir
     * convergência causal automática (`AFTER` ambas as versões) sem loop de conflito.
     *
     * Retorna o par `(resolvedEntity, auditEntry)` com `reason = SYNC_CONFLICT_RESOLVED_BY_USER` e `actor = USER`.
     */
    fun resolveAgendaConflictSelection(
        conflictLog: SyncConflictLogEntity,
        keepLocal: Boolean,
        resolvedAtEpochMs: Long = System.currentTimeMillis(),
        localDeviceId: String,
    ): Pair<AgendaEventEntity, AgendaEventAuditEntity> {
        require(conflictLog.entityType == ENTITY_TYPE_AGENDA_EVENT) {
            "Expected conflict entityType=$ENTITY_TYPE_AGENDA_EVENT, got ${conflictLog.entityType}"
        }
        require(localDeviceId.isNotBlank()) {
            "Valid localInstallationDeviceId is required to resolve an agenda sync conflict"
        }
        val localRecord = json.decodeFromString<SyncAgendaEventRecord>(conflictLog.localPayloadJson)
        val remoteRecord = json.decodeFromString<SyncAgendaEventRecord>(conflictLog.remotePayloadJson)
        val localEntity = localRecord.toEntity()
        val remoteEntity = remoteRecord.toEntity()

        val localVector = VersionVector.of(localRecord.versionVector)
        val remoteVector = VersionVector.of(remoteRecord.versionVector)
        val resolvedVector = localVector.join(remoteVector).increment(localDeviceId)

        val chosen = if (keepLocal) localEntity else remoteEntity
        val other = if (keepLocal) remoteEntity else localEntity

        val resolvedEntity = chosen.copy(
            revision = maxOf(chosen.revision, other.revision) + 1L,
            updatedAt = maxOf(resolvedAtEpochMs, maxOf(chosen.updatedAt, other.updatedAt)),
            originDeviceId = localDeviceId,
            versionVectorJson = resolvedVector.toCanonicalJson(),
        )
        val auditEntry = AgendaEventAuditEntity(
            id = idGenerator(),
            eventId = chosen.id,
            fromStatus = localEntity.status,
            toStatus = chosen.status,
            reason = AgendaStatusReason.SYNC_CONFLICT_RESOLVED_BY_USER.name,
            actor = AgendaTransitionActor.USER.name,
            previousScheduledDate = localEntity.scheduledDate,
            newScheduledDate = chosen.scheduledDate,
            occurredAtMs = resolvedAtEpochMs,
        )
        return resolvedEntity to auditEntry
    }

    private data class SingleAgendaResolution(
        val resolvedEntity: AgendaEventEntity,
        val conflictLog: SyncConflictLogEntity? = null,
        val conflictAudit: AgendaEventAuditEntity? = null,
    )

    private fun resolveSingleAgendaEvent(
        local: AgendaEventEntity,
        remote: AgendaEventEntity,
        nowEpochMs: Long,
        sameSourceBundleDevice: Boolean,
        localDeviceId: String,
    ): SingleAgendaResolution {
        // 1. Validação de limite de 64 entradas sem descarte (Garantia G2)
        val vLocal = VersionVector.fromJson(local.versionVectorJson)
        val vRemote = VersionVector.fromJson(remote.versionVectorJson)

        // 2. Conteúdo e estado idênticos -> sem conflito (preserva vLocal se backup legado v2 com vRemote vazio)
        if (hasSameAgendaContent(local, remote)) {
            return when {
                vLocal.isNotEmpty && vRemote.isNotEmpty -> {
                    val joined = vLocal.join(vRemote)
                    val winner = when (vLocal.compareToCausal(vRemote)) {
                        VersionVectorRelation.BEFORE -> remote
                        VersionVectorRelation.AFTER -> local
                        else -> {
                            val remoteWins = compareCausality(
                                hlcA = remote.hlcTimestamp,
                                revA = remote.revision,
                                updatedA = remote.updatedAt,
                                hlcB = local.hlcTimestamp,
                                revB = local.revision,
                                updatedB = local.updatedAt,
                            ) > 0
                            if (remoteWins) remote else local
                        }
                    }
                    SingleAgendaResolution(
                        resolvedEntity = winner.copy(versionVectorJson = joined.toCanonicalJson()),
                    )
                }
                vRemote.isEmpty -> {
                    // Garantia G4: backup v2 com conteúdo idêntico preserva vLocal intacto
                    SingleAgendaResolution(resolvedEntity = local)
                }
                else -> {
                    // vLocal vazio e vRemote com vetor válido -> adota vetor remoto
                    SingleAgendaResolution(resolvedEntity = remote)
                }
            }
        }

        // 3. Fail-safe oncológico absoluto (TB-035 / TC-CONC-012): BLOCKED_ONCOLOGY_GATE sempre prevalece
        val localOncologyBlocked = isOncologyBlocked(local)
        val remoteOncologyBlocked = isOncologyBlocked(remote)
        if (localOncologyBlocked != remoteOncologyBlocked) {
            val winner = if (localOncologyBlocked) local else remote
            val joined = vLocal.join(vRemote)
            val resolvedVector = if (localDeviceId.isNotBlank()) joined.increment(localDeviceId) else joined
            return SingleAgendaResolution(
                resolvedEntity = winner.copy(
                    revision = maxOf(local.revision, remote.revision) + 1L,
                    updatedAt = maxOf(local.updatedAt, remote.updatedAt),
                    originDeviceId = localDeviceId.ifBlank { winner.originDeviceId },
                    versionVectorJson = resolvedVector.toCanonicalJson(),
                ),
            )
        }

        // 4. Causalidade formal via VersionVector quando ambos os vetores estão presentes (Garantia G2)
        if (vLocal.isNotEmpty && vRemote.isNotEmpty) {
            return when (vLocal.compareToCausal(vRemote)) {
                VersionVectorRelation.BEFORE -> {
                    // V_L < V_R: fast-forward limpo para remote (cobre N->N+1, N->N+2, tombstone linear, clock skew)
                    SingleAgendaResolution(resolvedEntity = remote)
                }
                VersionVectorRelation.AFTER -> {
                    // V_L > V_R: pacote remoto antigo/fora de ordem -> mantém local
                    SingleAgendaResolution(resolvedEntity = local)
                }
                VersionVectorRelation.EQUAL -> {
                    // Mesmo vetor causal com conteúdo divergente (anomalia/corrupção) -> conflito explícito, zero LWW
                    buildExplicitAgendaConflict(
                        local = local,
                        remote = remote,
                        reason = REASON_AGENDA_CONCURRENT_EDIT,
                        nowEpochMs = nowEpochMs,
                    )
                }
                VersionVectorRelation.CONCURRENT -> {
                    // V_L || V_R -> conflito explícito PENDING_USER_REVIEW + auditoria SYNC_CONFLICT_DETECTED (G3 / D-B31-03)
                    val reason = classifyAgendaConflictReason(local, remote)
                    buildExplicitAgendaConflict(
                        local = local,
                        remote = remote,
                        reason = reason,
                        nowEpochMs = nowEpochMs,
                    )
                }
            }
        }

        // 5. Fallback conservador para registros legados v2 (vLocal.isEmpty || vRemote.isEmpty — Garantia G4)
        val sameOriginDevice = sameSourceBundleDevice || (
            local.originDeviceId.isNotBlank() &&
                local.originDeviceId == remote.originDeviceId
            )
        if (sameOriginDevice) {
            val remoteWins = compareCausality(
                hlcA = remote.hlcTimestamp,
                revA = remote.revision,
                updatedA = remote.updatedAt,
                hlcB = local.hlcTimestamp,
                revB = local.revision,
                updatedB = local.updatedAt,
            ) > 0
            return SingleAgendaResolution(resolvedEntity = if (remoteWins) remote else local)
        }

        // Causalidade desconhecida com divergência entre dispositivos distintos -> conflito explícito (zero LWW!)
        val reason = classifyAgendaConflictReason(local, remote)
        return buildExplicitAgendaConflict(
            local = local,
            remote = remote,
            reason = reason,
            nowEpochMs = nowEpochMs,
        )
    }

    private fun classifyAgendaConflictReason(
        local: AgendaEventEntity,
        remote: AgendaEventEntity,
    ): String {
        val localStatus = runCatching { AgendaEventStatus.valueOf(local.status) }.getOrNull()
        val remoteStatus = runCatching { AgendaEventStatus.valueOf(remote.status) }.getOrNull()

        if (localStatus != null && remoteStatus != null && localStatus.isTerminal && remoteStatus.isTerminal) {
            return if (localStatus != remoteStatus) {
                REASON_AGENDA_DIVERGENT_TERMINAL
            } else {
                REASON_AGENDA_CONCURRENT_EDIT
            }
        }

        val isScheduledVsSnoozed =
            (localStatus == AgendaEventStatus.SCHEDULED && remoteStatus == AgendaEventStatus.SNOOZED) ||
                (localStatus == AgendaEventStatus.SNOOZED && remoteStatus == AgendaEventStatus.SCHEDULED)
        if (isScheduledVsSnoozed) {
            return if (local.scheduledDate != remote.scheduledDate) {
                REASON_AGENDA_SNOOZE_DATE_DIVERGENCE
            } else {
                // Decisão D-B31-03: SCHEDULED x SNOOZED concorrente com mesma data -> conflito explícito
                REASON_AGENDA_CONCURRENT_EDIT
            }
        }

        return REASON_AGENDA_CONCURRENT_EDIT
    }

    private fun buildExplicitAgendaConflict(
        local: AgendaEventEntity,
        remote: AgendaEventEntity,
        reason: String,
        nowEpochMs: Long,
    ): SingleAgendaResolution {
        // B3-AUD-BAIXO-02: em tombstone concorrente (localDeleted && !remoteDeleted), preservar o registro ativo (remote) em tela
        val displayedEntity = if (local.deletedAt != null && remote.deletedAt == null) remote else local
        val conflictLog = buildAgendaConflictLog(
            local = local,
            remote = remote,
            reason = reason,
            detectedAt = nowEpochMs,
        )
        val conflictAudit = AgendaEventAuditEntity(
            id = idGenerator(),
            eventId = local.id,
            fromStatus = local.status,
            toStatus = displayedEntity.status,
            reason = AgendaStatusReason.SYNC_CONFLICT_DETECTED.name,
            actor = AgendaTransitionActor.SYNC_MERGE.name,
            previousScheduledDate = local.scheduledDate,
            newScheduledDate = displayedEntity.scheduledDate,
            occurredAtMs = nowEpochMs,
        )
        return SingleAgendaResolution(
            resolvedEntity = displayedEntity,
            conflictLog = conflictLog,
            conflictAudit = conflictAudit,
        )
    }

    private fun isOncologyBlocked(entity: AgendaEventEntity): Boolean =
        entity.status == AgendaEventStatus.BLOCKED.name &&
            entity.statusChangeReason == AgendaStatusReason.BLOCKED_ONCOLOGY_GATE.name

    private fun agendaPrecedenceRank(status: String): Int = when (status) {
        AgendaEventStatus.BLOCKED.name -> 0
        AgendaEventStatus.COMPLETED.name -> 1
        AgendaEventStatus.SCHEDULED.name,
        AgendaEventStatus.SNOOZED.name,
        -> 2
        AgendaEventStatus.DECLINED.name -> 3
        AgendaEventStatus.CANCELLED.name,
        AgendaEventStatus.SUPERSEDED.name,
        -> 4
        AgendaEventStatus.PENDING_REVIEW.name -> 5
        else -> 6
    }

    private fun hasSameAgendaContent(a: AgendaEventEntity, b: AgendaEventEntity): Boolean =
        a.patientId == b.patientId &&
            a.origin == b.origin &&
            a.category == b.category &&
            a.status == b.status &&
            a.clinicalPriority == b.clinicalPriority &&
            a.scheduledDate == b.scheduledDate &&
            a.snoozedUntilEpochMs == b.snoozedUntilEpochMs &&
            a.completedAtEpochMs == b.completedAtEpochMs &&
            a.completionOutcome == b.completionOutcome &&
            a.linkedExamId == b.linkedExamId &&
            a.title == b.title &&
            a.notes == b.notes &&
            a.notificationEnabled == b.notificationEnabled &&
            a.guidelineReviewAcknowledgedAtEpochMs == b.guidelineReviewAcknowledgedAtEpochMs &&
            a.statusChangeReason == b.statusChangeReason &&
            a.deletedAt == b.deletedAt

    private fun buildAgendaConflictLog(
        local: AgendaEventEntity,
        remote: AgendaEventEntity,
        reason: String,
        detectedAt: Long,
    ): SyncConflictLogEntity = SyncConflictLogEntity(
        id = idGenerator(),
        entityType = ENTITY_TYPE_AGENDA_EVENT,
        entityId = local.id,
        localPayloadJson = json.encodeToString(local.toSyncRecord()),
        remotePayloadJson = json.encodeToString(remote.toSyncRecord()),
        conflictReason = reason,
        resolutionStatus = STATUS_PENDING_USER_REVIEW,
        detectedAt = detectedAt,
        resolvedAt = null,
    )

    private fun buildConflictLog(
        local: PsaExamEntity,
        remote: PsaExamEntity,
        reason: String,
        detectedAt: Long,
    ): SyncConflictLogEntity = SyncConflictLogEntity(
        id = idGenerator(),
        entityType = ENTITY_TYPE_PSA_EXAM,
        entityId = local.id,
        localPayloadJson = json.encodeToString(local.toSyncRecord()),
        remotePayloadJson = json.encodeToString(remote.toSyncRecord()),
        conflictReason = reason,
        resolutionStatus = STATUS_PENDING_USER_REVIEW,
        detectedAt = detectedAt,
        resolvedAt = null,
    )

    private fun hasSameClinicalContent(a: PsaExamEntity, b: PsaExamEntity): Boolean =
        a.patientId == b.patientId &&
            a.laboratoryId == b.laboratoryId &&
            a.collectionDate == b.collectionDate &&
            a.originalUnit == b.originalUnit &&
            a.isUndetectable == b.isUndetectable &&
            bigDecimalEquals(a.detectionLimitNgMl, b.detectionLimitNgMl) &&
            bigDecimalEquals(a.psaTotalOriginal, b.psaTotalOriginal) &&
            bigDecimalEquals(a.psaTotalNgMl, b.psaTotalNgMl) &&
            bigDecimalEquals(a.psaFreeOriginal, b.psaFreeOriginal) &&
            bigDecimalEquals(a.psaFreeNgMl, b.psaFreeNgMl) &&
            a.psaFreeUnit == b.psaFreeUnit &&
            a.assayMethodSnapshot == b.assayMethodSnapshot &&
            a.calibrationStandard == b.calibrationStandard &&
            bigDecimalEquals(a.labRefRangeMinNgMl, b.labRefRangeMinNgMl) &&
            bigDecimalEquals(a.labRefRangeMaxNgMl, b.labRefRangeMaxNgMl) &&
            a.labProtocolCode == b.labProtocolCode &&
            a.clinicalEventTag == b.clinicalEventTag &&
            a.notes == b.notes &&
            a.attachmentRefId == b.attachmentRefId &&
            a.attachmentSha256 == b.attachmentSha256

    private fun bigDecimalEquals(a: BigDecimal?, b: BigDecimal?): Boolean {
        if (a == null && b == null) return true
        if (a == null || b == null) return false
        return a.compareTo(b) == 0
    }

    private fun compareCausality(
        hlcA: String,
        revA: Long,
        updatedA: Long,
        hlcB: String,
        revB: Long,
        updatedB: Long,
    ): Int {
        if (hlcA.isNotBlank() && hlcB.isNotBlank() && hlcA != hlcB) {
            return hlcA.compareTo(hlcB)
        }
        if (revA != revB) {
            return revA.compareTo(revB)
        }
        return updatedA.compareTo(updatedB)
    }

    companion object {
        const val ENTITY_TYPE_PSA_EXAM = "PSA_EXAM"
        const val ENTITY_TYPE_AGENDA_EVENT = "AGENDA_EVENT"
        const val STATUS_PENDING_USER_REVIEW = "PENDING_USER_REVIEW"
        const val REASON_CONCURRENT_CLINICAL_EDIT = "CONCURRENT_CLINICAL_EDIT"
        const val REASON_TOMBSTONE_VS_EDIT = "TOMBSTONE_VS_EDIT"
        const val REASON_AGENDA_CONCURRENT_EDIT = "AGENDA_CONCURRENT_EDIT"
        const val REASON_AGENDA_DIVERGENT_TERMINAL = "AGENDA_DIVERGENT_TERMINAL"
        const val REASON_AGENDA_SNOOZE_DATE_DIVERGENCE = "AGENDA_SNOOZE_DATE_DIVERGENCE"
    }
}
