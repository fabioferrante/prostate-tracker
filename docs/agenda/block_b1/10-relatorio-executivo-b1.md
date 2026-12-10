# 10 — Relatório Executivo do Bloco B.1

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação da Agenda Opt-In e Notificações  
**Data:** 09/12/2026  
**Modo:** Análise e documentação pura (zero código Kotlin, zero alterações em Gradle, banco, schemas, telas ou versões).

---

## 1. Síntese da Especificação

A especificação do **Bloco B.1** projeta a camada de acompanhamento temporal e notificações locais do Prostate Tracker sobre a fundação já aprovada no Bloco A.2.1 (`TemporalFollowUpGuidance`), preservando rigorosamente:

- **Separação arquitetural:** `Motor clínico (:core:clinical-engine) → TemporalFollowUpGuidance (:core:model) → Agenda (:core:model.agenda + :core:data) → Notificações (:app / WorkManager)`.
- **Zero módulos Gradle adicionais:** aproveita os 10 módulos existentes sem introduzir dependências circulares nem quebrar o isolamento físico do flavor `storeNeutral`.
- **Modelo tipado de 3 origens distintas:** `CLINICAL_SUGGESTION` (exclusivamente via `TemporalFollowUpGuidance`), `PHYSICIAN_DEFINED_DATE` (orientação médica registrada pelo usuário) e `MANUAL_REMINDER` (lembrete pessoal livre).
- **Máquina de estados enxuta:** **8 estados persistidos** (`PENDING_REVIEW`, `SCHEDULED`, `SNOOZED`, `COMPLETED`, `DECLINED`, `CANCELLED`, `SUPERSEDED`, `BLOCKED`) + **2 estados derivados em runtime** (`REMINDER_ACTIVE`, `EXPIRED`), acompanhados por log de auditoria *append-only* (`AgendaEventAuditEntry`).
- **Notificações locais offline e privadas:** `WorkManager` como executor descartável (Room + SQLCipher como única fonte de verdade), dois canais separados, `POST_NOTIFICATIONS` contextual no Android 13+, texto 100% neutro na tela bloqueada (zero PHI), política anti-spam para eventos vencidos e reconstrução automática pós-reboot/sync/fuso.
- **Persistência e Sync E2EE:** futura migração não destrutiva `v2 → v3` (`agenda_event`, `agenda_event_audit`, `agenda_local_dispatch`), extensão retrocompatível de `VaultBackupBundle` e resolução de conflitos **sem LWW silencioso** (com fail-safe oncológico).
- **UX fiel ao primeiro design Stitch:** 10 telas/fluxos conceituais (`T18–T21` + integração em `T04`/`T15`), PT-BR/EN, WCAG AA e acessibilidade completa.
- **Matriz de validação:** **47 casos de teste especificados (`TB-001` a `TB-047`)** cobrindo funcional, clínico, notificações, persistência/sync, segurança biométrica e flavors.

---

## 2. Resultado da Auditoria Independente do Bloco B.1

A especificação foi submetida a uma auditoria independente em modo **READ-ONLY** (`Independent Block B.1 Spec Auditor`) confrontando os 10 documentos contra o código real do projeto (`TemporalFollowUpGuidance.kt`, `TemporalGuidanceResolver.kt`, `ClinicalEvaluationCoordinator.kt`, `MainViewModel.kt`, `DatabaseModule.kt`, `KeystoreManager.kt`, `SyncModels.kt`, `SyncConflictResolver.kt`, `DriveSyncOrchestrator.kt`, `DriveSyncWorker.kt`, `FlavorModule.kt`, `AndroidManifest.xml`).

- **Veredito inicial da auditoria:** *APROVADO COM RESSALVAS* (`0 Críticos`, `4 Altos`, `5 Médios`, `1 Baixo`, `1 Informativo`).
- **Todos os 10 achados acionáveis foram corrigidos integralmente nos documentos do Bloco B.1:**

| Achado | Severidade | Correção Aplicada na Especificação |
| :--- | :---: | :--- |
| `ALTO-01` | Alto | Criada interface `PostSyncAgendaReconciler` em `:core:sync` (injetada em `DriveSyncWorker` / `resetRemoteVaultAndResync()`), provida por `:app` via `@Binds` — elimina dependência circular `:core:sync → :app` (`03`, `04`, `05`). |
| `ALTO-02` | Alto | Eliminado risco de bypass de biometria na tela bloqueada: `D-B4` revisada recomendando Opção B (*Abrir aplicativo* via `T03`); se Opção A escolhida, exige `setAuthenticationRequired(true)` / supressão sob biometria ativa + delegação fora da main thread (`04`, `09`). |
| `ALTO-03` | Alto | Adicionada matriz completa `local × remote` (terminais divergentes = `CONFLICT_PENDING`), deduplicação pós-merge por `suggestionFingerprintSha256` (UUIDs distintos offline) e proteção anti-apagamento para `schemaVersion = 1 → 2` (`05`). |
| `ALTO-04` | Alto | Adicionado `clinicalPriority: TemporalPriority?` em `AgendaEvent`/`agenda_event`; separado `ONCOLOGY_BLOCKED` (bloqueio terminal) de `INVALID_PHYSICAL_INPUT` (não destrói eventos válidos); unificado `P1` bloqueando `P2`/`P3`/`P4` (`02`, `03`, `05`). |
| `MÉDIO-01` | Médio | Esclarecido escopo de `allowsManualPhysicianDate`, regras para janelas no passado (`latestDate < today` / `earliestDate < today`), `TemporalUnit.HOURS` (48h) e consulta de `sourceDataRefs`/`suppressedRuleIds` via `evaluationSnapshotId` (`01`, `02`, `05`, `07`). |
| `MÉDIO-02` | Médio | Adicionados `SNOOZED → SNOOZED`, retorno automático `SNOOZED → SCHEDULED` no disparo, `SNOOZED` vencido em `EXPIRED`, chaves `_lead`/`_day`/`_snooze`, guarda `skipLead()` e formato de `last_notified_trigger_key` (`02`, `04`). |
| `MÉDIO-03` | Médio | Documentada correção pré-requisito no B.2 para retorno do `snapshotId` persistido em `ClinicalEvaluationCoordinator`, serialização da corrida em `MainViewModel.savePsaExam()` e guarda `exam.collectionDate > event.evaluationDate && exam.deletedAt == null` (`02`, `03`). |
| `MÉDIO-04` | Médio | Documentados `RECEIVE_BOOT_COMPLETED`, `android:directBootAware="false"` (obrigatório por SQLCipher/Keystore CE) e allow-list estrita de `intent.action` (`04`). |
| `MÉDIO-05` | Médio | Fechada política de round-trip seguro no `storeNeutral` (`CLINICAL_SUGGESTION` ocultas na UI, preservadas intactas no Room/bundle, sem notificações nem bloqueio destrutivo) e adicionado `guidelineReviewAcknowledgedAtEpochMs` para dispensa do badge "Manter" (`02`, `05`, `06`, `07`). |
| `BAIXO-01` | Baixo | Padronizados nomes (`agenda_local_dispatch`, `SyncConflictResolver.mergeAgendaEvents`), adicionado fluxo de conflito de Agenda em `T15` (`07`) e adicionados `TB-043` a `TB-047` (`08`). |

- **Status final da especificação B.1:** **PRONTA PARA APROVAÇÃO DO PROPRIETÁRIO** (`0` achados Críticos, Altos, Médios ou Baixos em aberto).

---

## 3. Riscos e Limitações Reconhecidas

1. **Atrasos de Doze Mode no `WorkManager`:** notificações locais não têm precisão ao segundo (comportamento intencional e seguro para lembretes de saúde preventiva; informado ao usuário).
2. **Negação de `POST_NOTIFICATIONS` ou restrições agressivas de OEM (Xiaomi/Samsung):** o aplicativo continua exibindo todos os eventos e vencidos internamente na Agenda ao abrir.
3. **Conflitos concorrentes entre dois dispositivos offline:** exigem intervenção explícita do usuário (`CONFLICT_PENDING`) por proibição deliberada de LWW silencioso.
4. **Orientação médica registrada pelo usuário (`PHYSICIAN_DEFINED_DATE`):** o aplicativo não valida nem audita a conduta médica — apenas organiza a data informada com rotulagem transparente.

---

## 4. Decisões Aprovadas pelo Proprietário (Requisitos Obrigatórios do B.2)

Formalizadas em [09-decisoes-pendentes-do-proprietario.md](file:///d:/dev/projetos/antigravity/prostate_tracker/docs/agenda/block_b1/09-decisoes-pendentes-do-proprietario.md):
- **D-B1 — Opção A:** 4ª aba `Agenda` no `PtArchitecturalDock` + card de acesso em `T04`.
- **D-B2 — Opção A:** Lembretes manuais + datas médicas no flavor `storeNeutral` (zero motor clínico, validado por dependências e DEX).
- **D-B3 — Opção B:** Confirmação explícita obrigatória ao registrar novo PSA (*"Este exame corresponde ao acompanhamento agendado anteriormente?"*) — nunca conclusão automática.
- **D-B4 — Opção B:** Notificação com ação única *"Abrir aplicativo"*, passando por `T03` (zero Snooze na notificação).
- **D-B5 — Opção A:** Notificações `false` + sugestões passivas `true` por padrão na primeira instalação.

---

## 5. Gate para o Bloco B.2

Executar segunda auditoria independente READ-ONLY sobre a documentação B.1 corrigida e registrar o veredito em `docs/agenda/block_b1/auditoria-final-b1.md` antes de escrever qualquer código do Bloco B.2.
