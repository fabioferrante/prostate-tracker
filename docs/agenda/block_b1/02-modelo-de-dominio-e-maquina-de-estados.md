# 02 — Modelo de Domínio e Máquina de Estados da Agenda

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação (Documentação — sem código)  
**Localização proposta na implementação (Bloco B.2):** `core/model/.../agenda/` (JVM puro, zero Android/Room/WorkManager).

---

## 1. Modelo Tipado de Eventos (`AgendaEvent`)

### 1.1. Origens Distintas (`AgendaEventOrigin`)
| Valor | Descrição | Pode Ter Janela Clínica? | Rótulo Obrigatório na UI |
| :--- | :--- | :---: | :--- |
| `CLINICAL_SUGGESTION` | Originado exclusivamente de `TemporalFollowUpGuidance` (`CONDITIONAL_WINDOW_SUGGESTION`) | Sim (preservada imutável) | *"Sugestão baseada na diretriz [Nome/Versão]"* |
| `PHYSICIAN_DEFINED_DATE` | Data ou prazo recebido em consulta médica e registrado pelo usuário | Opcional (se vinculada a uma sugestão) | *"Orientação médica registrada pelo usuário"* |
| `MANUAL_REMINDER` | Lembrete pessoal livre criado pelo usuário | Não (`null`) | *"Lembrete pessoal — criado pelo usuário"* |

> **Regra de ouro:** `PHYSICIAN_DEFINED_DATE` **nunca** afirma que o aplicativo validou a conduta médica; declara explicitamente que se trata de informação registrada pelo usuário. `MANUAL_REMINDER` **nunca** recebe classificação de recomendação clínica.

### 1.2. Categorias de Acompanhamento (`AgendaEventCategory`)
- `PSA_REPEAT_CONFIRMATORY` (repetição confirmatória / pós-interferência / estabilização 5-ARI)
- `PSA_ROUTINE_FOLLOW_UP` (acompanhamento preventivo periódico)
- `UROLOGY_CONSULTATION` (consulta ou retorno médico)
- `LAB_RESULT_CHECK` (buscar resultado / solicitar guia de exame)
- `OTHER_PERSONAL` (lembrete pessoal diverso)

### 1.3. Estrutura Conceitual de `AgendaEvent`
- **Identificação e Controle:** `id` (UUID v7), `patientId`, `origin: AgendaEventOrigin`, `category: AgendaEventCategory`, `status: AgendaEventStatus`, `createdAtEpochMs`, `updatedAtEpochMs`, `deletedAtEpochMs: Long?`, `revision: Long`, `hlcTimestamp: String`, `originDeviceId: String`.
- **Datas e Janela:**
  - `clinicalWindowMinDate: LocalDate?` e `clinicalWindowMaxDate: LocalDate?` *(imutáveis após criação — cópia fiel de `TemporalWindowSpec.earliestDate`/`latestDate`, jamais substituídos pela escolha do usuário)*.
  - `clinicalWindowMinAmount: Int?`, `clinicalWindowMaxAmount: Int?`, `clinicalWindowUnit: TemporalUnit?`, `clinicalAnchorType: TemporalAnchorType?`, `clinicalAnchorDate: LocalDate?`.
  - `scheduledDate: LocalDate?` *(data escolhida pelo usuário dentro da janela, data médica registrada ou data do lembrete manual; `null` enquanto `PENDING_REVIEW`, `DECLINED` ou `BLOCKED`)*.
  - `snoozedUntilEpochMs: Long?` *(quando em estado `SNOOZED`)*.
  - `completedAtEpochMs: Long?`, `completionOutcome: AgendaCompletionOutcome?` (`COMPLETED_EXAM_LINKED`, `COMPLETED_MANUAL`, `PERFORMED_OUTSIDE_APP`).
- **Metadados Clínicos (somente quando `origin == CLINICAL_SUGGESTION`, todos `null` para `MANUAL_REMINDER`):**
  - `clinicalPriority: TemporalPriority?` *(imutável — `P2_CONFIRMATORY_REPEAT`, `P3_CONDITIONED_FOLLOW_UP`, `P4_PERIODIC_PREVENTIVE`; permite distinguir a natureza do acompanhamento sem reconstruir regras)*.
  - `sourceRuleId: String?`, `guidelineProfile: GuidelineProfile?`, `guidelineVersion: String?`, `ruleCatalogVersion: String?`, `evaluationSnapshotId: String?`, `evaluationDate: LocalDate?`, `justificationKey: RuleMessageKey?`, `conditionsSummary: List<String>`, `referenceIds: List<String>`, `suggestionFingerprintSha256: String?`.
  - `guidelineReviewAcknowledgedAtEpochMs: Long?` *(preenchido quando o usuário escolhe "Manter" no badge "Gerado sob diretriz anterior — revisar", dispensando o aviso visual sem alterar a diretriz original registrada)*.
  - *Nota sobre `sourceDataRefs` e `suppressedRuleIds`:* consultados diretamente do `ClinicalInterpretationSnapshot` via `evaluationSnapshotId` (não duplicados em `agenda_event`).
- **Conteúdo do Usuário (sempre local/cifrado, nunca enviado em payload de notificação):**
  - `title: String?` *(para `MANUAL_REMINDER` / `PHYSICIAN_DEFINED_DATE`)*, `notes: String?`, `linkedExamId: String?` *(quando concluído por um exame registrado)*.
- **Rastreabilidade de Substituição/Bloqueio:**
  - `supersededBySnapshotId: String?`, `supersededByEventId: String?`, `statusChangeReason: AgendaStatusReason?`.

### 1.4. Histórico Imutável de Transições (`AgendaEventAuditEntry`)
Cada transição de estado grava um registro *append-only* com:
- `id` (UUID v7), `eventId`, `fromStatus`, `toStatus`, `reason: AgendaStatusReason`, `actor: AgendaTransitionActor` (`USER`, `CLINICAL_EVALUATION`, `ONCOLOGY_GATE`, `SYSTEM_CLOCK`), `relatedSnapshotId: String?`, `relatedExamId: String?`, `previousScheduledDate: LocalDate?`, `newScheduledDate: LocalDate?`, `occurredAtEpochMs: Long`.

---

## 2. Análise Crítica dos Estados: Persistidos vs. Derivados

Nem todos os 11 estados listados devem ser persistidos no banco — persistir estados puramente derivados do relógio ou do WorkManager causaria dessincronização entre dispositivos!

| Estado | Persistido ou Derivado? | Semântica Exata |
| :--- | :---: | :--- |
| **`PENDING_REVIEW`** | **Persistido** | Sugestão clínica gerada a partir de `TemporalFollowUpGuidance` aguardando decisão opt-in do usuário. Não agenda notificação. |
| **`SCHEDULED`** | **Persistido** | Evento com data confirmada (`scheduledDate != null`) — inclui sugestão clínica **aceita** (fusão de `ACCEPTED` + `SCHEDULED`), data médica registrada e lembrete manual ativo. |
| **`SNOOZED`** | **Persistido** | Evento agendado adiado temporariamente pelo usuário até `snoozedUntilEpochMs`. |
| **`COMPLETED`** | **Persistido (terminal)** | Acompanhamento efetivamente concluído/realizado (vinculado a exame registrado ou marcado como realizado pelo usuário). |
| **`DECLINED`** | **Persistido (terminal)** | Sugestão clínica recusada explicitamente pelo usuário. Impede reapresentação automática do mesmo `suggestionFingerprintSha256`. |
| **`CANCELLED`** | **Persistido (terminal)** | Evento anteriormente agendado (`SCHEDULED`/`SNOOZED`) cancelado voluntariamente pelo usuário. |
| **`SUPERSEDED`** | **Persistido (terminal)** | Sugestão ou evento clínico substituído por nova avaliação clínica/novo exame/nova diretriz. Preserva integralmente origem e justificativa. |
| **`BLOCKED`** | **Persistido (terminal/suspenso)** | Evento clínico preventivo bloqueado pela ativação de `RULE-GATE-001 / ONCOLOGY_BLOCKED`, `RULE-RISK-003` ou `P1_PRIORITY_MEDICAL_EVALUATION`. *(Nunca aplicado em caso de `INVALID_PHYSICAL_INPUT` — erro de digitação não destrói eventos válidos existentes.)* |
| *`ACCEPTED`* | **Eliminado como estado separado** | Aceitar uma sugestão clínica exige escolher a data (`scheduledDate`), transitando atomicamente de `PENDING_REVIEW → SCHEDULED` (com registro `USER_ACCEPTED_SUGGESTION` no log de auditoria). Evita eventos "aceitos sem data" órfãos. |
| *`REMINDER_ACTIVE`* | **Derivado (UI / Runtime)** | Verdadeiro quando `status in [SCHEDULED, SNOOZED]` E notificações globais + do evento estão ativas + WorkManager agendado. Nunca persistido no banco. |
| *`EXPIRED` (Vencido)* | **Derivado (UI / Runtime)** | Verdadeiro quando `(status == SCHEDULED && scheduledDate < today)`, `(status == SNOOZED && scheduledDate < today && (snoozedUntilEpochMs == null || snoozedUntilEpochMs < now))` ou `(status == PENDING_REVIEW && clinicalWindowMaxDate != null && clinicalWindowMaxDate < today)`. Não altera o banco por virada de relógio, evitando conflitos falsos de sync. |

### Diferenças Semânticas entre Estados Finais
- **`COMPLETED` (Concluído/Realizado):** o acompanhamento aconteceu (ex.: paciente fez o PSA ou foi à consulta). Subtipo `completionOutcome` distingue *realizado com exame vinculado* de *marcado manualmente como realizado*.
- **`CANCELLED` (Cancelado):** o usuário desistiu de um evento que já havia agendado.
- **`DECLINED` (Recusado):** o usuário optou por não aceitar uma sugestão clínica ainda em `PENDING_REVIEW`.
- **`SUPERSEDED` (Substituído):** o sistema (via nova avaliação) determinou que a sugestão/evento clínico anterior perdeu validade diante de novos dados clínicos.
- **`BLOCKED` (Bloqueado):** uma trava de segurança clínica (`ONCOLOGY_BLOCKED` / `P1`) proibiu a continuidade do acompanhamento preventivo.

---

## 3. Diagrama da Máquina de Estados

```mermaid
stateDiagram-v2
    [*] --> PENDING_REVIEW : Sugestão clínica (opt-in)
    [*] --> SCHEDULED : Lembrete manual / Data médica

    PENDING_REVIEW --> SCHEDULED : Usuário aceita e escolhe data
    PENDING_REVIEW --> DECLINED : Usuário recusa sugestão
    PENDING_REVIEW --> SUPERSEDED : Nova avaliação / novo exame
    PENDING_REVIEW --> BLOCKED : ONCOLOGY_BLOCKED ou P1

    SCHEDULED --> SNOOZED : Usuário adia lembrete
    SCHEDULED --> COMPLETED : Exame registrado / Usuário conclui
    SCHEDULED --> CANCELLED : Usuário cancela
    SCHEDULED --> SUPERSEDED : Nova avaliação invalida evento clínico
    SCHEDULED --> BLOCKED : ONCOLOGY_BLOCKED ou P1 (só eventos clínicos)

    SNOOZED --> SNOOZED : Usuário adia novamente
    SNOOZED --> SCHEDULED : Disparo do lembrete adiado / Reagendamento
    SNOOZED --> COMPLETED : Exame registrado / Usuário conclui
    SNOOZED --> CANCELLED : Usuário cancela
    SNOOZED --> SUPERSEDED : Nova avaliação invalida evento clínico
    SNOOZED --> BLOCKED : ONCOLOGY_BLOCKED ou P1 (só eventos clínicos)

    COMPLETED --> [*]
    DECLINED --> [*]
    CANCELLED --> [*]
    SUPERSEDED --> [*]
    BLOCKED --> [*]
```

---

## 4. Regras Formais de Lifecycle

| Gatilho | Efeito em `CLINICAL_SUGGESTION` (`PENDING_REVIEW`) | Efeito em `CLINICAL_SUGGESTION` (`SCHEDULED` / `SNOOZED`) | Efeito em `PHYSICIAN_DEFINED_DATE` e `MANUAL_REMINDER` |
| :--- | :--- | :--- | :--- |
| **Novo exame de PSA registrado** | Marca como `SUPERSEDED` se nova avaliação mudar `suggestionFingerprint` ou `kind != CONDITIONAL_WINDOW_SUGGESTION`. | **Decisão D-B3 (Opção B — Confirmação explícita obrigatória):** **NUNCA** conclui automaticamente o evento agendado. Quando existir evento PSA (`PSA_REPEAT_CONFIRMATORY` / `PSA_ROUTINE_FOLLOW_UP`) elegível (`exam.collectionDate > event.evaluationDate && exam.deletedAt == null && linkedExamId == null`), apresenta confirmação explícita: *"Este exame corresponde ao acompanhamento agendado anteriormente?"*. Somente após resposta positiva marca `COMPLETED` (`COMPLETED_EXAM_LINKED`, vinculando `linkedExamId`, preservando data de coleta, `evaluationDate`, origem e impedindo associações inválidas ou duplicadas); se resposta negativa, preserva o evento intacto. Se nova avaliação gerar `P1` ou `ONCOLOGY_BLOCKED`, marca `BLOCKED`. | **Preservados intactos** (novo exame de PSA não cancela consulta urológica manual nem data médica sem confirmação do usuário). |
| **Nova avaliação clínica (`EVALUATED`)** | Se `suggestionFingerprint` igual a uma `DECLINED`, **não** recria `PENDING_REVIEW`. Se diferente e elegível, substitui `PENDING_REVIEW` anterior (`SUPERSEDED`) e cria nova `PENDING_REVIEW`. | Se a nova avaliação emitir `P0_BLOCKED (ONCOLOGY_BLOCKED)` ou `P1_PRIORITY_MEDICAL_EVALUATION`, marca **todos** os `CLINICAL_SUGGESTION` ativos (`P2`, `P3` e `P4`) como `BLOCKED`. Se emitir `P2`/`P3` diferente, marca como `SUPERSEDED` e abre nova `PENDING_REVIEW`. | **Preservados intactos.** |
| **Mudança de diretriz (`GuidelineProfile`)** | `PENDING_REVIEW` antiga passa a `SUPERSEDED` (`GUIDELINE_CHANGED`); nova sugestão só aparece se a nova diretriz suportar janela numérica. | **NÃO altera silenciosamente.** Evento aceito na diretriz antiga preserva `guidelineProfile`/`guidelineVersion` originais e exibe badge *"Gerado sob diretriz anterior — revisar"*, permitindo ao usuário *Manter* (grava `guidelineReviewAcknowledgedAtEpochMs` e dispensa o badge), *Cancelar* ou *Substituir*. | **Preservados intactos.** |
| **Bloqueio oncológico (`RULE-GATE-001`)** | Transição imediata para `BLOCKED` (`ONCOLOGY_BLOCKED`). | Transição imediata para `BLOCKED` + **cancelamento imediato de WorkManager**. | `MANUAL_REMINDER` e `PHYSICIAN_DEFINED_DATE` permanecem acessíveis na Agenda no modo documental neutro (o flag `allowsManualPhysicianDate == false` no card clínico suprime apenas o atalho dentro do card da diretriz, nunca o registro independente na Agenda). |
| **Dados insuficientes / inválidos (`P0_BLOCKED` com `INVALID_PHYSICAL_INPUT`, `INSUFFICIENT_DATA` ou `clinicalEvaluationError != null`)** | Não cria nova sugestão; `PENDING_REVIEW` existente não é promovida nem apagada. | **NÃO transiciona para `BLOCKED` nem sobrescreve eventos válidos existentes** (um erro de digitação nunca destrói a agenda clínica); exibe aviso `CAUTION` (`M-01`). | **Preservados intactos.** |
| **Diretriz / versão indisponível no catálogo futuro** | Não reconstrói sugestão a partir de versão obsoleta. | Evento persistido permanece legível com seus metadados históricos (`guidelineProfile`, `guidelineVersion`, `ruleCatalogVersion`). | **Preservados intactos.** |

### 4.1. Regras para Janelas no Passado e `TemporalUnit.HOURS`
- **Janela inteiramente no passado (`latestDate != null && latestDate < today`):** o `AgendaPolicyEngine` **não** gera `PENDING_REVIEW` agendável no passado; exibe apenas orientação informativa (*"A janela de referência já passou — converse com seu médico ou registre uma data atual"*).
- **Janela parcialmente no passado (`earliestDate != null && earliestDate < today` e `latestDate == null || latestDate >= today`):** a sugestão `PENDING_REVIEW` é criada normalmente preservando `clinicalWindowMinDate` original para transparência, e o `DatePicker` sugere como data inicial `max(today, earliestDate)`.
- **`TemporalUnit.HOURS` (ex.: `PREANALYTICAL_MECHANICAL_48H`, 48h):** `TemporalGuidanceResolver` já projeta `earliestDate = eventDate.plusDays(2)` e `latestDate = null`; a Agenda trata exatamente como janela aberta (`earliestDate` a partir de D+2, sem teto artificial).
