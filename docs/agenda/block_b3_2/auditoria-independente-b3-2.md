# Auditoria Independente READ-ONLY — Bloco B.3.2 (Version Vector & Garantias G1–G5)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Data:** 09/12/2026  
**Modo:** Auditoria independente estritamente READ-ONLY sobre código-fonte, schemas, testes e XMLs reais.

---

## 1. Resultado da Auditoria e Fechamento dos Achados

- **Veredito inicial da auditoria independente:** *APROVADO COM RESSALVAS* (`0` Críticos, `0` Altos, `1` Médio, `2` Baixos, `2` Informativos).
- **Todos os 3 achados acionáveis foram corrigidos e revalidados imediatamente (`BUILD SUCCESSFUL`, `323/323` unitários, `STORE_NEUTRAL_DEX_HITS=0`):**

| Achado | Severidade | Evidência Original | Correção Aplicada e Revalidada |
| :--- | :---: | :--- | :--- |
| **`MÉDIO-01`** | Médio | `MainViewModel.wipeAllLocalData()` (L1748–1757) não resetava `localInstallationDeviceId` / `localInstallationIdentityInitialized`. | Adicionados `localInstallationDeviceId = null` e `localInstallationIdentityInitialized = false` em `wipeAllLocalData()`, garantindo nova inicialização limpa pós-wipe e rota real de recuperação (`G1`). |
| **`BAIXO-01`** | Baixo | `ensureSyncKeyAndMetadataReady()` retornava silenciosamente se identidade corrompida, podendo deixar UI em `Syncing`. | Publicado erro explícito `IDENTITY_CORRUPTED` em `syncState`/`syncErrorMessage`/`statusMessage` + alterado `ensureSyncKeyAndMetadataReady(): Boolean` com early-return nos 4 chamadores (`onGoogleAccountAuthorized`, `setSyncEnabled`, `triggerManualSync`, `resetRemoteVaultAndResync`), revalidado (`BUILD SUCCESSFUL`). |
| **`BAIXO-02`** | Baixo | Persistência pós-merge em `DriveSyncWorker.kt` (L174–205) rodava fora de transação única. | Injetado `DatabaseTransactionRunner` em `DriveSyncWorker` e envolvido todo o bloco de persistência pós-merge + outbox + metadata em `transactionRunner.runInTransaction { ... }`. |
| **`INFORMATIVO-01`** | Info | XMLs `*ReleaseUnitTest` não foram reexecutados (foco em `Debug` + `assemblePersonalDebug` + `assembleStoreNeutralDebug`). | Documentado como informativo. |
| **`INFORMATIVO-02`** | Info | `AgendaPolicyEngine.reconcile()` tem guarda defensiva `if (deviceId.isNotBlank())`; em runtime `AgendaLifecycleCoordinator` já exige `requireValidLocalDeviceId()`. | Documentado como defesa em profundidade. |

---

## 2. Verificação das Garantias G1–G5 Pós-Correções

| Garantia | Status |
| :--- | :---: |
| **G1 — Identidade causal estável por instalação (`localInstallationDeviceId`, fail-closed, excluída do backup, reset no wipe)** | **CONFORME** |
| **G2 — `VersionVector` JVM puro (`BEFORE`/`AFTER`/`EQUAL`/`CONCURRENT`, `increment`, `join`, limite 64 sem descarte)** | **CONFORME** |
| **G3 — Preservação integral em `sync_conflict_log`, auditoria `SYNC_CONFLICT_DETECTED`/`SYNC_CONFLICT_RESOLVED_BY_USER`, `join + 1`, `D-B31-03`** | **CONFORME** |
| **G4 — Room `v3 → v4` (`MIGRATION_3_4`, `4.json`, `MigrationTestHelper` `2/2`) + `VaultBackupBundle v3` (`v1`/`v2`/`v3`)** | **CONFORME** |
| **G5 — Escopo exclusivo em `agenda_event`, `psa_exam`/motor clínico/`USER-INDICATOR-001`/`versionCode`/`versionName` intactos, `STORE_NEUTRAL_DEX_HITS=0`** | **CONFORME** |
