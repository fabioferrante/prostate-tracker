# 07 — Especificação de UX, Fluxos e Telas Conceituais

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação (Documentação — sem código)  
**Identidade visual obrigatória:** Primeiro design aprovado do Google Stitch (*Porcelain Clinical Light* / *Midnight Precision Dark*, paleta grafite, roxo e lavanda, cards informativos, hierarquia clara — **Obsidian Clinical Intelligence estritamente rejeitado**).

---

## 1. Integração na Navegação Atual (**D-B1 — Opção A Aprovada**)

- Adicionar o 4º destino **`Agenda`** no `PtArchitecturalDock` (`Resumo` | `Histórico` | `Agenda` | `Ajustes`), com badge discreto numérico apenas quando houver sugestão `PENDING_REVIEW` ou evento vencido.
- Adicionar card-resumo de acesso direto à Agenda na tela principal `T04` (Resumo), preservando os padrões visuais do primeiro Stitch sem redesenho global.

---

## 2. Inventário das 10 Telas / Fluxos Conceituais

### 1. Visão Geral da Agenda (`T18`)
- **Objetivo:** Centralizar sugestões clínicas pendentes, próximos acompanhamentos e acesso rápido para criar lembrete manual ou registrar data médica.
- **Informações exibidas:**
  - Bloco *"Aguardando sua revisão"* (cards de sugestões `PENDING_REVIEW` — somente flavor `personal` e se `!isOncologyBlocked`).
  - Bloco *"Próximos acompanhamentos"* (eventos `SCHEDULED`/`SNOOZED`, ordenados cronologicamente, destacando origem via badge: *Diretriz*, *Médico* ou *Pessoal*).
  - Bloco *"Pendentes / Vencidos"* (eventos com `scheduledDate < today`, sem tom alarmista).
  - Banner informativo quando `TemporalFollowUpGuidance.kind == INFORMATIONAL_ONLY` (ex.: `BR_CONJUNTAS_2026` qualitativa ou `RULE-ABS-002` avaliação presencial), com CTA *"Registrar data combinada com o médico"*.
- **Ações:** Revisar sugestão, Criar lembrete manual (`PtPrimaryButton`), Registrar data médica (`PtSecondaryButton`), Ver histórico (`PtTextActionButton`), Abrir configurações de notificações (ícone no topo).
- **Estados:**
  - *Vazio:* Card educativo explicando que a agenda é opcional e permite registrar lembretes manuais, datas médicas ou revisar sugestões quando disponíveis.
  - *Erro clínico (`clinicalEvaluationError != null`):* `PtClinicalBanner(CAUTION)` informando que novas sugestões estão suspensas até nova avaliação válida; lembretes manuais continuam visíveis.
  - *Bloqueado (`ONCOLOGY_BLOCKED`):* `PtClinicalBanner(ONCOLOGY_BLOCKED)` informando que sugestões preventivas estão bloqueadas, mantendo acesso aos lembretes manuais e datas do oncologista/urologista.

### 2. Próximos Acompanhamentos (Seção / Lista Filtrável em `T18`)
- **Objetivo:** Visualizar linha do tempo futura com filtros por origem (*Todos* | *Diretriz* | *Médico* | *Pessoal* via `ConnectedSplitSelector`).
- **Informações:** Data formatada regionalmente (`dd/MM/yyyy` PT-BR / `MM/dd/yyyy` `en-US`), título/categoria, badge de origem, indicador de notificação ativa (`sininho` sutil) e status de adiamento se `SNOOZED`. Quando um evento clínico `SCHEDULED` foi gerado sob diretriz anterior à atualmente selecionada e `guidelineReviewAcknowledgedAtEpochMs == null`, exibe o badge *"Gerado sob diretriz anterior — revisar"* com ações *Manter* (grava `guidelineReviewAcknowledgedAtEpochMs` e dispensa o badge preservando a diretriz original), *Cancelar* ou *Substituir*.
- **Ações:** Tocar no card abre detalhes; ações rápidas acessíveis (`>= 48dp`) para Concluir, Adiar ou Cancelar.

### 3. Detalhes de uma Sugestão Clínica (`T19`)
- **Objetivo:** Transparência e explicabilidade total antes da decisão opt-in.
- **Informações:** Regra de origem (`sourceRuleId`), instituição e versão da diretriz (`guidelineProfile`, `guidelineVersion`), data da avaliação (`evaluationDate`), justificativa localizada (`justificationKey`), janela clínica original (`earliestDate` a `latestDate`, ou janela aberta *"a partir de..."* / *"até..."*), condições aplicadas e referências bibliográficas (`referenceIds`).
- **Ações:** *Aceitar e escolher data* (`PtPrimaryButton`), *Registrar data do médico* (`PtSecondaryButton`), *Recusar sugestão* (`PtSecondaryButton` neutro, sem vermelho).

### 4. Aceitar ou Recusar Sugestão (Fluxo em `T19`)
- **Aceitar:** Abre o seletor de data (`Fluxo 5`).
- **Recusar:** Diálogo de confirmação leve explicando que essa sugestão não será reapresentada automaticamente enquanto não houver nova avaliação clínica que altere o cenário; grava `DECLINED` + `suggestionFingerprintSha256`.

### 5. Escolher Data Dentro de uma Janela (Modal / Seção em `T19`)
- **Objetivo:** Permitir ao usuário escolher a data desejada mantendo visível a janela clínica original.
- **Informações:** Faixa destacada visualmente (*"Janela sugerida pela diretriz: 15/12/2026 a 01/03/2027"*), `DatePicker` com indicação clara se a data escolhida está dentro ou fora da janela, toggle *"Ativar lembrete para esta data"*.
- **Regra de clareza:** Rótulo explícito: *"Data escolhida por você — janela de referência da diretriz preservada no histórico"*. Quando `earliestDate < today` (janela parcialmente no passado), o `DatePicker` inicia em `max(today, earliestDate)` mantendo `earliestDate` original visível no texto de referência. Quando `latestDate < today` (janela integralmente vencida), não abre sugestão agendável no passado — exibe apenas card informativo orientando registro de data atual ou conversa médica.

### 6. Registrar Data Definida pelo Médico (`T20` — modo `PHYSICIAN_DEFINED_DATE`)
- **Objetivo:** Registrar retorno ou exame combinado em consulta médica.
- **Campos:** Tipo de acompanhamento (PSA, Consulta urológica, Exame complementar, Outro), Data (`BirthDateOutlinedField`-style com `DatePicker` e máscara regional), Descrição opcional (limite 240 caracteres), Toggle de notificação.
- **Aviso explícito:** *"Origem registrada: orientação médica informada pelo usuário (não validada automaticamente pelo aplicativo)."*

### 7. Criar Lembrete Manual (`T20` — modo `MANUAL_REMINDER`)
- **Objetivo:** Organização pessoal livre (solicitar guia, buscar resultado, agendar consulta, anotar dúvida).
- **Campos:** Título (obrigatório, máx. 100 chars), Categoria, Data (`DatePicker`), Observações opcionais (máx. 240 chars), Toggle de notificação.
- **Rótulo:** *"Lembrete pessoal — criado pelo usuário"*.

### 8. Adiar (`Snooze`), Concluir e Confirmação Pós-Exame (`D-B3` Opção B Aprovada)
- **Adiar (exclusivamente dentro do app — `D-B4` Opção B):** Opções rápidas (*+1 dia*, *+3 dias*, *+1 semana* ou *Escolher nova data*). Atualiza `SNOOZED` e reagenda no WorkManager.
- **Concluir manualmente:** Pergunta se deseja vincular a um exame já registrado (*Concluído com exame*), marcar como *Realizado* ou *Realizado fora do app*. Grava `COMPLETED` + entrada no log de auditoria e cancela notificações.
- **Confirmação explícita ao salvar novo exame de PSA (`D-B3` Opção B):** Ao salvar um novo exame de PSA quando existir evento PSA agendado elegível (`exam.collectionDate > event.evaluationDate && linkedExamId == null`), o app **não** conclui automaticamente — apresenta diálogo explícito: *"Este exame corresponde ao acompanhamento agendado anteriormente?"* com opções *Sim, concluir e vincular* e *Não, manter evento agendado*. Associações duplicadas (`examId` já vinculado a outro evento) ou retroativas são bloqueadas.

### 9. Histórico de Eventos (`T21`)
- **Objetivo:** Rastreabilidade completa de todos os eventos passados (`COMPLETED`, `CANCELLED`, `DECLINED`, `SUPERSEDED`, `BLOCKED`).
- **Informações:** Linha do tempo vertical (mesmo padrão visual da Etapa 2.2 em `T07`) com origem, data original, estado final, motivo da transição (ex.: *"Substituído por novo exame em 09/12/2026"*) e versão da diretriz original.
- **Ações:** Filtrar por status; inspecionar linha do tempo de auditoria do evento (`AgendaEventAuditEntry`). Sem opção de exclusão física destrutiva.

### 10. Configurações de Notificações e Agenda (Seção em `T15` Ajustes)
- **Controles:**
  - Switch *"Sugestões clínicas na agenda"* (somente flavor `personal`, separado de notificações).
  - Switch *"Notificações locais"* (dispara pedido contextual de `POST_NOTIFICATIONS` no Android 13+; mostra status se negada no sistema).
  - Seletor `ConnectedSplitSelector` de **Antecedência** (`No dia` | `1d` | `3d` | `7d` | `14d`).
  - Seletor de **Horário preferido** (TimePicker padrão `09:00`).
  - Switch *"Privacidade máxima na tela bloqueada"* (padrão ON — oculta até a categoria na tela bloqueada).
  - **Resolução de Conflitos de Agenda (`CONFLICT_PENDING`):** quando `SyncConflictResolver` registrar conflito concorrente de `AgendaEvent` em `sync_conflict_log`, o card de Sincronização em `T15` exibe alerta discreto com fluxo comparativo lado a lado (*"Versão deste aparelho"* vs. *"Versão da nuvem"*, mostrando origem, status e data formatada regionalmente) para escolha explícita do usuário (sem LWW silencioso).

---

## 3. Requisitos de Internacionalização e Acessibilidade

- **PT-BR e EN:** 100% das strings em `strings.xml` e `values-pt-rBR/strings.xml`, datas via `LocaleFormatters` (`dd/MM/yyyy` PT-BR/`en-GB`, `MM/dd/yyyy` `en-US`).
- **Acessibilidade:** Alvos de toque `>= 48dp`, contraste WCAG AA `>= 4.5:1` nos temas Claro (*Porcelain Clinical*) e Escuro (*Midnight Precision*), `contentDescription` semântico nos badges de origem/status, suporte integral a `fontScale 200%` e movimento reduzido.
