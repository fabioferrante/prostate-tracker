# A1-04 — Decisões Pendentes que Exigem Aprovação do Proprietário

**Projeto:** Prostate Tracker  
**Etapa:** Bloco A.1 — Priorização e Validação das Recomendações Clínicas (READ-ONLY)  
**Regra:** Nenhuma das decisões abaixo foi aplicada no código. Todas exigem aprovação explícita do proprietário antes do **Bloco A.2**.

---

## Decisão D1 — Periodicidade da Diretriz `BR_CONJUNTAS_2026`

- **Contexto:** A documentação científica (`docs/clinical/regras-clinicas.md` L522–547) descreve periodicidade **individualizada** (destacando espaçamento amplo se `> 60 anos` e `PSA < 1,0 ng/mL`, sem anos fixos). O código atual (`DefaultClinicalEngine.kt:1678–1694`) emite `2..4` anos e `4..8` anos como aproximações operacionais. O PDF integral da Versão 1.2026 não pôde ser inspecionado página a página via web aberta.
- **Alternativas:**
  - **Opção A (Recomendada):** Remover `intervalMinYears`/`intervalMaxYears` de `BR_CONJUNTAS_2026` no motor (deixando recomendação **qualitativa individualizada** + aviso de espaçamento amplo se `> 60a` e `< 1,0`) e permitir que o usuário registre manualmente o intervalo combinado com seu urologista.
  - **Opção B:** Validar o PDF oficial integral das Diretrizes Brasileiras Conjuntas 1.2026 (fornecido pelo proprietário) antes do Bloco A.2; manter intervalos numéricos **somente** se constarem literalmente no texto oficial.
  - **Opção C (Não recomendada):** Manter `2..4` / `4..8` anos como estão no código atual. *Consequência:* viola a diretriz do projeto de não inventar prazos sem fonte verificável e cria falso consenso com AUA/EAU.

---

## Decisão D2 — Prazo de Repetição Confirmatória (`4 a 6 semanas`) em `BR_CONJUNTAS_2026` (`RULE-ABS-001`)

- **Contexto:** `RULE-ABS-001` no código (`GuidelineProfilesData.kt`) usa `confirmRepeatWindowCode = "4_TO_6_WEEKS"` para `BR_CONJUNTAS_2026`. Esse prazo consta na documentação da Etapa 1, mas não pôde ser confirmado literalmente no PDF integral via busca web aberta.
- **Alternativas:**
  - **Opção A (Recomendada):** Manter `"4_TO_6_WEEKS"` provisoriamente **apenas como sugestão opt-in** (nunca agendamento automático) e condicioná-lo à confirmação no PDF oficial da Versão 1.2026 antes de liberar para terceiros.
  - **Opção B:** Tratar `BR_CONJUNTAS_2026` em `RULE-ABS-001` como qualitativo ("repetir para confirmar conforme orientação médica", igual à `EAU_2026`) até confirmação literal no PDF oficial.

---

## Decisão D3 — Faixas Aproximadas da `EAU_2026` (`computeGuidelineInterval`)

- **Contexto:** A fonte oficial da EAU (`uroweb.org`) publica (força *Weak*): **`2 anos`** para homens inicialmente em risco (`PSA > 1,0` aos 40a ou `> 2,0` aos 60a) e **`até 8 anos`** para homens sem risco. O código atual (`DefaultClinicalEngine.kt:1610–1633`) adiciona um piso fixo de `4` anos (`4..8`) e um ramo intermediário `2..4` anos não publicado textualmente pela EAU.
- **Alternativas:**
  - **Opção A (Recomendada):** Ajustar o contrato temporal da `EAU_2026` para refletir literalmente a fonte: `2 anos` (`exact = 2`) nos critérios de risco, `até 8 anos` (`max = 8`, sem piso artificial) nos critérios de baixo risco, e **sem prazo numérico** (individualizado com médico) nos casos intermediários não cobertos pelos dois marcos da EAU.
  - **Opção B:** Manter `2..4` e `4..8` apenas como texto educativo na UI, mas **bloquear** sugestão de data automática nos ramos aproximados.

---

## Decisão D4 — Remoção de Intervalo Numérico em `USPSTF_2018`

- **Contexto:** A `USPSTF_2018` (*JAMA*, mai/2018) recomenda decisão individual para rastreamento "periódico" (Grau C, 55–69a) sem algoritmo prescritivo de anos, mas o código (`DefaultClinicalEngine.kt:1714–1719`) emite `2..4` anos.
- **Alternativas:**
  - **Opção A (Recomendada):** Remover `intervalMinYears`/`intervalMaxYears` da `USPSTF_2018` (alinhando-a à fonte primária como acompanhamento periódico individualizado sem prazo automático).
  - **Opção B (Não recomendada):** Manter `2..4` anos. *Consequência:* contradiz o texto oficial da USPSTF.

---

## Decisão D5 — Critério de Histórico Familiar no `UK_NSC_NICE_2026` (*BRCA2*)

- **Contexto:** A decisão final do UK NSC publicada em maio/2026 recomenda rastreamento a cada 2 anos (45–61 anos) especificamente para portadores de variante patogênica ***BRCA2* E com histórico familiar** (mama, ovário, pâncreas ou próstata). O código atual (`DefaultClinicalEngine.kt:1696`) verifica apenas `BRCA2 && age in 45..61`.
- **Alternativas:**
  - **Opção A (Recomendada):** Alinhar a condição no Bloco A.2 para exigir também histórico familiar registrado (`hasFamilyHistoryProstateCancer == true` ou campo específico de histórico familiar oncológico hereditário) antes de liberar o intervalo de 2 anos no perfil `UK_NSC_NICE_2026`.
  - **Opção B:** Manter a condição atual (apenas `BRCA2` + `45–61a`) com nota explícita de divergência/simplificação.

---

## Decisão D6 — Tratamento da 1ª Elevação Isolada sobre *Nadir* de 5-ARI (`RULE-PRE-003` / `RULE-PRE-003B`)

- **Contexto:** As fontes primárias (PCPT/REDUCE) indicam confirmar qualquer elevação sobre o *nadir* repetindo o PSA em **"algumas semanas"** após checar adesão e excluir infecção. A documentação interna (`indicadores-matematicos.md` L199) sugeriu `>= 4 semanas` / `delta >= 0,3 ng/mL`, mas o código não tem regra dedicada para a 1ª elevação isolada (só `RULE-PRE-003B` após 2 exames consecutivos `> nadir`).
- **Alternativas:**
  - **Opção A (Recomendada):** No Bloco A.2, criar orientação informativa específica (P3) para a 1ª elevação isolada sobre o *nadir* ("verificar adesão contínua ao 5-ARI, excluir infecções e discutir repetição confirmatória em algumas semanas com o médico"), **sem prazo numérico fixo automático**, preservando `RULE-PRE-003B` (P1) quando confirmada.
  - **Opção B:** Adotar intervalo mínimo de `>= 14 dias` (mesmo critério de `RULE-ABS-002`) para validar a confirmação de `RULE-PRE-003B`, evitando falso positivo se o usuário cadastrar dois exames no mesmo dia ou em dias seguidos. *(Compatível com Opção A — recomendável aprovar A + B em conjunto.)*

---

## Decisão D7 — Cadastro de Data de Resolução Clínica em Interferências Pré-Analíticas (`RULE-PRE-001`)

- **Contexto:** Em ITU e prostatite, a contagem de `4 a 6 semanas` começa na **resolução clínica / fim do tratamento** (`nhs.uk`, `mayoclinic.org`), não na data do exame nem no início dos sintomas. Hoje `PreAnalyticalInterferenceEvent` só armazena `eventDate`.
- **Alternativas:**
  - **Opção A (Recomendada):** Adicionar futuramente o campo opcional `resolvedDate: LocalDate?` (para infecção/prostatite/retenção). Se ausente, `RULE-PRE-001` fica apenas informativa (P3 sem data); se preenchido, habilita sugestão opt-in de `4–6 semanas` a partir de `resolvedDate`. Para procedimentos (biópsia/cistoscopia/cirurgia), contar `>= 6 semanas` a partir de `eventDate`; para ejaculação/ciclismo, `48 horas` a partir de `eventDate`.
  - **Opção B:** Não adicionar `resolvedDate` e manter `RULE-PRE-001` sempre como orientação qualitativa sem cálculo de data para infecções.

---

## Decisão D8 — Política de Data Sugerida Dentro de Faixas (Ex.: `4–6 semanas`, `2–4 anos`)

- **Contexto:** Mesmo nas diretrizes com janela publicada (`ACS`: 2 sem–3m; `NCCN`: 1–2a / 2–4a; `AUA`: 2–4a), o prazo é um **intervalo**, não um dia único.
- **Alternativas:**
  - **Opção A (Recomendada):** **Opt-in com escolha explícita do usuário:** exibir a janela completa da diretriz (ex.: *"entre 06/01/2027 e 20/01/2027 — 4 a 6 semanas"*), sem criar lembrete automático; se o usuário tocar em *"Criar lembrete"*, pré-selecionar o **início conservador da janela** (para confirmação P2/P3) ou permitir **escolha livre de data dentro da janela / data combinada com o médico** (para rotina P4).
  - **Opção B:** Nunca pré-selecionar data; exigir que o usuário escolha manualmente no calendário toda vez.

---

## Decisão D9 — Correções Técnicas Prévias de Fundação (`MT-01..03`, `DA-02..03`)

- **Contexto:** O Bloco A identificou 5 defeitos técnicos objetivos que comprometem a confiabilidade de qualquer agenda futura:
  1. `MT-01`: `RULE-FREQ-001` não é suprimida sob `RULE-PRE-002` e `RULE-PRE-001`.
  2. `MT-02`: Falta precedência explícita entre `RULE-PRE-001` e `RULE-ABS-001`.
  3. `MT-03`: Dupla conversão de `detectionLimitNgMl` quando `isUndetectable = true` e unidade `NG_DL`/`PG_ML`.
  4. `DA-02`: `inputDigestSha256` em `Mappers.kt` ignora sintomas, volume/PI-RADS, PSA livre e troca de laboratório.
  5. `DA-03`: Colisão de `@PrimaryKey` (`snapshotId`) no Room ao alternar diretriz `A → B → A` no mesmo dia.
- **Recomendação:** Autorizar a correção desses 5 itens no **Bloco A.2** (junto ao contrato tipado de recomendação temporal), **antes** de construir qualquer tela de agenda ou `WorkManager`.
