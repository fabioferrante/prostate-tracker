# 01 — Visão Geral, Escopo e Requisitos da Agenda Opt-In e Notificações

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação Arquitetural, Funcional, Científica e de UX (Documentação)  
**Data:** 09/12/2026  
**Pré-requisito aprovado:** Blocos A, A.1, A.2 e A.2.1 (`TemporalFollowUpGuidance`, Room `v2`, `216` execuções unitárias / `200` testes únicos + `3/3` instrumentados, `0` achados Críticos/Altos/Médios).

---

## 1. Propósito e Limites do Produto

A Agenda do Prostate Tracker é uma **ferramenta pessoal de organização temporal** para ajudar o usuário a registrar, acompanhar e lembrar de exames laboratoriais, retornos e consultas urológicas.

- **O que a Agenda É:** camada determinística, rastreável e estritamente **opt-in** que consome exclusivamente o contrato `TemporalFollowUpGuidance` (no flavor `personal`) e permite ao usuário registrar datas definidas pelo médico e lembretes manuais pessoais.
- **O que a Agenda NÃO É:** sistema autônomo de decisão clínica, prescritor de periodicidade, substituto do urologista ou módulo de acompanhamento oncológico.

```mermaid
flowchart LR
    CE["Motor Clínico\n(:core:clinical-engine)"] --> TFG["TemporalFollowUpGuidance\n(:core:model)"]
    TFG --> AG["Agenda Opt-In\n(:core:model.agenda + :core:data)"]
    AG --> DB["Room + SQLCipher\n(Fonte de Verdade)"]
    DB --> NOTIF["Notificações Locais\n(WorkManager em :app)"]
    DB --> SYNC["Google Drive E2EE\n(:core:sync)"]
```

---

## 2. Princípios Inegociáveis

1. **Zero prazos inventados:** nenhum prazo numérico pode ser criado fora da evidência fundamentada já aprovada no Bloco A.2 (`BR_CONJUNTAS_2026` rotina e `RULE-ABS-001` BR permanecem qualitativos; `USPSTF_2018` permanece qualitativa; `EAU_2026` usa apenas `2 anos` e `até 8 anos`).
2. **Zero interpretação de texto livre:** a Agenda consome **exclusivamente** campos tipados de `TemporalFollowUpGuidance` (`priority`, `kind`, `window`, `blockReason`, `sourceRuleId`, `guidelineProfile`, `guidelineVersion`, `ruleCatalogVersion`, `referenceIds`, `evaluationSnapshotId`).
3. **Opt-in absoluto:** nenhuma sugestão clínica gera notificação ou evento agendado sem ação explícita do usuário.
4. **Distinção visual e semântica rigorosa:** *Sugestão clínica* ≠ *Data definida pelo médico (declarada pelo usuário)* ≠ *Lembrete manual pessoal*.
5. **Preservação do bloqueio oncológico (`RULE-GATE-001`):** sob `ONCOLOGY_BLOCKED`, sugestões preventivas são bloqueadas e lembretes preventivos ativos são suspensos/revogados, preservando o histórico documental.
6. **Isolamento do Indicador Pessoal (`USER-INDICATOR-001`):** `USER-INDICATOR-001` permanece 100% fora da Agenda clínica e jamais gera sugestões ou notificações clínicas.
7. **Proibição de snapshot obsoleto (`M-01`):** enquanto `clinicalEvaluationError != null`, nenhuma sugestão clínica pode ser gerada ou atualizada a partir de snapshot anterior.
8. **Privacidade máxima na tela bloqueada:** notificações exibem exclusivamente texto neutro, sem PSA, diagnósticos, sintomas, PI-RADS ou termos oncológicos.
9. **Offline-first e fonte de verdade no Room:** `WorkManager` é apenas executor descartável; o banco criptografado Room + SQLCipher é a única fonte de verdade.
10. **Histórico imutável:** eventos concluídos, cancelados, recusados ou substituídos nunca são apagados fisicamente (apenas transições de estado + log de auditoria + soft delete para sync).

---

## 3. Análise de Adequação do Contrato `TemporalFollowUpGuidance`

Inspeção direta de `core/model/.../TemporalFollowUpGuidance.kt` (Bloco A.2) confirma que o contrato atual **já atende à quase totalidade dos requisitos da Agenda**, sem necessidade de refatoração do motor clínico:

| Requisito da Agenda | Campo já presente em `TemporalFollowUpGuidance` | Status |
| :--- | :--- | :---: |
| Prioridade clínica (`P0–P5`) | `priority: TemporalPriority` | Presente |
| Natureza (`BLOCKED` / `INFORMATIONAL_ONLY` / `CONDITIONAL_WINDOW_SUGGESTION`) | `kind: TemporalGuidanceKind` | Presente |
| Janela mínima/máxima e datas-âncora | `window: TemporalWindowSpec?` (`minAmount`, `maxAmount`, `unit`, `anchorType`, `anchorDate`, `earliestDate`, `latestDate`) | Presente |
| Opt-in obrigatório e discussão médica | `requiresUserConfirmation`, `requiresPhysicianDiscussion`, `allowsManualPhysicianDate` | Presente |
| Motivo de bloqueio / ausência de prazo | `blockReason: TemporalBlockReason?` | Presente |
| Rastreabilidade de regra, diretriz e avaliação | `sourceRuleId`, `suppressedRuleIds`, `guidelineProfile`, `guidelineVersion`, `ruleCatalogVersion`, `referenceIds`, `evaluationSnapshotId`, `sourceDataRefs` | Presente |
| Exclusão do Indicador Pessoal | `isPersonalIndicatorExcluded: Boolean = true` | Presente |

### Limitações menores identificadas (sem exigir mudança obrigatória no contrato)
1. **Data da avaliação (`evaluationReferenceDate`):** não está no `TemporalFollowUpGuidance`, mas já existe em `ClinicalInterpretationSnapshot.referenceDate` — a Agenda recebe o par `(snapshot.referenceDate, snapshot.temporalGuidance)`.
2. **Identidade lógica de sugestão para respeitar recusas (`suggestionFingerprint`):** para não reapresentar uma sugestão já recusada pelo usuário em reavaliações idênticas, a Agenda calcula um SHA-256 canônico sobre `(sourceRuleId, guidelineProfile, guidelineVersion, window?.minAmount, window?.maxAmount, window?.unit, window?.anchorDate, conditionsSummary)`. Não requer alteração no motor clínico.
3. **Rastreabilidade de `sourceDataRefs` e `suppressedRuleIds`:** permanecem persistidos no `ClinicalInterpretationSnapshot` referenciado por `evaluationSnapshotId`, sendo consultados sob demanda na tela de detalhes (`T19`) sem duplicação de colunas na tabela `agenda_event`.

---

## 4. Requisitos Funcionais e Não Funcionais

### Funcionais (RF)
- **RF-01:** Gerar rascunho de sugestão clínica (`PENDING_REVIEW`) somente quando `kind == CONDITIONAL_WINDOW_SUGGESTION`, sugestões clínicas estiverem habilitadas nas preferências e não houver recusa ativa para o mesmo `suggestionFingerprint`.
- **RF-02:** Exibir orientações `INFORMATIONAL_ONLY` (sem prazo) em área informativa sem criar data arbitrária, permitindo registro de *Data definida pelo médico* ou *Lembrete manual*.
- **RF-03:** Permitir aceitar sugestão escolhendo uma data dentro da janela clínica (ou registrando data definida pelo médico), preservando os limites originais da janela para rastreabilidade.
- **RF-04:** Permitir recusar sugestão (com registro de recusa e não reapresentação automática para o mesmo `suggestionFingerprint`).
- **RF-05:** Permitir criar, editar, adiar (`snooze`), concluir/marcar como realizado e cancelar eventos manuais, datas médicas e eventos clínicos aceitos.
- **RF-06:** Reavaliar lifecycle automaticamente diante de novo exame, nova avaliação clínica, mudança de diretriz ou ativação de `ONCOLOGY_BLOCKED`.
- **RF-07:** Agendar, reagendar, cancelar e reconstruir notificações locais neutras via `WorkManager`.
- **RF-08:** Sincronizar eventos e histórico de transições via Google Drive E2EE (`appDataFolder`) com resolução explícita de conflitos (sem LWW silencioso).

### Não Funcionais (RNF)
- **RNF-01:** 100% funcional offline; perda de rede ou indisponibilidade do Google Drive nunca impede uso da agenda.
- **RNF-02:** Criptografia em repouso via SQLCipher (`AES-256`) + Android Keystore; preferências via DataStore + Google Tink AEAD.
- **RNF-03:** Zero dependência direta ou indireta de `:core:clinical-engine` no flavor `storeNeutral`.
- **RNF-04:** Internacionalização completa PT-BR e EN com formatação regional de datas (`dd/MM/yyyy` vs. `MM/dd/yyyy`).
- **RNF-05:** Acessibilidade WCAG AA (`>= 4.5:1`), alvos de toque `>= 48dp`, compatibilidade com TalkBack e `fontScale 200%`.
