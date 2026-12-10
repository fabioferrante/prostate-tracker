# 03 — Arquitetura, Organização Modular e Integração

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação (Documentação — sem código)

---

## 1. Decisão Arquitetural sobre Módulos Gradle

Avaliamos 3 alternativas frente aos 10 módulos existentes (`settings.gradle.kts`):

| Alternativa | Prós | Contras | Decisão |
| :--- | :--- | :--- | :---: |
| **A. Criar novo módulo `:core:agenda`** | Isolamento físico dedicado | Aumenta grafo Gradle (11 módulos), duplica boilerplate KSP/Hilt/JUnit, e ainda dependeria de `:core:model`, `:core:database`, `:core:data`, `:core:security` | Rejeitada (complexidade injustificada na v1) |
| **B. Distribuir coerentemente nos módulos existentes (`:core:model`, `:core:database`, `:core:data`, `:core:sync`, `:core:security`, `:app`)** | Zero novos módulos Gradle; mantém `:core:model` 100% JVM puro (igual `personal/` e `validation/`); zero dependência circular; isolamento físico `personal` vs. `storeNeutral` preservado | Requer disciplina de pacotes (`com.prostatetracker.core.model.agenda`, `com.prostatetracker.core.data.agenda`) | **RECOMENDADA** |
| **C. Colocar tudo em `:app`** | Rápido | Acopla lógica de domínio/lifecycle ao Android e dificulta testes JVM puros e sync | Rejeitada |

### Mapa de Responsabilidades por Módulo Existente

```mermaid
flowchart TB
    subgraph JVM["Camada JVM Pura (Zero Android)"]
        M[":core:model\n• TemporalFollowUpGuidance\n• agenda/AgendaModels.kt\n• agenda/AgendaPolicyEngine.kt"]
        G[":core:guidelines"]
        CE[":core:clinical-engine\n(somente flavor personal)"]
        G --> M
        CE --> M
        CE --> G
    end

    subgraph CORE_ANDROID["Camada Core Android"]
        SEC[":core:security\n• AppPreferences (prefs de agenda/notif)"]
        DB[":core:database\n• AgendaEventEntity\n• AgendaEventAuditEntity\n• AgendaDao + MIGRATION_2_3"]
        SYNC[":core:sync\n• SyncAgendaEventRecord\n• SyncAgendaAuditRecord\n• SyncConflictResolver.mergeAgendaEvents\n• PostSyncAgendaReconciler (interface)"]
        DATA[":core:data\n• AgendaRepository\n• AgendaLifecycleCoordinator"]
        DB --> M
        DB --> SEC
        SYNC --> M
        SYNC --> DB
        SYNC --> SEC
        DATA --> M
        DATA --> G
        DATA --> DB
        DATA --> SEC
    end

    subgraph APP["Camada App Android (:app)"]
        FLAV["FlavorModule\n(personal vs storeNeutral)"]
        NOTIF["agenda/NotificationScheduler\n(WorkManager + Channels + BootReceiver)"]
        VM["MainViewModel / AgendaViewModel"]
        UI["Telas T18–T21 + T04/T15"]
        FLAV --> CE
        VM --> DATA
        VM --> NOTIF
        UI --> VM
    end
```

**Verificação de ausência de ciclos:**
- `:core:model` não depende de ninguém.
- `:core:clinical-engine` não sabe que a Agenda existe.
- `:core:data` consome `TemporalFollowUpGuidance` (de `:core:model`) sem importar `:core:clinical-engine`.
- `:app` (flavor `storeNeutral`) não importa `:core:clinical-engine` nem em tempo de compilação nem transitivamente.

---

## 2. Integração com `ClinicalEvaluationCoordinator` e `MainViewModel`

```mermaid
sequenceDiagram
    participant VM as MainViewModel
    participant CEC as ClinicalEvaluationCoordinator
    participant ALC as AgendaLifecycleCoordinator
    participant DB as Room + SQLCipher
    participant WM as AgendaNotificationScheduler (WorkManager)

    VM->>CEC: evaluateAndPersistResult(patientId, triggerExamId)
    CEC->>DB: Persiste ClinicalInterpretationSnapshotEntity (append-only)
    CEC-->>VM: ClinicalEvaluationResult.Success(snapshot)
    VM->>ALC: reconcileWithSnapshot(patientId, snapshot, triggerExamId)
    ALC->>DB: Lê eventos ativos e recusas (suggestionFingerprint)
    ALC->>DB: Aplica transições (SUPERSEDED / BLOCKED / PENDING_REVIEW) + AuditEntry em transação única
    ALC-->>VM: AgendaReconciliationResult(eventsToCancel, eventsToSchedule)
    VM->>WM: reconcileScheduledNotifications(patientId)
```

### Regras Críticas de Integração
1. **Falha na avaliação clínica (`M-01`):** se `ClinicalEvaluationCoordinator` retornar `ClinicalEvaluationResult.Failure`, `AgendaLifecycleCoordinator.reconcileWithSnapshot` **NÃO é chamado** — nenhum evento clínico novo é criado nem sobrescrito.
2. **Integridade do `snapshotId` e eliminação de corrida em `MainViewModel` (pré-requisito técnico no Bloco B.2):**
   - Quando `ClinicalEvaluationCoordinator` deduplicar por `inputDigestSha256`, deve retornar o `snapshotId` efetivamente persistido no Room (e não o UUID descartado em memória), evitando `evaluation_snapshot_id` órfão em `agenda_event`.
   - Em `MainViewModel.savePsaExam()`, serializar/deduplicar o disparo de `recalculateClinicalSnapshot(profile.id, triggerExamId = savedExamId)` para não correr em paralelo com a chamada sem `triggerExamId` de `observeClinicalData()`.
3. **Transação atômica:** toda atualização em `agenda_event` + inserção em `agenda_event_audit` ocorre dentro de `database.withTransaction { ... }` sob `Mutex` dedicado em `AgendaLifecycleCoordinator`.
4. **Execução pós-sync / pós-restauração sem dependência circular:** `:core:sync` define a interface neutra `PostSyncAgendaReconciler` (`suspend fun onPostSyncReconcile()`), injetada em `DriveSyncWorker` (após `DriveSyncOrchestrator.synchronize(...)` concluir com sucesso) e no fluxo `resetRemoteVaultAndResync()` de `MainViewModel`. O módulo `:app` provê a implementação concreta ligada a `AgendaNotificationScheduler.reconcileAllFromDatabase()` via `@Binds` no Hilt, mantendo a direção `:app → :core:sync` intacta.

---

## 3. Regras de Consumo de `TemporalFollowUpGuidance`

| `TemporalFollowUpGuidance.kind` | `priority` / `blockReason` | Comportamento da Agenda (`AgendaPolicyEngine`) |
| :--- | :---: | :--- |
| `BLOCKED` | `P0_BLOCKED` (`ONCOLOGY_BLOCKED`) | Bloqueia (`BLOCKED`) todos os eventos `CLINICAL_SUGGESTION` ativos (`PENDING_REVIEW`, `SCHEDULED`, `SNOOZED`), cancela seus jobs no WorkManager e **não** cria nova sugestão. |
| `BLOCKED` | `P0_BLOCKED` (`INVALID_PHYSICAL_INPUT` ou `DISTRIBUTION_FLAVOR_NEUTRAL`) | **Não** altera nem bloqueia eventos `CLINICAL_SUGGESTION` válidos já existentes; apenas impede criação de novas sugestões clínicas. |
| `INFORMATIONAL_ONLY` | `P1_PRIORITY_MEDICAL_EVALUATION` | Bloqueia (`BLOCKED`) **todos** os eventos `CLINICAL_SUGGESTION` ativos (`P2`, `P3` e `P4`), cancela seus jobs (pois avaliação urológica prioritária prevalece sobre qualquer repetição preventiva/confirmatória), exibe orientação informativa sem data na tela de Agenda e oferece botão para o usuário registrar manualmente consulta/data médica. |
| `INFORMATIONAL_ONLY` | `P2` / `P3` / `P4` / `P5` | **Não** cria `PENDING_REVIEW` com data. Exibe explicação do `blockReason` (ex.: *"Diretriz brasileira usa periodicidade individualizada — registre a data combinada com seu urologista"* ou *"Informe a data de resolução da infecção para calcular a janela de 4–6 semanas"*). |
| `CONDITIONAL_WINDOW_SUGGESTION` | `P2` / `P3` / `P4` | Se `agendaClinicalSuggestionsEnabled == true`, a janela não estiver integralmente vencida (`latestDate == null || latestDate >= today`) e `suggestionFingerprintSha256` **não** constar como `DECLINED` nem já existir como `PENDING_REVIEW`/`SCHEDULED`, cria **uma** sugestão `PENDING_REVIEW` preservando `window.earliestDate`, `window.latestDate` e `clinicalPriority` exatamente como fornecidos. |
