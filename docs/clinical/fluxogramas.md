# Fluxogramas Clínicos Determinísticos — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão do Catálogo:** `1.0.0-v1-2026.12`  
**Data de Referência:** `05/12/2026`  
**Escopo:** Visualização determinística dos fluxos de decisão do Motor Clínico (escopo estritamente preventivo/pré-diagnóstico).  
**Documentos Relacionados:** [regras-clinicas.md](regras-clinicas.md), [motor-clinico.md](motor-clinico.md) e [indicadores-matematicos.md](indicadores-matematicos.md).

---

## 1. Pipeline Geral do Motor Clínico (Estágios 1 a 6 e Gate Oncológico)

```mermaid
flowchart TD
    IN["Entrada: ClinicalEngineInput (Perfil, Exames PSA, Imagem, Diretriz)"] --> S1["Estágio 1: Validação Física e Normalização para ng/mL (RULE-PRE-005)"]
    S1 --> V1{"Dados fisicamente válidos?"}
    V1 -- "Não (ex.: PSA < 0 ou fPSA > tPSA)" --> ERR["Retornar INVALID_INPUT (Sem cálculo ou inferência)"]
    V1 -- "Sim" --> S2["Estágio 2: Gate Oncológico Obrigatório (RULE-GATE-001)"]
    S2 --> G1{"Diagnóstico prévio de CaP, cirurgia, RT, VA ou ADT?"}
    G1 -- "Sim" --> BLK["Status: ONCOLOGY_BLOCKED — Bloquear 100% do motor preventivo (Permitir apenas registro, gráficos neutros e exportação)"]
    G1 -- "Não" --> S3["Estágio 3: Interferências Pré-Analíticas, 5-ARIs e Comparabilidade Laboratorial (RULE-PRE-001..004)"]
    S3 --> S4["Estágio 4: Cálculo Matemático — Camada 2 (Delta, %fPSA, PSAD, PSAV OLS, Nadir 5-ARI)"]
    S4 --> S5["Estágio 5: Avaliação de Regras Versionadas por Diretriz (RISK, ABS, EVO, FREE, DENS, FREQ, DATA)"]
    S5 --> S6["Estágio 6: Montar ClinicalInterpretationSnapshot Imutável (4 Camadas + ExplainabilityRecord + SHA-256)"]
```

---

## 2. Fluxo de Interpretação de PSA Elevado (Confirmação vs. Elevação Persistente)

```mermaid
flowchart TD
    START["PSA Total Normalizado >= Limiar da Diretriz (ex.: > 3,0 ng/mL)"] --> SYM{"Sintomas clínicos ou DRE suspeito? (RULE-RISK-003)"}
    SYM -- "Sim" --> EVAL_SYM["Desviar do fluxo assintomático: Recomendar avaliação médica presencial prioritária"]
    SYM -- "Não" --> HIGH{"PSA Total > 10,0 ng/mL? (RULE-ABS-003)"}
    HIGH -- "Sim" --> EVAL_HIGH["Prioridade para avaliação urológica presencial e descarte de prostatite/retenção"]
    HIGH -- "Não (Zona 3,0–10,0 ng/mL)" --> CONF{"Interferência pré-analítica aguda? (RULE-PRE-001)"}
    CONF -- "Sim (ITU, prostatite, biópsia < 6s, ejaculação/ciclismo < 48h)" --> WAIT_PRE["Marcar CONFOUNDED_PREANALYTICAL: Repetir após resolução (4–6 sem trauma/infecção ou 48h mecânico)"]
    CONF -- "Não" --> LAB{"Houve troca de laboratório ou calibração WHO vs. Hybritech? (RULE-PRE-004)"}
    LAB -- "Sim" --> FLAG_LAB["Anexar alerta de viés inter-ensaio (~15–25%) e prosseguir com cautela"]
    LAB -- "Não" --> PERS
    FLAG_LAB --> PERS{"Elevação confirmada em >= 2 exames válidos (>= 14 dias)? (RULE-ABS-002)"}
    PERS -- "Não (1ª elevação isolada)" --> REP["RULE-ABS-001: Nunca indicar biópsia com exame único; discutir repetição (BR: 4–6 sem; ACS: 2 sem–3m; AUA: meses)"]
    PERS -- "Sim (Elevação persistente)" --> URO["RULE-ABS-002: Avaliação urológica para estratificação pré-biópsia"]
    URO --> IMG{"RMmp / PI-RADS v2.1 ou Volume disponível?"}
    IMG -- "Sim" --> MAT["RULE-DENS-001 / 002: Exibir PSAD e contexto informativo da Matriz PI-RADS v2.1 x PSAD"]
    IMG -- "Não" --> DIV["RULE-DENS-003: Informar papel da RMmp pré-biópsia (Forte BR/EAU/NICE vs. Condicional AUA 2026) e %fPSA se disponível"]
```

---

## 3. Fluxo de Usuários de 5-ARIs (Finasterida / Dutasterida) e Monitoramento pelo *Nadir*

```mermaid
flowchart TD
    U5["Usuário declara uso de 5-ARI (Finasterida 1/5 mg ou Dutasterida 0,5 mg)"] --> PROHIB["Invariante: NUNCA substituir valor observado por 2x como dado oficial"]
    PROHIB --> DUR{"Uso contínuo >= 6 meses? (RULE-PRE-002 vs. 003)"}
    DUR -- "Não (< 6 meses ou duração desconhecida)" --> STAB["RULE-PRE-002: Fase de estabilização — Nadir ainda não atingido; aguardar >= 6 meses para novo basal"]
    DUR -- "Sim (>= 6 meses)" --> NADIR["Identificar PSA Nadir: menor PSA válido após >= 6 meses de uso contínuo (FORMULA-5ARI-001)"]
    NADIR --> COMP{"PSA atual > PSA Nadir? (Sem interferência aguda)"}
    COMP -- "Não (Estável ou em queda)" --> OK5["RULE-PRE-003: Estável no nadir; exibir valor observado + nota contextual de supressão média (~50%)"]
    COMP -- "Sim (1ª elevação sobre o nadir)" --> CHECK_ADH["Verificar adesão contínua ao 5-ARI e fatores pré-analíticos; repetir exame para confirmação"]
    CHECK_ADH --> CONF5{"Elevação confirmada em >= 2 exames acima do nadir?"}
    CONF5 -- "Não" --> OK5
    CONF5 -- "Sim" --> ALERT5["RULE-PRE-003B: Alerta prioritário para avaliação urológica (mesmo se PSA bruto < 3,0 ng/mL)"]
```

---

## 4. Fluxo de Periodicidade de Acompanhamento por Diretriz (Sem Anualidade Universal)

```mermaid
flowchart TD
    FREQ_IN["PSA abaixo do limiar, assintomático, sem alerta de nadir 5-ARI"] --> AGE_LOW{"Idade < Idade de início da diretriz para estrato de risco? (RULE-FREQ-002)"}
    AGE_LOW -- "Sim" --> BELOW["Informar: abaixo da idade recomendada pela diretriz (decisão compartilhada)"]
    AGE_LOW -- "Não" --> AGE_HIGH{"Idade >= 70 anos ou > 75 anos? (RULE-FREQ-003)"}
    AGE_HIGH -- "Sim" --> OLD["Individualizar ou considerar interrupção conforme diretriz + Aviso: App não estima expectativa de vida (10–15 anos)"]
    AGE_HIGH -- "Não (Faixa ativa)" --> PROF{"Perfil de Diretriz Selecionado (RULE-FREQ-001)"}
    PROF -- "BR_CONJUNTAS_2026" --> P_BR["Individualizado por risco/PSA basal (espaçar amplamente se > 60a com PSA < 1,0)"]
    PROF -- "EAU_2026" --> P_EAU{"PSA > 1,0 (40a) ou > 2,0 (60a)?"}
    P_EAU -- "Sim" --> EAU_2["Intervalo informativo: 2 anos"]
    P_EAU -- "Não" --> EAU_8["Intervalo informativo: até 8 anos"]
    PROF -- "AUA_SUO_2026" --> P_AUA["Intervalo informativo: 2 a 4 anos (personalizável)"]
    PROF -- "NCCN_2026" --> P_NCCN{"PSA < 1,0 ou 1,0–3,0 ng/mL?"}
    P_NCCN -- "PSA < 1,0" --> NCCN_24["Intervalo informativo: 2 a 4 anos"]
    P_NCCN -- "PSA 1,0–3,0" --> NCCN_12["Intervalo informativo: 1 a 2 anos"]
    PROF -- "ACS_2026" --> P_ACS{"Alto risco (>= 45a: negros ou 1º grau < 65a / múltiplos)?"}
    P_ACS -- "Sim" --> ACS_1["Intervalo informativo: 1 ano (2 anos se apenas 1 parente >= 65a)"]
    P_ACS -- "Não (Risco padrão 50–69a)" --> ACS_2["Intervalo informativo: 2 anos"]
    PROF -- "MS_INCA_BR / UK_NSC" --> P_REST["Não recomenda rastreio populacional de rotina (UK NSC: 2 anos apenas para BRCA2 45–61a)"]
```

---

## 5. Fluxo de Validação de Comparabilidade Laboratorial (`RULE-PRE-004`)

```mermaid
flowchart TD
    L_START["Série com >= 2 exames de PSA"] --> L_LAB{"Mesmo laboratório registrado?"}
    L_LAB -- "Não ou desconhecido" --> L_WARN1["Marcar LAB_CHANGED_OR_UNKNOWN"]
    L_LAB -- "Sim" --> L_MET{"Mesmo método analítico?"}
    L_MET -- "Não ou desconhecido" --> L_WARN2["Marcar METHOD_CHANGED_OR_UNKNOWN"]
    L_MET -- "Sim" --> L_CAL{"Mesmo padrão de calibração (WHO 96/670 vs. Hybritech)?"}
    L_CAL -- "Não (Troca confirmada)" --> L_BIAS["ALERTA ALTO: Ensaios não intercambiáveis (viés típico de 15–25% entre WHO 96/670 e Hybritech)"]
    L_CAL -- "Desconhecido" --> L_UNK["Flag conservador: CALIBRATION_UNKNOWN (exibir em MissingDataNotice)"]
    L_CAL -- "Sim" --> L_OK["Comparabilidade analítica preservada (SERIES_COMPARABLE)"]
    L_WARN1 --> L_FLAG["Anexar flag CAUTION_LAB_CHANGE em Delta e PSAV (não bloquear visualização, mas alertar na explicabilidade)"]
    L_WARN2 --> L_FLAG
    L_BIAS --> L_FLAG
```
