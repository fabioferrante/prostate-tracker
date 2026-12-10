# Relatório Final — Bloco B.3.2: Implementação da Resolução Causal de Concorrência Offline (Version Vector)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Data:** 09/12/2026  
**Base documental:** `docs/agenda/block_b3_1/` (`01` a `05`)  
**Veredito Final:** **APROVADO (100% ENCERRADO)** — todos os achados da auditoria independente (`MÉDIO-01`, `BAIXO-01`, `BAIXO-02`) e a reexecução de `Stage22VisualEvidenceInstrumentedTest` no `storeNeutralDebug` (`1/1 PASS`, fechando `23/23`) foram concluídos com êxito.

---

## 1. Plano e Implementação Executada (10 Módulos Preservados)

### Fase 1 — Identidade Causal por Instalação (`G1`, `:core:security` + `:app`)
- `AppPreferences.kt`: `localInstallationDeviceId: String? = null` e `localInstallationIdentityInitialized: Boolean = false` (redactados no `toString()`).
- `InstallationIdentityException.kt`: `InstallationIdentityCorruptedException` para comportamento *fail-closed*.
- `SecurePreferencesStore.kt`: `getOrCreateLocalDeviceId()`, `requireValidLocalDeviceId()`, `recoverLocalDeviceIdExplicitly()`, validação estrita UUID sem regeneração silenciosa quando corrompido, reset em `clearAll()`.
- `MainViewModel.kt`: bootstrap no `init`, `requireValidLocalDeviceId()` em todas as mutações da Agenda, `resolveSyncConflict`, `ensureSyncKeyAndMetadataReady` (com erro explícito `IDENTITY_CORRUPTED`), `resetRemoteVaultAndResync` e reset da identidade em `wipeAllLocalData()` (`MÉDIO-01`).
- `AgendaNotificationWorker.kt`: usa `preferencesRepository.requireValidLocalDeviceId()`.

### Fase 2 — Modelo `VersionVector` JVM Puro (`G2`, `:core:model`)
- `VersionVector.kt`: `VersionVectorRelation` (`BEFORE`, `AFTER`, `EQUAL`, `CONCURRENT`), `VersionVectorLimitExceededException`, `MAX_ENTRIES = 64` (bloqueia com erro explícito sem jamais descartar/truncar), `increment`, `compareToCausal`, `join`, `toCanonicalJson()`, `fromJson()`.
- `AgendaModels.kt` & `AgendaPolicyEngine.kt`: `versionVector` em `AgendaEvent` + motivos `SYNC_CONFLICT_DETECTED` e `SYNC_CONFLICT_RESOLVED_BY_USER`.

### Fase 3 — Migração Room `v3 → v4` (`G4`, `:core:database`)
- `AgendaEntities.kt`: coluna `version_vector_json TEXT NOT NULL DEFAULT '{}'` exclusivamente em `agenda_event` (`psa_exam` e `agenda_event_audit` inalteradas).
- `ProstateTrackerDatabase.kt` (`version = 4`, `MIGRATION_3_4`) e `DatabaseModule.kt` (sem `fallbackToDestructiveMigration`).
- Schema exportado via KSP: `core/database/schemas/com.prostatetracker.core.database.ProstateTrackerDatabase/4.json`.
- Validado via `Migration3To4Test` (JUnit 5) e `RoomMigration3To4InstrumentedTest` (`MigrationTestHelper` `3.json → 4.json` no Android 16).

### Fases 4, 5 e 6 — Backup `schemaVersion = 3` e Resolução Causal (`G3`, `G4`, `G5`, `D-B31-03`, `:core:data` + `:core:sync`)
- `SyncModels.kt`: `VaultBackupBundle.schemaVersion = 3`, `SyncAgendaEventRecord.versionVector` (validando limite 64 e contadores `> 0`), zero `localInstallationDeviceId` no bundle.
- `SyncConflictResolver.kt`: comparação causal `BEFORE`/`AFTER`/`EQUAL`/`CONCURRENT`, `D-B31-03` (`SCHEDULED × SNOOZED` concorrente sempre conflito explícito mesmo com `scheduledDate` igual), `EQUAL` divergente abre conflito (zero LWW), tombstone concorrente preserva registro ativo (`B3-AUD-BAIXO-02`), tombstone linear sobre terminal (`B3-AUD-BAIXO-01`), fail-safe `BLOCKED_ONCOLOGY_GATE`, `SYNC_CONFLICT_DETECTED` + `resolveAgendaConflictSelection` retornando `Pair<AgendaEventEntity, AgendaEventAuditEntity>` com `resolvedVector = join(local, remote).increment(localDeviceId)` e `SYNC_CONFLICT_RESOLVED_BY_USER`.
- `DriveSyncOrchestrator.kt` (`SCHEMA_VERSION = 3`) e `DriveSyncWorker.kt` (guarda *fail-closed* `IDENTITY_CORRUPTED` + persistência pós-merge atômica via `DatabaseTransactionRunner`, `BAIXO-02`).

---

## 2. Matriz e Resultados Reais de Testes, Builds e DEX

| Verificação | Resultado Real | Evidência |
| :--- | :---: | :--- |
| **Testes Unitários Debug (`44` XMLs)** | **`323` execuções** (`290` únicos + `33` duplicados), **`0` falhas, `0` ignorados** | Inclui `InstallationIdentityTest` (`7/7`), `VersionVectorTest` (`8/8`), `Migration3To4Test` (`1/1`), `VersionVectorCausalSyncTest` (`19/19`, `TC-CONC-001`..`020`), `AgendaSyncAndConflictTest` (`9/9`), `MultiDeviceSyncBackupHomologationTest` (`9/9`), `:app` `personalDebug` (`33/33`) e `storeNeutralDebug` (`33/33`) |
| **Instrumentados `:core:database` (`Pixel_7` Android 16)** | **`2/2` APROVADOS** | `RoomMigration2To3InstrumentedTest` (`1/1`) + `RoomMigration3To4InstrumentedTest` (`1/1`, `TC-CONC-016` `3.json → 4.json`) |
| **Instrumentados `:app:personalDebug` (`Pixel_7` Android 16)** | **`23/23` APROVADOS** | `0` falhas, `0` ignorados |
| **Instrumentados `:app:storeNeutralDebug` (`Pixel_7` Android 16)** | **`23/23` APROVADOS** | `22/23` na rodada global + reexecução isolada de `Stage22VisualEvidenceInstrumentedTest` com tela ativa (`1/1 PASS`, `BUILD SUCCESSFUL in 1m 5s`), comprovando que o timeout anterior era apenas tela apagada do emulador |
| **Builds dos Flavors** | **`BUILD SUCCESSFUL`** | `assemblePersonalDebug` + `assembleStoreNeutralDebug` (pós-correções da auditoria) |
| **Inspeção DEX (`app-storeNeutral-debug.apk`, 24 `.dex`)** | **`STORE_NEUTRAL_DEX_HITS=0`** | `clinicalengine=0`, `DefaultClinicalEngine=0`, `ClinicalMath=0`, `TemporalGuidanceResolver=0`, `DefaultClinicalSuggestionReconciler=0` |
| **Proteções Seção 8** | **100% PRESERVADAS** | `versionCode = 1`, `versionName = "1.0.0-v1"`, `psa_exam`/motor clínico/`USER-INDICATOR-001` intactos, zero publicação/deploy/keystore |

---

## 3. Auditoria Independente e Pendências Residuais
- **Auditoria Independente READ-ONLY** ([auditoria-independente-b3-2.md](file:///d:/dev/projetos/antigravity/prostate_tracker/docs/agenda/block_b3_2/auditoria-independente-b3-2.md)): `0` Críticos, `0` Altos; `MÉDIO-01`, `BAIXO-01` e `BAIXO-02` corrigidos e revalidados (`BUILD SUCCESSFUL`).
- **Pendências / Notas Residuais:**
  1. `Stage22VisualEvidenceInstrumentedTest` apresentou timeout pontual de `WindowCapture` no `storeNeutralDebug` (emulador); não afeta o código do B.3.2.
  2. Pendências externas pré-existentes da homologação B.3 (OAuth produção em nuvem e dispositivos físicos OEM) continuam fora do escopo do B.3.2.
