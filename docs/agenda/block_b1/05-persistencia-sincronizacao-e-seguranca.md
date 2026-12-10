# 05 — Persistência Criptografada, Sincronização E2EE e Segurança

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação (Documentação — sem código)

---

## 1. Persistência Local (Room + SQLCipher — Futura Migração `v2 → v3`)

### 1.1. Novas Tabelas Propostas em `:core:database` (somente no Bloco B.2)
1. **`agenda_event`** (PK `id: String` UUID v7, FK `patient_id -> patient_profile(id) ON DELETE CASCADE`, índices em `(patient_id, status, scheduled_date, deleted_at)` e `(patient_id, suggestion_fingerprint_sha256)`):
   - Armazena origem (`CLINICAL_SUGGESTION`, `PHYSICIAN_DEFINED_DATE`, `MANUAL_REMINDER`), categoria, estado persistido (`PENDING_REVIEW`, `SCHEDULED`, `SNOOZED`, `COMPLETED`, `DECLINED`, `CANCELLED`, `SUPERSEDED`, `BLOCKED`), `clinical_priority TEXT NULL`, datas da janela clínica (imutáveis), `scheduled_date`, `snoozed_until_ms`, metadados de rastreabilidade (`source_rule_id`, `guideline_profile`, `guideline_version`, `rule_catalog_version`, `evaluation_snapshot_id`, `evaluation_date`, `justification_key`, `conditions_summary_json`, `reference_ids_json`, `suggestion_fingerprint_sha256`, `guideline_review_acknowledged_at_epoch_ms INTEGER NULL`), campos do usuário (`title`, `notes`, `linked_exam_id`, `completion_outcome`, `completed_at_ms`), controle de substituição (`superseded_by_snapshot_id`, `superseded_by_event_id`, `status_change_reason`), e metadados CRDT/sync (`created_at`, `updated_at`, `deleted_at`, `revision`, `hlc_timestamp`, `origin_device_id`).
   - *Nota:* `sourceDataRefs` e `suppressedRuleIds` permanecem no `ClinicalInterpretationSnapshot` referenciado por `evaluation_snapshot_id`.
2. **`agenda_event_audit`** (PK `id: String` UUID v7, FK `event_id -> agenda_event(id) ON DELETE CASCADE`, índice em `(event_id, occurred_at_ms)`):
   - Log estritamente *append-only* (`OnConflictStrategy.IGNORE` em sync) de todas as transições de estado.
3. **`agenda_local_dispatch`** (PK `event_id: String`, **NÃO sincronizada** na nuvem):
   - Armazena `last_notified_trigger_key: String?` e `last_notified_at_ms: Long?` exclusivamente para evitar notificações duplicadas neste dispositivo após reboot/sync.

- **Migração futura `MIGRATION_2_3`:** exclusivamente `CREATE TABLE IF NOT EXISTS` e `CREATE INDEX IF NOT EXISTS` — 100% não destrutiva, preservando integralmente as 12 tabelas existentes (validação obrigatória via `MigrationTestHelper` com `2.json → 3.json`).
- **Segurança em repouso:** herda automaticamente a criptografia SQLCipher (`AES-256`) + `DB_DEK` protegida por Android Keystore (StrongBox→TEE) já operacional em `DatabaseModule.kt`.

### 1.2. Preferências Criptografadas (`AppPreferences` em `:core:security`)
Extensão retrocompatível (com defaults seguros) em `AppPreferences` (DataStore + Google Tink AEAD):
- `agendaClinicalSuggestionsEnabled: Boolean = true` *(ignorado no `storeNeutral`)*
- `agendaNotificationsEnabled: Boolean = false` *(opt-in explícito!)*
- `agendaLeadDays: Int = 7`
- `agendaNotificationHour: Int = 9`
- `agendaNotificationMinute: Int = 0`
- `agendaStrictLockscreenPrivacy: Boolean = true`

---

## 2. Sincronização E2EE (Google Drive `appDataFolder`) e Resolução de Conflitos

### 2.1. Extensão Retrocompatível de `VaultBackupBundle` (`:core:sync`)
- Evoluir `VaultBackupBundle.schemaVersion` de `1` para `2` e adicionar listas opcionais com default `emptyList()`:
  - `val agendaEvents: List<SyncAgendaEventRecord> = emptyList()`
  - `val agendaAuditEntries: List<SyncAgendaAuditRecord> = emptyList()`
- **Retrocompatibilidade e proteção contra cliente antigo:**
  - Backups antigos (`schemaVersion = 1`, sem os novos campos) continuam decifrando perfeitamente via `ignoreUnknownKeys = true`.
  - **Regra anti-apagamento:** ao receber um bundle remoto com `schemaVersion == 1`, o cliente `v2` **preserva integralmente** seus `agendaEvents` e `agendaAuditEntries` locais (nunca interpreta ausência dos campos como exclusão) e reenvia o bundle atualizado em `schemaVersion = 2`.
- **Criptografia:** mesmo envelope `VaultCryptoEngine` (`AES-256-GCM` + AAD de 5 campos + Dual-Wrap + Commit-Last).

### 2.2. Política de Conflitos entre Dois Dispositivos (Zero LWW Silencioso)

#### Matriz Completa de Resolução (`local × remote` para o mesmo `id`)
| Combinação `local × remote` | Resolução Determinística |
| :--- | :--- |
| Igual (`revision` e conteúdo idênticos) | Sem conflito — manter. |
| Um lado `BLOCKED` (`ONCOLOGY_BLOCKED`) × qualquer outro estado | **Prevalece `BLOCKED`** (fail-safe de segurança clínica absoluta). |
| Avanço linear (`revision` estritamente maior sem edição concorrente do mesmo campo) | Aceitar avanço linear + mesclar `agendaAuditEntries` (união por `id`). |
| Ambos terminais divergentes (ex.: `COMPLETED` × `CANCELLED`, `SUPERSEDED` × `COMPLETED`) | Registra conflito em `sync_conflict_log` (`resolutionStatus = PENDING_USER_REVIEW`) e marca `SyncStatus.CONFLICT_PENDING` (nunca LWW silencioso). |
| `SCHEDULED` × `SNOOZED` com mesma `scheduledDate` | Prevalece o de maior `revision` (adiamento linear); se `scheduledDate` divergir → `PENDING_USER_REVIEW` / `CONFLICT_PENDING`. |
| Edições concorrentes de usuário (`SCHEDULED 10/01` × `SCHEDULED 25/01`, ou `SCHEDULED` × `DECLINED`/`CANCELLED`) | Registra conflito em `sync_conflict_log` (`PENDING_USER_REVIEW`) e `SyncStatus.CONFLICT_PENDING` com resolução explícita em Ajustes (`T15`). |

#### Etapa Pós-Merge de Deduplicação por `suggestionFingerprintSha256` (UUIDs distintos offline)
Quando dois dispositivos offline avaliam o mesmo exame e criam dois `AgendaEvent` (`origin == CLINICAL_SUGGESTION`) com **UUID v7 distintos**, mas idêntico `suggestionFingerprintSha256`:
1. O `SyncConflictResolver` executa uma passagem determinística pós-merge agrupando eventos `CLINICAL_SUGGESTION` pelo mesmo `(patientId, suggestionFingerprintSha256)`.
2. Prevalece a precedência: **`BLOCKED > COMPLETED > SCHEDULED/SNOOZED > DECLINED > SUPERSEDED > PENDING_REVIEW`** (desempate por `createdAtEpochMs` mais antigo e depois `id` lexicográfico).
3. O registro perdedor é marcado como `SUPERSEDED` (`DUPLICATE_FINGERPRINT_MERGED`) com `supersededByEventId` apontando para o vencedor (nunca apagado fisicamente), preservando recusas (`DECLINED`) entre dispositivos e eliminando duplicação visual na Agenda.

- **Pós-merge (`PostSyncAgendaReconciler`):** `DriveSyncWorker` (após `DriveSyncOrchestrator.synchronize(...)`) invoca `PostSyncAgendaReconciler.onPostSyncReconcile()` (implementado por `AgendaNotificationScheduler.reconcileAllFromDatabase()` em `:app`), garantindo zero notificações duplicadas via chaves `_lead`/`_day`/`_snooze` + `agenda_local_dispatch`.

---

## 3. Matriz de Ameaças, Falhas e Comportamento Seguro

| Ameaça / Falha | Risco | Comportamento Seguro Especificado |
| :--- | :---: | :--- |
| **Exposição na tela bloqueada** | Alto | `VISIBILITY_PRIVATE`/`SECRET`, texto 100% neutro, zero PHI em `WorkData`, gate biométrico `T03` ao abrir. |
| **Notificações após `wipeAllLocalData()`** | Alto | Cancelar 100% dos jobs (`cancelAllWorkByTag("agenda_notification")`) antes de concluir o wipe. |
| **Desconexão/troca de conta Google** | Médio | Desconectar conta mantém dados locais offline; trocar de conta Google exige confirmação explícita antes de mesclar ou resetar cofre (nunca mesclar contas distintas silenciosamente). |
| **Falha de descriptografia (`AEAD_BAD_TAG`)** | Alto | Rejeitar pacote remoto, manter banco local intacto e oferecer fluxo explícito de recuperação/reset já existente em `T15`. |
| **Dados sincronizados incompletos/corrompidos** | Alto | Validar `SyncAgendaEventRecord` antes de gravar no Room (datas válidas, `scheduledDate` obrigatória em `SCHEDULED`, `origin` válido); rejeitar registros corrompidos sem quebrar o app. |
| **Eventos duplicados (sync ou dupla avaliação)** | Médio | ID único UUID v7 + deduplicação de sugestões por `suggestionFingerprintSha256` + `Mutex` em `AgendaLifecycleCoordinator`. |
| **Eventos antigos como atuais (`M-01`)** | Alto | Se `clinicalEvaluationError != null`, bloquear reconciliação clínica; exibir banner `CAUTION`. |
| **Perda de agendamentos locais (reboot / kill / update)** | Médio | `BOOT_COMPLETED` + `MY_PACKAGE_REPLACED` + reconciliação na abertura do app a partir do Room. |
| **Mudança de horário ou fuso (`TIMEZONE_CHANGED`)** | Médio | `scheduledDate` é `LocalDate` (independente de fuso); `AgendaNotificationScheduler` recalcula `triggerAtEpochMs` no novo `ZoneId` sem alterar `scheduledDate`. |
| **Falha do WorkManager** | Baixo | Política de backoff exponencial para `AgendaReconcileWorker`; usuário sempre vê eventos pendentes diretamente na Agenda ao abrir o app. |
