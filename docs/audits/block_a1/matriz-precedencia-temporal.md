# A1-03 — Matriz de Precedência Temporal e Resolução de Conflitos

**Projeto:** Prostate Tracker  
**Etapa:** Bloco A.1 — Priorização e Validação das Recomendações Clínicas (READ-ONLY)  
**Objetivo:** Definir qual recomendação prevalece quando múltiplas regras disparam no mesmo *snapshot*, quais devem ser suprimidas como sugestão temporal, quais permanecem apenas como contexto informativo e quando lembretes anteriores devem ser invalidados.

---

## 1. Princípio Clínico de Precedência

A precedência **não** é definida por conveniência de programação nem por severidade numérica arbitrária. Ela decorre da **segurança clínica documental**:
1. **Escopo e integridade física (`P0`)** impedem qualquer raciocínio preventivo (`RULE-GATE-001`, `RULE-PRE-005`).
2. **Desvio diagnóstico / avaliação presencial (`P1`)** invalida qualquer agenda de rastreamento assintomático (`RULE-RISK-003`, `RULE-ABS-003`, `RULE-ABS-002`, `RULE-PRE-003B`, `RULE-DENS-002` PI-RADS 4–5).
3. **Condicionantes pré-analíticos e farmacológicos (`P3`)** impedem interpretar ou agendar como se o exame fosse limpo/estável (`RULE-PRE-001`, `RULE-PRE-002`).
4. **Confirmação de elevação isolada (`P2`)** tem prioridade sobre o intervalo de rotina (`RULE-ABS-001` sobre `RULE-FREQ-001`).
5. **Periodicidade preventiva (`P4`)** só se aplica quando **nenhuma** das condições acima está ativa, o paciente está na faixa etária elegível (`!RULE-FREQ-002`, `!RULE-FREQ-003` de corte) e a diretriz possui intervalo fundamentado.

---

## 2. Matriz de Precedência entre Pares Conflitantes

| Conflito | Regra Prevalente | Recomendação Suprimida (Temporal) | Permanece como Informação? | Exige Nova Avaliação / Decisão Médica? | Lembrete Anterior Deve Ser Invalidado? | Justificativa Clínica e Documental |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- |
| **`RULE-GATE-001` vs. qualquer regra preventiva** | **`RULE-GATE-001` (P0)** | **100%** das recomendações e sugestões preventivas (`ABS`, `EVO`, `FREQ`, `PRE` preventivo) | Não (apenas Camada 1 Observada + histórico neutro) | Sim (acompanhamento oncológico exclusivo) | **SIM (revogação imediata e obrigatória)** | Critérios de rastreamento não se aplicam a pacientes com câncer diagnosticado, vigilância ativa, prostatectomia, radioterapia ou ADT (`REF-04`, `REF-08`, `REF-09`, `REF-11`). |
| **`RULE-PRE-005` vs. qualquer recomendação** | **`RULE-PRE-005` (P0)** | **100%** das sugestões temporais | Não (apenas erro de validação física) | Sim (corrigir dado de entrada) | Não revoga lembrete válido anterior, mas **impede** criar/alterar agenda com dado inválido | Entrada fisicamente impossível (`PSA < 0`, `livre > total`, data futura) não pode alimentar decisão clínica (`REF-33`). |
| **`RULE-RISK-003` vs. qualquer acompanhamento preventivo** | **`RULE-RISK-003` (P1)** | `RULE-FREQ-001` e qualquer lembrete de rastreamento rotineiro | Sim (`RULE-ABS-001..004` e indicadores permanecem visíveis como dados para a consulta) | **Sim (avaliação diagnóstica presencial)** | **SIM (suspender/invalidar lembretes de rastreamento de rotina)** | Sintomas (LUTS, hematúria) ou DRE suspeito tiram o paciente do fluxo assintomático (`MS_INCA_BR`, `NICE NG12`, `NCCN`, SBU — `REF-01,03,05,11,12`). |
| **`RULE-ABS-003` (`PSA > 10`) vs. rotina (`RULE-FREQ-001`)** | **`RULE-ABS-003` (P1)** | `RULE-FREQ-001` (já suprimida no código) e `RULE-ABS-001` | Sim (`RULE-PRE-001` se houver prostatite/retenção aguda concomitante permanece visível como hipótese benigna a discutir com o médico) | **Sim (avaliação presencial prioritária)** | **SIM (invalidar lembrete de rotina)** | PSA `> 10 ng/mL` requer avaliação presencial sem atrasos (`REF-08`, `REF-32`); não deve ser convertido em lembrete rotineiro. |
| **`RULE-ABS-002` (elevação persistente) vs. rotina (`RULE-FREQ-001`)** | **`RULE-ABS-002` (P1)** | `RULE-FREQ-001` (já suprimida) e `RULE-ABS-001` | Sim (`RULE-DENS-001/002/003`, `RULE-FREE-001` permanecem como apoio para consulta) | **Sim (avaliação urológica para RMmp/PSAD)** | **SIM (invalidar lembrete de rotina e de confirmação anterior)** | Elevação já confirmada em `>= 2` exames válidos (`>= 14d`); próximo passo é avaliação urológica (`REF-04,08–11,22–25`). |
| **`RULE-PRE-003B` (alta confirmada pós-*nadir* 5-ARI) vs. `RULE-FREQ-001`** | **`RULE-PRE-003B` (P1)** | `RULE-FREQ-001` e `RULE-ABS-004` (já suprimidas no código) | Sim (`RULE-PRE-003` contextual permanece) | **Sim (avaliação urológica prioritária)** | **SIM (invalidar lembrete de rotina)** | Sob 5-ARI, qualquer elevação confirmada acima do *nadir* é sinal de alerta mesmo com PSA bruto `< 3,0 ng/mL` (PCPT/REDUCE — `REF-28,29,30`). |
| **`RULE-PRE-001` (interferência pré-analítica) vs. `RULE-ABS-001` (1ª elevação)** | **`RULE-PRE-001` (P3) prevalece para a contagem de espera** | Sugestão direta da janela de `RULE-ABS-001` **enquanto interferência não resolvida** | **Sim:** `RULE-ABS-001` permanece visível como contexto ("PSA acima do limiar, mas exame potencialmente confundido") | Sim (retestar apenas após resolução clínica da interferência + janela de espera) | **SIM (se havia lembrete antigo de rotina)**; nova sugestão só após data de resolução | Um PSA coletado durante prostatite/ITU/retenção/biópsia ou `< 48h` de ejaculação/ciclismo é `CONFOUNDED_PREANALYTICAL` (`REF-32`, `REF-12`). A contagem de `4–6 sem` inicia na **resolução clínica**, não na coleta contaminada. *(Lacuna atual no motor: ambas disparam sem precedência explícita.)* |
| **`RULE-PRE-001` (interferência) vs. `RULE-FREQ-001` (rotina, com PSA `< limiar`)** | **`RULE-PRE-001` (P3) bloqueia agendamento de rotina baseado em exame contaminado** | Sugestão automática de `RULE-FREQ-001` baseada em coleta não confiável | Sim (orientação de que o exame teve fator de interferência) | Decisão compartilhada (se o exame não for considerado válido como basal) | Mantém lembrete anterior se aplicável; **não** agenda novo ciclo longo com base em exame confundido | `fluxogramas.md` L73 prevê fluxo limpo sem interferência; código atual (`DefaultClinicalEngine.kt:1158`) **não** exclui `RULE-PRE-001` de `RULE-FREQ-001`. |
| **`RULE-PRE-002` (5-ARI `< 6 meses` / estabilização) vs. `RULE-FREQ-001`** | **`RULE-PRE-002` (P3)** | **`RULE-FREQ-001` DEVE ser suprimida** enquanto `< 180 dias` ou `startDate == null` | Sim (`RULE-ABS-004` / contexto educativo) | Sim (estabelecer *nadir* após 6–12 meses de uso contínuo com médico) | **SIM (invalidar lembrete de 2–8 anos anterior ao início do 5-ARI)** | Agendar próximo PSA em 2–8 anos durante a fase de supressão inicial (`< 6m`) impede estabelecer o *nadir* basal (`REF-04,09,28–30`). *(Lacuna crítica atual no motor: `RULE-FREQ-001` dispara junto com `RULE-PRE-002`.)* |
| **`RULE-DATA-002` (`uses5AriStatus == null`) vs. `RULE-FREQ-001` / `RULE-ABS-001`** | **`RULE-DATA-002` bloqueia sugestão temporal automática** | Sugestão automática de data/lembrete | Sim (exibe interpretação condicional com aviso de dado faltante) | Sim (usuário informar se usa ou não 5-ARI) | Não criar novo lembrete até preencher o campo | Desconhecer uso de finasterida/dutasterida pode mascarar um PSA `> 3,0` como `1,5 ng/mL` (`REF-30`). |
| **`RULE-FREQ-003` (`>= 70a` ou `>60a` com `<1,0`) vs. `RULE-FREQ-001`** | **`RULE-FREQ-003` (P5) bloqueia automação em `>= 70a`** | Sugestão automática de rotina em `>= 70 anos` | Sim (exibe faixa da diretriz apenas como texto informativo com aviso de expectativa de vida) | **Sim (avaliação médica de expectativa de vida `>= 10/15 anos`)** | **SIM (suspender renovação automática ao atingir limite etário)** | O aplicativo não calcula expectativa de vida (`REF-04,08,09,11,15`). |
| **`RULE-EVO-003` (`PSAV > 0,75` com PSA `< limiar`) vs. `RULE-FREQ-001`** | **Coexistência com cautela (bloqueia automação silenciosa)** | Não dispara biópsia; bloqueia agendamento longo automático sem revisão médica | Sim (ambas exibidas de forma transparente) | Sim (compartilhar tendência com urologista) | Não renovar rotina longa automaticamente | `RULE-EVO-003` protege contra biópsia indevida (`REF-27`), mas orienta discutir o histórico com o médico. |

---

## 3. Eventos de Invalidação Obrigatória de Lembretes Futuros

Quando o módulo de agenda existir em etapa futura, os seguintes eventos deverão **invalidar ou exigir reconfirmação** de lembretes clínicos pendentes:
1. **Ativação de `RULE-GATE-001` (`ONCOLOGY_BLOCKED`):** revogação imediata e silenciosa de 100% dos lembretes preventivos.
2. **Registro de novo exame de PSA:** reavalia o motor; se o novo exame satisfizer a repetição/rotina esperada ou disparar `P1`/`P2`/`P3`, encerra ou invalida o lembrete anterior.
3. **Ativação de `RULE-RISK-003` (sintomas/DRE suspeito):** suspende lembretes de rastreamento de rotina e destaca a orientação de consulta presencial.
4. **Início ou interrupção de 5-ARI (`RULE-PRE-002`):** invalida lembrete de rotina pré-5-ARI até nova avaliação.
5. **Mudança de `GuidelineProfile` pelo usuário:** **nunca** sobrescreve nem agenda automaticamente pela nova diretriz; marca lembrete clínico anterior como *"Desatualizado pela mudança de diretriz — revisar"*.
6. **Exclusão ou edição retroativa do último exame:** recalcula o *snapshot* e solicita revisão de qualquer lembrete vinculado ao exame alterado.
