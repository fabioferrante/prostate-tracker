# Limitações Clínicas, Laboratoriais, Estatísticas e de Escopo — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão:** `1.0.0-v1-2026.12`  
**Data de Referência:** `05/12/2026`  
**Finalidade:** Documentar com transparência absoluta tudo o que o PSA, os indicadores derivados e o Motor Clínico v1 **não conseguem fazer**, evitando falsa segurança, sobrediagnóstico induzido por software ou uso fora do escopo seguro.  
**Base Documental:** [pesquisa-cientifica.md](../research/pesquisa-cientifica.md), [comparativo-diretrizes.md](../research/comparativo-diretrizes.md), [referencias-bibliograficas.md](../research/referencias-bibliograficas.md) (`REF-01`–`REF-33`) e [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md).

---

## 1. Limitações Intrínsecas do Biomarcador PSA

1. **O PSA é órgão-específico, não câncer-específico:**
   - Elevações do PSA ocorrem frequentemente por condições benignas altamente prevalentes, como Hiperplasia Prostática Benigna (HPB), prostatite aguda ou crônica (inclusive subclínica), infecção do trato urinário (ITU), retenção urinária, cateterismo e procedimentos urológicos (`REF-32`).
   - Portanto, **um PSA elevado jamais equivale a diagnóstico de câncer**.
2. **Tumores clinicamente significativos podem cursar com PSA baixo ("falso negativo"):**
   - Como demonstrado no braço controle do ensaio PCPT (`REF-28`), não existe um limiar de PSA abaixo do qual o risco de câncer de próstata seja rigorosamente zero.
   - Assim, um PSA abaixo de `3,0 ng/mL` (ou `4,0 ng/mL`) reduz a probabilidade estatística, mas **não garante ausência de doença** e **não substitui avaliação clínica ou exame físico** quando indicados pelo médico.
3. **Risco real de sobrediagnóstico e sobretratamento:**
   - Mesmo com redução comprovada de 13% na mortalidade específica no seguimento de 23 anos do ERSPC (`RR = 0,87`; `NNI = 456`; `NND = 12`, `REF-17`), o rastreamento clássico aumentou em 30% a incidência cumulativa (`RR = 1,30`), detectando tumores indolentes (ISUP Grau 1) que não causariam danos em vida.
   - Embora a via moderna guiada por RM multiparamétrica (PROMIS, PRECISION, STHLM3-MRI, Göteborg-2 — `REF-22`–`REF-25`) reduza drasticamente esse dano, o sobrediagnóstico não é eliminado a zero.

---

## 2. Limitações Biológicas, Pré-Analíticas e Laboratoriais

1. **Variabilidade biológica intra-individual elevada ($CV_I$ e *RCV*):**
   - O PSA flutua naturalmente em torno do ponto homeostático individual com coeficiente de variação intra-individual ($CV_I$) de aproximadamente **15% a 20%**, resultando em um Valor de Mudança de Referência (*RCV*) frequentemente superior a **40–50%** (`REF-31`).
   - No estudo de Eastham et al. (*JAMA*, 2003, `REF-31`), **44%** dos homens com PSA > 4,0 ng/mL e **31%** com PSA > 2,5 ng/mL retornaram espontaneamente ao normal em coletas subsequentes sem intervenção.
   - Consequência: oscilações entre exames individuais podem ser ruído biológico puro; inversamente, uma queda ou normalização subsequente **não prova ausência de câncer** (`RULE-EVO-004`).
2. **Não-intercambialidade entre plataformas e padrões de calibração (`REF-33`):**
   - Ensaios calibrados pelo padrão internacional **WHO 96/670** (PSA total) / **WHO 96/668** (PSA livre) geram resultados **15% a 25% menores** (~20% em média) do que ensaios calibrados pelo padrão histórico **Hybritech Tandem-R**.
   - Trocar de laboratório ou de metodologia analítica pode criar falsos aumentos ou falsas quedas de ~20% sem nenhuma mudança clínica real. Além disso, muitos laudos brasileiros não informam explicitamente a calibração usada, limitando a detecção automática ao marcador conservador de mudança de laboratório (`RULE-PRE-004`).
3. **Instabilidade pré-analítica severa do PSA livre (`%fPSA`):**
   - O PSA livre degrada rapidamente *in vitro* quando o soro não é separado e refrigerado/processado dentro de poucas horas, podendo produzir valores falsamente baixos de `%fPSA` (`REF-27`). O aplicativo não tem como auditar o tempo de centrifugação/transporte do laboratório.
4. **Fatores confundidores subclínicos não declarados:**
   - Prostatite crônica assintomática, ejaculação não informada pelo usuário ou variações de adesão a medicamentos podem distorcer o resultado sem que o motor consiga detectá-los.

---

## 3. Limitações Estatísticas dos Indicadores Derivados

1. **Velocidade do PSA (`PSAV`):**
   - A análise empírica de Vickers et al. (*JNCI*, 2011, `REF-27`) demonstrou que adicionar `PSAV` a modelos com PSA total, idade, toque retal e histórico familiar gerou ganho clinicamente insignificante na AUC (`0,702` → `0,709`) e provocaria biópsias desnecessárias em ~1 a cada 7 homens se usada como critério isolado.
   - Além disso, 56% dos homens com `PSAV > 0,75 ng/mL/ano` normalizaram espontaneamente (`REF-31`). Por isso, na v1, a `PSAV` é bloqueada abaixo de 3 medições / 18 meses e **nunca** recomenda biópsia isoladamente (`RULE-EVO-003`).
2. **Densidade do PSA (`PSAD`) e Qualidade da Imagem:**
   - A precisão da `PSAD` depende diretamente da acurácia da medição do volume prostático (`REF-07`). Volumes medidos por ultrassom transabdominal são notoriamente imprecisos comparados à RM multiparamétrica.
   - Exames de imagem antigos (`> 12 meses`) podem não refletir o volume atual da glândula (crescimento por HPB ou redução por 5-ARI).
   - A acurácia do escore PI-RADS v2.1 depende da qualidade técnica do aparelho de RM e da experiência do radiologista — razão pela qual a AUA/SUO 2026 (`REF-09`) e o estudo PROBASE (`REF-26`) enfatizam heterogeneidade real fora de centros especializados.
3. **Inibidores da 5-Alfa-Redutase (Finasterida / Dutasterida):**
   - A supressão média de ~50% após 6–12 meses esconde variação interindividual de `< 20%` a `> 70%`, e o fator médio tende a aumentar além de `2,0` após anos de uso contínuo (`REF-28`, `REF-29`, `REF-30`).
   - Qualquer falha de adesão (interrupção temporária do comprimido) eleva o PSA e pode simular falsa progressão sobre o *nadir*; o app depende integralmente do relato fiel do usuário.

---

## 4. Limitações de Escopo Clínico Deliberadas na v1

1. **Exclusão total do seguimento oncológico pós-diagnóstico (`RULE-GATE-001`):**
   - A v1 **não suporta** vigilância ativa, seguimento pós-prostatectomia radical (onde PSA ≥ 0,2 ng/mL já pode indicar recidiva bioquímica), pós-radioterapia curativa (critério de Phoenix: *nadir* + 2,0 ng/mL e fenômeno *PSA bounce*) ou doença avançada/metastática em terapia hormonal (ADT / tempo de duplicação do PSA — PSADT).
   - Qualquer usuário com histórico oncológico prostático tem o motor preventivo **100% bloqueado** (`ONCOLOGY_BLOCKED`).
2. **Impossibilidade de estimar expectativa de vida:**
   - Diretrizes modernas vinculam o rastreamento e sua interrupção à **expectativa de vida (≥ 10 a 15 anos)** (`REF-04`, `REF-08`, `REF-09`, `REF-11`).
   - O aplicativo **não coleta comorbidades sistêmicas, fragilidade geriátrica ou estado funcional** e **não calcula expectativa de vida**; essa avaliação é estritamente médica (`RULE-FREQ-003`).
3. **Ausência de calculadoras multivariáveis completas e biomarcadores proprietários:**
   - A v1 não implementa internamente calculadoras proprietárias ou complexas de risco de biópsia (como PCPT, ERSPC-RC, Stockholm3, 4Kscore ou *phi*), nem interpreta laudos genéticos brutos (distinção entre variante de significado incerto — VUS — e variante patogênica).
4. **Divergências estruturais não resolvidas entre diretrizes:**
   - Não existe consenso científico único sobre rastreamento populacional (MS/INCA e UK NSC contrários vs. Diretrizes BR 2026, EAU, AUA/SUO, NCCN e ACS a favor), idade de início (45 vs. 50 vs. 55 anos), intervalos (2 vs. 2–4 vs. até 8 anos), papel do toque retal (SBU vs. AUA 2026) e força da RMmp pré-biópsia (EAU/BR/NICE vs. AUA 2026) (`comparativo-diretrizes.md` §4).
   - O motor expõe essas divergências sem impor consenso artificial.

---

## 5. Limitações de Segurança, Autonomia e Enquadramento Legal

1. **Não substitui consulta médica, exame físico, imagem ou biópsia:**
   - O PROSTATE TRACKER v1 é uma ferramenta determinística de organização longitudinal e apoio informativo/educativo. Nenhuma saída do motor constitui diagnóstico médico, prescrição de exame, indicação ou contraindicação de biópsia.
2. **Qualidade dos dados de entrada (Garbage In, Garbage Out):**
   - Embora `RULE-PRE-005` bloqueie impossibilidades físicas (`PSA < 0`, `PSA_livre > PSA_total`, `volume <= 0`), erros de digitação plausíveis (ex.: digitar `3,8` em vez de `0,38`) ou omissão de diagnóstico oncológico prévio dependem da conferência ativa do usuário e do médico contra os laudos originais.
3. **Fronteira Regulatória (ANVISA — RDC nº 657/2022 e RDC nº 751/2022):**
   - Conforme [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md), a inserção de avisos de limitação não elimina o enquadramento regulatório como SaMD caso o módulo analítico seja distribuído publicamente ou comercializado sem regularização prévia na ANVISA.
