# 03 — Resultados da Homologação Operacional (Bloco B.3)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Data:** 09/12/2026  
**Dados Utilizados:** 100% sintéticos (nenhuma conta Google pessoal ou arquivo real no Drive tocado).

---

## 1. Google OAuth e Google Drive (Seção 4.4)

| Cenário | Resultado | Evidência / Observação |
| :--- | :---: | :--- |
| Escopo mínimo (`drive.appdata` exclusivo, sem escopos excessivos) | **APROVADO** | `MainActivity.kt:209` (`DriveAuthorizationProvider.DRIVE_APPDATA_SCOPE`) |
| CRUD `appDataFolder`, HTTP 401/403 revogação (`AuthRequired`), HTTP 503 retry (`TransientFailure`) | **APROVADO (ambiente controlado)** | `MultiDeviceSyncBackupHomologationTest` sobre `DriveAppDataClient` + `MockWebServer` HTTP local (`100%` dos dados locais preservados) |
| Login OAuth real em nuvem / conta de teste dedicada / modo produção | **NÃO EXECUTADO (PENDÊNCIA EXTERNA)** | OAuth Android Client ID no Google Cloud Console permanece em **modo de teste** (restrito a `personal` + SHA-1 debug) e sem conta de teste dedicada configurada para testes destrutivos |

---

## 2. Sincronização entre Dois Dispositivos (Seção 4.5)

Executada em ambiente controlado com dois participantes lógicos isolados (Dispositivo A × Dispositivo B) sobre `VaultCryptoEngine` real (`AES-256-GCM` + AAD 5 campos) + `DriveSyncOrchestrator` + `SyncConflictResolver` + `MockWebServer` HTTP local:

| Cenário | Resultado | Evidência |
| :--- | :---: | :--- |
| Dispositivo A cria eventos → E2EE → Dispositivo B recebe com auditorias | **APROVADO** | `homolog45_deviceACreatesManualAndPhysicianEvents_syncsE2EE_deviceBReceivesWithAudits` (zero-knowledge no fio validado) |
| Dispositivo B altera data (`rev=2`) → Dispositivo A recebe atualização sequencial | **APROVADO (após correção `B3-ALTO-01`)** | Falhou na Fase 2 (falso conflito); corrigido na Fase 3 e revalidado na Fase 4 (`PASS`) |
| Alterações offline concorrentes (`rev=2` vs `rev=2`) → `CONFLICT_PENDING` (zero LWW silencioso) → resolução explícita | **APROVADO** | `homolog45_concurrentOfflineEdits_generatePendingUserReviewWithoutSilentLww_andExplicitResolutionPreservesAudits` |
| Estados terminais (`CANCELLED`, `DECLINED`, `COMPLETED`, `SUPERSEDED`), deduplicação por fingerprint e tombstones | **APROVADO (após correção `B3-MÉDIO-01`)** | `homolog45_terminalStates_fingerprintDeduplication_andTombstonesSync` + `b3Medio01LinearTombstonePropagatesWhileConcurrentDeleteRaisesConflict` |
| Sincronização física entre 2 aparelhos reais via Drive real | **NÃO EXECUTADO (LIMITAÇÃO AMBIENTAL)** | Apenas 1 emulador disponível (0 dispositivos físicos) |

---

## 3. Backup, Recuperação e Funcionamento Offline (Seções 4.6 e 4.7)

| Cenário | Resultado | Evidência |
| :--- | :---: | :--- |
| Backup E2EE `schemaVersion 2` e restauração em dispositivo limpo | **APROVADO** | `homolog46_schemaV2EncryptedBackup_restoreOnCleanDevice_preservesEventsAndAudits` |
| Compatibilidade `schemaVersion 1 → 2` (regra anti-apagamento) | **APROVADO** | `homolog46_legacySchemaV1Backup_withoutAgendaEvents_preservesLocalAgendaEventsOnSync` |
| Backup truncado, JSON inválido, chave errada e ciphertext adulterado (`AEAD_BAD_TAG`) | **APROVADO** | `homolog46_corruptedTruncatedJsonAndAeadBadTag_rejectedSafelyPreservingLocalData` (100% dos dados locais preservados) |
| Operações offline → falha graciosa (`OfflineSkipped`/503) → recuperação online | **APROVADO** | `homolog47_offlineOperations_failGracefullyWithOfflineSkippedOrTransient_thenRecoverOnline` |

---

## 4. Homologação dos Flavors (`personalDebug` vs. `storeNeutralDebug` — Seção 5)

| Verificação | `personalDebug` | `storeNeutralDebug` |
| :--- | :---: | :---: |
| Build APK (`assemble*Debug`) | **APROVADO** | **APROVADO** |
| Testes unitários (`:app:test*DebugUnitTest`) | **33/33 APROVADOS** | **33/33 APROVADOS** |
| Instalação ADB + inicialização `COLD` sem crashes | **APROVADO** (`pid=17399`/`17573`) | **APROVADO** (`pid=21798`) |
| Canais de notificação registrados no Android 16 | `pt_agenda_clinical_followups` + `pt_agenda_manual_reminders` | **Somente** `pt_agenda_manual_reminders` |
| Testes instrumentados (`Pixel_7(AVD) - 16`) | **23/23 APROVADOS** (Fase 2 e Fase 4) | **23/23 APROVADOS na Fase 2** *(re-execução Fase 4 interrompida por `/data` do AVD 96% cheio — `B3-AUD-MED-02`)* |
| Classpath + Inspeção DEX (`24` `.dex`) | `:core:clinical-engine` presente | **0 ocorrências** de `clinicalengine`, `DefaultClinicalEngine`, `TemporalGuidanceResolver`, `DefaultClinicalSuggestionReconciler` |
