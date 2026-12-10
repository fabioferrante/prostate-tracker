# A1-01 — Auditoria de Fontes Originais das Recomendações Temporais

**Projeto:** Prostate Tracker  
**Etapa:** Bloco A.1 — Priorização e Validação das Recomendações Clínicas (READ-ONLY)  
**Data da verificação web:** 09/12/2026  
**Escopo:** Confronto direto entre fontes primárias oficiais, documentação interna (`docs/clinical/`, `docs/research/`) e código implementado (`:core:guidelines`, `:core:clinical-engine`).

> [!IMPORTANT]
> **Princípio de auditoria:** A documentação interna do projeto **não** foi tratada como substituta das fontes primárias. Onde o PDF integral oficial exige login ou não estava acessível na íntegra via web aberta, a limitação está explicitamente declarada.

---

## 1. Síntese das Fontes Primárias Verificadas

| Diretriz / Tema | Instituição | Documento / Versão / Data | URL Oficial / DOI | Acesso à Fonte Primária |
| :--- | :--- | :--- | :--- | :--- |
| **`BR_CONJUNTAS_2026`** | SBU, SBOC, SBRT, SBP, CBR, SBMN | *Diretrizes Brasileiras Conjuntas para o Tratamento do Câncer da Próstata* — Versão 1.2026 (nov/2026) | `https://sboc.org.br` / `https://portaldaurologia.org.br` / `https://cbr.org.br` | **Parcial** (comunicados e resumos oficiais das sociedades verificados; PDF integral não lido página a página via web aberta) |
| **`EAU_2026`** | European Association of Urology (EAU-EANM-ESTRO-ESUR-ISUP-SIOG) | *EAU Guidelines on Prostate Cancer* — Edição 2026 | `https://uroweb.org/guidelines/prostate-cancer` | **Verificada diretamente** (`uroweb.org`) |
| **`ACS_2026`** | American Cancer Society (Hoffman RM, Wolf AM, Etzioni RD et al.) | *ACS Guideline for the Early Detection of Prostate Cancer, 2026* (*CA Cancer J Clin*, nov/2026) | DOI: `10.3322/caac.70112` / `https://www.cancer.org` | **Verificada diretamente** (`cancer.org`) |
| **`AUA_SUO_2026`** | American Urological Association / SUO (Lin DW et al.) | *Updates to Early Detection of Prostate Cancer: AUA/SUO Guideline (2026)* (*J Urol*, fev–mai/2026) | DOI: `10.1097/JU.0000000000004995` / `https://www.auanet.org` / `auajournals.org` | **Verificada diretamente** (`auajournals.org` / PubMed/NIH) |
| **`NCCN_2026`** | National Comprehensive Cancer Network | *NCCN Clinical Practice Guidelines in Oncology: Prostate Cancer Early Detection* — v1.2026 / v2.2026 | `https://www.nccn.org/guidelines/guidelines-detail?category=2&id=1460` | **Parcial** (PDF oficial exige login gratuito no portal NCCN; intervalos confirmados via fontes urológicas secundárias de referência) |
| **`USPSTF_2018`** | U.S. Preventive Services Task Force | *Screening for Prostate Cancer: USPSTF Recommendation Statement* (*JAMA*, mai/2018 — vigente em dez/2026) | DOI: `10.1001/jama.2018.3710` / `https://www.uspreventiveservicestaskforce.org/uspstf/recommendation/prostate-cancer-screening` | **Verificada diretamente** (`uspreventiveservicestaskforce.org`) |
| **`UK_NSC_NICE_2026`** | UK National Screening Committee & NICE (NG12 / NG131) | *UK NSC Prostate Cancer Screening Recommendation* (mai/2026) + *NICE NG12* (sintomáticos) | `https://view-health-screening-recommendations.service.gov.uk/prostate-cancer/` / `https://www.nice.org.uk/guidance/ng12` | **Verificada diretamente** (`service.gov.uk`, `cancerresearchuk.org`, `nice.org.uk`) |
| **`MS_INCA_BR`** | Ministério da Saúde (SAPS/COSAH) & INCA | *Nota Técnica nº 9/2023-COSAH/CGACI/DGCI/SAPS/MS* (vigente em 2026) | `https://www.gov.br/saude/` / `https://www.gov.br/inca/` | **Verificada diretamente** (`gov.br`) |
| **5-ARI (PCPT / REDUCE)** | Thompson IM et al. (*NEJM* 2003/2013); Andriole GL et al. (*NEJM* 2010); Sarkar RR et al. (*JAMA Intern Med* 2019) | *PCPT*, *REDUCE* e revisão de supressão de PSA por finasterida/dutasterida | DOI: `10.1056/NEJMoa030660`, `10.1056/NEJMoa0908127`, `10.1001/jamainternmed.2019.0280` (`nih.gov`) | **Verificada diretamente** (`nih.gov` / `cancer.gov`) |
| **Interferências Pré-Analíticas** | NHS / NICE / Mayo Clinic Laboratories / Cleveland Clinic | Padrões pré-analíticos de coleta de PSA (infecção, trauma, ejaculação, ciclismo) | `https://www.nhs.uk`, `https://www.mayoclinic.org`, `https://my.clevelandclinic.org` | **Verificada diretamente** (`nhs.uk`, `mayoclinic.org`) |

---

## 2. Validação Detalhada por Diretriz e Tema

### 2.1. `BR_CONJUNTAS_2026` (SBU / SBOC / SBRT / SBP / CBR / SBMN)
- **Evidência encontrada na fonte (verificação web 09/12/2026):**
  - Confirma-se o lançamento em novembro de 2026 da Versão 1.2026 pelas sociedades brasileiras.
  - Idades de início de rastreamento individualizado: **50 anos** (população geral), **45 anos** (homens negros e histórico familiar de 1º grau), **40 anos** (mutações hereditárias como *BRCA1/2*, Síndrome de Lynch), condicionado à expectativa de vida (documentos públicos citam `> 10 anos`; documentação interna registra `>= 15 anos` com legado SBU de 10 anos).
  - Limiar de `PSA > 3 ng/mL` como ponto de corte para disparar investigação adicional (como RMmp pré-biópsia), reforçando que valor isolado não confirma câncer.
  - Os intervalos numéricos explícitos encontrados em resumos públicos (PSA a cada 6 meses, DRE a cada 12 meses, RMmp a cada 1–2 anos) pertencem à **Vigilância Ativa** (pacientes **já diagnosticados** com câncer de baixo risco — **estritamente fora do escopo V1** e bloqueados por `RULE-GATE-001`).
- **Divergência entre fonte, documentação interna e código:**
  - Documentação interna (`docs/clinical/regras-clinicas.md` L522–547): descreve periodicidade **individualizada** sem anos fixos e cita repetição confirmatória em `4 a 6 semanas` (`RULE-ABS-001`).
  - Código (`DefaultClinicalEngine.kt:1678–1694`): `computeGuidelineInterval` emite **`4..8` anos** (`age > 60 && psa < 1.00`) e **`2..4` anos** (`BR_2026_RISK_INDIVIDUALIZED`).
- **Interpretação técnica:** As faixas `2..4` e `4..8` anos no código são **aproximações operacionais do desenvolvedor** (inspiradas em AUA/NCCN/EAU), e **não** prazos numéricos rígidos comprovados na fonte primária brasileira. Além disso, o prazo `4 a 6 semanas` de `RULE-ABS-001` não pôde ser confirmado literalmente no PDF integral da Versão 1.2026 por indisponibilidade de leitura página a página via busca aberta.
- **Limitação de acesso:** PDF integral da Versão 1.2026 das Diretrizes Brasileiras Conjuntas não disponível para inspeção literal de parágrafo na web aberta — marcado como **verificação parcial**.
- **Proposta / Decisão pendente:** Ver `A1-04` (Decisão D1 e D2).

### 2.2. `EAU_2026` (European Association of Urology)
- **Evidência encontrada na fonte (`uroweb.org`):**
  - **Periodicidade (*Risk-adapted re-testing*, força: *Weak*):**
    - **A cada 2 anos** para homens inicialmente em risco: `PSA > 1 ng/mL` aos 40 anos, `PSA > 2 ng/mL` aos 60 anos, ou fatores de alto risco (histórico familiar / mutação *BRCA2*).
    - **Adiar seguimento por até 8 anos (*up to 8 years*)** para homens que não estão em risco (`PSA < 1 ng/mL` aos 40 anos ou `PSA < 2 ng/mL` aos 60 anos).
  - **Repetição de PSA alterado (3–10 ng/mL, DRE normal, assintomático, força: *Weak*):**
    - Recomenda **repetir o PSA antes de investigações adicionais** (calculadoras de risco, RMmp ou biópsia). **Não publica prazo numérico fixo** em semanas ou meses.
  - **Expectativa de vida (força: *Strong*):** interromper detecção precoce se expectativa de vida `< 15 anos`.
- **Divergência entre fonte e código (`DefaultClinicalEngine.kt:1610–1633`):**
  - O código fixa o piso em **`4` anos** (`4..8` anos em `EAU_LOW_BASELINE_UP_TO_8Y`), enquanto a EAU publica *"até 8 anos"* sem piso rígido de 4 anos.
  - O código cria um ramo intermediário **`2..4` anos** (`EAU_RISK_ADAPTED_STANDARD`) para homens fora das duas condições extremas (ex.: 46–59 anos com PSA `1,00–3,00`, ou exatamente `PSA == 1,00` aos 40a / `PSA == 2,00` aos 60a). Esse ramo intermediário é **interpretação técnica**, não texto explícito da EAU.
- **Limitação clínica:** Recomendação de periodicidade é **fraca (*Weak*)** e subordinada à expectativa de vida `>= 15 anos` (que o aplicativo não mede).

### 2.3. `ACS_2026` (American Cancer Society)
- **Evidência encontrada na fonte (`cancer.org`, Hoffman et al. nov/2026):**
  - **Risco médio (50–69 anos):** PSA a cada **2 anos**.
  - **Alto risco (45–69 anos — homens negros ou parente de 1º grau `< 65a` ou múltiplos parentes de 1º grau):** PSA **anual (1 ano)**.
  - **Risco moderado (45–69 anos — homem não-negro com 1 parente de 1º grau `>= 65a`):** PSA a cada **2 anos**.
  - **Repetição de PSA elevado (`>= 3,0 ng/mL`):** repetir entre **2 semanas e 3 meses** antes de RM/biomarcadores/biópsia.
- **Alinhamento com o código:** **Totalmente alinhado** em `DefaultClinicalEngine.kt:1657–1677` e `GuidelineProfilesData.kt` (`confirmRepeatWindowCode = "2_WEEKS_TO_3_MONTHS"`).

### 2.4. `AUA_SUO_2026` (American Urological Association / SUO)
- **Evidência encontrada na fonte (`auajournals.org`, `nih.gov`):**
  - **Periodicidade (50–69 anos, risco médio):** intervalo regular de **2 a 4 anos**, personalizável pelo PSA basal.
  - **Repetição de PSA recém-elevado:** repetir **"em alguns meses"** (*within a few months*) antes de biomarcadores secundários, imagem ou biópsia.
  - **5-ARI:** alerta sobre supressão artificial do PSA (~50%) e risco de diagnóstico tardio se não considerado.
- **Alinhamento com o código:** **Alinhado** (`2..4` anos em `DefaultClinicalEngine.kt:1651–1656`; `confirmRepeatWindowCode = "FEW_MONTHS"`). Como *"alguns meses"* é qualitativo, **não** deve ser convertido automaticamente em uma data fixa sem confirmação do usuário/médico.

### 2.5. `NCCN_2026` (National Comprehensive Cancer Network)
- **Evidência encontrada (fontes secundárias de referência urológica; PDF oficial sob login):**
  - **Risco médio (a partir de 45 anos, DRE normal se feito):**
    - `PSA < 1,0 ng/mL`: repetir a cada **2 a 4 anos**.
    - `PSA 1,0 a 3,0 ng/mL`: repetir a cada **1 a 2 anos**.
    - `PSA > 3,0 ng/mL`: avaliação adicional (repetir PSA, biomarcadores, RMmp ou biópsia — sem prazo numérico fixo universal).
- **Alinhamento com o código:** **Alinhado** (`DefaultClinicalEngine.kt:1634–1650`; `confirmRepeatWindowCode = "CONFIRM_REPEAT"`).
- **Limitação de acesso:** PDF oficial do NCCN exige login no portal `nccn.org`.

### 2.6. `USPSTF_2018` (U.S. Preventive Services Task Force)
- **Evidência encontrada na fonte (`uspreventiveservicestaskforce.org`, *JAMA* mai/2018):**
  - **55–69 anos (Grau C):** decisão individual para rastreamento **"periódico"**. A declaração observa descritivamente que ensaios usaram intervalos de 1 a 4 anos e que intervalos menos frequentes (ex.: 2–4 anos) reduzem danos, **mas não publica um algoritmo prescritivo de periodicidade**.
  - **`>= 70 anos` (Grau D):** recomenda **contra** o rastreamento.
- **Divergência entre fonte e código (`DefaultClinicalEngine.kt:1714–1719`):**
  - O código emite `intervalMinYears = "2"`, `intervalMaxYears = "4"` (`USPSTF_GRADE_C_SHARED_DECISION`), extrapolando uma observação descritiva do texto como se fosse prazo normativo. **Não deve gerar agendamento automático.**

### 2.7. `UK_NSC_NICE_2026` (UK National Screening Committee & NICE NG12)
- **Evidência encontrada na fonte (`service.gov.uk`, `cancerresearchuk.org`, `nice.org.uk`):**
  - **UK NSC (maio/2026):** recomenda rastreamento direcionado a cada **2 anos** exclusivamente para homens de **45 a 61 anos** portadores de variante patogênica ***BRCA2* E com histórico familiar** (câncer de mama, ovário, pâncreas ou próstata). Rejeita rastreamento populacional, *BRCA1*, homens negros e histórico familiar sem *BRCA2*.
  - **NICE NG12:** aplica-se exclusivamente a pacientes **sintomáticos** (limiares etários para encaminhamento diagnóstico; não define periodicidade preventiva).
- **Divergência sutil encontrada no código (`DefaultClinicalEngine.kt:1695–1709`):**
  - O código exige apenas `germlineMutations.contains(GermlineMutation.BRCA2) && age in 45..61`, sem verificar o critério adicional de **histórico familiar** publicado na decisão final de maio/2026 do UK NSC.

### 2.8. `MS_INCA_BR` (Ministério da Saúde / INCA)
- **Evidência encontrada na fonte (`gov.br`, Nota Técnica nº 9/2023):**
  - Recomenda **contra** o rastreamento populacional de assintomáticos.
  - Se o paciente solicitar espontaneamente, orienta decisão compartilhada sobre riscos e benefícios; em sintomáticos ou alto risco, trata como investigação diagnóstica.
  - **Zero algoritmo de periodicidade.**
- **Alinhamento com o código:** **Totalmente alinhado** (`NO_ROUTINE_POPULATION_SCREENING`, sem `intervalMinYears`/`intervalMaxYears`).

### 2.9. Inibidores da 5-Alfa-Redutase (5-ARI — Finasterida / Dutasterida)
- **Evidência encontrada nas fontes (PCPT, REDUCE, `nih.gov`, `cancer.gov`):**
  - Redução média de ~50% do PSA ocorre após **6 a 12 meses** de uso contínuo, estabelecendo o **nadir**.
  - **Qualquer elevação confirmada a partir do nadir** requer avaliação urológica (mesmo que o PSA bruto esteja `< 3,0 ng/mL`).
  - **Confirmação de 1ª elevação sobre o nadir:** as fontes indicam checar adesão, afastar infecção/inflamação e repetir em **"algumas semanas"** (*a few weeks*).
- **Divergência entre documentação interna e fontes primárias:**
  - `docs/clinical/indicadores-matematicos.md` L199 menciona *"preferencialmente $\Delta_{\text{nadir}} \ge 0{,}3\text{ ng/mL}$ ou confirmação em intervalo $\ge 4$ semanas"*. Esse corte numérico exato (`4 semanas` / `0,3 ng/mL`) **não é consenso universal publicado** pelas diretrizes oficiais — é uma heurística interna da Etapa 1.
  - No código (`ClinicalMath.kt:444–450`), `RULE-PRE-003B` dispara com `>= 2` exames consecutivos pós-nadir `> nadir`, sem intervalo mínimo em dias e sem mensagem específica para a 1ª elevação isolada sobre o nadir.

### 2.10. Interferências Pré-Analíticas
- **Evidência encontrada nas fontes (`nhs.uk`, `mayoclinic.org`, `clevelandclinic.org`, `prostatecanceruk.org`):**
  - **Ejaculação:** abstinência de **pelo menos 48 horas** antes da coleta.
  - **Exercício vigoroso / ciclismo:** evitar por **48 horas** antes da coleta.
  - **ITU / Prostatite aguda ou recente:** aguardar **resolução clínica completa / término do tratamento** + **4 a 6 semanas pós-resolução**.
  - **Biópsia prostática / cistoscopia / cateterismo / cirurgia urológica:** aguardar **pelo menos 6 semanas** após o procedimento.
  - **Toque retal (DRE):** elevação após DRE simples costuma ser clinicamente desprezível, mas boa prática é coletar sangue antes do exame (massagem prostática/estímulo intenso: aguardar alguns dias).
- **Ponto crítico de contagem temporal:** Em ITU/prostatite, o marco zero da contagem de `4 a 6 semanas` é a **data de resolução clínica**, e **não** a data do exame alterado nem a data de início dos sintomas.

---

## 3. Separação Explícita: Evidência vs. Interpretação vs. Decisão

| Item | Evidência na Fonte Primária | Interpretação Técnica no Código Atual | Decisão Necessária do Proprietário |
| :--- | :--- | :--- | :--- |
| `BR_CONJUNTAS_2026` periodicidade | Individualizada (sem anos fixos comprovados; PDF integral não lido na íntegra) | Emite `2..4` e `4..8` anos | **D1:** Remover intervalos numéricos automáticos na BR e deixar qualitativo/manual? |
| `BR_CONJUNTAS_2026` repetição `4–6 sem` | Presente na doc interna (`REF-04`), não confirmada textualmente no PDF integral aberto | `repeatWindow = "4_TO_6_WEEKS"` | **D2:** Manter `4–6 semanas` como sugestão opt-in ou validar no PDF oficial antes do Bloco A.2? |
| `EAU_2026` periodicidade | `2 anos` (risco) ou `até 8 anos` (baixo risco), força *Weak* | Adiciona piso `4` em `4..8` e ramo intermediário `2..4` | **D3:** Manter apenas os 2 marcos literais da EAU ou preservar faixa aproximada como texto educativo? |
| `USPSTF_2018` periodicidade | Grau C "periódico" sem algoritmo prescritivo | Emite `2..4` anos | **D4:** Remover `2..4` anos da `USPSTF_2018` e classificá-la como sem agendamento automático? |
| `UK_NSC_NICE_2026` *BRCA2* | `45–61 anos`, a cada `2 anos`, ***BRCA2* + histórico familiar** | Checa apenas `BRCA2` + `45–61a` | **D5:** Exigir também histórico familiar conforme decisão final de maio/2026 do UK NSC? |
| 5-ARI 1ª elevação sobre nadir | Repetir em "algumas semanas" após checar adesão/infecção | Sem regra dedicada; doc cita `>= 4 sem` | **D6:** Criar orientação informativa sem prazo numérico fixo (vs. exigir intervalo mínimo em `003B`)? |
