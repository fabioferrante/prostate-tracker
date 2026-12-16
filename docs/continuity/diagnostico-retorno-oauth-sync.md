# Diagnóstico Técnico — Bloqueio Pós-Seleção de Conta Google na Sincronização

- **Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)
- **Data:** 2026-12-15
- **Versão preservada:** `versionCode = 1`, `versionName = "1.0.0-v1"`
- **Status:** Correção implementada e validada por compilação/testes unitários (`personalDebug` + `storeNeutralDebug`); **homologação real com Google Drive pendente de execução no aparelho/emulador ativo**.

---

## 1. Causas Raiz Identificadas no Fluxo de Retorno OAuth (Passos 1–10)

1. **`MainActivity.googleAuthLauncher` ocultava `ApiException` quando `resultCode != RESULT_OK`:**
   - O Google Play Services frequentemente retorna `RESULT_CANCELED` contendo um `ApiException` real em `activityResult.data` (ex.: `DEVELOPER_ERROR (10)`, `SIGN_IN_REQUIRED`, `NETWORK_ERROR`).
   - O código anterior ia direto para `RESULT_CANCELED -> mainViewModel.onGoogleAuthorizationCancelled()`, limpando `syncErrorMessage = null` — deixando o usuário sem progresso e sem erro visível após escolher a conta.
2. **Ausência de tratamento para 2ª resolução encadeada (`authResult.hasResolution()`):**
   - Em aparelhos com 2+ contas Google (fluxo 2-step: seletor de conta → tela de consentimento), `getAuthorizationResultFromIntent(data)` pode retornar uma segunda resolução (`hasResolution() == true`). Antes, caía em erro genérico ou não lançava o segundo `PendingIntent`.
3. **Corrida de estado entre `ensureSyncKeyAndMetadataReady()` e `observeSyncMetadata()` + ausência de feedback imediato:**
   - `onGoogleAccountAuthorized` não marcava `PtSyncState.Syncing` imediatamente antes de chamar `inspectRemoteVault(...)` na rede.
   - `ensureSyncKeyAndMetadataReady()` gravava `SyncStatus.IDLE_SYNCED` no Room antes de enfileirar o `DriveSyncWorker`, e o Flow `observeSyncMetadata()` sobrescrevia `PtSyncState.Syncing` antes mesmo de o worker iniciar.
   - `enqueueDriveSyncWorker()` silenciava exceções do `WorkManager` dentro de `runCatching {}`.
4. **Perda da operação original após `ResolutionRequired`:**
   - Quando `setSyncEnabled`, `triggerManualSync`, `requestUnlockOrSetupVault` ou `resetRemoteVaultAndResync` emitiam `ResolutionRequired`, a ação original não era preservada para retomada após o retorno do seletor Google.

---

## 2. Sequência de Eventos — Antes vs. Depois

| Etapa | Antes | Depois |
|---|---|---|
| **1–4. Solicitação & Lançamento** | Sem guarda contra disparos concorrentes; ação de origem perdida. | `oauthResolutionInFlight` + `PendingSyncAuthAction` preservam a operação original e evitam lançamentos duplicados. |
| **5–6. Retorno da Activity** | `RESULT_CANCELED` ignorava `activityResult.data`; 2ª resolução não era tratada. | Inspeciona `data` para extrair `ApiException` real antes de classificar como cancelamento; suporta 2ª resolução até `MAX_OAUTH_RESOLUTIONS = 2`. |
| **7–8. Sessão & Estado no ViewModel** | Sem `PtSyncState.Syncing` imediato; `ensureSyncKeyAndMetadataReady()` gravava `IDLE_SYNCED`. | `syncAuthContinuationMutex` serializa retomada; UI entra imediatamente em `PtSyncState.Syncing`; Room grava `SyncStatus.SYNCING` com `lastErrorCode = null`. |
| **9–10. Retomada & Worker** | `enqueueDriveSyncWorker()` engolia falhas silenciosamente. | Retoma exatamente a `PendingSyncAuthAction` original; qualquer falha de enfileiramento é exibida em `PtSyncState.Error`. |
| **Instrumentação segura (`PtSyncAuth`)** | Inexistente. | Logs `step=1..11` via `Log.i/w("PtSyncAuth", ...)` **sem** tokens, e-mails, IDs pessoais ou dados clínicos (removidos pelo R8 em release). |

---

## 3. Arquivos Modificados

- `app/src/main/kotlin/com/prostatetracker/app/MainActivity.kt`
- `app/src/main/kotlin/com/prostatetracker/app/state/MainViewModel.kt`
- `core/sync/src/main/kotlin/com/prostatetracker/core/sync/DriveSyncWorker.kt`

(Preservados integralmente: Room v4, Backup schema v3, E2EE, Dual-Wrap, Version Vector, motor clínico, escopo `drive.appdata`, OAuth Console, `versionCode = 1` e `versionName = "1.0.0-v1"`.)

---

## 4. Testes Executados e Pendência Real

- `:core:sync:testDebugUnitTest`: **PASS**
- `:app:testPersonalDebugUnitTest`: **PASS**
- `:app:testStoreNeutralDebugUnitTest`: **PASS**
- `:app:assemblePersonalDebug` e `:app:assembleStoreNeutralDebug`: **PASS** (`BUILD SUCCESSFUL in 53s`)
- **Pendência obrigatória para declaração de homologação:** instalar [app-personal-debug.apk](file:///d:/dev/projetos/antigravity/prostate_tracker/app/build/outputs/apk/personal/debug/app-personal-debug.apk) em aparelho físico ou emulador ativo (o `emulator-5554` local permaneceu com shell ADB travado) e executar a seleção de conta + sincronização real com Google Drive. Caso ocorra qualquer bloqueio em runtime, filtrar Logcat por `PtSyncAuth` (`adb logcat -s PtSyncAuth`) mostra exatamente em qual `step=1..11` o fluxo parou.
