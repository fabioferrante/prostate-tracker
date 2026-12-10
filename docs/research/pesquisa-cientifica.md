# Pesquisa Científica: Rastreamento, Detecção Precoce do Câncer de Próstata e Interpretação Longitudinal do PSA

**Projeto:** PROSTATE TRACKER  
**Data de referência da verificação:** 05/12/2026  
**Escopo clínico estrito:** Acompanhamento preventivo, rastreamento oportunístico/estruturado e investigação pré-diagnóstica do câncer de próstata por meio do Antígeno Prostático Específico (PSA) e marcadores derivados.

---

## 0. Delimitação Estrita de Escopo Clínico (Pré-Diagnóstico vs. Pós-Diagnóstico)

Este relatório e todas as regras clínicas dele derivadas aplicam-se **exclusivamente** a homens **sem diagnóstico confirmado de câncer de próstata** (rastreamento em assintomáticos, acompanhamento longitudinal preventivo e investigação inicial de elevação de PSA ou sintomas urinários inferiores — LUTS/HPB).

> **Separação Clínica Obrigatória:**  
> Os limiares, intervalos, indicadores e algoritmos descritos neste documento **NÃO se aplicam** ao seguimento de pacientes com câncer de próstata já diagnosticado, que obedecem a critérios oncológicos completamente distintos:
> - **Vigilância Ativa (câncer localizado de baixo risco):** protocolos próprios de PSA seriado, RM seriada e biópsias confirmatórias/periódicas.
> - **Pós-Prostatectomia Radical:** o PSA esperado é indetectável; a recidiva bioquímica é tipicamente definida por PSA ≥ 0,2 ng/mL confirmado (ou limiares ultrassensíveis em discussão especializada), e não pelos limiares pré-diagnósticos de 3,0 ou 4,0 ng/mL.
> - **Pós-Radioterapia Curativa:** a recidiva bioquímica segue o critério de Phoenix (*nadir* + 2,0 ng/mL), sendo esperado o fenômeno de *PSA bounce*.
> - **Doença Avançada / Metastática em Terapia Hormonal (ADT):** monitorada por resposta ao *nadir*, progressão bioquímica em resistência à castração e tempo de duplicação do PSA (PSADT).
>
> Qualquer software de apoio ao paciente ou clínico para acompanhamento preventivo deve **bloquear ou separar rigorosamente** perfis pós-diagnóstico para evitar interpretações catastróficas (por exemplo, classificar um PSA de 0,5 ng/mL pós-prostatectomia como "normal").

---

## 1. Hierarquia de Evidência — Nível 1A: Diretrizes Clínicas Nacionais (Brasil)

O cenário brasileiro até dezembro de 2026 é marcado por uma **divergência estrutural explícita** entre a política de saúde pública (Ministério da Saúde / INCA — contra o rastreamento populacional de rotina em assintomáticos) e as sociedades médicas especializadas (Diretrizes Brasileiras Conjuntas de novembro de 2026 — a favor do rastreamento individualizado estratificado por risco com decisão compartilhada).

### 1.1 Ministério da Saúde (Brasil) / CONITEC
- **Instituição:** Ministério da Saúde (MS) — Secretaria de Atenção Primária à Saúde (SAPS) / Coordenação de Atenção à Saúde do Homem (COSAH) e Comissão Nacional de Incorporação de Tecnologias no SUS (CONITEC).
- **Documentos oficiais:**
  - *Nota Técnica nº 9/2023-COSAH/CGACI/DGCI/SAPS/MS* — Recomendação sobre o não rastreamento populacional do câncer de próstata (`REF-01`).
  - *Diretrizes Diagnósticas e Terapêuticas (DDT) do Adenocarcinoma de Próstata* (Portaria SAS/MS nº 498, de 11 de maio de 2016) e processos de atualização/consulta pública da CONITEC para estruturação do *PCDT de Adenocarcinoma de Próstata* (`REF-02`).
- **Versão/Ano e Data verificada:** Nota Técnica de 2023 (vigente em dezembro de 2026); DDT de 2016 com revisões em tramitação na CONITEC para PCDT terapêutico/assistencial.
- **URL oficial:** `https://www.gov.br/saude/` e `https://www.gov.br/conitec/`
- **Nível de evidência / Força da recomendação:** Recomendação contrária ao rastreamento populacional organizado (baseada em síntese de evidências de saúde pública e revisões sistemáticas internacionais).
- **População aplicável:** Homens assintomáticos na Atenção Primária à Saúde (SUS).
- **Recomendações centrais:**
  1. **Não recomenda o rastreamento populacional (em massa)** com PSA e/ou toque retal em homens assintomáticos.
  2. Orienta o **diagnóstico precoce** (investigação ágil de homens que apresentam sinais ou sintomas urinários ou clínicos sugestivos).
  3. Se o homem assintomático demandar espontaneamente o exame, preconiza **decisão compartilhada e informada**, expondo benefícios incertos em mortalidade global versus riscos concretos de sobrediagnóstico, falsos positivos, complicações de biópsia e sequelas de sobretratamento (incontinência urinária e disfunção erétil).
- **Limitações e Divergências:** Diverge frontalmente da SBU, SBOC e das Diretrizes Brasileiras Conjuntas 2026 quanto à oferta ativa de rastreamento em assintomáticos; também não incorpora, na atenção primária do SUS, algoritmos escalonados de PSA basal e RM multiparamétrica pré-biópsia de forma universal.

### 1.2 Instituto Nacional de Câncer (INCA)
- **Instituição:** Instituto Nacional de Câncer (INCA / Ministério da Saúde).
- **Documento oficial:** *Posicionamento do INCA acerca do rastreamento do câncer de próstata* e *Diretrizes para Detecção Precoce do Câncer de Próstata* (`REF-03`).
- **Versão/Ano e Data verificada:** Posicionamento técnico reiterado anualmente até 2026, em alinhamento integral à Nota Técnica nº 9/2023 do MS.
- **URL oficial:** `https://www.gov.br/inca/`
- **Nível de evidência / Força da recomendação:** Recomendação contrária ao rastreamento populacional de rotina em assintomáticos.
- **População aplicável:** População masculina brasileira geral.
- **Recomendações centrais:** Reforça que o rastreamento populacional não demonstrou benefício líquido suficiente para justificar programas organizados em massa frente às altas taxas de sobrediagnóstico de tumores indolentes. Enfatiza a educação em saúde, a investigação de sintomas e a qualificação do acesso ao diagnóstico e tratamento oportuno.
- **Limitações e Divergências:** Alinhado ao Ministério da Saúde e ao UK NSC (população geral), mas em desacordo com as sociedades médicas brasileiras (SBU/SBOC) e com a mudança de postura da ACS (2026).

### 1.3 Diretrizes Brasileiras Conjuntas de Câncer de Próstata (2026) — SBU, SBOC, SBRT, SBP, CBR e SBMN
- **Instituições:** Força-tarefa multidisciplinar reunindo **Sociedade Brasileira de Urologia (SBU)**, **Sociedade Brasileira de Oncologia Clínica (SBOC)**, **Sociedade Brasileira de Radioterapia (SBRT)**, **Sociedade Brasileira de Patologia (SBP)**, **Colégio Brasileiro de Radiologia e Diagnóstico por Imagem (CBR)** e **Sociedade Brasileira de Medicina Nuclear (SBMN)**, com participação do Instituto Oncoguia.
- **Documento oficial:** *Diretrizes Brasileiras Conjuntas para o Tratamento e Manejo do Câncer da Próstata — Versão 2026* (`REF-04`).
- **Versão/Ano e Data verificada:** **Versão 2026 — CONFIRMADA.** Lançada oficialmente em **novembro de 2026** (divulgação nacional em 17/11/2026), representando a primeira diretriz brasileira unificada de sete entidades abrangendo tanto saúde suplementar quanto equivalência para o SUS.
- **URL oficial:** `https://sboc.org.br` e `https://portaldaurologia.org.br` (SBU)
- **Nível de evidência / Força da recomendação:** Consenso multidisciplinar nacional baseado em evidências internacionais (ensaios randomizados e diretrizes EAU/NCCN/AUA adaptadas à realidade epidemiológica brasileira).
- **População aplicável e Idade de início (com decisão compartilhada e expectativa de vida adequada):**
  - **Risco habitual (população geral assintomática):** início aos **50 anos**.
  - **Alto risco:** início aos **45 anos** para homens **negros/afrodescendentes** e homens com **histórico familiar** (especialmente parente de 1º grau diagnosticado antes dos 65 anos).
  - **Altíssimo risco genético:** início aos **40 anos** para portadores de mutações germinativas patogênicas associadas (como *BRCA1*, *BRCA2*, Síndrome de Lynch e genes relacionados em painéis hereditários como *HOXB13*).
- **Recomendações centrais de PSA e diagnóstico pré-biópsia:**
  - **Limiar de alerta:** **PSA > 3,0 ng/mL** adotado como ponto de corte operacional na atenção primária/triagem.
  - **Confirmação obrigatória:** Um PSA isolado > 3,0 ng/mL **não indica biópsia imediata**; recomenda-se **repetir a dosagem em 4 a 6 semanas** para descartar elevações transitórias.
  - **RM Multiparamétrica (RMmp) pré-biópsia:** Fortemente recomendada sempre que disponível diante de PSA persistentemente alterado, visando reduzir biópsias desnecessárias (em até ~66% em tumores indolentes na literatura citada pelo documento).
  - **Inibidores da 5-alfa-redutase (5-ARIs):** Alerta explícito de que finasterida e dutasterida reduzem o PSA em cerca de 50%, exigindo correção/ajuste cuidadoso na interpretação clínica.
  - **Critérios de interrupção:** Descontinuar ou individualizar rigorosamente quando a **expectativa de vida for < 15 anos** (ou < 10 anos segundo documentos prévios da SBU) ou **acima dos 75 anos**. Destaca que homens > 60 anos com PSA < 1,0 ng/mL ou aos 75 anos com PSA < 3,0 ng/mL têm baixíssimo risco de câncer letal, permitindo espaçamento amplo ou encerramento.
- **Limitações e Divergências:** Diverge do Ministério da Saúde/INCA quanto à recomendação ativa de rastreamento em assintomáticos. Também diverge parcialmente da AUA/SUO 2026 quanto ao toque retal (ver seção 1.4).

### 1.4 Sociedade Brasileira de Urologia (SBU) e Sociedade Brasileira de Oncologia Clínica (SBOC) — Posicionamentos Específicos
- **SBU (`REF-05`):** Além de coliderar as Diretrizes Conjuntas de novembro de 2026, a SBU mantém notas técnicas próprias (reafirmadas em campanhas do Novembro Azul) destacando que, no Brasil, parcela elevada dos diagnósticos no SUS ainda ocorre em estágios avançados (III e IV). A SBU **mantém a defesa do toque retal como exame físico complementar** de baixo custo, rápido e acessível para avaliar consistência, volume e nódulos que o PSA isolado pode não detectar — posição que **diverge** da AUA/SUO 2026 (que desenfatizou o toque retal no rastreio de assintomáticos com PSA baixo).
- **SBOC (`REF-06`):** Coliderou o esforço de unificação das Diretrizes Brasileiras Conjuntas (novembro de 2026), integrando recomendações de aconselhamento e testagem genética germinativa (*BRCA1/2*, Lynch, *HOXB13*) e equidade assistencial entre SUS e saúde suplementar.

### 1.5 Colégio Brasileiro de Radiologia (CBR) e PI-RADS v2.1
- **Instituição:** Colégio Brasileiro de Radiologia e Diagnóstico por Imagem (CBR), em alinhamento com o Comitê Diretor PI-RADS (ACR / ESUR / AdMeTech).
- **Documento oficial:** *PI-RADS v2.1: Prostate Imaging – Reporting and Data System* (Turkbey et al., *European Urology*, 2019; adotado pelo CBR e incorporado às Diretrizes Brasileiras Conjuntas 2026) (`REF-07`).
- **Versão/Ano e Data verificada:** PI-RADS v2.1 (publicado em março/setembro de 2019; permanece a versão padrão vigente em dezembro de 2026).
- **DOI:** `10.1016/j.eururo.2019.02.033`
- **Recomendações centrais:**
  - Padroniza aquisição e laudo de RM multiparamétrica da próstata em escala de 1 a 5 (1–2: muito baixa/baixa probabilidade de câncer clinicamente significativo; 3: equívoco/zona cinzenta; 4–5: alta/muito alta probabilidade).
  - Padroniza a medição do volume prostático pela fórmula do elipsoide ($\text{Largura} \times \text{Altura} \times \text{Comprimento} \times 0{,}52$) na RM, base obrigatória para cálculo confiável da **densidade do PSA (PSAD)**.
  - Recomenda integração da categoria PI-RADS com a PSAD (limiares 0,10 / 0,15 / 0,20 ng/mL/cm³) para decidir sobre biópsia, especialmente em casos PI-RADS 1–2 (evitar biópsia se PSAD < 0,15–0,20) e PI-RADS 3 (evitar biópsia se PSAD < 0,10; considerar fortemente se ≥ 0,15; indicar se > 0,20).

---

## 2. Hierarquia de Evidência — Nível 1B: Diretrizes Clínicas Internacionais

### 2.1 European Association of Urology (EAU)
- **Instituição:** European Association of Urology (EAU), em conjunto com EANM, ESTRO, ESUR, ISUP e SIOG.
- **Documento oficial:** *EAU-EANM-ESTRO-ESUR-ISUP-SIOG Guidelines on Prostate Cancer* (`REF-08`).
- **Versão/Ano e Data verificada:** **Edição 2026** (atualização anual contínua publicada em 2025/2026 no portal oficial).
- **URL oficial:** `https://uroweb.org/guidelines/prostate-cancer`
- **Nível de evidência / Força da recomendação:** Sistema GRADE adaptado (recomendações classificadas em *Strong* e *Weak*).
- **População aplicável:** Homens bem informados, com **expectativa de vida ≥ 15 anos** (*Strong*), em estratégia individualizada adaptada ao risco:
  - **≥ 50 anos:** risco padrão.
  - **≥ 45 anos:** histórico familiar de câncer de próstata (especialmente diagnóstico jovem) ou homens de **ancestralidade africana**.
  - **≥ 40 anos:** portadores de mutação germinativa em ***BRCA2***.
- **Recomendações centrais:**
  - **Intervalos adaptados ao PSA basal (*Weak*):** repetir a cada **2 anos** para homens inicialmente em risco (**PSA > 1,0 ng/mL aos 40 anos** ou **PSA > 2,0 ng/mL aos 60 anos**); adiar o seguimento por **até 8 anos** para homens abaixo desses limiares.
  - **Repetição do PSA (*Weak*):** em homens assintomáticos com PSA entre **3 e 10 ng/mL** e toque retal normal, **repetir o PSA** antes de prosseguir para investigação adicional.
  - **Estratificação pré-biópsia (*Strong*):** para PSA persistentemente elevado (3–20 ng/mL), utilizar calculadoras de risco calibradas, **RM multiparamétrica** ou biomarcadores adicionais antes de indicar biópsia. **RMmp antes da biópsia** é fortemente recomendada para reduzir sobrediagnóstico.
  - **Alinhamento europeu:** Suporta a transição de rastreio oportunístico para programas organizados baseados em risco (Recomendação do Conselho da UE e consórcio **PRAISE-U**: PSA → calculadora de risco/PSAD → RM → biópsia seletiva).
- **Limitações e Divergências:** Adota exigência mais rigorosa de expectativa de vida (**≥ 15 anos**, frente aos ≥ 10 anos da NCCN/SBU tradicional) e intervalos mais longos para PSA basal muito baixo (até 8 anos, versus 2–4 anos na NCCN/AUA).

### 2.2 American Urological Association / Society of Urologic Oncology (AUA/SUO)
- **Instituição:** American Urological Association (AUA) e Society of Urologic Oncology (SUO).
- **Documento oficial:** *Early Detection of Prostate Cancer: AUA/SUO Guideline (2023, Amended 2026)* — artigo de atualização: Lin DW, Carlsson S, Filson CP, et al., *Updates to Early Detection of Prostate Cancer: AUA/SUO Guideline (2026)*, *The Journal of Urology* (`REF-09`).
- **Versão/Ano e Data verificada:** Diretriz base **2023**, **Emenda 2026** publicada online em **fevereiro de 2026** (edição impressa de maio de 2026; revisão de literatura nov/2022–dez/2024).
- **URL oficial / DOI:** `https://www.auanet.org/guidelines-and-quality/guidelines/early-detection-of-prostate-cancer` | DOI: `10.1097/JU.0000000000004995`
- **Nível de evidência / Força da recomendação:** Classificação AUA (Forte / Moderada / Condicional / Princípio Clínico / Opinião de Especialista; Evidência Grau A, B ou C).
- **População aplicável:**
  - **Risco padrão:** oferecer rastreio regular entre **50 e 69 anos** (decisão compartilhada); início de PSA basal pode ser oferecido entre **45 e 50 anos**.
  - **Alto risco:** iniciar entre **40 e 45 anos** para homens **negros**, homens com **histórico familiar forte**, portadores de **mutações germinativas** e — novidade formal da emenda 2026 — indivíduos com **altos escores de risco poligênico (PRS)**.
- **Recomendações centrais:**
  - **Intervalo de rastreamento:** a cada **2 a 4 anos** (personalizável conforme PSA basal e preferência do paciente).
  - **Repetição obrigatória do PSA:** diante de PSA recém-elevado, **repetir o PSA** antes de solicitar biomarcadores secundários, RM ou biópsia.
  - **Toque retal (DRE):** a emenda 2026 **desenfatiza explicitamente o DRE** como ferramenta de rastreamento isolada em homens assintomáticos com PSA baixo, reconhecendo-o como barreira à adesão; mantém seu papel na avaliação diagnóstica de sintomáticos.
  - **5-ARIs:** adiciona alertas explícitos sobre supressão do PSA por finasterida/dutasterida e o risco de atraso diagnóstico e maior mortalidade quando não ajustado.
  - **RMmp pré-biópsia:** mantém redação mais cautelosa que a EAU — clínicos **"podem" (*may*)** usar RMmp antes da biópsia inicial (Evidência Grau A), citando desafios reais de padronização de qualidade e interpretação radiológica na prática comunitária.
  - **PSAV e PSAD:** reconhece as limitações da velocidade do PSA (PSAV) isolada; integra PSAD e calculadoras multivariáveis (ex.: PCPT) na decisão compartilhada pré-biópsia.
- **Limitações e Divergências:** Diverge da EAU/Diretrizes Brasileiras 2026 na força da recomendação de RMmp pré-biópsia (*may* vs. *strong*) e diverge da SBU/NCCN quanto à desenfatização do toque retal no rastreio inicial.

### 2.3 American Cancer Society (ACS)
- **Instituição:** American Cancer Society (ACS).
- **Documento oficial:** *American Cancer Society guideline for the early detection of prostate cancer, 2026* — Hoffman RM, Wolf AM, Etzioni RD, et al., *CA: A Cancer Journal for Clinicians* (`REF-10`).
- **Versão/Ano e Data verificada:** **Versão 2026 — CONFIRMADA.** Publicada em **12 de novembro de 2026** (primeira grande atualização da ACS desde 2010).
- **URL oficial / DOI:** `https://www.cancer.org` | DOI: `10.3322/caac.70112`
- **Nível de evidência / Força da recomendação:** Recomendações qualificadas/fortes baseadas em revisão sistemática atualizada incluindo o seguimento de longo prazo do ERSPC (23 anos) e ensaios modernos com RMmp.
- **População aplicável e Recomendações centrais (mudança histórica de paradigma):**
  - **Risco habitual (50–69 anos):** abandona o modelo puramente passivo de "converse com seu médico" de 2010 e passa a **recomendar proativamente rastreamento regular com PSA a cada 2 anos**.
  - **Alto risco (≥ 45 anos):** recomenda **rastreamento anual a partir dos 45 anos** para homens **negros** e para homens não negros com **histórico familiar forte** (parente de 1º grau diagnosticado < 65 anos ou múltiplos parentes de 1º grau). Para homens com apenas 1 parente de 1º grau diagnosticado ≥ 65 anos, recomenda **a cada 2 anos a partir dos 45 anos**.
  - **Idosos:** entre **70 e 74 anos**, decisão **individualizada** baseada em saúde e expectativa de vida; **≥ 75 anos**, rastreamento geralmente **não recomendado**.
  - **Limiar de PSA e confirmação:** reduz o limiar padrão de PSA elevado para **3,0 ng/mL** (45–69 anos), recomendando **repetição em 2 semanas a 3 meses** para confirmar elevação antes de exames secundários (biomarcadores reflexos e RMmp).
- **Limitações e Divergências:** Representa a postura mais proativa entre as grandes entidades norte-americanas até dezembro de 2026, criando contraste acentuado com a USPSTF (2018, Grau C), o Ministério da Saúde/INCA e o UK NSC.

### 2.4 National Comprehensive Cancer Network (NCCN)
- **Instituição:** National Comprehensive Cancer Network (NCCN).
- **Documento oficial:** *NCCN Clinical Practice Guidelines in Oncology: Prostate Cancer Early Detection* (`REF-11`).
- **Versão/Ano e Data verificada:** **Versão 1.2026** (publicada no final de novembro de 2025) e **Versão 2.2026** (atualização vigente em 2026).
- **URL oficial:** `https://www.nccn.org/guidelines/guidelines-detail?category=2&id=1460`
- **Nível de evidência / Força da recomendação:** Categorias NCCN (predominantemente Categoria 2A — consenso uniforme baseado em evidência de menor nível/clínica).
- **População aplicável:**
  - **Risco padrão:** iniciar discussão e PSA basal aos **45 anos** (até 75 anos, se expectativa de vida adequada).
  - **Alto risco:** iniciar aos **40 anos** para homens **negros/afrodescendentes**, portadores de mutações germinativas (*BRCA1/2*, *HOXB13*, Síndrome de Lynch) e histórico familiar suspeito/forte.
- **Recomendações centrais:**
  - **Intervalos estratificados por PSA basal (45–75 anos, DRE normal se realizado):**
    - **PSA < 1,0 ng/mL:** repetir em **2 a 4 anos**.
    - **PSA 1,0–3,0 ng/mL:** repetir em **1 a 2 anos**.
    - **PSA > 3,0 ng/mL** (e/ou DRE muito suspeito): repetir PSA e avaliar indicação de testes secundários (biomarcadores séricos/urinários como %fPSA, phi, 4Kscore; PSAD) e **RMmp** antes da biópsia.
  - **Acima de 75 anos:** apenas em homens muito selecionados e saudáveis (sem comorbidades limitantes), com limiar de ação mais elevado (frequentemente ≥ 4,0 ng/mL) e interrupção se PSA < 3,0 ng/mL.
- **Limitações e Divergências:** Inicia o rastreio de risco padrão mais cedo (**45 anos**) que EAU, ACS e Diretrizes Brasileiras 2026 (50 anos), e adota intervalos mais frequentes (1–2 anos para PSA 1–3 ng/mL) que a EAU.

### 2.5 National Institute for Health and Care Excellence (NICE) & UK National Screening Committee (UK NSC)
- **Instituições:** NICE (Inglaterra/País de Gales) e UK NSC (Comitê Nacional de Rastreamento do Reino Unido).
- **Documentos oficiais:**
  - *NICE Guideline NG12 — Suspected cancer: recognition and referral* (limiares etários de encaminhamento em atenção primária) (`REF-12`).
  - *NICE Guideline NG131 — Prostate cancer: diagnosis and management* (uso de RMmp pré-biópsia) (`REF-13`).
  - *UK NSC Prostate Cancer Screening Recommendation Review (2026)* (`REF-14`).
- **Versão/Ano e Data verificada:** NICE NG12/NG131 vigentes (atualizações contínuas até 2026); **UK NSC atualizou sua posição no início de 2026**.
- **URL oficial:** `https://www.nice.org.uk/guidance/ng12`, `https://www.nice.org.uk/guidance/ng131` e `https://view-health-screening-recommendations.service.gov.uk/prostate-cancer/`
- **População aplicável e Recomendações centrais:**
  - **Separação crucial:** NICE NG12/NG131 **não são diretrizes de rastreamento populacional**, mas sim de **avaliação diagnóstica em pacientes sintomáticos** (LUTS, disfunção erétil, hematúria visível) ou com suspeita clínica.
  - **Limiares etários NICE NG12 (encaminhamento urgente em sintomáticos):**
    - < 40 anos: julgamento clínico
    - 40–49 anos: **> 2,5 µg/L** (ng/mL)
    - 50–59 anos: **> 3,5 µg/L**
    - 60–69 anos: **> 4,5 µg/L**
    - 70–79 anos: **> 6,5 µg/L**
    - > 79 anos: julgamento clínico
  - **NICE NG131:** recomenda **RMmp como exame de primeira linha antes da biópsia** para pacientes encaminhados com suspeita de câncer localizado.
  - **UK NSC (Atualização 2026):**
    - **População geral:** mantém **rejeição** ao rastreamento populacional (e também não recomendou rastreio universal apenas por histórico familiar genérico ou para homens negros, aguardando resultados do ensaio clínico britânico **TRANSFORM**).
    - **Novo programa direcionado (2026):** pela primeira vez, recomendou um **programa nacional direcionado de PSA a cada 2 anos para homens de 45 a 61 anos portadores de variante patogênica em *BRCA2*** com histórico familiar relevante (mama, ovário, pâncreas ou próstata).
- **Limitações e Divergências:** O Reino Unido mantém a postura mais restritiva entre as economias desenvolvidas para rastreamento populacional, divergindo fortemente de ACS 2026, AUA/SUO 2026, NCCN 2026 e EAU 2026, embora tenha aberto a primeira exceção formal para *BRCA2* em 2026.

### 2.6 U.S. Preventive Services Task Force (USPSTF)
- **Instituição:** U.S. Preventive Services Task Force (USPSTF).
- **Documento oficial:** *Screening for Prostate Cancer: US Preventive Services Task Force Recommendation Statement* (JAMA, 2018) e *Draft Research Plan* (2023) (`REF-15`).
- **Versão/Ano e Data verificada:** **Recomendação oficial vigente: maio de 2018.** Ciclo de atualização iniciado em outubro–novembro de 2023 (*Draft Research Plan*), porém **ainda em andamento** — nenhuma nova recomendação preliminar (*Draft Recommendation*) ou final foi publicada até 05/12/2026.
- **URL oficial / DOI:** `https://www.uspreventiveservicestaskforce.org/uspstf/recommendation/prostate-cancer-screening` | DOI: `10.1001/jama.2018.3710`
- **Nível de evidência / Força da recomendação:**
  - **55 a 69 anos — Grau C:** decisão individualizada e compartilhada sobre rastreamento periódico com PSA.
  - **≥ 70 anos — Grau D:** recomenda **contra** o rastreamento de rotina baseado em PSA.
- **População aplicável:** Homens assintomáticos nos EUA (reconhece maior risco em homens negros e com histórico familiar, mas em 2018 não estabeleceu algoritmos separados).
- **Limitações e Divergências:** A recomendação de 2018 precede a consolidação da RMmp pré-biópsia (PRECISION, Göteborg-2, STHLM3-MRI), o aumento massivo da vigilância ativa e o seguimento de 23 anos do ERSPC (2025), motivos centrais pelos quais a ACS (nov/2026) e a AUA/SUO (2026) divergiram da cautela da USPSTF.

---

## 3. Hierarquia de Evidência — Nível 2: Revisões Sistemáticas e Ensaios Clínicos Pivotais

### 3.1 Revisão Sistemática Cochrane (Ilic et al.)
- **Referência:** Ilic D, Neuberger MM, Djulbegovic M, Dahm P. *Screening for prostate cancer*. Cochrane Database of Systematic Reviews, 2013 (`CD004720`) e revisão sistemática associada no *BMJ* (2018) (`REF-16`).
- **Achados principais:** Na metanálise de 5 ensaios clínicos randomizados (incluindo ERSPC e PLCO), o rastreamento com PSA **não demonstrou redução estatisticamente significativa na mortalidade específica por câncer de próstata** na análise agrupada heterogênea (RR ~0,95–1,00 dependendo do modelo) nem na mortalidade global, enquanto aumentou substancialmente a incidência de câncer localizado (sobrediagnóstico) e danos de biópsia/tratamento.
- **Limitação metodológica crítica:** O agrupamento estatístico sofreu forte diluição pela inclusão do ensaio **PLCO**, cuja contaminação maciça do braço controle inviabilizou a comparação "rastreamento vs. não rastreamento". Além disso, os dados agrupados são majoritariamente da era **pré-RM multiparamétrica**.

### 3.2 ERSPC — European Randomized Study of Screening for Prostate Cancer (Seguimentos de 16, 21 e 23 anos)
- **Referências:**
  - **23 anos (marco definitivo):** Roobol MJ et al., *European Study of Prostate Cancer Screening — 23-Year Follow-up*, *N Engl J Med*, final de 2025, DOI: `10.1056/NEJMoa2503223` (`REF-17`).
  - **21 anos (Seção Rotterdam):** *European Urology*, 2023 (`REF-18`).
  - **16 anos (multicêntrico):** Hugosson J et al., *European Urology*, 2019 (`REF-19`).
- **Desenho:** 162.236 homens na faixa etária central (55–69 anos) em 8 países europeus; PSA a cada 2–4 anos (corte típico 3,0 ng/mL).
- **Resultados quantitativos (Seguimento de 23 anos, NEJM 2025):**
  - **Redução da mortalidade específica por câncer de próstata:** **13% menor** no braço rastreado (RR = **0,87**; IC 95%: 0,80–0,95).
  - **Redução de risco absoluto (ARR):** **0,22%** (IC 95%: 0,10–0,34).
  - **NNI (Número Necessário para Convidar para evitar 1 óbito):** caiu de 628 (16 anos) para **456** (23 anos).
  - **NND (Número Necessário para Diagnosticar para evitar 1 óbito):** caiu de 18 (16 anos) para **12** (23 anos).
  - **Incidência cumulativa / sobrediagnóstico:** permaneceu 30% maior no braço rastreado (RR = 1,30; IC 95%: 1,26–1,33), porém a relação benefício/dano melhorou consistentemente com o tempo de seguimento.
  - *(Na coorte de Rotterdam em 21 anos: redução de 27% na mortalidade específica [RR 0,73] e 33% em doença metastática [RR 0,67]; NNI = 246, NND = 14).*

### 3.3 PLCO e CAP (Seguimento de 15 anos)
- **PLCO (EUA, Andriole/Pinsky et al., `REF-20`):** Não mostrou diferença na mortalidade específica entre o braço de rastreamento organizado e o controle. Entretanto, análises posteriores comprovaram **contaminação superior a 80%** no braço controle (homens realizando PSA oportunístico fora do protocolo), transformando o estudo em uma comparação entre "rastreamento organizado" e "rastreamento oportunístico", e não contra ausência de rastreio.
- **CAP (Reino Unido — Martin RM et al., *JAMA*, maio de 2024, `REF-21`):** Ensaio randomizado por conglomerados com > 400.000 homens avaliando um **único convite** de PSA (baixa intensidade). Aos 10 anos não houve efeito; na atualização de **15 anos (2024)** houve redução estatisticamente significativa, porém **clinicamente muito pequena**, na mortalidade específica (**RR = 0,92**; IC 95%: 0,85–0,99; *p* = 0,03; redução absoluta < 1 óbito por 1.000 homens convidados), às custas de maior detecção de tumores de baixo grau (Gleason ≤ 6). Confirma que **uma única dosagem isolada de PSA** tem impacto absoluto mínimo.

### 3.4 A Revolução da RM Pré-Biópsia: PROMIS, PRECISION, STHLM3-MRI, Göteborg-2 e PROBASE
Estes cinco ensaios transformaram todas as diretrizes modernas (2023–2026) ao atacar o principal defeito do rastreamento clássico com PSA (o sobrediagnóstico de tumores ISUP Grau 1):
- **PROMIS (*The Lancet*, 2017, Ahmed et al., `REF-22`):** Estudo de validação nível 1 provando que a RMmp tem sensibilidade muito superior à biópsia sistemática guiada por ultrassom transretal (TRUS) para câncer clinicamente significativo (csPCa), permitindo evitar ~27% das biópsias iniciais com segurança.
- **PRECISION (*NEJM*, 2018, Kasivisvanathan et al., `REF-23`):** Ensaio multicêntrico randomizado demonstrando superioridade da via RMmp + biópsia alvo sobre biópsia sistemática padrão (mais detecção de csPCa e menos detecção de tumores clinicamente insignificantes).
- **STHLM3-MRI (*NEJM*, 2021, Eklund et al., `REF-24`):** Ensaio populacional sueco (50–74 anos) provando que a via guiada por RM (associada ao teste Stockholm3 ou PSA) **reduz pela metade o sobrediagnóstico** e diminui biópsias desnecessárias mantendo não inferioridade para csPCa.
- **Göteborg-2 (*NEJM*, 2022 DOI: `10.1056/NEJMoa2209454` e resultados de 4 anos no *NEJM*, 2024 DOI: `10.1056/NEJMoa2406050`, Hugosson et al., `REF-25`):** Demonstrou que, em homens com PSA ≥ 3,0 ng/mL, realizar RM e **omitir biópsias sistemáticas** (fazendo apenas biópsia direcionada quando a RM é positiva) reduz drasticamente o diagnóstico de tumores indolentes (ISUP Grau 1) em mais de 50%, sem comprometer de forma relevante a detecção de tumores clinicamente significativos.
- **PROBASE (Alemanha, 2023–2024, `REF-26`):** Ensaio prospectivo randomizado avaliando rastreamento adaptado ao risco iniciado com **PSA basal aos 45 anos vs. 50 anos** combinado com RMmp seletiva; evidenciou baixíssima prevalência de câncer agressivo aos 45 anos em homens de risco padrão e destacou o impacto da qualidade/experiência do radiologista na taxa de positividade da RM.

---

## 4. Evidências sobre Indicadores Derivados do PSA e Fatores de Interferência

### 4.1 Relação PSA Livre / PSA Total (%fPSA)
- **Base científica (`REF-27`):** O PSA circula no sangue ligado a proteínas (principalmente alfa-1-antiquimotripsina) ou na forma livre. No câncer de próstata, há maior proporção de PSA ligado e, portanto, **menor %fPSA** em comparação à Hiperplasia Prostática Benigna (HPB).
- **Faixa de utilidade clínica:** Primariamente na "zona cinzenta" do PSA total entre **4,0 e 10,0 ng/mL** (ou 2,5–10 ng/mL em alguns protocolos) com toque retal normal.
- **Limiares usuais e limitações:** Não existe ponto de corte universal consensual; valores **< 10–15%** aumentam a probabilidade de câncer, enquanto **> 25%** favorecem HPB benigna. **Limitações críticas:**
  1. **Instabilidade pré-analítica severa:** o PSA livre degrada rapidamente *in vitro* se o soro não for separado e refrigerado/processado em poucas horas, gerando resultados falsamente baixos.
  2. **Confusão por volume prostático e inflamação:** próstatas grandes (HPB) e prostatite alteram a razão.
  3. **Substituição progressiva:** nas diretrizes 2026 (EAU, AUA/SUO, NCCN), %fPSA isolado tem sido progressivamente superado ou incorporado em painéis multivariáveis (4Kscore, phi, Stockholm3) e RMmp.

### 4.2 Velocidade do PSA (PSAV — ng/mL/ano)
- **Evidência seminal — Vickers et al. (*JNCI*, 2011, `REF-27`):** Avaliação empírica rigorosa das diretrizes de PSAV na detecção precoce demonstrou que adicionar a PSAV a modelos multivariáveis contendo PSA total, idade, DRE e histórico familiar produziu ganho **clinicamente desprezível na AUC (de 0,702 para 0,709)**, com desempenho ainda pior para tumores de alto grau (Gleason ≥ 7), enquanto dispararia **biópsias desnecessárias em ~1 a cada 7 homens** quando usada como critério isolado.
- **Razões estatísticas e biológicas da fragilidade:** Como a PSAV subtrai duas ou mais medições seriadas, ela amplifica a variação biológica intra-individual (~15–20%), flutuações inflamatórias transitórias e diferenças inter-ensaio. No estudo de Eastham et al. (*JAMA*, 2003, `REF-31`), **56% dos homens com PSAV > 0,75 ng/mL/ano normalizaram espontaneamente** no seguimento.
- **Posição das diretrizes 2026 (AUA/SUO, EAU, NCCN):** **Nenhuma grande diretriz moderna recomenda biópsia baseada exclusivamente em PSAV quando o PSA total é baixo/normal.** A tendência longitudinal serve apenas como **sinal contextual complementar** (exigindo no mínimo 3 medições ao longo de ≥ 18–24 meses, preferencialmente no mesmo laboratório/ensaio) para motivar reavaliação clínica, nunca como gatilho isolado de biópsia.

### 4.3 Densidade do PSA (PSAD — ng/mL/cm³) e Integração com PI-RADS v2.1
- **Definição:** $\text{PSAD} = \frac{\text{PSA Total (ng/mL)}}{\text{Volume Prostático (cm}^3\text{ ou mL)}}$, preferencialmente com volume medido por RM multiparamétrica (fórmula do elipsoide: $L \times A \times C \times 0{,}52$) (`REF-07`, `REF-08`).
- **Limiares validados na literatura e diretrizes EAU/CBR:**
  - **< 0,10 ng/mL/cm³:** muito baixo risco de csPCa (sugere HPB).
  - **0,10 – 0,15 ng/mL/cm³:** risco intermediário-baixo.
  - **0,15 – 0,20 ng/mL/cm³:** ponto de corte clássico (0,15) de risco intermediário-alto.
  - **> 0,20 ng/mL/cm³:** alto risco — produção desproporcional de PSA para o tamanho glandular.
- **Matriz PI-RADS v2.1 × PSAD (adotada por EAU e CBR):**
  - **PI-RADS 1–2:** evitar biópsia se PSAD < 0,15 (e frequentemente < 0,20); considerar biópsia/investigação se PSAD > 0,20.
  - **PI-RADS 3 (zona cinzenta):** evitar biópsia (acompanhamento) se PSAD < 0,10; considerar se 0,10–0,15; **considerar fortemente se 0,15–0,20**; **indicar biópsia se > 0,20**.
  - **PI-RADS 4–5:** indicar biópsia independentemente da PSAD.

### 4.4 Inibidores da 5-Alfa-Redutase (5-ARIs: Finasterida e Dutasterida)
- **Evidência pivotal:** Ensaios **PCPT** (*NEJM*, 2003/2013 — finasterida 5 mg) e **REDUCE** (*NEJM*, 2010 — dutasterida 0,5 mg) (`REF-28`, `REF-29`), além do estudo de coorte populacional de **Sarkar et al. (*JAMA Internal Medicine*, 2019)** com > 80.000 pacientes (`REF-30`).
- **Mecanismo:** Os 5-ARIs inibem a conversão de testosterona em di-hidrotestosterona (DHT), reduzindo o volume prostático e diminuindo o PSA sérico em **~50% em média após 6 a 12 meses** de uso contínuo (inclusive em doses menores como finasterida 1 mg para alopecia androgenética, embora com magnitude mais variável).
- **Por que a "regra de dobrar o PSA" (×2) é uma aproximação imprecisa após 6–12 meses:**
  1. **Alta variabilidade interindividual:** a queda de 50% é uma média populacional; em indivíduos específicos a redução pode variar de < 20% a > 70%.
  2. **Dependência do tempo de uso e do *nadir*:** antes de 6 meses o *nadir* ainda não foi atingido; após anos de uso (como observado no PCPT), o fator de correção médio tende a aumentar além de 2,0 (chegando a ~2,3–2,5 após anos) em função do crescimento contínuo ou comportamento diferencial de tumores.
  3. **Critério clínico mais sensível:** Além da estimativa aproximada de dobrar o valor para comparação com limiares usuais, a conduta mais segura na prática urológica (enfatizada na AUA/SUO 2026) é **estabelecer um novo PSA basal (*nadir*) após 6 meses de uso contínuo** e encarar **qualquer elevação confirmada a partir do *nadir*** (mesmo dentro da faixa dita "normal" não ajustada) como sinal de alerta máximo para investigação.
- **Impacto na mortalidade (Sarkar et al., 2019):** A falha médica em reconhecer o uso de 5-ARIs e ajustar a interpretação do PSA associou-se a **atraso diagnóstico significativo**, apresentação em estágio mais avançado/grau mais alto e **aumento da mortalidade específica por câncer de próstata**.

### 4.5 Fatores de Interferência Pré-Analíticos, Biológicos e Analíticos
1. **Fatores clínicos/mecânicos transitórios (`REF-32`):**
   - **Prostatite aguda/crônica e Infecção do Trato Urinário (ITU):** causam elevações maciças e prolongadas por ruptura da barreira epitelial e aumento da permeabilidade vascular; exigem tratamento adequado e repetição do PSA após resolução completa (tipicamente 4 a 6 semanas).
   - **Retenção urinária aguda / cateterismo vesical:** elevação aguda expressiva; aguardar resolução e intervalo de semanas antes de dosar.
   - **Biópsia prostática, cistoscopia ou cirurgia uretral/prostática:** trauma tecidual intenso; aguardar **pelo menos 6 semanas** (mínimo 4–6 semanas) para nova dosagem confiável.
   - **Ejaculação recente:** pode elevar transitoriamente o PSA total e livre; recomenda-se abstinência sexual de **24 a 48 horas** antes da coleta.
   - **Ciclismo intenso / exercício vigoroso:** microtrauma perineal ou congestão pélvica pode elevar transitoriamente o PSA em parte dos homens; recomenda-se evitar ciclismo vigoroso nas **48 horas** prévias.
   - **Toque retal (DRE):** elevação estatística **clinicamente desprezível** na maioria dos estudos; ainda assim, a boa prática laboratorial preconiza coletar o sangue **antes** do DRE ou aguardar alguns dias se houver massagem prostática.
2. **Variação biológica intra-individual ($CV_I$ e $RCV$):**
   - O PSA flutua naturalmente em torno de um ponto de equilíbrio homeostático (**$CV_I$ tipicamente ~15–20%**, gerando um Valor de Mudança de Referência — *RCV* — frequentemente acima de 40–50% para que uma variação entre duas coletas seja estatisticamente distinguível de ruído biológico/analítico).
   - No estudo clássico de **Eastham et al. (*JAMA*, 2003, `REF-31`)**, **44%** dos homens com PSA > 4,0 ng/mL e **31%** com PSA > 2,5 ng/mL **retornaram espontaneamente ao normal** em dosagens subsequentes sem qualquer intervenção. Isso fundamenta a regra unânime das diretrizes 2026: **nunca indicar biópsia com base em um único PSA elevado isolado**.
3. **Variação inter-ensaio e calibração (WHO 96/670 vs. Hybritech, `REF-33`):**
   - Ensaios calibrados pelo padrão internacional **WHO 96/670** (PSA total) / **WHO 96/668** (PSA livre) produzem resultados **aproximadamente 15% a 25% menores** (~20% em média) do que ensaios calibrados pelo padrão histórico **Hybritech Tandem-R** (ex.: um valor de ~4,0 ng/mL em Hybritech corresponde a ~3,0–3,2 ng/mL em WHO 96/670).
   - **Implicação crítica para acompanhamento longitudinal:** Os resultados de diferentes laboratórios/métodos **NÃO são intercambiáveis**. Alterações aparentes de 20% em uma série histórica podem ser puramente artefato de mudança de laboratório ou kit analítico. O registro longitudinal deve armazenar **método analítico, padrão de calibração (quando informado no laudo) e laboratório**, sinalizando qualquer troca de plataforma.
