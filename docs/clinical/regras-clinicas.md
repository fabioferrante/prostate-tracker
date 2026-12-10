# Catálogo Versionado de Regras Clínicas — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão do Catálogo (`RuleCatalogVersion`):** `1.0.0-v1-2026.12`  
**Data de Vigência:** `2026-12-05`  
**Escopo Clínico Estrito:** Acompanhamento preventivo longitudinal e investigação pré-diagnóstica de homens **sem diagnóstico prévio de câncer de próstata**.  
**Motor:** 100% determinístico, versionado, auditável, **zero IA generativa**, desacoplado de strings de interface (uso exclusivo de `MessageKey` + parâmetros estruturados para i18n PT-BR/EN).  
**Base Científica:** Exclusivamente evidências verificadas em [pesquisa-cientifica.md](../research/pesquisa-cientifica.md), [comparativo-diretrizes.md](../research/comparativo-diretrizes.md) e [referencias-bibliograficas.md](../research/referencias-bibliograficas.md) (`REF-01` a `REF-33`), em conformidade com as fronteiras de linguagem não-diagnóstica de [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md).

---

## 1. Princípios Inegociáveis e Camadas de Saída

Toda regra deste catálogo respeita estritamente as **4 camadas de saída** do Motor Clínico (detalhadas em [motor-clinico.md](motor-clinico.md)):
1. **Camada 1 — Dados Observados (`OBSERVED`):** Valores brutos e normalizados registrados pelo usuário (PSA total, PSA livre, data, laboratório, método, calibração, medicações, fatores pré-analíticos, volume prostático, categoria PI-RADS, perfil de risco).
2. **Camada 2 — Indicadores Matematicamente Calculados (`CALCULATED`):** $\Delta\text{PSA}$, $\Delta\%\text{PSA}$, `%fPSA`, `PSAV` (quando aplicável), `PSAD` (quando aplicável), *nadir* sob 5-ARI (ver [indicadores-matematicos.md](indicadores-matematicos.md)).
3. **Camada 3 — Interpretações Clínicas (`INTERPRETATION`):** Achados determinísticos rastreáveis por `RuleId` + `ReferenceId` + `GuidelineProfile`, expondo divergências reais entre diretrizes sem fabricar falso consenso.
4. **Camada 4 — Recomendações de Acompanhamento (`FOLLOW_UP`):** Orientações não-prescritivas e não-diagnósticas para discussão com o urologista/médico.

### Proibições Absolutas (Hard Invariants)
- **NUNCA** diagnosticar câncer de próstata nem afirmar "positivo/negativo para câncer".
- **NUNCA** estimar crescimento tumoral ou tempo de duplicação tumoral na v1.
- **NUNCA** indicar biópsia com base em um único exame de PSA elevado isolado.
- **NUNCA** indicar biópsia com base isolada na Velocidade do PSA (`PSAV`).
- **NUNCA** interpretar redução ou normalização do PSA como prova de ausência de câncer.
- **NUNCA** aplicar multiplicação automática cega (`×2`) como valor oficial de PSA em usuários de 5-ARIs (finasterida/dutasterida) sem contexto de tempo de uso e monitoramento a partir do *nadir*.
- **NUNCA** executar regras preventivas em pacientes com diagnóstico prévio de câncer de próstata (`RULE-GATE-001` tem precedência absoluta).

---

## 2. Perfis de Diretriz Suportados (`GuidelineProfile`)

O usuário ou médico seleciona explicitamente um perfil de diretriz de referência. Quando há divergência relevante com outras grandes diretrizes (ex.: MS/INCA vs. Diretrizes Brasileiras Conjuntas 2026), o motor anexa um bloco estruturado de `GuidelineDivergenceNote`.

| Código (`GuidelineProfile`) | Diretriz de Referência | Versão / Vigência | Fontes |
| :--- | :--- | :--- | :--- |
| `BR_CONJUNTAS_2026` *(padrão BR)* | Diretrizes Brasileiras Conjuntas (SBU/SBOC/SBRT/SBP/CBR/SBMN) | Versão 2026 (nov/2026) | `REF-04`, `REF-05`, `REF-06`, `REF-07` |
| `EAU_2026` | European Association of Urology (EAU) | Edição 2026 | `REF-08` |
| `AUA_SUO_2026` | American Urological Association / SUO | 2023, Emenda 2026 (fev/mai 2026) | `REF-09` |
| `NCCN_2026` | National Comprehensive Cancer Network (NCCN) | V1.2026 / V2.2026 | `REF-11` |
| `ACS_2026` | American Cancer Society (ACS) | Versão 2026 (nov/2026) | `REF-10` |
| `MS_INCA_BR` *(perfil informativo/restritivo)* | Ministério da Saúde / INCA (Brasil) | NT nº 9/2023 (vigente 2026) | `REF-01`, `REF-02`, `REF-03` |
| `USPSTF_2018` *(perfil comparativo)* | U.S. Preventive Services Task Force | Maio/2018 (vigente dez/2026) | `REF-15` |
| `UK_NSC_NICE_2026` *(perfil comparativo/sintomático)* | UK NSC (rastreio) & NICE NG12/NG131 (sintomáticos) | Atualização 2026 / Vigentes 2026 | `REF-12`, `REF-13`, `REF-14` |

---

## 3. Catálogo de Regras Clínicas

### Grupo GATE — Bloqueio de Escopo Oncológico

#### `RULE-GATE-001` — Bloqueio Oncológico Obrigatório (`ONCOLOGY_BLOCKED`)
- **Nome:** Bloqueio Estrito do Motor Preventivo para Histórico Oncológico Prostático
- **Camada:** Gate de Segurança (Estágio 2 — Precedência Absoluta, curto-circuita todo o pipeline interpretativo)
- **Descrição:** Bloqueia 100% das interpretações, alertas e recomendações de rastreamento preventivo caso o paciente declare diagnóstico prévio de câncer de próstata ou qualquer tratamento/modalidade oncológica prostática (vigilância ativa, prostatectomia radical, radioterapia prostática ou terapia de privação androgênica — ADT). Mantém liberados apenas registro de exames, histórico cronológico, gráficos neutros e exportação para o oncologista/urologista.
- **Condições de Aplicação:**
  ```text
  profile.hasProstateCancerDiagnosis == true
  OR profile.onActiveSurveillance == true
  OR profile.hasPriorRadicalProstatectomy == true
  OR profile.hasPriorProstateRadiotherapy == true
  OR profile.onAndrogenDeprivationTherapy == true
  ```
- **Parâmetros:** `engineStatus = "ONCOLOGY_BLOCKED"`, `suppressPreventiveRules = true`, `allowDataRecording = true`, `allowExport = true`.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-11` (e delimitação de escopo em `pesquisa-cientifica.md` §0 e `enquadramento-anvisa.md` §2.4).
- **Versão da Diretriz:** Transversal (Diretrizes 2026 — pré-diagnóstico vs. seguimento oncológico).
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Depende de autodeclaração fidedigna do usuário no cadastro ou atualização do perfil clínico. Não substitui revisão do prontuário oncológico.
- **MessageKey & Parâmetros i18n:** `clinical.gate.oncology_blocked` (`params: { triggers: List<OncologyTriggerEnum> }`)
- **Casos de Teste Vinculados:** `TC-001`, `TC-002`, `TC-003`

---

### Grupo PRE — Fatores Pré-Analíticos, Medicações (5-ARIs) e Comparabilidade Laboratorial

#### `RULE-PRE-001` — Interferência Clínica ou Mecânica Pré-Analítica
- **Nome:** Detecção de Fatores Pré-Analíticos Transitórios que Alteram o PSA
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Sinaliza que o exame mais recente (ou exame sob análise) foi coletado na presença de condição clínica ou mecânica capaz de elevar transitoriamente o PSA (prostatite aguda/crônica, ITU, retenção urinária/cateterismo, biópsia prostática, cistoscopia, cirurgia uretral/prostática nas últimas 6 semanas, ejaculação ou ciclismo vigoroso nas últimas 48 horas, ou massagem prostática/DRE traumático imediatamente prévio). Marca o exame como `CONFOUNDED_PREANALYTICAL` para impedir conclusão definitiva de elevação.
- **Condições de Aplicação:**
  ```text
  latestExam.preAnalyticalFlags.containsAny([
    ACUTE_OR_RECENT_PROSTATITIS_LT_6W,
    UTI_ACTIVE_OR_LT_6W,
    URINARY_RETENTION_OR_CATHETER_LT_6W,
    PROSTATE_BIOPSY_OR_CYSTOSCOPY_OR_SURGERY_LT_6W,
    EJACULATION_LT_48H,
    VIGOROUS_CYCLING_LT_48H,
    PROSTATIC_MASSAGE_OR_POST_DRE_COLLECTION
  ])
  ```
- **Parâmetros:**
  - `waitWindowMajorTraumaOrInfectionWeeks = [4, 6]` (prostatite, ITU, biópsia, cistoscopia, retenção/cateterismo)
  - `waitWindowMinorHours = [24, 48]` (ejaculação: 24–48h; ciclismo vigoroso: 48h)
  - `dreNote`: elevação após toque retal simples é geralmente clinicamente desprezível, porém coleta pré-DRE é boa prática.
- **Fonte Médica:** `REF-32` (Mayo Clinic Laboratories / Literatura de Medicina Laboratorial), `REF-12` (NICE NG12 — excluir ITU/prostatite).
- **Versão da Diretriz:** Padrão laboratorial vigente até 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Fatores não relatados pelo usuário (como prostatite subclínica assintomática) não podem ser detectados automaticamente pelo aplicativo.
- **MessageKey & Parâmetros i18n:** `clinical.pre.transient_interference_detected` (`params: { flags: List<PreAnalyticalFlag>, recommendedWaitWindow: String }`)
- **Casos de Teste Vinculados:** `TC-004`, `TC-005`

#### `RULE-PRE-002` — Uso de 5-ARI em Fase de Estabilização (< 6 Meses)
- **Nome:** Inibidor de 5-Alfa-Redutase em Fase Inicial (Nadir Não Estabelecido)
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Identifica usuários em uso de finasterida (1 mg ou 5 mg) ou dutasterida (0,5 mg) há menos de 6 meses contínuos (ou com duração desconhecida). Alerta que o PSA sérico está em processo de supressão progressiva (~50% em média após 6–12 meses), que o novo valor basal (*nadir*) ainda não foi estabelecido e que **não se deve aplicar multiplicação automática por 2** como valor oficial.
- **Condições de Aplicação:**
  ```text
  profile.medication.uses5ARI == true
  AND (profile.medication.fiveAriDurationMonths == null OR profile.medication.fiveAriDurationMonths < 6)
  ```
- **Parâmetros:** `minStabilizationMonths = 6`, `expectedMeanSuppressionPct = 50`, `allowBlind2xMultiplication = false`.
- **Fonte Médica:** `REF-04`, `REF-09`, `REF-28` (PCPT), `REF-29` (REDUCE), `REF-30` (Sarkar et al., 2019).
- **Versão da Diretriz:** Diretrizes BR 2026 / AUA-SUO Emenda 2026 / PCPT / REDUCE.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** A resposta individual varia amplamente (< 20% a > 70% de redução); doses menores (finasterida 1 mg para alopecia) apresentam supressão mais variável.
- **MessageKey & Parâmetros i18n:** `clinical.pre.five_ari_stabilizing` (`params: { drugName: String, durationMonths: Int? }`)
- **Casos de Teste Vinculados:** `TC-006`

#### `RULE-PRE-003` — Uso Contínuo de 5-ARI (≥ 6 Meses) e Monitoramento a partir do *Nadir*
- **Nome:** Monitoramento Longitudinal sob 5-ARI Baseado no *Nadir* (Sem Multiplicação Cega)
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Para usuários em uso contínuo de finasterida ou dutasterida há ≥ 6 meses, o motor preserva integralmente o **valor observado real** do PSA, identifica o *nadir* (menor PSA válido obtido após ≥ 6 meses de uso contínuo) e monitora **qualquer elevação confirmada a partir do *nadir*** como sinal prioritário para avaliação urológica — mesmo que o valor bruto pareça "baixo" ou abaixo de 3,0 ng/mL. Fornece apenas uma nota contextual explicando que os 5-ARIs reduzem o PSA em ~50% em média (com grande variabilidade individual e fator tendendo a > 2 após anos de uso), nunca exibindo um "PSA multiplicado por 2" como dado oficial.
- **Condições de Aplicação:**
  ```text
  profile.medication.uses5ARI == true
  AND profile.medication.fiveAriDurationMonths >= 6
  ```
  - **Subcondição de Alerta de Elevação sobre o *Nadir* (`RULE-PRE-003B`):**
    ```text
    calculated.fiveAriNadirPsa != null
    AND latestExam.psaTotalNgMl > calculated.fiveAriNadirPsa
    AND latestExam.isConfirmedRiseAboveNadir == true
    AND NOT latestExam.hasAcutePreAnalyticalConfounder
    ```
- **Parâmetros:** `minNadirMonths = 6`, `alertOnConfirmedNadirRise = true`, `showBlind2xAsOfficial = false`.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-11`, `REF-28`, `REF-29`, `REF-30`.
- **Versão da Diretriz:** Diretrizes BR 2026 / EAU 2026 / AUA-SUO 2026 / NCCN 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Adesão irregular ao medicamento pode simular elevação real do PSA ("falsa elevação por interrupção do 5-ARI"); o app depende do relato correto de uso contínuo.
- **MessageKey & Parâmetros i18n:**
  - Base: `clinical.pre.five_ari_nadir_monitoring` (`params: { drugName: String, nadirValue: Double?, nadirDate: LocalDate?, observedPsa: Double }`)
  - Elevação sobre nadir: `clinical.pre.five_ari_confirmed_rise_above_nadir` (`params: { nadirValue: Double, currentPsa: Double, deltaFromNadir: Double }`)
- **Casos de Teste Vinculados:** `TC-007`, `TC-008`

#### `RULE-PRE-004` — Mudança de Laboratório, Método Analítico ou Calibração (WHO vs. Hybritech)
- **Nome:** Quebra de Comparabilidade Analítica Inter-Ensaio
- **Camada:** Interpretação Clínica (`INTERPRETATION`)
- **Descrição:** Detecta quando dois exames consecutivos (ou a série usada para tendência/PSAV) foram realizados em laboratórios diferentes, métodos analíticos diferentes ou padrões de calibração distintos (ex.: **WHO 96/670** vs. **Hybritech Tandem-R**). Alerta explicitamente que ensaios não são intercambiáveis e que diferenças aparentes de **15% a 25%** (~20% em média) podem decorrer exclusivamente de viés analítico/calibração, e não de mudança biológica real.
- **Condições de Aplicação:**
  ```text
  exams.size >= 2 AND (
    latestExam.calibrationStandard != previousExam.calibrationStandard
    OR latestExam.assayMethod != previousExam.assayMethod
    OR latestExam.laboratoryId != previousExam.laboratoryId
  )
  ```
- **Parâmetros:** `calibrationBiasRangePct = [15, 25]`, `flagSeriesComparability = "NON_COMPARABLE_OR_CAUTION"`.
- **Fonte Médica:** `REF-33` (OMS WHO 96/670 / 96/668 vs. Hybritech Tandem-R).
- **Versão da Diretriz:** Padrão metrológico internacional vigente.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Muitos laudos laboratoriais não informam o padrão de calibração (WHO vs. Hybritech); quando ausente, o motor assume `CALIBRATION_UNKNOWN` e usa a mudança de laboratório como marcador conservador de cautela.
- **MessageKey & Parâmetros i18n:** `clinical.pre.lab_or_assay_changed` (`params: { changeType: Enum[CALIBRATION|METHOD|LAB], previousLab: String?, currentLab: String? }`)
- **Casos de Teste Vinculados:** `TC-009`, `TC-010`

#### `RULE-PRE-005` — Validação Física e Normalização de Unidades
- **Nome:** Integridade Física e Conversão Canônica de Unidades
- **Camada:** Validação / Dados Observados (Estágio 1)
- **Descrição:** Normaliza todas as concentrações de PSA para a unidade canônica `ng/mL` (`1 µg/L = 1 ng/mL`; `1 ng/dL = 0,01 ng/mL`; `1 pg/mL = 0,001 ng/mL`) e bloqueia/rejeita registros fisicamente impossíveis (`PSA_total < 0`, `PSA_livre < 0`, `PSA_livre > PSA_total`, volume prostático `<= 0` ou data futura).
- **Condições de Aplicação:**
  ```text
  exam.psaTotalNormalized < 0
  OR (exam.psaFreeNormalized != null AND (exam.psaFreeNormalized < 0 OR exam.psaFreeNormalized > exam.psaTotalNormalized))
  OR (exam.prostateVolumeMl != null AND exam.prostateVolumeMl <= 0)
  OR exam.examDate > referenceDate
  ```
- **Parâmetros:** `canonicalUnit = "ng/mL"`, `conversionFactors = { "ng/mL": 1.0, "ug/L": 1.0, "ng/dL": 0.01, "pg/mL": 0.001 }`.
- **Fonte Médica:** Princípio metrológico padrão (`REF-33`) e gestão de riscos de usabilidade (IEC 62366-1 citado em `enquadramento-anvisa.md` §3.3).
- **Versão da Diretriz:** Padrão SI / Medicina Laboratorial.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Erros de digitação dentro de faixas fisiológicas plausíveis (ex.: digitar `4,5` em vez de `0,45`) não podem ser rejeitados automaticamente, exigindo confirmação visual do usuário.
- **MessageKey & Parâmetros i18n:** `clinical.pre.invalid_physical_input` (`params: { field: String, reason: InputErrorEnum }`)
- **Casos de Teste Vinculados:** `TC-011`, `TC-012`

---

### Grupo ABS — Avaliação do PSA Absoluto e Confirmação

#### `RULE-ABS-001` — Primeira Elevação Isolada de PSA Acima do Limiar da Diretriz
- **Nome:** Elevação Inicial Isolada de PSA — Necessidade de Repetição Confirmatória
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Dispara quando o exame mais recente ultrapassa o limiar de alerta da diretriz selecionada pela primeira vez (ou após exame anterior abaixo do limiar), sem confirmação subsequente. Reforça que **um único PSA elevado nunca confirma câncer nem indica biópsia imediata** (até 44% das elevações > 4,0 ng/mL e 31% > 2,5 ng/mL normalizam espontaneamente), recomendando discussão médica para repetição confirmatória no prazo preconizado pela diretriz após afastar interferências.
- **Condições de Aplicação:**
  ```text
  NOT profile.hasProstateCancerDiagnosis
  AND latestExam.psaTotalNgMl >= threshold(guidelineProfile, patientAge, hasSymptoms) // > 3.0 para BR/EAU/NCCN; >= 3.0 para ACS
  AND (previousValidExam == null OR previousValidExam.psaTotalNgMl < threshold(guidelineProfile, patientAge, hasSymptoms))
  AND latestExam.psaTotalNgMl <= 10.0
  ```
- **Parâmetros por Diretriz:**
  - `BR_CONJUNTAS_2026`: limiar `> 3,0 ng/mL`, janela de repetição `4 a 6 semanas` (`REF-04`).
  - `EAU_2026`: limiar `> 3,0 ng/mL` (zona 3–10 ng/mL com DRE normal), recomendação de repetição antes de investigação adicional (`REF-08`).
  - `AUA_SUO_2026`: elevação recém-detectada (`>= 3,0 ng/mL` operacional), repetir em alguns meses antes de biomarcadores/RM/biópsia (`REF-09`).
  - `NCCN_2026`: `> 3,0 ng/mL` (45–75 anos) ou `> 4,0 ng/mL` (> 75 anos selecionados), repetir para confirmar (`REF-11`).
  - `ACS_2026`: `>= 3,0 ng/mL` (45–69 anos), repetir em `2 semanas a 3 meses` (`REF-10`).
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-10`, `REF-11`, `REF-31` (Eastham et al., *JAMA* 2003).
- **Versão da Diretriz:** Diretrizes 2026 (conforme perfil selecionado).
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Se houver sintomas clínicos ou toque retal suspeito (`RULE-RISK-003`), a conduta não aguarda protocolo de assintomático.
- **MessageKey & Parâmetros i18n:** `clinical.abs.first_elevation_confirm_repeat` (`params: { psaValue: Double, threshold: Double, guidelineProfile: String, repeatWindow: String }`)
- **Casos de Teste Vinculados:** `TC-013`, `TC-014`

#### `RULE-ABS-002` — Elevação Persistente Confirmada de PSA
- **Nome:** Elevação Confirmada de PSA em Dosagens Seriadas — Avaliação Urológica
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Dispara quando há **pelo menos duas dosagens válidas consecutivas** acima do limiar da diretriz selecionada (com intervalo mínimo ≥ 2 semanas entre elas e sem interferência pré-analítica aguda no exame confirmatório). Recomenda avaliação presencial com urologista para estratificação adicional pré-biópsia (como RM multiparamétrica / PI-RADS v2.1, densidade do PSA, calculadoras de risco ou biomarcadores reflexos, conforme a diretriz selecionada).
- **Condições de Aplicação:**
  ```text
  examsValidNoAcuteConfounder.size >= 2
  AND latestExam.psaTotalNgMl >= threshold(guidelineProfile, patientAge, hasSymptoms)
  AND previousValidExam.psaTotalNgMl >= threshold(guidelineProfile, patientAge, hasSymptoms)
  AND daysBetween(previousValidExam.examDate, latestExam.examDate) >= 14
  ```
- **Parâmetros:** `minConfirmationIntervalDays = 14`, `thresholds` idênticos a `RULE-ABS-001`.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-10`, `REF-11`, `REF-22` (PROMIS), `REF-23` (PRECISION), `REF-24` (STHLM3-MRI), `REF-25` (Göteborg-2).
- **Versão da Diretriz:** Diretrizes 2026 (conforme perfil selecionado).
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Elevação persistente também ocorre em HPB volumosa e prostatite crônica; não equivale a diagnóstico de câncer.
- **MessageKey & Parâmetros i18n:** `clinical.abs.persistent_elevation_urology_eval` (`params: { currentPsa: Double, previousPsa: Double, threshold: Double, guidelineProfile: String }`)
- **Casos de Teste Vinculados:** `TC-015`

#### `RULE-ABS-003` — Elevação Expressiva de PSA (> 10,0 ng/mL)
- **Nome:** PSA Acima de 10,0 ng/mL — Prioridade para Avaliação Clínica Presencial
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Quando o PSA total ultrapassa `10,0 ng/mL` (fora da zona cinzenta habitual de 3–10 ng/mL), sinaliza prioridade para avaliação médica presencial tanto para investigar causas benignas agudas de elevação acentuada (ex.: prostatite aguda, retenção urinária) quanto para investigação urológica estruturada sem atrasos desnecessários.
- **Condições de Aplicação:**
  ```text
  latestExam.psaTotalNgMl > 10.0
  ```
- **Parâmetros:** `highPsaAttentionThresholdNgMl = 10.0`.
- **Fonte Médica:** `REF-08` (EAU 2026 — zona 3–10 vs. 3–20 ng/mL), `REF-32` (causas inflamatórias/obstrutivas agudas).
- **Versão da Diretriz:** EAU 2026 / Prática Urológica Padrão.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Valores > 10 ng/mL podem ocorrer em prostatite aguda bacteriana ou retenção urinária recente; jamais comunicar como diagnóstico oncológico.
- **MessageKey & Parâmetros i18n:** `clinical.abs.marked_elevation_priority_eval` (`params: { psaValue: Double, hasAcuteConfounder: Boolean }`)
- **Casos de Teste Vinculados:** `TC-016`

#### `RULE-ABS-004` — PSA Abaixo do Limiar de Alerta da Diretriz
- **Nome:** PSA Abaixo do Ponto de Corte Operacional da Diretriz Selecionada
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Quando o PSA mais recente está abaixo do limiar operacional da diretriz selecionada (e o paciente não está com elevação confirmada sobre o *nadir* sob 5-ARI nem com sintomas/DRE suspeito), informa que o valor encontra-se abaixo do ponto de corte de referência da diretriz escolhida, **sempre acompanhado da ressalva explícita** de que um PSA baixo reduz a probabilidade estatística, mas **não exclui totalmente** a possibilidade de câncer de próstata.
- **Condições de Aplicação:**
  ```text
  latestExam.psaTotalNgMl < threshold(guidelineProfile, patientAge, hasSymptoms)
  AND NOT ruleTriggered("RULE-PRE-003B")
  AND NOT ruleTriggered("RULE-RISK-003")
  ```
- **Parâmetros:** `threshold` conforme `guidelineProfile`.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-10`, `REF-11`, `REF-28` (PCPT demonstrou ocorrência de tumores inclusive com PSA baixo).
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Não substitui avaliação clínica ou toque retal quando indicado pelo médico.
- **MessageKey & Parâmetros i18n:** `clinical.abs.below_threshold_contextual` (`params: { psaValue: Double, threshold: Double, guidelineProfile: String }`)
- **Casos de Teste Vinculados:** `TC-017`

#### `RULE-ABS-005` — Divergência de Postura e Limiares entre Diretrizes
- **Nome:** Transparência sobre Divergências entre Políticas Públicas e Sociedades Médicas
- **Camada:** Interpretação Clínica (`INTERPRETATION` — Bloco `GuidelineDivergenceNote`)
- **Descrição:** Sempre que o perfil selecionado divergir de outra diretriz de referência relevante (por exemplo: `BR_CONJUNTAS_2026` recomendando rastreio individualizado vs. `MS_INCA_BR` contrário ao rastreamento populacional em assintomáticos; ou `NICE NG12` usando limiares etários em sintomáticos: > 2,5 [40–49], > 3,5 [50–59], > 4,5 [60–69], > 6,5 [70–79] µg/L vs. limiar fixo 3,0 ng/mL em assintomáticos), anexa nota comparativa estruturada e neutra.
- **Condições de Aplicação:**
  ```text
  guidelineProfile IN [BR_CONJUNTAS_2026, EAU_2026, AUA_SUO_2026, NCCN_2026, ACS_2026, MS_INCA_BR, USPSTF_2018, UK_NSC_NICE_2026]
  AND (patient.isAsymptomatic == true OR guidelineProfile == UK_NSC_NICE_2026)
  ```
- **Parâmetros:** `divergenceTopic = "SCREENING_POLICY_AND_THRESHOLDS"`.
- **Fonte Médica:** `REF-01`, `REF-03`, `REF-04`, `REF-10`, `REF-12`, `REF-14`, `REF-15`.
- **Versão da Diretriz:** Comparativo 2026 (`comparativo-diretrizes.md` §4).
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Nota educativa/comparativa; a escolha final da conduta cabe ao médico e ao paciente em decisão compartilhada.
- **MessageKey & Parâmetros i18n:** `clinical.abs.guideline_divergence_policy` (`params: { selectedProfile: String, contrastingProfiles: List<String> }`)
- **Casos de Teste Vinculados:** `TC-018`

---

### Grupo EVO — Evolução Longitudinal e Cinética do PSA

#### `RULE-EVO-001` — Elevação Abrupta Acima da Variabilidade Biológica Esperada
- **Nome:** Aumento Relativo Expressivo entre Coletas Consecutivas (Acima do RCV Típico)
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Detecta aumentos percentuais acentuados entre duas dosagens consecutivas (`>= +50%`, acima do Valor de Mudança de Referência — *RCV* — típico de 40–50% decorrente de $CV_I$ ~15–20%), especialmente quando acompanhados de aumento absoluto relevante (`>= 0,5 ng/mL`). Sinaliza que oscilações abruptas frequentemente decorrem de causas inflamatórias/infecciosas transitórias, artefato pré-analítico ou troca de laboratório, recomendando revisão de fatores confundidores e confirmação laboratorial junto ao médico.
- **Condições de Aplicação:**
  ```text
  calculated.deltaPsaPct != null
  AND calculated.deltaPsaPct >= 50.0
  AND calculated.deltaPsaAbs >= 0.5
  AND NOT ruleTriggered("RULE-PRE-004") // se houve troca de lab, sinalizar cautela analítica conjuntamente
  ```
- **Parâmetros:** `rcvReferencePct = 50.0`, `minAbsoluteDeltaNgMl = 0.5`.
- **Fonte Médica:** `REF-31` (Eastham et al., *JAMA* 2003 — variação biológica $CV_I$ ~15–20%), `REF-32`.
- **Versão da Diretriz:** Literatura laboratorial e clínica vigente até 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Valores muito baixos (ex.: de 0,2 para 0,35 ng/mL) geram variações percentuais altas sem relevância clínica; por isso exige-se também `deltaPsaAbs >= 0,5 ng/mL`.
- **MessageKey & Parâmetros i18n:** `clinical.evo.abrupt_rise_check_confounders` (`params: { deltaAbs: Double, deltaPct: Double, intervalDays: Int }`)
- **Casos de Teste Vinculados:** `TC-019`

#### `RULE-EVO-002` — Velocidade do PSA (`PSAV`) Matematicamente Aplicável (Dado Contextual)
- **Nome:** Tendência Longitudinal de PSAV Válida como Informação Complementar
- **Camada:** Interpretação Clínica (`INTERPRETATION`)
- **Descrição:** Quando os pré-requisitos metodológicos mínimos da PSAV são atendidos (≥ 3 medições válidas, janela total ≥ 18 meses, ausência de interferência aguda nas coletas e sem início recente de 5-ARI na janela), apresenta a `PSAV` calculada por regressão linear (OLS) apenas como **sinal contextual complementar** de tendência, sempre acompanhada do alerta de comparabilidade caso haja mudança de laboratório.
- **Condições de Aplicação:**
  ```text
  calculated.psavStatus == "APPLICABLE"
  AND calculated.psavValueNgMlPerYear != null
  ```
- **Parâmetros:** `minMeasurements = 3`, `minTimeSpanMonths = 18`, `method = "OLS_LINEAR_REGRESSION"`.
- **Fonte Médica:** `REF-08`, `REF-09`, `REF-11`, `REF-27` (Vickers et al., *JNCI* 2011).
- **Versão da Diretriz:** EAU 2026 / AUA-SUO 2026 / NCCN 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Mesmo quando matematicamente válida, a PSAV adiciona ganho mínimo de discriminação (AUC 0,702 → 0,709 em Vickers et al., 2011) sobre PSA total, idade e histórico familiar.
- **MessageKey & Parâmetros i18n:** `clinical.evo.psav_contextual_trend` (`params: { psavValue: Double, measurementCount: Int, spanMonths: Double, labConsistency: String }`)
- **Casos de Teste Vinculados:** `TC-020`

#### `RULE-EVO-003` — Veto de Indicação Isolada por Velocidade do PSA (`PSAV`)
- **Nome:** Proibição de Gatilho Isolado de Biópsia por PSAV com PSA Abaixo do Limiar
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Quando a `PSAV` está elevada (ex.: `> 0,75 ng/mL/ano` ou `> 0,35 ng/mL/ano` em valores baixos) porém o PSA total permanece abaixo do limiar de alerta da diretriz, o motor **bloqueia qualquer sugestão de biópsia** baseada na PSAV, informando explicitamente que nenhuma grande diretriz moderna (EAU 2026, AUA/SUO 2026, NCCN 2026) recomenda biópsia apenas por PSAV isolada (dado o alto risco de biópsias desnecessárias e normalização espontânea em 56% dos casos segundo Eastham et al.). Sugere apenas compartilhamento do histórico com o médico.
- **Condições de Aplicação:**
  ```text
  calculated.psavStatus == "APPLICABLE"
  AND calculated.psavValueNgMlPerYear > 0.75
  AND latestExam.psaTotalNgMl < threshold(guidelineProfile, patientAge, hasSymptoms)
  ```
- **Parâmetros:** `psavHistoricalRefNgMlYear = 0.75`, `allowBiopsyRecommendationFromPsavAlone = false`.
- **Fonte Médica:** `REF-27` (Vickers et al., *JNCI* 2011), `REF-31` (Eastham et al., *JAMA* 2003), `REF-08`, `REF-09`, `REF-11`.
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Não descarta necessidade de acompanhamento médico caso existam outros fatores (ex.: *nadir* sob 5-ARI, toque retal alterado ou alto risco genético).
- **MessageKey & Parâmetros i18n:** `clinical.evo.psav_alone_not_biopsy_trigger` (`params: { psavValue: Double, currentPsa: Double }`)
- **Casos de Teste Vinculados:** `TC-021`

#### `RULE-EVO-004` — Redução do PSA Não Exclui Câncer de Próstata
- **Nome:** Alerta de Não-Exclusão Diante de Queda ou Normalização do PSA
- **Camada:** Interpretação Clínica (`INTERPRETATION`)
- **Descrição:** Dispara quando ocorre redução do PSA em relação a um exame anterior (especialmente após uma elevação prévia acima do limiar). Esclarece que, embora a queda sugira flutuação biológica ou resolução de processo inflamatório benigno, **a redução do PSA nunca deve ser interpretada como prova de ausência de câncer de próstata**, mantendo-se a necessidade de seguimento conforme orientação urológica.
- **Condições de Aplicação:**
  ```text
  calculated.deltaPsaAbs != null
  AND calculated.deltaPsaAbs < 0
  AND previousValidExam.psaTotalNgMl >= threshold(guidelineProfile, patientAge, hasSymptoms)
  ```
- **Parâmetros:** `requirePriorElevationAboveThreshold = true`.
- **Fonte Médica:** `REF-27`, `REF-31` (flutuação biológica do PSA).
- **Versão da Diretriz:** Princípio clínico transversal vigente até 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Aplicável mesmo quando a redução ocorre após uso empírico de antibióticos (o que não descarta malignidade coexistente).
- **MessageKey & Parâmetros i18n:** `clinical.evo.psa_drop_does_not_exclude_cancer` (`params: { previousPsa: Double, currentPsa: Double, deltaPct: Double }`)
- **Casos de Teste Vinculados:** `TC-022`

---

### Grupo FREE — Relação PSA Livre / PSA Total (`%fPSA`)

#### `RULE-FREE-001` — Relação `%fPSA` na Zona Cinzenta
- **Nome:** Interpretação Contextual da Relação PSA Livre / Total na Zona Cinzenta
- **Camada:** Interpretação Clínica (`INTERPRETATION`)
- **Descrição:** Quando `%fPSA` é válida e o PSA total encontra-se na zona cinzenta (`4,0–10,0 ng/mL` na regra clássica/BR 2026, ou `2,5–10,0 ng/mL` em protocolos ampliados EAU/NCCN), classifica o valor de forma estritamente informativa (`< 10%` ou `< 15%`: menor proporção livre, maior probabilidade relativa de investigação urológica; `15%–25%`: faixa intermediária; `> 25%`: padrão mais frequentemente associado a HPB). Inclui obrigatoriamente alerta sobre **instabilidade pré-analítica severa do PSA livre *in vitro*** (degradação rápida se não refrigerado/processado prontamente) e informa que diretrizes 2026 priorizam RMmp e painéis multivariáveis quando disponíveis.
- **Condições de Aplicação:**
  ```text
  calculated.freeToTotalRatioPct != null
  AND latestExam.psaTotalNgMl >= 2.5
  AND latestExam.psaTotalNgMl <= 10.0
  ```
- **Parâmetros:**
  - `greyZoneLowerStrict = 4.0`, `greyZoneLowerExtended = 2.5`, `greyZoneUpper = 10.0`
  - `lowCutoffsPct = [10.0, 15.0]`, `highCutoffPct = 25.0`
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-11`, `REF-27`.
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Sem ponto de corte universal consensual; fortemente confundida por próstatas volumosas (HPB), prostatite e atraso no processamento laboratorial do soro.
- **MessageKey & Parâmetros i18n:** `clinical.free.ratio_in_grey_zone` (`params: { ratioPct: Double, band: Enum[LOW_LT_15|INTERMEDIATE_15_25|HIGH_GT_25], psaTotal: Double }`)
- **Casos de Teste Vinculados:** `TC-023`, `TC-024`

#### `RULE-FREE-002` — Relação `%fPSA` Fora da Zona Cinzenta
- **Nome:** `%fPSA` Calculada Fora da Faixa de Utilidade Clínica
- **Camada:** Interpretação Clínica (`INTERPRETATION`)
- **Descrição:** Quando o usuário informa PSA livre com PSA total `< 2,5 ng/mL` ou `> 10,0 ng/mL`, exibe o valor matemático na Camada 2, mas informa na Camada 3 que a relação `%fPSA` possui utilidade clínica limitada fora da zona cinzenta, não devendo orientar decisão isoladamente.
- **Condições de Aplicação:**
  ```text
  calculated.freeToTotalRatioPct != null
  AND (latestExam.psaTotalNgMl < 2.5 OR latestExam.psaTotalNgMl > 10.0)
  ```
- **Parâmetros:** `greyZoneMin = 2.5`, `greyZoneMax = 10.0`.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-11`.
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Mesmo quando fora da zona cinzenta, laboratórios frequentemente liberam o cálculo no laudo; o app evita superinterpretação.
- **MessageKey & Parâmetros i18n:** `clinical.free.ratio_outside_grey_zone` (`params: { ratioPct: Double, psaTotal: Double }`)
- **Casos de Teste Vinculados:** `TC-025`

---

### Grupo DENS — Densidade do PSA (`PSAD`) e Integração com PI-RADS v2.1

#### `RULE-DENS-001` — Estratificação pela Densidade do PSA (`PSAD`)
- **Nome:** Interpretação Contextual da Densidade do PSA (`PSAD`)
- **Camada:** Interpretação Clínica (`INTERPRETATION`)
- **Descrição:** Quando há volume prostático válido (`> 0 cm³` ou calculado pela fórmula do elipsoide $L \times W \times H \times 0{,}52$) obtido em janela temporal confiável (preferencialmente por RM multiparamétrica; ultrassom sinalizado com menor precisão), estratifica a `PSAD` nas faixas validadas por EAU/CBR: `< 0,10` (muito baixo risco relativo / sugestivo de componente benigno/HPB), `0,10–0,15` (intermediário-baixo), `0,15–0,20` (ponto de corte clássico de risco intermediário-alto) e `> 0,20 ng/mL/cm³` (produção desproporcional de PSA em relação ao volume glandular). Se o usuário usa 5-ARI, anexa alerta de que o PSA suprimido reduz artificialmente a PSAD calculada.
- **Condições de Aplicação:**
  ```text
  calculated.psadStatus == "APPLICABLE"
  AND calculated.psadValueNgMlPerCm3 != null
  ```
- **Parâmetros:**
  - `cutoffs = [0.10, 0.15, 0.20]` (ng/mL/cm³)
  - `maxVolumeAgeMonths = 12` (acima de 12 meses, exibe flag `STALE_VOLUME_WARNING`)
  - `preferredModality = "MRI"`
- **Fonte Médica:** `REF-07` (PI-RADS v2.1 / CBR), `REF-08` (EAU 2026), `REF-09` (AUA/SUO 2026).
- **Versão da Diretriz:** PI-RADS v2.1 (vigente 2026) / EAU 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Volumes estimados por ultrassom transabdominal possuem alta imprecisão comparado à RM; uso de 5-ARI altera tanto PSA quanto volume prostático.
- **MessageKey & Parâmetros i18n:** `clinical.dens.psad_stratification` (`params: { psadValue: Double, band: Enum[VERY_LOW|LOW_INT|HIGH_INT|HIGH], volumeModality: String, isStaleVolume: Boolean, uses5ARI: Boolean }`)
- **Casos de Teste Vinculados:** `TC-026`, `TC-027`

#### `RULE-DENS-002` — Integração Contextual Matriz PI-RADS v2.1 × PSAD
- **Nome:** Correlação Informativa entre Categoria PI-RADS v2.1 e PSAD
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Quando o usuário registra um laudo recente de RM multiparamétrica com categoria PI-RADS v2.1 (`1` a `5`) junto à `PSAD` válida, apresenta a matriz de referência EAU/CBR exclusivamente como material informativo para discussão com o urologista (sem prescrever nem contraindicar biópsia autonomamente):
  - **PI-RADS 1–2:** baixa probabilidade na imagem; diretrizes geralmente discutem evitar biópsia se `PSAD < 0,15–0,20` e reavaliar investigação se `PSAD > 0,20`.
  - **PI-RADS 3 (equívoco):** diretrizes frequentemente discutem acompanhamento se `PSAD < 0,10`, avaliação individualizada se `0,10–0,15`, forte consideração se `0,15–0,20` e investigação/biópsia se `> 0,20`.
  - **PI-RADS 4–5:** alta/muito alta probabilidade na imagem; diretrizes recomendam discussão prioritária de investigação/biópsia com urologista independentemente da PSAD.
- **Condições de Aplicação:**
  ```text
  latestImaging.modality == "MP_MRI"
  AND latestImaging.piradsScore IN [1, 2, 3, 4, 5]
  AND latestImaging.ageMonths <= 12
  ```
- **Parâmetros:** `piradsCategories = [1..5]`, `psadCutoffs = [0.10, 0.15, 0.20]`.
- **Fonte Médica:** `REF-07` (PI-RADS v2.1 / CBR), `REF-08` (EAU 2026), `REF-04` (Diretrizes BR 2026).
- **Versão da Diretriz:** PI-RADS v2.1 / EAU 2026 / BR 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** A qualidade técnica da RM e a experiência do radiologista impactam diretamente a acurácia do escore PI-RADS (`REF-09`, `REF-26`).
- **MessageKey & Parâmetros i18n:** `clinical.dens.pirads_psad_matrix_context` (`params: { piradsScore: Int, psadValue: Double?, matrixCell: String }`)
- **Casos de Teste Vinculados:** `TC-028`

#### `RULE-DENS-003` — Divergência sobre Força da Recomendação de RMmp Pré-Biópsia
- **Nome:** Nota de Divergência: RM Multiparamétrica Pré-Biópsia (Forte vs. Condicional)
- **Camada:** Interpretação Clínica (`INTERPRETATION` — Bloco `GuidelineDivergenceNote`)
- **Descrição:** Quando há elevação persistente de PSA (`RULE-ABS-002`) sem RM registrada, informa que Diretrizes Brasileiras 2026, EAU 2026 e NICE NG131 recomendam **fortemente** RMmp pré-biópsia quando disponível, enquanto a AUA/SUO 2026 adota redação **condicional (*may use*)** por reconhecer heterogeneidade de qualidade técnica e leitura radiológica na prática comunitária.
- **Condições de Aplicação:**
  ```text
  ruleTriggered("RULE-ABS-002") AND latestImaging.modality != "MP_MRI"
  ```
- **Parâmetros:** `divergenceTopic = "PRE_BIOPSY_MPMRI_STRENGTH"`.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-13`, `REF-22`–`REF-26`.
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Disponibilidade de RMmp varia significativamente entre SUS e saúde suplementar no Brasil.
- **MessageKey & Parâmetros i18n:** `clinical.dens.mpmri_guideline_divergence` (`params: { selectedProfile: String }`)
- **Casos de Teste Vinculados:** `TC-015`

---

### Grupo RISK — Estratificação de Alto Risco e Sintomas Clínicos

#### `RULE-RISK-001` — Alto Risco por Ancestralidade Negra ou Histórico Familiar
- **Nome:** Perfil de Alto Risco (Ancestralidade Negra / Histórico Familiar)
- **Camada:** Interpretação Clínica (`INTERPRETATION`)
- **Descrição:** Identifica homens de ancestralidade negra/afrodescendente ou com histórico familiar de câncer de próstata (especialmente parente de 1º grau diagnosticado < 65 anos ou múltiplos familiares). Ajusta a idade de referência de início conforme a diretriz selecionada (`45 anos` em BR 2026, EAU 2026 e ACS 2026; `40–45 anos` em AUA/SUO 2026; `40 anos` em NCCN 2026) e registra divergência com o UK NSC 2026 (que não recomenda rastreio universal nesses grupos aguardando o ensaio TRANSFORM) e MS/INCA.
- **Condições de Aplicação:**
  ```text
  profile.riskFactors.blackOrAfricanAncestry == true
  OR profile.riskFactors.firstDegreeRelativeProstateCancer == true
  ```
- **Parâmetros:**
  - `startAgeByGuideline`: `{ BR_CONJUNTAS_2026: 45, EAU_2026: 45, ACS_2026: 45, AUA_SUO_2026: 40, NCCN_2026: 40 }`
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-10`, `REF-11`, `REF-14`.
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Não calcula risco absoluto individualizado; serve para contextualizar idade de início e periodicidade com o médico.
- **MessageKey & Parâmetros i18n:** `clinical.risk.high_risk_ancestry_or_family` (`params: { factors: List<RiskFactorEnum>, startAge: Int, guidelineProfile: String }`)
- **Casos de Teste Vinculados:** `TC-029`

#### `RULE-RISK-002` — Altíssimo Risco Genético Germinativo (*BRCA1/2*, Lynch, *HOXB13*, PRS)
- **Nome:** Perfil de Altíssimo Risco Genético Hereditário
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Identifica portadores declarados de variantes patogênicas germinativas (*BRCA1*, *BRCA2*, Síndrome de Lynch, *HOXB13*) ou alto escore de risco poligênico (PRS — incluído formalmente na AUA/SUO 2026). Sinaliza idade de início antecipada (`40 anos` em BR 2026, EAU 2026 [*BRCA2*], NCCN 2026 e AUA/SUO 2026; `45–61 anos` a cada 2 anos no programa direcionado do UK NSC 2026 para *BRCA2* + histórico familiar) e reforça acompanhamento urológico/oncogenético especializado.
- **Condições de Aplicação:**
  ```text
  profile.riskFactors.germlineMutations.containsAny([BRCA1, BRCA2, LYNCH_SYNDROME, HOXB13])
  OR profile.riskFactors.highPolygenicRiskScore == true
  ```
- **Parâmetros:** `startAgeHereditary = 40` (45 no UK NSC *BRCA2* / ACS individualizado).
- **Fonte Médica:** `REF-04`, `REF-06`, `REF-08`, `REF-09`, `REF-11`, `REF-14`.
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** O aplicativo não interpreta laudos genéticos nem confirma patogenicidade de variantes (VUS vs. patogênica).
- **MessageKey & Parâmetros i18n:** `clinical.risk.very_high_genetic_risk` (`params: { mutations: List<String>, startAge: Int, guidelineProfile: String }`)
- **Casos de Teste Vinculados:** `TC-030`

#### `RULE-RISK-003` — Presença de Sintomas Urinários/Clínicos ou Toque Retal Suspeito
- **Nome:** Desvio do Fluxo Assintomático para Avaliação Diagnóstica Presencial
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Quando o usuário relata sintomas urinários inferiores novos/progressivos (LUTS), hematúria visível, disfunção erétil de início recente ou registro médico de toque retal (DRE) suspeito/nodular, sinaliza que o caso **sai do escopo de rastreamento de assintomáticos** e enquadra-se em **investigação diagnóstica presencial** (inclusive sob MS/INCA e NICE NG12), independentemente de o PSA estar baixo.
- **Condições de Aplicação:**
  ```text
  profile.symptoms.hasLuts == true
  OR profile.symptoms.hasVisibleHematuria == true
  OR profile.symptoms.hasSuspiciousDreReportedByPhysician == true
  ```
- **Parâmetros:** `overrideAsymptomaticInterval = true`.
- **Fonte Médica:** `REF-01`, `REF-03`, `REF-05`, `REF-11`, `REF-12` (NICE NG12).
- **Versão da Diretriz:** MS/INCA / SBU / NCCN 2026 / NICE NG12.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Sintomas urinários são muito mais frequentemente causados por HPB ou ITU do que por câncer, porém exigem exame médico presencial.
- **MessageKey & Parâmetros i18n:** `clinical.risk.symptomatic_or_suspicious_dre_eval` (`params: { symptoms: List<SymptomEnum> }`)
- **Casos de Teste Vinculados:** `TC-031`

---

### Grupo FREQ — Periodicidade Configurável por Diretriz (Sem Anualidade Universal)

#### `RULE-FREQ-001` — Sugestão Informativa de Intervalo conforme Diretriz e PSA Basal
- **Nome:** Periodicidade de Seguimento Adaptada ao Risco, PSA Basal e Diretriz
- **Camada:** Recomendação de Acompanhamento (`FOLLOW_UP`)
- **Descrição:** Calcula o intervalo informativo de discussão para próximo PSA **exclusivamente segundo a diretriz selecionada**, sem impor anualidade universal (que não tem respaldo nas diretrizes modernas para risco padrão com PSA baixo):
  - `BR_CONJUNTAS_2026`: individualizado conforme risco/PSA basal; destaca espaçamento amplo se `idade > 60` e `PSA < 1,0 ng/mL` (`REF-04`).
  - `EAU_2026`: `2 anos` se `PSA > 1,0` aos 40 anos ou `PSA > 2,0` aos 60 anos; até `8 anos` se abaixo desses limiares (`REF-08`).
  - `AUA_SUO_2026`: `2 a 4 anos` (50–69 anos risco padrão), personalizável conforme PSA basal (`REF-09`).
  - `NCCN_2026`: `2 a 4 anos` se `PSA < 1,0 ng/mL`; `1 a 2 anos` se `PSA 1,0–3,0 ng/mL` (`REF-11`).
  - `ACS_2026`: `2 anos` para risco padrão (50–69 anos); `1 ano` para alto risco (≥ 45 anos: homens negros ou 1º grau < 65 anos / múltiplos); `2 anos` se apenas 1 parente de 1º grau ≥ 65 anos (`REF-10`).
  - `MS_INCA_BR` / `UK_NSC_NICE_2026` (população geral): não define intervalo de rastreamento rotineiro (exceto UK NSC 2026: `2 anos` para *BRCA2* 45–61 anos).
- **Condições de Aplicação:**
  ```text
  NOT ruleTriggered("RULE-GATE-001")
  AND NOT ruleTriggered("RULE-ABS-001")
  AND NOT ruleTriggered("RULE-ABS-002")
  AND NOT ruleTriggered("RULE-ABS-003")
  AND NOT ruleTriggered("RULE-RISK-003")
  AND patientAge IN guidelineStartToStopRange(guidelineProfile, riskTier)
  ```
- **Parâmetros:** Tabela de intervalos por `guidelineProfile`, `riskTier`, `patientAge` e `latestExam.psaTotalNgMl`.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-10`, `REF-11`, `REF-14`.
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** O intervalo é puramente informativo para discussão com o médico; a decisão final depende de comorbidades e preferências do paciente.
- **MessageKey & Parâmetros i18n:** `clinical.freq.guideline_followup_interval` (`params: { guidelineProfile: String, intervalMinYears: Int?, intervalMaxYears: Int?, basis: String }`)
- **Casos de Teste Vinculados:** `TC-032`, `TC-033`

#### `RULE-FREQ-002` — Idade Abaixo da Faixa de Início da Diretriz Selecionada
- **Nome:** Idade Inferior ao Início Recomendado pela Diretriz
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Quando o usuário assintomático possui idade inferior à idade de início da diretriz selecionada para seu estrato de risco (ex.: 42 anos sem fatores de risco em `BR_CONJUNTAS_2026` / `EAU_2026` / `ACS_2026`), informa que a diretriz selecionada não indica rastreamento rotineiro nessa faixa etária (citando baixa prevalência de câncer agressivo em risco padrão jovem, como observado no PROBASE) e recomenda decisão compartilhada com o médico.
- **Condições de Aplicação:**
  ```text
  patientAge < startAge(guidelineProfile, riskTier)
  AND NOT ruleTriggered("RULE-RISK-003")
  ```
- **Parâmetros:** `startAge` por diretriz e estrato de risco.
- **Fonte Médica:** `REF-04`, `REF-08`, `REF-09`, `REF-10`, `REF-11`, `REF-26` (PROBASE).
- **Versão da Diretriz:** Diretrizes 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Fatores de risco não cadastrados pelo usuário (ex.: mutação germinativa desconhecida) podem alterar a idade real de início.
- **MessageKey & Parâmetros i18n:** `clinical.freq.below_screening_start_age` (`params: { patientAge: Int, recommendedStartAge: Int, guidelineProfile: String }`)
- **Casos de Teste Vinculados:** `TC-034`

#### `RULE-FREQ-003` — Idade Avançada, Critérios de Interrupção e Limite de Expectativa de Vida
- **Nome:** Individualização ou Interrupção em Idade Avançada (Limite de Expectativa de Vida)
- **Camada:** Interpretação Clínica (`INTERPRETATION`) + Recomendação (`FOLLOW_UP`)
- **Descrição:** Ativa quando o usuário atinge a faixa de individualização/interrupção da diretriz (`>= 70 anos` em AUA/ACS/USPSTF; `> 75 anos` em BR 2026/NCCN; ou `> 60 anos` com `PSA < 1,0` / `75 anos` com `PSA < 3,0` em BR 2026). Destaca explicitamente que as diretrizes vinculam a continuidade do rastreio à **expectativa de vida (≥ 10 a 15 anos)** e que **o aplicativo não é capaz de estimar clinicamente a expectativa de vida**, cabendo exclusivamente ao médico avaliar saúde global e comorbidades.
- **Condições de Aplicação:**
  ```text
  patientAge >= 70
  OR (patientAge > 60 AND latestExam.psaTotalNgMl < 1.0)
  ```
- **Parâmetros:**
  - `individualizeAge = 70`, `typicalStopAge = 75`
  - `lifeExpectancyThresholdYears = { BR_CONJUNTAS_2026: 15, EAU_2026: 15, SBU_LEGACY: 10, NCCN_2026: 10 }`
- **Fonte Médica:** `REF-04`, `REF-05`, `REF-08`, `REF-09`, `REF-10`, `REF-11`, `REF-15`.
- **Versão da Diretriz:** Diretrizes 2026 + USPSTF 2018.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** O aplicativo não coleta índice de comorbidades nem calcula expectativa de vida.
- **MessageKey & Parâmetros i18n:** `clinical.freq.older_age_life_expectancy_caveat` (`params: { patientAge: Int, psaValue: Double, guidelineProfile: String }`)
- **Casos de Teste Vinculados:** `TC-035`

#### `RULE-FREQ-004` — Transparência sobre Divergência do Toque Retal (DRE)
- **Nome:** Nota Comparativa sobre Papel do Toque Retal (SBU vs. AUA/SUO 2026)
- **Camada:** Interpretação Clínica (`INTERPRETATION` — Bloco `GuidelineDivergenceNote`)
- **Descrição:** Em contextos de rastreamento assintomático, informa de forma equilibrada que a **SBU (Brasil)** mantém a defesa do toque retal como exame físico complementar acessível, enquanto a **AUA/SUO 2026** desenfatizou o DRE rotineiro em assintomáticos com PSA baixo por baixo rendimento isolado e barreira à adesão.
- **Condições de Aplicação:**
  ```text
  NOT ruleTriggered("RULE-GATE-001")
  AND NOT ruleTriggered("RULE-RISK-003")
  AND guidelineProfile IN [BR_CONJUNTAS_2026, AUA_SUO_2026, NCCN_2026, EAU_2026, ACS_2026]
  ```
- **Parâmetros:** `divergenceTopic = "DRE_ROLE_IN_ASYMPTOMATIC_SCREENING"`.
- **Fonte Médica:** `REF-05` (SBU), `REF-09` (AUA/SUO 2026), `REF-11` (NCCN 2026).
- **Versão da Diretriz:** 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Não substitui a avaliação física decidida pelo médico assistente.
- **MessageKey & Parâmetros i18n:** `clinical.freq.dre_guideline_divergence` (`params: { selectedProfile: String }`)
- **Casos de Teste Vinculados:** `TC-018`

---

### Grupo DATA — Dados Insuficientes Explícitos

#### `RULE-DATA-001` — Dados Insuficientes para Análise Longitudinal / Cinética
- **Nome:** Série Histórica Insuficiente para Tendência ou PSAV
- **Camada:** Interpretação Clínica (`INTERPRETATION` — Estado `INSUFFICIENT_DATA`)
- **Descrição:** Declara explicitamente quando não há exames suficientes para calcular variação ($\Delta$ exige ≥ 2 exames) ou Velocidade do PSA (`PSAV` exige ≥ 3 exames válidos abrangendo ≥ 18 meses), evitando estimativas artificiais ou extrapolação linear de dois pontos próximos.
- **Condições de Aplicação:**
  ```text
  exams.size < 2 OR calculated.psavStatus == "INSUFFICIENT_DATA"
  ```
- **Parâmetros:** `minExamsForDelta = 2`, `minExamsForPsav = 3`, `minSpanMonthsForPsav = 18`.
- **Fonte Médica:** `REF-27`, `REF-31`.
- **Versão da Diretriz:** Padrão estatístico e clínico vigente.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** Nenhum cálculo de tendência é forçado quando a série é curta.
- **MessageKey & Parâmetros i18n:** `clinical.data.insufficient_longitudinal_series` (`params: { examCount: Int, spanMonths: Double?, missingFor: List<String> }`)
- **Casos de Teste Vinculados:** `TC-036`

#### `RULE-DATA-002` — Dados Complementares Ausentes (Contexto Incompleto)
- **Nome:** Sinalização de Metadados Clínicos ou Laboratoriais Faltantes
- **Camada:** Interpretação Clínica (`INTERPRETATION` — Bloco `MissingDataNotice`)
- **Descrição:** Lista de forma transparente quais dados opcionais, mas clinicamente úteis, estão ausentes no registro (ex.: método/laboratório para comparabilidade, status de uso de 5-ARI, histórico familiar/ancestralidade, volume prostático para PSAD quando PSA > 3,0 ng/mL), explicando qual análise específica não pôde ser realizada.
- **Condições de Aplicação:**
  ```text
  profile.medication.uses5ARI == null
  OR latestExam.laboratoryId == null
  OR (latestExam.psaTotalNgMl > 3.0 AND latestImaging.prostateVolumeMl == null)
  ```
- **Parâmetros:** `missingFields: List<MissingFieldEnum>`.
- **Fonte Médica:** `REF-07`, `REF-30`, `REF-32`, `REF-33`.
- **Versão da Diretriz:** Transversal 2026.
- **Data de Vigência:** `2026-12-05`
- **Limitações Conhecidas:** O usuário não é obrigado a preencher campos que desconhece; o motor apenas torna explícito o que não foi avaliado.
- **MessageKey & Parâmetros i18n:** `clinical.data.missing_contextual_fields` (`params: { missingFields: List<String> }`)
- **Casos de Teste Vinculados:** `TC-037`

---

## 4. Tabela de Rastreabilidade de Casos de Teste Sintéticos (`TC-001` a `TC-037`)

| Caso de Teste | Cenário Sintético | Regras Esperadas | Resultado Clínico Esperado (Resumo) |
| :--- | :--- | :--- | :--- |
| `TC-001` | Homem 62a, diagnóstico prévio de CaP pós-prostatectomia, PSA = 0,4 ng/mL | `RULE-GATE-001` | `ONCOLOGY_BLOCKED`; zero regras preventivas disparadas (jamais chamar 0,4 de "normal"). |
| `TC-002` | Homem 68a, pós-radioterapia, PSA = 2,1 ng/mL | `RULE-GATE-001` | `ONCOLOGY_BLOCKED`; registro/exportação liberados. |
| `TC-003` | Homem 64a, em vigilância ativa, PSA = 5,2 ng/mL | `RULE-GATE-001` | `ONCOLOGY_BLOCKED`; zero alertas preventivos. |
| `TC-004` | Homem 55a, PSA = 6,8 ng/mL com prostatite aguda há 10 dias | `RULE-PRE-001`, `RULE-ABS-001` (sinalizado como confundido) | Exame marcado `CONFOUNDED_PREANALYTICAL`; orientar repetição 4–6 semanas após resolução. |
| `TC-005` | Homem 52a, PSA = 3,4 ng/mL, ciclismo vigoroso 12h antes | `RULE-PRE-001`, `RULE-ABS-001` | Alerta de possível interferência mecânica (< 48h); repetir após 48h de abstinência. |
| `TC-006` | Homem 61a, finasterida 5 mg há 3 meses, PSA = 2,4 ng/mL | `RULE-PRE-002` | Fase de estabilização (< 6 meses); *nadir* não atingido; proibida multiplicação cega ×2. |
| `TC-007` | Homem 63a, dutasterida 0,5 mg há 18 meses, *nadir* = 1,1 ng/mL, PSA atual = 1,1 ng/mL | `RULE-PRE-003`, `RULE-ABS-004` | Monitoramento pelo *nadir* estável; exibe valor observado 1,1 ng/mL + nota de supressão ~50%. |
| `TC-008` | Homem 65a, finasterida 5 mg há 2 anos, *nadir* = 1,0 ng/mL, dois exames seguintes = 1,4 e 1,7 ng/mL | `RULE-PRE-003` (`003B`) | Alerta prioritário de elevação confirmada sobre o *nadir* (mesmo com PSA bruto < 3,0 ng/mL). |
| `TC-009` | Homem 58a, exame 1 Lab A (WHO 96/670) = 2,6; exame 2 Lab B (Hybritech) = 3,2 ng/mL | `RULE-PRE-004`, `RULE-ABS-001` | Alerta de quebra de calibração (~15–25% de viés esperado); cautela na comparação longitudinal. |
| `TC-010` | Homem 58a, troca de laboratório sem calibração informada | `RULE-PRE-004`, `RULE-DATA-002` | Flag conservador de mudança de laboratório; `CALIBRATION_UNKNOWN`. |
| `TC-011` | Entrada em `µg/L` (`3,2 µg/L`) e `ng/dL` (`320 ng/dL`) | `RULE-PRE-005` | Ambos normalizados para `3,20 ng/mL` sem erro. |
| `TC-012` | Entrada fisicamente inválida: `PSA_total = 4,0`, `PSA_livre = 4,5` | `RULE-PRE-005` | Rejeição imediata de validação física (`PSA_FREE_EXCEEDS_TOTAL`). |
| `TC-013` | Homem 54a, assintomático, `BR_CONJUNTAS_2026`, 1º PSA = 3,8 ng/mL | `RULE-ABS-001`, `RULE-DATA-001` | 1ª elevação > 3,0; recomendar discussão para repetição confirmatória em 4–6 semanas. |
| `TC-014` | Homem 54a, assintomático, `ACS_2026`, 1º PSA = 3,0 ng/mL | `RULE-ABS-001` | Atinge limiar `>= 3,0 ng/mL` da ACS 2026; repetição em 2 semanas a 3 meses. |
| `TC-015` | Homem 59a, `BR_CONJUNTAS_2026`, dois PSAs sem interferência: 3,9 e 4,2 ng/mL (intervalo 45 dias), sem RM | `RULE-ABS-002`, `RULE-DENS-003` | Elevação persistente → avaliação urológica e discussão de RMmp pré-biópsia (+ nota de divergência AUA). |
| `TC-016` | Homem 66a, PSA = 14,5 ng/mL | `RULE-ABS-003` | Elevação expressiva (> 10 ng/mL) → prioridade para avaliação urológica e descarte de prostatite/retenção. |
| `TC-017` | Homem 56a, `BR_CONJUNTAS_2026`, PSA estável = 1,2 ng/mL | `RULE-ABS-004`, `RULE-FREQ-001` | Abaixo do limiar 3,0 ng/mL com ressalva de que PSA baixo não exclui câncer. |
| `TC-018` | Homem 55a, `BR_CONJUNTAS_2026`, assintomático | `RULE-ABS-005`, `RULE-FREQ-004` | Notas de divergência: MS/INCA (não rastreio populacional) e DRE (SBU vs. AUA 2026). |
| `TC-019` | Homem 57a, mesmo lab, PSA subiu de 1,4 para 2,6 ng/mL em 4 meses (+85,7%, +1,2 ng/mL) | `RULE-EVO-001` | Elevação abrupta acima do RCV (~50%); checar fatores pré-analíticos e confirmar com médico. |
| `TC-020` | Homem 60a, mesmo lab, 3 PSAs em 24 meses (1,5 → 1,8 → 2,1 ng/mL) | `RULE-EVO-002`, `RULE-ABS-004` | `PSAV = 0,30 ng/mL/ano` (OLS) exibida como contexto complementar. |
| `TC-021` | Homem 58a, mesmo lab, 3 PSAs em 20 meses (1,0 → 1,8 → 2,6 ng/mL; `PSAV = 0,96 ng/mL/ano`), PSA atual < 3,0 | `RULE-EVO-002`, `RULE-EVO-003` | Veto explícito de biópsia isolada por PSAV; apenas compartilhar tendência com médico. |
| `TC-022` | Homem 61a, PSA 1 = 4,1 ng/mL; PSA 2 = 2,7 ng/mL (queda de 34%) | `RULE-EVO-004`, `RULE-ABS-004` | Alerta explícito de que redução do PSA não prova ausência de câncer. |
| `TC-023` | Homem 62a, PSA total = 5,5 ng/mL, PSA livre = 0,66 ng/mL (`%fPSA = 12%`) | `RULE-FREE-001` | Faixa `< 15%` na zona cinzenta + aviso de instabilidade pré-analítica *in vitro*. |
| `TC-024` | Homem 62a, PSA total = 6,0 ng/mL, PSA livre = 1,68 ng/mL (`%fPSA = 28%`) | `RULE-FREE-001` | Faixa `> 25%` (mais compatível com HPB), sem excluir avaliação médica. |
| `TC-025` | Homem 55a, PSA total = 1,8 ng/mL, PSA livre = 0,36 ng/mL (`%fPSA = 20%`) | `RULE-FREE-002` | `%fPSA` exibida na Camada 2, mas marcada como baixa utilidade clínica fora da zona cinzenta. |
| `TC-026` | Homem 63a, PSA = 5,0 ng/mL, volume RM = 60 cm³ (`PSAD = 0,083 ng/mL/cm³`) | `RULE-DENS-001` | `PSAD < 0,10` (muito baixo risco relativo / compatível com HPB volumosa). |
| `TC-027` | Homem 63a, PSA = 5,0 ng/mL, volume US há 18 meses = 22 cm³ (`PSAD = 0,227`), em uso de finasterida | `RULE-DENS-001`, `RULE-PRE-003` | `PSAD > 0,20` + flags de volume antigo (> 12m), modalidade US (menor precisão) e uso de 5-ARI. |
| `TC-028` | Homem 64a, RMmp PI-RADS 3, `PSAD = 0,17 ng/mL/cm³` | `RULE-DENS-001`, `RULE-DENS-002` | Matriz EAU/CBR: PI-RADS 3 + PSAD 0,15–0,20 → discussão urológica sobre forte consideração de investigação. |
| `TC-029` | Homem negro, 46a, assintomático, `BR_CONJUNTAS_2026`, PSA = 0,9 ng/mL | `RULE-RISK-001`, `RULE-ABS-004`, `RULE-FREQ-001` | Alto risco (início aos 45a); abaixo do limiar. |
| `TC-030` | Homem 41a, mutação *BRCA2*, `EAU_2026`, PSA = 1,2 ng/mL | `RULE-RISK-002`, `RULE-FREQ-001` | Altíssimo risco genético (início aos 40a); PSA > 1,0 aos 40a → intervalo 2 anos na EAU. |
| `TC-031` | Homem 58a, PSA = 2,1 ng/mL, relata hematúria visível e LUTS progressivos | `RULE-RISK-003` | Sai do fluxo assintomático; encaminhamento para avaliação clínica presencial. |
| `TC-032` | Homem 61a, risco padrão, `EAU_2026`, PSA = 1,5 ng/mL | `RULE-FREQ-001`, `RULE-ABS-004` | PSA < 2,0 aos 60a na EAU → informa espaçamento de até 8 anos (sem impor anualidade). |
| `TC-033` | Homem 52a, risco padrão, `NCCN_2026`, PSA = 0,8 ng/mL | `RULE-FREQ-001`, `RULE-ABS-004` | PSA < 1,0 na NCCN → informa intervalo de 2 a 4 anos. |
| `TC-034` | Homem 42a, risco padrão (sem fatores), `BR_CONJUNTAS_2026`, PSA = 0,6 ng/mL | `RULE-FREQ-002`, `RULE-ABS-004` | Abaixo da idade de início (50a) da diretriz selecionada. |
| `TC-035` | Homem 77a, `BR_CONJUNTAS_2026`, PSA = 2,2 ng/mL | `RULE-FREQ-003`, `RULE-ABS-004` | Idade > 75a e PSA < 3,0 → considerar interrupção; alerta explícito de que o app não estima expectativa de vida. |
| `TC-036` | Homem 55a, apenas 2 PSAs com intervalo de 6 meses | `RULE-DATA-001` | $\Delta$ calculado; `PSAV = INSUFFICIENT_DATA` (< 3 exames e < 18 meses). |
| `TC-037` | Homem 59a, PSA = 4,2 ng/mL, sem laboratório, sem status de 5-ARI e sem volume prostático | `RULE-DATA-002`, `RULE-ABS-001` | Lista explícita de campos ausentes que impediram avaliação de PSAD, 5-ARI e comparabilidade. |
