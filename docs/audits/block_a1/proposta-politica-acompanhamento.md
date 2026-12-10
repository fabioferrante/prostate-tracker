# A1-05 — Proposta de Política de Acompanhamento Temporal e Confirmação do Usuário

**Projeto:** Prostate Tracker  
**Etapa:** Bloco A.1 — Priorização e Validação das Recomendações Clínicas (READ-ONLY)  
**Status:** Proposta para aprovação do proprietário (nenhum código implementado).

---

## 1. Separação Conceitual Obrigatória (4 Entidades Distintas)

Para impedir que uma orientação clínica seja confundida com prescrição ou agendamento automático, o produto deve separar rigorosamente quatro conceitos:

| Conceito | Origem | Quem Cria? | Possui Data Fixa? | Pode Disparar Notificação? |
| :--- | :--- | :--- | :---: | :---: |
| **1. Recomendação clínica** | Motor clínico (`:core:clinical-engine`) | Automática (determinística, versionada, rastreável) | **Nunca** (emite apenas prioridade `P0–P5`, regra, diretriz e, quando aplicável, faixa temporal) | **Não** |
| **2. Sugestão de acompanhamento** | Camada de política temporal (derivada do snapshot) | Automática (somente para `P2`/`P3`/`P4` elegíveis) | **Janela (início–fim)**, não data imposta | **Não** (apenas card/ação opt-in na UI) |
| **3. Lembrete confirmado pelo usuário** | Ação explícita do usuário sobre uma sugestão | **Usuário (opt-in explícito)** | **Sim** (data escolhida na janela ou combinada com o médico) | **Sim** (com conteúdo neutro na tela bloqueada) |
| **4. Lembrete manual pessoal** | Cadastro livre do usuário (ex.: "consulta urologista", "exame anual pedido pelo médico") | **Usuário** | **Sim** (data livre) | **Sim** (identificado explicitamente como *"Lembrete pessoal — definido pelo usuário"*) |

---

## 2. Fluxo Operacional Proposto

1. **Avaliação determinística:** O motor executa os 6 estágios e produz o `ClinicalInterpretationSnapshot` (com `ruleId`, `guidelineProfile`, `ruleCatalogVersion`, `referenceIds`).
2. **Resolução de prioridade e precedência:** Uma camada dedicada (ou contrato tipado no snapshot, a definir no Bloco A.2) aplica a matriz `P0–P5` (`A1-02`) e a precedência (`A1-03`), selecionando no máximo **uma** diretriz temporal ativa (`TemporalFollowUpGuidance`).
3. **Exibição transparente com explicabilidade:** O aplicativo exibe:
   - O que o motor identificou (prioridade `P0–P5`).
   - Qual regra e diretriz fundamentam a orientação (`ruleId`, instituição, versão, força da recomendação).
   - Quais dados faltam ou interferem.
4. **Ação opt-in quando houver janela fundamentada (`P2`, `P3` com marco, `P4` elegível):**
   - Exibe botão opcional: *"Agendar lembrete de acompanhamento"*.
   - Permite escolher uma data dentro da janela recomendada **ou** informar a data combinada com o médico.
   - Registra no lembrete o vínculo com o `snapshotId`, `ruleId` e `guidelineProfile` de origem.
5. **Comportamento quando NÃO houver prazo fundamentado (`P1`, `P2/P3/P4` sem janela numérica, `P5`):**
   - O aplicativo **não inventa data** e **não exibe** botão de "agendar pela diretriz".
   - Exibe a orientação clínica clara (ex.: *"Discuta avaliação urológica presencial com seu médico"*).
   - O usuário continua livre para criar um **lembrete pessoal manual**, claramente rotulado como critério pessoal (separado das diretrizes oficiais).

---

## 3. Critérios Objetivos para Permitir vs. Bloquear Sugestão Temporal

### 3.1. Condições Obrigatórias para PERMITIR Sugestão Temporal Opt-In
Todas as condições abaixo devem ser verdadeiras simultaneamente:
1. `engineStatus == EVALUATED` (bloqueia `ONCOLOGY_BLOCKED`, `INVALID_INPUT`, `INSUFFICIENT_DATA`).
2. Nenhuma regra `P0` ou `P1` ativa (`RULE-GATE-001`, `RULE-PRE-005`, `RULE-RISK-003`, `RULE-ABS-003`, `RULE-ABS-002`, `RULE-PRE-003B`, `RULE-DENS-002` PI-RADS 4–5).
3. `uses5AriStatus != null` (não sugerir prazo sem saber se o paciente usa 5-ARI).
4. **Para `P3` (`RULE-PRE-001`):** marco inicial válido presente (`resolvedDate` em infecções/prostatite; `eventDate` em procedimentos/ejaculação/ciclismo).
5. **Para `P3` (`RULE-PRE-002`):** `fiveAriStartDate != null` e `isContinuousUse == true` (marco de estabilização de 6 meses).
6. **Para `P2` (`RULE-ABS-001`):** ausência de interferência pré-analítica ativa + diretriz com janela numérica publicada (`ACS_2026`; `BR_CONJUNTAS_2026` conforme Decisão D2).
7. **Para `P4` (`RULE-FREQ-001`):** ausência de `P2`/`P3`, idade dentro da faixa elegível (`!RULE-FREQ-002` e `age < 70` — sem automação em `>= 70a` por ausência de cálculo de expectativa de vida) e diretriz com intervalo numérico publicado (`ACS_2026`, `NCCN_2026`, `AUA_SUO_2026`, `EAU_2026` nos marcos literais conforme D3, `UK_NSC_NICE_2026` apenas *BRCA2*+HF 45–61a conforme D5).

### 3.2. Condições que BLOQUEIAM Imediatamente Qualquer Sugestão Temporal
- `RULE-GATE-001 / ONCOLOGY_BLOCKED` (revoga também lembretes preventivos já confirmados).
- `RULE-PRE-005 / INVALID_INPUT`.
- `RULE-RISK-003` (sintomas urinários, hematúria ou DRE suspeito).
- `RULE-ABS-002`, `RULE-ABS-003`, `RULE-PRE-003B`, `RULE-DENS-002` (PI-RADS 4–5 ou 3 com PSAD alto).
- `RULE-FREQ-002` (`age < startAge`) e `RULE-FREQ-003` (`age >= 70`).
- `MS_INCA_BR`, `USPSTF_2018` (conforme D4), `UK_NSC_NICE_2026` (população geral) e `BR_CONJUNTAS_2026` para rotina (se aprovada D1 Opção A).
- `RULE-DATA-001` (`0` exames) ou `uses5AriStatus == null`.
- `USER-INDICATOR-001` (Indicador Pessoal de Atenção) — **jamais** origina sugestão ou notificação clínica.

---

## 4. Política de Privacidade das Notificações Futuras

Quando o módulo de notificações for implementado em etapa futura (após autorização):
- **Tela bloqueada (`VISIBILITY_PRIVATE`):** exibir exclusivamente texto neutro e genérico, por exemplo:
  - *"Prostate Tracker — Você tem um lembrete de acompanhamento agendado."*
- **Proibido em notificações:** valores de PSA, deltas, nomes de medicamentos, menções a câncer/biópsia/PI-RADS ou qualquer dado clínico sensível.
- **Compatibilidade com biometria e `FLAG_SECURE`:** ao tocar na notificação, o aplicativo respeita o `SessionLockManager` / `BiometricPromptCoordinator` antes de exibir detalhes clínicos.
- **Funcionamento 100% offline:** lembretes locais (`WorkManager` / `AlarmManager`), sem dependência de servidor push externo.
