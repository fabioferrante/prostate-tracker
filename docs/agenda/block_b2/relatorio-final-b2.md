# Relatório Final — Bloco B.2: Implementação da Agenda Opt-In e Notificações

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Data:** 09/12/2026  
**Base documental:** `docs/agenda/block_b1/` + [auditoria-final-b1.md](file:///d:/dev/projetos/antigravity/prostate_tracker/docs/agenda/block_b1/auditoria-final-b1.md)  
**Veredito Final:** **CONCLUÍDO E APROVADO** (todos os achados da auditoria independente B.2 corrigidos e revalidados).

---

## 1. Gate Obrigatório — Auditoria Final B.1
- Segunda auditoria independente READ-ONLY executada sobre os 10 documentos do Bloco B.1 confrontados com o código real.
- Resultado registrado em [auditoria-final-b1.md](file:///d:/dev/projetos/antigravity/prostate_tracker/docs/agenda/block_b1/auditoria-final-b1.md): **APROVADO PARA INICIAR BLOCO B.2** (`0` Críticos, `0` Altos, `0` Médios; 3 baixos editoriais higienizados).

---

## 2. Confirmação das Cinco Decisões Implementadas

| Decisão | Opção Aprovada | Evidência na Implementação |
| :--- | :---: | :--- |
| **D-B1** | **Opção A** | 4ª aba `Agenda` adicionada em `PtArchitecturalDock` (`PtComponents.kt`, `Routes.kt`, `ProstateTrackerRoot.kt`) com badge discreto sem vermelho + card-resumo em `T04` (`DashboardAndHistoryScreens.kt`). |
| **D-B2** | **Opção A** | Flavor `storeNeutral` restrito a `MANUAL_REMINDER` e `PHYSICIAN_DEFINED_DATE` via `AgendaCapabilities(false, true)` + `NoOpClinicalSuggestionReconciler`; round-trip seguro de `CLINICAL_SUGGESTION` sem apagar nem bloquear; **0 bytes** de `:core:clinical-engine` no DEX e classpath. |
| **D-B3** | **Opção B** | Conclusão automática proibida; diálogo explícito *"Este exame corresponde ao acompanhamento agendado anteriormente?"* (`ProstateTrackerRoot.kt`, `values-pt-rBR/strings.xml`); `AgendaPolicyEngine.validateExamLinkAssociation()` bloqueia duplicidade, retroatividade e categorias não-PSA. |
| **D-B4** | **Opção B** | Notificação oferece **exclusivamente** *"Abrir aplicativo"* (`AgendaNotificationWorker.kt`), zero Snooze na notificação; deep link (`EXTRA_OPEN_AGENDA`) sempre respeita `SessionLockManager` / `T03`. |
| **D-B5** | **Opção A** | Defaults em `AppPreferences`: `agendaNotificationsEnabled = false`, `agendaClinicalSuggestionsEnabled = true`, `agendaLeadDays = 7`, `agendaNotificationHour = 9`, `agendaNotificationMinute = 0`, `agendaStrictLockscreenPrivacy = true`; resetados em `wipeAllLocalData()`. |

---

## 3. Arquitetura Efetivamente Implementada (10 Módulos Preservados)

- **`:core:model` (JVM puro):** `AgendaModels.kt`, `AgendaStateMachine.kt` (8 estados persistidos + 2 derivados), `AgendaPolicyEngine.kt`.
- **`:core:security`:** 6 preferências da Agenda em `AppPreferences.kt` e `SecurePreferencesStore.kt`.
- **`:core:database`:** `AgendaEntities.kt` (`agenda_event`, `agenda_event_audit`, `agenda_local_dispatch`), `AgendaDao.kt`, `DatabaseTransactionRunner.kt`, `ProstateTrackerDatabase` (`version = 3`), `MIGRATION_2_3` não destrutiva e schema `3.json` gerado pelo KSP.
- **`:core:data`:** correção `MÉDIO-03` em `ClinicalEvaluationCoordinator.kt`, `ClinicalSuggestionReconciler.kt`, `AgendaMappers.kt`, `AgendaRepository.kt`, `AgendaLifecycleCoordinator.kt`.
- **`:core:sync`:** `PostSyncAgendaReconciler.kt` (sem dependência circular), `VaultBackupBundle` `schemaVersion = 1 → 2` com regra anti-apagamento, `SyncConflictResolver.mergeAgendaEvents` (zero LWW silencioso, fail-safe `BLOCKED_ONCOLOGY_GATE`, deduplicação por `suggestionFingerprintSha256`), integração em `DriveSyncOrchestrator.kt` e `DriveSyncWorker.kt`.
- **`:app` & `:core:designsystem`:** `AgendaCapabilities.kt`, `personal/FlavorModule.kt` (`DefaultClinicalSuggestionReconciler`), `storeNeutral/FlavorModule.kt` (`NoOpClinicalSuggestionReconciler`), `AgendaNotificationChannels.kt`, `AgendaNotificationContentPolicy.kt` (zero PHI), `AgendaNotificationScheduler.kt` (`_lead`/`_day`/`_snooze`, `skipLead()`, `@Binds` para `PostSyncAgendaReconciler`), `AgendaNotificationWorker.kt` (ícone monocromático `ic_stat_agenda.xml`, retorno `SNOOZED → SCHEDULED`), `AgendaReconcileWorker.kt`, `AgendaSystemEventsReceiver.kt` (`RECEIVE_BOOT_COMPLETED`, `directBootAware="false"`, allow-list), `MainViewModel.kt`, `AgendaScreens.kt` (`T18`–`T21`), `T04`, `T15` (ajustes + resolução lado a lado de conflitos) e i18n completo EN/PT-BR.
- **Preservação intacta:** zero alterações em `:core:clinical-engine`, `:core:guidelines` e `USER-INDICATOR-001`; botões destrutivos/cancelamento/recusa mantidos sem cor vermelha.

---

## 4. Resultados dos Testes, Migrações, Builds e DEX

| Verificação | Resultado Real | Evidência |
| :--- | :---: | :--- |
| **Testes Unitários (Debug — 39 XMLs)** | **278 execuções** (`245` únicos + `33` duplicados por flavor), **0 falhas, 0 ignorados** | `BUILD SUCCESSFUL` em todos os 10 módulos |
| **Testes Instrumentados (`Pixel_7(AVD) - 16`)** | **19/19 aprovados** (`0` falhas, `0` ignorados) | `:core:database:connectedDebugAndroidTest` (`1/1`) + `:app:connectedPersonalDebugAndroidTest` (`18/18`) |
| **Migração Room `v2 → v3`** | **APROVADA** (`2.json → 3.json`) | `Migration2To3Test` (JUnit 5) + `RoomMigration2To3InstrumentedTest` (`MigrationTestHelper` no SQLite real Android 16) |
| **Builds dos Flavors** | **APROVADOS** | `assemblePersonalDebug` + `assembleStoreNeutralDebug` (`BUILD SUCCESSFUL`) |
| **Classpath `storeNeutralDebugRuntimeClasspath`** | **0 ocorrências** de `:core:clinical-engine` | `gradlew :app:dependencies --configuration storeNeutralDebugRuntimeClasspath` |
| **Inspeção DEX (`app-storeNeutral-debug.apk`, 24 `.dex`)** | **0 ocorrências** de `clinicalengine`, `DefaultClinicalEngine`, `TemporalGuidanceResolver`, `DefaultClinicalSuggestionReconciler` | Leitura binária direta dos 24 `.dex` do APK final pós-correções |
| **Versões e Publicação** | **Inalteradas** | `versionCode = 1`, `versionName = "1.0.0-v1"` (`app/build.gradle.kts`); zero deploy/publicação |

---

## 5. Auditoria Independente Final B.2 e Fechamento de Todos os Achados

A auditoria independente READ-ONLY (`Independent Final B.2 Code Auditor`) emitiu inicialmente *Aprovado com Ressalvas* (**0 Críticos, 1 Alto, 2 Médios, 3 Baixos, 1 Informativo**). **Todos os 6 achados acionáveis foram corrigidos e revalidados na íntegra:**

| Achado | Severidade | Correção Aplicada e Revalidada |
| :--- | :---: | :--- |
| `ALTO-01` | Alto | `T18` filtra `eligibleLinkExam` via `AgendaPolicyEngine.validateExamLinkAssociation(...)` antes de exibir opção de vínculo; `MainViewModel.completeAgendaEventManually()` envolto em `runCatching` com mensagem localizada `agenda_link_exam_invalid_error`. |
| `MÉDIO-01` | Médio | `AgendaPolicyEngine.reconcile()` inclui `COMPLETED` e `CANCELLED` em `alreadyExistsWithFingerprint`, impedindo recriação de `PENDING_REVIEW` para cenário já encerrado. Coberto por teste de regressão `auditMedio01...`. |
| `MÉDIO-02` | Médio | `MainViewModel.resolveSyncConflict()` verifica `syncDao.observePendingConflicts().first().isEmpty()`, transiciona `SyncStatus.CONFLICT_PENDING → IDLE_SYNCED` (limpando `lastErrorCode`) e enfileira sync reativo se ativo. |
| `BAIXO-01` | Baixo | `SyncAgendaEventRecord.validateForImport()` rejeita `sourceRuleId != null` também para `PHYSICIAN_DEFINED_DATE`. Coberto por `auditBaixo01...`. |
| `BAIXO-02` | Baixo | `AgendaPolicyEngine.validateExamLinkAssociation()` valida `event.category in psaEligibleCategories`. Coberto por `auditBaixo02...`. |
| `BAIXO-03` | Baixo | Criado vetor monocromático transparente `app/src/main/res/drawable/ic_stat_agenda.xml` e aplicado em `AgendaNotificationWorker.setSmallIcon(...)`. |

---

## 6. Limitações Reconhecidas (Documentadas e Aceitas)
1. **Atrasos de Doze Mode no `WorkManager`:** lembretes são entregues na janela do horário escolhido sem precisão ao segundo (comportamento intencional e informado em `T15`).
2. **Granularidade de `TRIGGER_SNOOZE` (`INFO-01`):** usa `LocalDate` no `triggerKey` (suficiente para todas as opções multi-dia atuais `+1d`, `+3d`, `+7d`; se opções intra-dia forem criadas no futuro, incluir `epochMinutes` na chave).
3. **Homologação física de OAuth / notificações em OEMs agressivos:** permanece dependente de credenciais/testes em aparelho físico quando o proprietário decidir avançar para release.
