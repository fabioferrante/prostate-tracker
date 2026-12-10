package com.prostatetracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.prostatetracker.core.database.entity.AgendaEventAuditEntity
import com.prostatetracker.core.database.entity.AgendaEventEntity
import com.prostatetracker.core.database.entity.AgendaLocalDispatchEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AgendaDao {

    @Query(
        "SELECT * FROM agenda_event WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY COALESCE(scheduled_date, clinical_window_min_date, '9999-12-31') ASC, created_at DESC",
    )
    fun observeByPatient(patientId: String): Flow<List<AgendaEventEntity>>

    @Query(
        "SELECT * FROM agenda_event WHERE patient_id = :patientId AND deleted_at IS NULL " +
            "ORDER BY COALESCE(scheduled_date, clinical_window_min_date, '9999-12-31') ASC, created_at DESC",
    )
    suspend fun getByPatient(patientId: String): List<AgendaEventEntity>

    @Query(
        "SELECT * FROM agenda_event WHERE deleted_at IS NULL AND status IN ('SCHEDULED', 'SNOOZED')",
    )
    suspend fun getAllScheduledOrSnoozed(): List<AgendaEventEntity>

    @Query("SELECT * FROM agenda_event WHERE id = :eventId LIMIT 1")
    suspend fun getById(eventId: String): AgendaEventEntity?

    @Query("SELECT * FROM agenda_event WHERE patient_id = :patientId ORDER BY created_at ASC")
    suspend fun getAllIncludingDeletedByPatientForSync(patientId: String): List<AgendaEventEntity>

    @Query("SELECT * FROM agenda_event ORDER BY created_at ASC")
    suspend fun getAllIncludingDeletedForSync(): List<AgendaEventEntity>

    @Upsert
    suspend fun upsertEvent(entity: AgendaEventEntity)

    @Upsert
    suspend fun upsertEvents(entities: List<AgendaEventEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun appendAudit(entry: AgendaEventAuditEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun appendAudits(entries: List<AgendaEventAuditEntity>)

    @Query("SELECT * FROM agenda_event_audit WHERE event_id = :eventId ORDER BY occurred_at_ms ASC")
    fun observeAuditByEvent(eventId: String): Flow<List<AgendaEventAuditEntity>>

    @Query("SELECT * FROM agenda_event_audit WHERE event_id = :eventId ORDER BY occurred_at_ms ASC")
    suspend fun getAuditByEvent(eventId: String): List<AgendaEventAuditEntity>

    @Query("SELECT * FROM agenda_event_audit ORDER BY occurred_at_ms ASC")
    suspend fun getAllAuditForSync(): List<AgendaEventAuditEntity>

    @Query("SELECT * FROM agenda_local_dispatch WHERE event_id = :eventId LIMIT 1")
    suspend fun getLocalDispatch(eventId: String): AgendaLocalDispatchEntity?

    @Upsert
    suspend fun upsertLocalDispatch(entity: AgendaLocalDispatchEntity)

    @Query("DELETE FROM agenda_local_dispatch WHERE event_id = :eventId")
    suspend fun deleteLocalDispatch(eventId: String)

    @Query("DELETE FROM agenda_local_dispatch")
    suspend fun deleteAllLocalDispatches()

    @Query("DELETE FROM agenda_event_audit")
    suspend fun deleteAllAuditEntries()

    @Query("DELETE FROM agenda_event")
    suspend fun deleteAllEvents()

    @Transaction
    suspend fun deleteAllAgendaData() {
        deleteAllLocalDispatches()
        deleteAllAuditEntries()
        deleteAllEvents()
    }
}
