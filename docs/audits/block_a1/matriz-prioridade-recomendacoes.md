# A1-02 — Matriz de Prioridade Clínica das Recomendações (P0–P5)

**Projeto:** Prostate Tracker  
**Etapa:** Bloco A.1 — Priorização e Validação das Recomendações Clínicas (READ-ONLY)  
**Natureza da taxonomia:** Organização operacional de produto para priorização de comunicação e elegibilidade temporal — **não constitui classificação médica ou escore diagnóstico**.

---

## 1. Validação da Taxonomia P0–P5

A estrutura proposta de 6 níveis representa adequadamente a urgência clínica e o limite de segurança para automação:

| Nível | Categoria | Semântica no Produto | Pode Sugerir Janela/Data? | Restrição Obrigatória |
| :---: | :--- | :--- | :---: | :--- |
| **P0** | **Bloqueio** | Motor preventivo desligado ou entrada inválida | **NUNCA** | Cancela/suprime qualquer recomendação ou lembrete preventivo |
| **P1** | **Avaliação médica prioritária** | Desvio do rastreamento para consulta presencial/urológica | **NUNCA** | Não inventar prazo em horas/dias; não substituir consulta por lembrete de PSA de rotina |
| **P2** | **Confirmação de resultado** | Recomendação de repetir PSA para confirmar alteração | **CONDICIONAL** (somente se diretriz tiver janela publicada e sem interferência ativa) | Nunca confundir confirmação com indicação de biópsia |
| **P3** | **Acompanhamento condicionado** | Depende de resolução de interferência, estabilização de 5-ARI ou outro marco | **CONDICIONAL** (somente com marco inicial válido informado pelo usuário) | Sem marco inicial (ex.: data de resolução), apenas orientação informativa |
| **P4** | **Acompanhamento preventivo periódico** | Monitoramento de rotina conforme diretriz e perfil de risco | **CONDICIONAL** (somente se diretriz publicar intervalo numérico + opt-in) | Subordinado a ausência de P0/P1/P2/P3, faixa etária válida e decisão compartilhada |
| **P5** | **Informativo** | Contexto clínico, divergências, não-exclusão, dados faltantes | **NUNCA** | Exibição educativa; zero impacto em agenda automática |

---

## 2. Matriz Consolidada — Todas as 30 Regras do Motor Clínico

### 2.1. Regras Obrigatórias de Análise Individual (16 regras)

| Rule ID | Prioridade | Diretriz(es) | Condição de Disparo (Código Atual) | Dependência de Dados / Longitudinal | Elegibilidade Temporal | Justificativa e Restrições de Automação |
| :--- | :---: | :--- | :--- | :--- | :--- | :--- |
| **`RULE-GATE-001`** | **P0** | Transversal | Qualquer uma das 5 flags oncológicas = `true` | Perfil (`oncologyHistory`); não longitudinal | **Bloqueada** | Bloqueio absoluto (`ONCOLOGY_BLOCKED`). Deve impedir novas sugestões e revogar qualquer lembrete preventivo pré-existente. |
| **`RULE-ABS-003`** | **P1** | `EAU_2026` / Padrão clínico | `PSA > 10,0 ng/mL` | 1 exame | **Bloqueada** | Prioridade presencial sem prazo numérico ("sem atrasos"). Jamais substituir por lembrete de repetição de rotina. |
| **`RULE-RISK-003`** | **P1** | `MS_INCA_BR`, SBU, `NCCN`, `NICE NG12` | LUTS, hematúria visível ou DRE suspeito | Perfil (`symptoms`); não longitudinal | **Bloqueada** | Paciente sintomático sai do fluxo preventivo. Suprime `RULE-FREQ-001` e qualquer lembrete de rastreamento. |
| **`RULE-ABS-002`** | **P1** | Todas (conforme perfil) | `>= 2` exames válidos `>= limiar`, `<= 10,0`, intervalo `>= 14d` | `>= 2` exames limpos + datas | **Bloqueada** | Elevação já confirmada; próximo passo é consulta urológica presencial (RMmp/PSAD), sem data fixa calculável pelo app. |
| **`RULE-PRE-003B`** | **P1** | `BR`, `EAU`, `AUA`, `NCCN` | 5-ARI `>= 180d` + `>= 2` exames estáveis pós-*nadir* `> nadir` | 5-ARI + série pós-180d | **Bloqueada** | Elevação confirmada sobre *nadir* exige avaliação urológica prioritária mesmo com PSA `< 3,0 ng/mL`. |
| **`RULE-DENS-002`** | **P1** (PI-RADS 4–5 ou 3+PSAD≥0,15) / **P5** (PI-RADS 1–2 ou 3+PSAD<0,15) | PI-RADS v2.1 / `EAU` / `BR` | RMmp `<= 12m` com PI-RADS `1–5` | RMmp (data, PI-RADS) + PSAD | **Bloqueada** | Conduta (biópsia vs. seguimento) é decisão exclusivamente médica; nunca converter PI-RADS em data automática de PSA. |
| **`RULE-RISK-002`** | **P1** (encaminhamento especializado) / **P5** (estratificação) | `BR`, `EAU`, `AUA`, `NCCN`, `UK_NSC` | Mutação germinativa (*BRCA1/2*, Lynch, *HOXB13*) ou PRS alto | Perfil genético; não longitudinal | **Bloqueada** (exceto se `FREQ-001` elegível em `UK_NSC` *BRCA2*+HF) | Exige acompanhamento urológico/oncogenético especializado; não automatizar sem conduta médica. |
| **`RULE-ABS-001`** | **P2** | `BR`, `EAU`, `AUA`, `NCCN`, `ACS` | 1ª elevação `>= limiar` e `<= 10,0` (não confirmada) | Exame atual + anterior válido | **Condicional:** `BR` (`4–6 sem`*ver D2*), `ACS` (`2 sem–3m`); **Informativa (sem data):** `EAU`, `NCCN`, `AUA` ("alguns meses") | Só pode sugerir lembrete opt-in se não houver interferência ativa (`PRE-001`) e se a diretriz tiver janela numérica. Jamais sugerir biópsia. |
| **`RULE-EVO-001`** | **P2** (alerta de confirmação) / **P5** (sem prazo) | Literatura laboratorial | `deltaPct >= 50%` e `deltaAbs >= 0,50`, sem `PRE-004` | `>= 2` exames válidos | **Bloqueada (sem prazo publicado)** | Recomenda checar confundidores e discutir repetição com médico, mas não há janela numérica padronizada. |
| **`RULE-PRE-001`** | **P3** | Padrão lab / NICE / NHS | Interferência pré-analítica no último exame | `preAnalyticalFlags` / `interferenceEvents` | **Condicional:** `4–6 sem` pós-resolução (ITU/prostatite) ou pós-procedimento (`>=6 sem` biópsia); `48h` (ejaculação/ciclismo) | Sem data de resolução clínica (em ITU/prostatite), a contagem **não pode** ser iniciada automaticamente. |
| **`RULE-PRE-002`** | **P3** | `BR`, `AUA`, PCPT/REDUCE | 5-ARI ativo com `< 180d`, não contínuo ou sem `startDate` | `MedicationRecord` (`startDate`, continuidade) | **Condicional (marco de 6–12m)** somente se `startDate` válido e uso contínuo | Deve **suprimir `RULE-FREQ-001`** enquanto `< 6 meses` (lacuna atual no motor). Não aplicar `×2`. |
| **`RULE-PRE-003`** | **P3** (1ª alta pós-nadir) / **P5** (nadir estável) | `BR`, `EAU`, `AUA`, `NCCN` | 5-ARI contínuo `>= 180d` | 5-ARI + série válida pós-180d | **Bloqueada (sem prazo fixo)** | Se estável, apenas contexto de nadir; se 1ª alta isolada sobre nadir, orientar checar adesão e discutir repetição em "algumas semanas" (ver D6). |
| **`RULE-FREQ-001`** | **P4** | Conforme perfil selecionado | Sem `GATE`, `ABS-001..003`, `RISK-003`, `PRE-003B` (e futuramente sem `PRE-001`/`PRE-002`), idade na faixa | Idade, risco, PSA atual, diretriz | **Condicional por diretriz:** `ACS` (`1a`/`2a`), `NCCN` (`1–2a`/`2–4a`), `AUA` (`2–4a`), `EAU` (`2a`/`até 8a` *Weak*), `UK_NSC` (`2a` só *BRCA2*+HF 45–61a); **Bloqueada:** `MS_INCA`, `USPSTF`, `BR` (*pendente D1*) | Nunca criar lembrete sem opt-in do usuário; sujeita a expectativa de vida (não medida pelo app). |
| **`RULE-FREQ-002`** | **P5** (bloqueio de rotina precoce) | Todas | `age < startAge` e assintomático | `birthDate`, risco, diretriz | **Bloqueada** | Abaixo da idade de início; não gerar lembretes preventivos. |
| **`RULE-FREQ-003`** | **P5** (alerta de limite etário) | Todas | `age >= 70` ou (`age > 60` e `PSA < 1,0`), assintomático | `birthDate`, PSA, diretriz | **Bloqueada** | App não estima expectativa de vida (`< 10`/`< 15a`); proibido automatizar renovação de rotina em `>= 70a`. |
| **`RULE-DENS-001`** | **P5** | PI-RADS v2.1 / `EAU` / `AUA` | `PSAD` calculável (volume disponível) | PSA + imagem (`volume`/`LWH`, data) | **Bloqueada** | A validade de 12 meses do volume (`isStaleVolume`) indica qualidade do cálculo, **não** obrigação de repetir imagem. |

### 2.2. Demais Regras do Catálogo (14 regras — P0 / P5)

| Rule ID | Prioridade | Diretriz(es) | Papel Clínico | Elegibilidade Temporal | Restrição |
| :--- | :---: | :--- | :--- | :--- | :--- |
| **`RULE-PRE-005`** | **P0** | SI / IEC 62366-1 | Rejeição de entrada fisicamente inválida (`INVALID_INPUT`) | **Bloqueada** | Impede qualquer cálculo ou agendamento |
| **`RULE-PRE-004`** | **P5** | OMS / NIBSC | Quebra de comparabilidade inter-ensaio (viés 15–25%) | **Bloqueada** | Apenas cautela analítica; suprime `EVO-001` |
| **`RULE-ABS-004`** | **P5** | Todas | PSA abaixo do limiar (com ressalva de não-exclusão) | **Bloqueada** | Estado informativo; periodicidade cabe a `FREQ-001` |
| **`RULE-ABS-005`** | **P5** | Todos os 8 perfis | Nota de divergência entre políticas públicas e sociedades | **Bloqueada** | Educativo |
| **`RULE-EVO-002`** | **P5** | `EAU`, `AUA`, `NCCN` | PSAV válida como contexto complementar (`>=3` exames, `>=18m`) | **Bloqueada** | Janela de 18 meses é critério estatístico de entrada, não prazo futuro |
| **`RULE-EVO-003`** | **P5** | `EAU`, `AUA`, `NCCN` | Veto à indicação de biópsia por PSAV isolada (`>0,75` com PSA `< limiar`) | **Bloqueada** | Proteção contra falso alerta |
| **`RULE-EVO-004`** | **P5** | Transversal | Queda/normalização do PSA não exclui câncer | **Bloqueada** | Educativo |
| **`RULE-FREE-001`** | **P5** | `BR`, `EAU`, `AUA`, `NCCN` | `%fPSA` na zona cinzenta (`2,5–10,0`) + alerta pré-analítico | **Bloqueada** | Exame da mesma amostra; sem efeito temporal |
| **`RULE-FREE-002`** | **P5** | Transversal | `%fPSA` fora da faixa de utilidade clínica | **Bloqueada** | Educativo |
| **`RULE-DENS-003`** | **P5** | `BR`, `EAU`, `AUA`, `NICE` | Nota de divergência sobre RMmp pré-biópsia (forte vs. condicional) | **Bloqueada** | Educativo |
| **`RULE-RISK-001`** | **P5** | Todas | Estratificação de alto risco (ancestralidade negra / 1º grau) | **Bloqueada** | Modula `startAge` de `FREQ-001/002`; não gera data isolada |
| **`RULE-FREQ-004`** | **P5** | Sociedades | Nota de divergência sobre papel do DRE (SBU vs. AUA) | **Bloqueada** | Educativo |
| **`RULE-DATA-001`** | **P5** | Padrão estatístico | Declaração de série histórica insuficiente (`<2` ou `<3` em `18m`) | **Bloqueada** | Transparência de limitação |
| **`RULE-DATA-002`** | **P5** | Transversal | Sinalização de metadados faltantes (`lab`, `calibração`, `5-ARI`, `volume`) | **Bloqueada** | Quando `uses5AriStatus == null`, deve **bloquear** sugestões automáticas de `FREQ-001` e `ABS-001` |

---

## 3. Resumo da Distribuição por Prioridade

- **P0 (Bloqueio):** 2 regras (`RULE-GATE-001`, `RULE-PRE-005`).
- **P1 (Avaliação médica prioritária):** 6 regras (`RULE-ABS-003`, `RULE-RISK-003`, `RULE-ABS-002`, `RULE-PRE-003B`, `RULE-DENS-002` [PI-RADS 4–5 / 3 alto], `RULE-RISK-002`).
- **P2 (Confirmação de resultado):** 2 regras (`RULE-ABS-001`, `RULE-EVO-001`).
- **P3 (Acompanhamento condicionado):** 3 regras (`RULE-PRE-001`, `RULE-PRE-002`, `RULE-PRE-003` [1ª alta isolada sobre nadir]).
- **P4 (Acompanhamento preventivo periódico):** 1 regra (`RULE-FREQ-001`).
- **P5 (Informativo):** 16 regras (além dos estados contextuais de `RULE-DENS-002` baixo e `RULE-PRE-003` estável).
- **Fora do motor clínico:** `USER-INDICATOR-001` (Indicador Pessoal de Atenção) — **não entra na escala P0–P5**, permanece isolado e nunca gera notificação clínica.
