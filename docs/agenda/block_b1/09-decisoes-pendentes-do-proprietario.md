# 09 — Decisões Funcionais Aprovadas pelo Proprietário (`D-B1` a `D-B5`)

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 → Bloco B.2 (Decisões formalmente aprovadas em 09/12/2026)  
**Regra:** Todas as decisões abaixo são requisitos obrigatórios para a implementação do Bloco B.2.

---

## Decisão D-B1 — Ponto de Entrada da Agenda na Navegação (`PtArchitecturalDock`)
- **Decisão Aprovada: Opção A.**
- Adicionar a 4ª aba **`Agenda`** no `PtArchitecturalDock` (`Resumo | Histórico | Agenda | Ajustes`) + card de acesso direto à Agenda na tela principal `T04`, preservando a navegação e os padrões visuais do primeiro Stitch sem redesenho global.

---

## Decisão D-B2 — Agenda de Lembretes Manuais no Flavor `storeNeutral`
- **Decisão Aprovada: Opção A.**
- O flavor `storeNeutral` utiliza **exclusivamente** `MANUAL_REMINDER` e `PHYSICIAN_DEFINED_DATE`, com `NoOpClinicalSuggestionReconciler`, zero dependência de `:core:clinical-engine` e validação por inspeção de dependências e análise DEX.

---

## Decisão D-B3 — Comportamento de Novo Exame PSA sobre Evento Clínico `SCHEDULED`
- **Decisão Aprovada: Opção B (Confirmação explícita obrigatória).**
- Ao registrar um novo PSA, o aplicativo **não** conclui automaticamente um evento agendado.
- Apresenta confirmação explícita: *"Este exame corresponde ao acompanhamento agendado anteriormente?"*.
- Somente após confirmação positiva do usuário o evento é concluído (`COMPLETED_EXAM_LINKED`) e vinculado ao `linkedExamId`, preservando data de coleta, data de avaliação, origem da decisão e impedindo associações inválidas ou duplicadas (inclusive offline e pós-sync). Resposta negativa mantém o evento intacto.

---

## Decisão D-B4 — Ação Rápida de Adiamento (`Snooze`) Direto na Notificação
- **Decisão Aprovada: Opção B.**
- A notificação oferece **somente** a ação **"Abrir aplicativo"**. Não implementar adiamento direto pela notificação nesta versão; qualquer modificação exige abertura do app e passagem pelo gate biométrico `T03` quando habilitado.

---

## Decisão D-B5 — Notificações Padrão ao Instalar o Aplicativo
- **Decisão Aprovada: Opção A.**
- Na primeira instalação: `agendaNotificationsEnabled = false` e `agendaClinicalSuggestionsEnabled = true` (sugestões aparecem passivamente para revisão opt-in, sem gerar agendamentos ou notificações automaticamente).
