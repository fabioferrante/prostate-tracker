# Auditoria de Regressão — Recuperação da Sincronização e Validação das Microanimações

- **Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)
- **Data:** 2026-12-15
- **Referência Git (`HEAD`):** `dfed553342852d9fbe40c0e16f71968662154449` (`main...origin/main`)
- **Versão preservada:** `versionCode = 1`, `versionName = "1.0.0-v1"`
- **Classificação Final:** **PASS COM RESSALVAS** (homologação física pendente em aparelho real e emulador reiniciado).

---

## 1. Linha do Tempo das Alterações

| Fase | Estado / Origem | Descrição objetiva | Resultado observado |
|---|---|---|---|
| **Baseline Git** | `dfed553342852d9fbe40c0e16f71968662154449` | Primeiro `personalRelease` gerado após publicação da marca OAuth em `prostatetracker.linkzivo.com`. | Upload inicial funcionou em aparelho real, mas **limpar dados + restaurar falhou com `SQLiteConstraintException`**. |
| **Alteração local #1** | Working tree (não commitada) | Unificação canônica de `patient_id` + precedência descritiva do perfil remoto em onboarding vazio + `softDelete` do placeholder local + guardas de FK (`laboratory_id`, interferências e auditorias órfãs). | Corrigiu o `SQLiteConstraintException`, porém ao instalar por cima em aparelho com 2+ contas Google expôs **`AUTH_RESOLUTION_REQUIRED`**. |
| **Alteração local #2** | Working tree (não commitada) | Cache em memória do `accessToken` de sessão (TTL 45 min) + `.setAccount(Account(email, "com.google"))` no `GoogleDriveAuthorizationBridge`. | **Regressão percebida pelo usuário:** após reiniciar o processo (sem cache em memória) e sem e-mail salvo (GIS retorna `null` em `toGoogleSignInAccount()?.email` quando só `drive.appdata` é pedido), todos os botões de sync em `T15` caíam em `ResolutionRequired` sem disparar o `PendingIntent`, impedindo a sincronização de iniciar. |
| **Alteração local #3** | Working tree (não commitada) | Auto-disparo de `pendingGoogleAuthResolution` (`PendingIntent`) via `MainActivity` + botão **Tentar novamente** redirecionando erros `AUTH_*`/`HTTP_401`/`HTTP_403` para `onConnectGoogleAccount`. | Destrava o fluxo de re-autorização OAuth em aparelhos multi-conta (**ainda pendente de teste no aparelho físico**). |
| **Alteração local #4** | Working tree (não commitada) | Sistema global de microanimações (`PtMotionTokens.kt` + 10 arquivos UI/Design System). | Zero regressão em estado, cliques, navegação, ViewModel ou sincronização. |

---

## 2. Identificação das Quatro Alterações Anteriores às Animações

Todas as alterações desde `dfed553342852d9fbe40c0e16f71968662154449` permanecem exclusivamente no working tree local (zero commits, zero push):

1. **Unificação de `patient_id` e integridade de FKs na restauração:** `SyncConflictResolver.kt`, `DriveSyncOrchestrator.kt`, `DriveSyncWorker.kt`, `DriveSyncOrchestratorTest.kt`.
2. **Cache de sessão em memória e `setAccount` no `GoogleDriveAuthorizationBridge`:** `SyncModels.kt`, `SyncModule.kt`, `DriveSyncWorker.kt`, `MainViewModel.kt`.
3. **Disparo automático da resolução OAuth (`PendingIntent`) em `T15`/`MainActivity`:** `MainViewModel.kt`, `MainActivity.kt`, `ExportAndSettingsScreens.kt`.
4. **Testes E2E de auditoria de sincronização e recuperação (Cenários A–F):** `SyncRecoveryEndToEndAuditTest.kt`.

---

## 3. Última Versão Comprovadamente Funcional

- **`dfed553342852d9fbe40c0e16f71968662154449`:** primeira sincronização (upload) funcionou em aparelho real, porém **não** possuía restauração pós-limpeza de dados funcional (`SQLiteConstraintException` por divergência de `patient_id`).
- **Linha de base reproduzível atual (working tree + `SyncRecoveryEndToEndAuditTest`):** primeira versão com restauração pós-limpeza de dados, integridade de FKs e resolução OAuth multi-conta cobertos por testes automatizados, **aguardando validação física no smartphone**.

---

## 4. Causa Raiz das Falhas de Sincronização

### 4.1. `SQLiteConstraintException` na recuperação pós-limpeza de dados
- Ao limpar dados do app, o onboarding (`T02`) cria um novo `PatientProfileEntity(id = UUID_B, updatedAt = T_agora)`.
- Ao sincronizar, `resolvePatientProfile(local = UUID_B, remote = UUID_A)` elegia `UUID_B` (por `updatedAt` mais recente), persistindo apenas `UUID_B` em `patient_profile`, enquanto todos os registros remotos (`psa_exam`, `medication_record`, `clinical_condition`, `complementary_exam`, `agenda_event`) ainda tinham `patient_id = UUID_A`, violando `FOREIGN KEY (patient_id) REFERENCES patient_profile(id)`.

### 4.2. `AUTH_RESOLUTION_REQUIRED` e sincronização que não iniciava
- Em aparelhos com **2+ contas Google**, `Identity.getAuthorizationClient(context).authorize(request)` sem `.setAccount(...)` retorna `result.hasResolution() == true` (`DriveAuthState.ResolutionRequired(pendingIntent)`).
- Como o app solicita estritamente o escopo mínimo `drive.appdata` (sem escopo `email`), `authResult.toGoogleSignInAccount()?.email` frequentemente retorna `null`, salvando o rótulo genérico `"Conta Google conectada"`.
- Ao atualizar o APK ou reabrir o app (`cachedAccessToken == null`), todos os pontos de entrada em `MainViewModel` (`triggerManualSync`, `setSyncEnabled`, `requestUnlockOrSetupVault`, `resetRemoteVaultAndResync`) recebiam `ResolutionRequired(pendingIntent)`, mas **nunca lançavam o `PendingIntent` na `MainActivity`**, gravando apenas estado de erro estático e impedindo o início da sincronização.

---

## 5. Arquivos Modificados para Correção

- `core/sync/src/main/kotlin/com/prostatetracker/core/sync/SyncConflictResolver.kt`
- `core/sync/src/main/kotlin/com/prostatetracker/core/sync/DriveSyncOrchestrator.kt`
- `core/sync/src/main/kotlin/com/prostatetracker/core/sync/DriveSyncWorker.kt`
- `core/sync/src/main/kotlin/com/prostatetracker/core/sync/SyncModels.kt`
- `core/sync/src/main/kotlin/com/prostatetracker/core/sync/di/SyncModule.kt`
- `app/src/main/kotlin/com/prostatetracker/app/state/MainViewModel.kt`
- `app/src/main/kotlin/com/prostatetracker/app/MainActivity.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/screens/ExportAndSettingsScreens.kt`
- `core/sync/src/test/kotlin/com/prostatetracker/core/sync/DriveSyncOrchestratorTest.kt`
- `core/sync/src/test/kotlin/com/prostatetracker/core/sync/SyncRecoveryEndToEndAuditTest.kt`

---

## 6. Evidências Antes e Depois da Correção

| Problema | Antes | Depois |
|---|---|---|
| Limpar dados + restaurar cofre | `SQLiteConstraintException` (FK `patient_id` quebrada) | `DriveSyncOrchestratorTest` + `SyncRecoveryEndToEndAuditTest` comprovam rebind canônico de `patient_id`, restauração integral do perfil remoto e `softDelete` do placeholder local. |
| Reabrir app multi-conta + "Sincronizar agora" | `ResolutionRequired` ignorado → erro estático, sync nunca inicia | `MainViewModel.handleAuthResolutionRequired()` entrega `PendingIntent` à `MainActivity`, que dispara `googleAuthLauncher.launch(...)` automaticamente; botão **Tentar novamente** em erros `AUTH_*`/`401`/`403` chama `onConnectGoogleAccount`. |
| Integridade do protocolo | Room v4, Backup v3, Version Vector, Dual-Wrap, Write-Ahead + Commit-Last | 100% preservados sem migrações ou simplificações. |

---

## 7. Resultados por Cenário de Sincronização (A–F)

| Cenário | Automação E2E (`MockWebServer` + `VaultCryptoEngine`) | Execução Física (Conta Google Real) |
|---|---|---|
| **A. Conexão inicial (`drive.appdata` + Dual-Wrap)** | **PASS** (`SyncRecoveryEndToEndAuditTest`) | **PENDENTE** (reteste com APK corrigido) |
| **B. Primeira sincronização (manifest + snapshot + SHA-256)** | **PASS** (`SyncRecoveryEndToEndAuditTest`) | **PENDENTE** |
| **C. Recuperação pós-limpeza de dados (rebind FK + desbloqueio)** | **PASS** (`SyncRecoveryEndToEndAuditTest` + `DriveSyncOrchestratorTest`) | **PENDENTE** |
| **D. Desconexão e reconexão idempotente (zero duplicação)** | **PASS** (`SyncRecoveryEndToEndAuditTest` + `OAuthContinuityAndRevocationTest`) | **PENDENTE** |
| **E. Integridade, rede (503), revogação (401) e concorrência** | **PASS** (`SyncRecoveryEndToEndAuditTest` + `VersionVectorCausalSyncTest`) | **PENDENTE** |
| **F. Restauração completa + rejeição `AEAD_BAD_TAG`** | **PASS** (`SyncRecoveryEndToEndAuditTest`) | **PENDENTE** |

---

## 8. Auditoria e Resultado das Microanimações

Revisados todos os 11 arquivos (`PtMotionTokens.kt`, `PtSpacing.kt`, `PtLongitudinalChart.kt`, `PtComponents.kt`, `ConnectedSelectors.kt`, `ProstateTrackerRoot.kt`, `DashboardAndHistoryScreens.kt`, `AgendaScreens.kt`, `ClinicalInfoScreens.kt`, `ExamEntryAndDetailScreens.kt`, `ExportAndSettingsScreens.kt`):

- **Regressões encontradas:** **0**.
- Estados de formulário/filtros/dialogs permanecem hoisted fora de `AnimatedVisibility`/`AnimatedContent`.
- `MainViewModel` permanece Activity-scoped (`by viewModels()`), sem recriação por transições de `NavHost`.
- Sincronização é 100% independente de estados visuais.
- `PtMotionTokensTest` comprova limites de duração (`140–220 ms`) e colapso para `SnapSpec`/`EnterTransition.None`/`ExitTransition.None` em `reducedMotion = true`.
- **Execução instrumentada runtime (`1x` e `0x`):** **PENDENTE** (shell ADB de `emulator-5554` travado sem resposta).

---

## 9. Resultado dos Dois Flavors

- `:app:assemblePersonalDebug`: **PASS**
- `:app:assembleStoreNeutralDebug`: **PASS**
- Testes unitários executados (`:core:sync`, `:core:designsystem`, `:core:clinical-engine`, `:app` personal + storeNeutral): **`140/140 PASS` (`0` falhas, `0` erros)** nos módulos Android + motor clínico verde.
- Compilação `androidTest` nos 2 flavors: **PASS**
- Isolamento `storeNeutral`: **`DEX_COUNT=26 STORE_NEUTRAL_DEX_HITS=0` (PASS)**

---

## 10. Pendências de Homologação Física

1. Reinstalar o APK atualizado em ambiente de teste/aparelho físico com 2+ contas Google e executar presencialmente os Cenários A–F (incluindo limpeza de dados → onboarding → conectar → desbloquear cofre → sincronizar → conferir restauração de exames e agenda).
2. Reiniciar `emulator-5554` (ou conectar aparelho físico via USB) e executar `UiAccessibilityAndFunctionalInstrumentedTest` em escala de animação `1x` e `0x`.

---

## 11. Classificação Final

**PASS COM RESSALVAS** — causa raiz da regressão de sincronização e recuperação identificada, corrigida com intervenção mínima e comprovada em bateria automatizada ponta a ponta (`140/140` unitários + `STORE_NEUTRAL_DEX_HITS = 0`), sem regressões nas microanimações; aprovação definitiva condicionada à execução presencial dos Cenários A–F e dos testes instrumentados em runtime.
