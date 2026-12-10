# Especificação Matemática dos Indicadores Clínicos — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão da Especificação:** `1.0.0`  
**Data de Referência:** `05/12/2026`  
**Camada de Pertencimento:** Camada 2 (`CALCULATED` — Indicadores Matematicamente Calculados), estritamente separada da Camada 1 (`OBSERVED`) e das Camadas 3–4 (`INTERPRETATION` / `FOLLOW_UP`).  
**Regra Geral de Precisão:** Todos os cálculos intermediários devem ser executados em ponto flutuante de precisão dupla (`IEEE 754 binary64` ou aritmética decimal exata `BigDecimal`), aplicando-se arredondamento **apenas na saída final** pelo método **HALF_UP** (arredondamento comercial padrão), conforme a precisão definida para cada indicador.

---

## 1. Normalização Canônica de Unidades (`FORMULA-UNIT-001`)

### 1.1 Definição e Fatores de Conversão
A unidade canônica interna do PROSTATE TRACKER para PSA total e PSA livre é **nanograma por mililitro (`ng/mL`)**.

$$
\text{PSA}_{\text{ng/mL}} = \text{PSA}_{\text{bruto}} \times k_{\text{unidade}}
$$

| Unidade de Entrada | Equivalência Dimensional | Fator $k_{\text{unidade}}$ | Exemplo de Entrada | Valor Normalizado |
| :--- | :--- | :---: | :---: | :---: |
| `ng/mL` | Padrão canônico | $1{,}0$ | `3,45 ng/mL` | `3,45 ng/mL` |
| `µg/L` (ou `ug/L`) | $1\,\mu\text{g/L} = 1\,\text{ng/mL}$ | $1{,}0$ | `3,45 µg/L` | `3,45 ng/mL` |
| `ng/dL` | $1\,\text{ng/dL} = 0{,}01\,\text{ng/mL}$ | $0{,}01$ | `345 ng/dL` | `3,45 ng/mL` |
| `pg/mL` | $1\,\text{pg/mL} = 0{,}001\,\text{ng/mL}$ | $0{,}001$ | `3450 pg/mL` | `3,45 ng/mL` |

### 1.2 Domínio de Validade e Arredondamento
- **Domínio válido:** $\text{PSA}_{\text{ng/mL}} \ge 0$. Valores negativos retornam `INVALID_INPUT` (`RULE-PRE-005`).
- **Valores abaixo do limite de detecção (ex.: `< 0,05 ng/mL`):** Armazena-se `isUndetectable = true` e `detectionLimitNgMl = 0,05`, exibindo exatamente `< 0,05 ng/mL` na Camada 1 sem substituir silenciosamente por `0` em divisões.
- **Precisão de exibição:** 2 casas decimais (`0,01 ng/mL`; 3 casas se $< 0{,}10$ e informado assim no laudo).

---

## 2. Variação Absoluta ($\Delta\text{PSA}$) e Variação Percentual ($\Delta\%\text{PSA}$) (`FORMULA-DELTA-001`)

### 2.1 Fórmulas
Sejam $(t_1, P_1)$ e $(t_2, P_2)$ dois exames ordenados cronologicamente ($t_2 > t_1$), com valores normalizados em `ng/mL`:

$$
\Delta\text{PSA} = P_2 - P_1 \quad (\text{ng/mL})
$$

$$
\Delta\%\text{PSA} = \left( \frac{P_2 - P_1}{P_1} \right) \times 100 \quad (\%)
$$

$$
\Delta t_{\text{dias}} = t_2 - t_1 \quad \text{e} \quad \Delta t_{\text{anos}} = \frac{\Delta t_{\text{dias}}}{365{,}25}
$$

### 2.2 Domínio de Validade e Condições de Não-Aplicabilidade
- Exige no mínimo **2 exames válidos** com $t_2 > t_1$. Com $< 2$ exames, ambos retornam `INSUFFICIENT_DATA` (`RULE-DATA-001`).
- **Tratamento de divisão por zero / PSA indetectável:** Se $P_1 = 0$ ou `exam1.isUndetectable == true`, então $\Delta\text{PSA}$ ainda pode ser sinalizado com cautela, mas **$\Delta\%\text{PSA}$ retorna obrigatoriamente `NOT_APPLICABLE_ZERO_BASELINE`** (jamais `Infinity`, `NaN` ou erro de execução).
- **Sinalização de comparabilidade:** Se houve troca de laboratório, método ou calibração (`WHO 96/670` vs. `Hybritech`, `REF-33`), o cálculo é exibido acompanhado da flag `LAB_CHANGED_CAUTION` (lembrando viés esperado de ~15–25%).
- **Precisão:** $\Delta\text{PSA}$ com 2 casas decimais (`+0,45 ng/mL`); $\Delta\%\text{PSA}$ com 1 casa decimal (`+18,2%`).

### 2.3 Exemplo Numérico Resolvido
- Exame 1 (`2025-06-01`): $P_1 = 2{,}40\text{ ng/mL}$
- Exame 2 (`2026-06-01`): $P_2 = 3{,}12\text{ ng/mL}$
- $\Delta\text{PSA} = 3{,}12 - 2{,}40 = +0{,}72\text{ ng/mL}$
- $\Delta\%\text{PSA} = \frac{0{,}72}{2{,}40} \times 100 = +30{,}0\%$
- $\Delta t = 365\text{ dias} \approx 1{,}00\text{ ano}$

---

## 3. Velocidade do PSA (`PSAV`) (`FORMULA-PSAV-001`)

### 3.1 Fórmula Oficial (Regressão Linear por Mínimos Quadrados — OLS)
Para uma série de $n \ge 3$ medições válidas $(t_i, P_i)$ onde $x_i = \frac{t_i - t_1}{365{,}25}$ representa o tempo decorrido em **anos** a partir da primeira medição da janela ($x_1 = 0$) e $y_i = P_i$ é o PSA total em `ng/mL`:

$$
\bar{x} = \frac{1}{n}\sum_{i=1}^{n} x_i, \qquad \bar{y} = \frac{1}{n}\sum_{i=1}^{n} y_i
$$

$$
\text{PSAV}_{\text{OLS}} = \frac{\sum_{i=1}^{n} (x_i - \bar{x})(y_i - \bar{y})}{\sum_{i=1}^{n} (x_i - \bar{x})^2} \quad (\text{ng/mL/ano})
$$

### 3.2 Por que OLS e NÃO a Taxa Simples de Dois Pontos ($\frac{P_2 - P_1}{\Delta t}$)?
A taxa entre apenas dois pontos ($\frac{P_2 - P_1}{t_2 - t_1}$) amplifica drasticamente a variabilidade biológica intra-individual ($CV_I \approx 15\text{–}20\%$, `REF-31`) e gera valores extremos artificialmente altos quando $\Delta t$ é curto (ex.: $+0{,}4$ ng/mL em 3 meses projeta $+1{,}6$ ng/mL/ano sem significado biológico real). A regressão OLS com $n \ge 3$ medições sobre uma janela longa reduz a variância do estimador de inclinação.

### 3.3 Pré-Requisitos Obrigatórios de Aplicabilidade
A `PSAV` **SÓ** retorna status `APPLICABLE` se **TODAS** as condições abaixo forem satisfeitas:
1. **Número mínimo de medições:** $n \ge 3$ exames válidos (sem erro físico e sem flag de interferência pré-analítica aguda `RULE-PRE-001`).
2. **Janela temporal mínima:** $x_n - x_1 \ge 1{,}50\text{ anos}$ (**18 meses** ou `548 dias`), alinhado à literatura documentada (`REF-27`, `pesquisa-cientifica.md` §4.2).
3. **Estabilidade farmacológica:** Ausência de início ou interrupção de 5-ARI dentro da janela analisada (se o paciente iniciou 5-ARI durante a série, a série pré-5-ARI e pós-5-ARI não podem ser misturadas → `NOT_APPLICABLE_5ARI_TRANSITION`).
4. **Comparabilidade laboratorial:** Preferencialmente mesmo laboratório/método; caso haja troca de laboratório/calibração na janela, calcula-se apenas com flag obrigatória `CAUTION_LAB_CHANGE_IN_SERIES` (`REF-33`).

Se qualquer critério 1–3 falhar, o motor **NÃO exibe número inventado**, retornando `status = INSUFFICIENT_DATA` ou `NOT_APPLICABLE_CONFOUNDED`.
- **Precisão:** 2 casas decimais (`ng/mL/ano`).
- **Lembrete clínico obrigatório (`RULE-EVO-003`):** `PSAV` nunca serve como indicação isolada de biópsia (`REF-27`).

### 3.4 Exemplo Numérico Resolvido (OLS Passo a Passo)
Série de 3 exames válidos no mesmo laboratório:
- $i=1$: `2024-12-01` → $x_1 = 0{,}00\text{ anos}$, $y_1 = 1{,}50\text{ ng/mL}$
- $i=2$: `2025-12-01` → $x_2 = 365 / 365{,}25 = 0{,}9993\text{ anos}$, $y_2 = 1{,}85\text{ ng/mL}$
- $i=3$: `2026-12-01` → $x_3 = 730 / 365{,}25 = 1{,}9986\text{ anos}$, $y_3 = 2{,}10\text{ ng/mL}$

Passo 1 — Checagem de pré-requisitos: $n = 3 \ge 3$; janela $= 1{,}9986\text{ anos} \ge 1{,}50\text{ anos}$ → `APPLICABLE`.  
Passo 2 — Médias:
$$\bar{x} = \frac{0 + 0{,}9993 + 1{,}9986}{3} = 0{,}9993\text{ anos}, \qquad \bar{y} = \frac{1{,}50 + 1{,}85 + 2{,}10}{3} = 1{,}8167\text{ ng/mL}$$

Passo 3 — Numerador e Denominador:
$$\sum (x_i - \bar{x})(y_i - \bar{y}) = (-0{,}9993)(-0{,}3167) + (0)(0{,}0333) + (0{,}9993)(0{,}2833) = 0{,}3165 + 0 + 0{,}2831 = 0{,}5996$$
$$\sum (x_i - \bar{x})^2 = (-0{,}9993)^2 + 0^2 + (0{,}9993)^2 = 1{,}9972$$

Passo 4 — Inclinação:
$$\text{PSAV}_{\text{OLS}} = \frac{0{,}5996}{1{,}9972} = 0{,}3002 \approx \mathbf{+0{,}30\text{ ng/mL/ano}}$$

---

## 4. Relação PSA Livre / PSA Total (`%fPSA`) (`FORMULA-FPSA-001`)

### 4.1 Fórmula
Com `PSA_livre` e `PSA_total` coletados na **mesma amostra** e normalizados em `ng/mL`:

$$
\%\text{fPSA} = \left( \frac{\text{PSA}_{\text{livre}}}{\text{PSA}_{\text{total}}} \right) \times 100 \quad (\%)
$$

### 4.2 Validação Física e Faixa de Utilidade Clínica
- **Validação física obrigatória (`RULE-PRE-005`):**
  - Exige $\text{PSA}_{\text{total}} > 0$ e $0 \le \text{PSA}_{\text{livre}} \le \text{PSA}_{\text{total}}$.
  - Se $\text{PSA}_{\text{livre}} > \text{PSA}_{\text{total}}$: retorna erro imediato `INVALID_INPUT (PSA_FREE_EXCEEDS_TOTAL)` — biologicamente impossível que a fração livre supere o total.
  - Se $\text{PSA}_{\text{total}} = 0$ ou `isUndetectable`: retorna `NOT_APPLICABLE_ZERO_TOTAL`.
- **Faixa de utilidade clínica (`REF-04`, `REF-08`, `REF-11`, `REF-27`):**
  - Zona cinzenta clássica: $4{,}0 \le \text{PSA}_{\text{total}} \le 10{,}0\text{ ng/mL}$ (ampliada para $2{,}5 \le \text{PSA}_{\text{total}} \le 10{,}0\text{ ng/mL}$ em protocolos EAU/NCCN).
  - Fora dessa faixa, o número é exibido na Camada 2, porém `RULE-FREE-002` marca `OUTSIDE_CLINICAL_UTILITY_ZONE`.
- **Precisão:** 1 casa decimal (`14,2%`).

### 4.3 Exemplo Numérico Resolvido
- $\text{PSA}_{\text{total}} = 5{,}60\text{ ng/mL}$, $\text{PSA}_{\text{livre}} = 0{,}78\text{ ng/mL}$
- Validação: $0 \le 0{,}78 \le 5{,}60$ (válido); $5{,}60 \in [4{,}0;\, 10{,}0]$ (zona cinzenta).
- $\%\text{fPSA} = \frac{0{,}78}{5{,}60} \times 100 = 13{,}9285\% \approx \mathbf{13{,}9\%}$ (`RULE-FREE-001` → faixa `< 15%` + alerta de estabilidade *in vitro*).

---

## 5. Densidade do PSA (`PSAD`) e Volume Prostático (`FORMULA-PSAD-001`)

### 5.1 Fórmulas
1. **Volume prostático pelo método do elipsoide** (padrão PI-RADS v2.1, `REF-07`), quando informadas as 3 dimensões ortogonais em centímetros ($L$ = comprimento longitudinal, $W$ = largura transversal, $H$ = altura anteroposterior):

$$
V_{\text{elipsoide}} = L \times W \times H \times 0{,}52 \quad (\text{cm}^3 \text{ ou mL})
$$

*(Nota: $1\text{ cm}^3 = 1\text{ mL}$. Se o laudo já informar o volume diretamente calculado pelo radiologista, utiliza-se o volume reportado com precedência sobre dimensões digitadas separadamente.)*

2. **Densidade do PSA (`PSAD`):**

$$
\text{PSAD} = \frac{\text{PSA}_{\text{total}}\,(\text{ng/mL})}{V_{\text{prostático}}\,(\text{cm}^3\text{ ou mL})} \quad (\text{ng/mL/cm}^3)
$$

### 5.2 Domínio de Validade, Modalidade de Imagem e Validade Temporal
- **Domínio físico:** $V > 0$ e $\text{PSA}_{\text{total}} \ge 0$. Se $V \le 0$, retorna `INVALID_INPUT`. Se não houver exame de imagem com volume, retorna `INSUFFICIENT_DATA`.
- **Hierarquia de preferência de modalidade (`REF-07`, `REF-08`):**
  1. **RM Multiparamétrica (`MP_MRI`):** padrão-ouro (maior acurácia volumétrica).
  2. **Ultrassom Transretal (`TRUS`):** aceitável com nota de menor precisão que RM.
  3. **Ultrassom Transabdominal (`TRANSABDOMINAL_US`):** exibir flag `LOW_PRECISION_VOLUME_MODALITY` (tende a superestimar ou subestimar o volume significativamente).
- **Validade temporal do exame de imagem:**
  - Diferença entre a data do PSA e a data do exame de imagem $\le 12\text{ meses}$: `APPLICABLE`.
  - Diferença $> 12\text{ meses}$: calcula com flag obrigatória `STALE_VOLUME_WARNING` (pois o volume prostático pode ter crescido por HPB ou reduzido sob 5-ARI).
- **Precisão:** 2 ou 3 casas decimais (`0,14 ng/mL/cm³` — recomenda-se armazenar 3 e exibir 2 casas decimais com arredondamento `HALF_UP`, exibindo a 3ª casa se estiver próximo aos limiares `0,10`, `0,15` ou `0,20`).

### 5.3 Exemplo Numérico Resolvido
- Exame de RMmp (`2026-10-15`): $L = 4{,}8\text{ cm}$, $W = 5{,}2\text{ cm}$, $H = 3{,}9\text{ cm}$
- Volume pelo elipsoide:
  $$V = 4{,}8 \times 5{,}2 \times 3{,}9 \times 0{,}52 = 97{,}344 \times 0{,}52 = 50{,}61888 \approx \mathbf{50{,}6\text{ cm}^3}$$
- PSA total (`2026-11-10`, mesmo mês): $\text{PSA}_{\text{total}} = 6{,}20\text{ ng/mL}$
- Densidade do PSA:
  $$\text{PSAD} = \frac{6{,}20}{50{,}61888} = 0{,}12248 \approx \mathbf{0{,}12\text{ ng/mL/cm}^3}$$
- Classificação na Camada 3 (`RULE-DENS-001`): faixa `0,10–0,15 ng/mL/cm³` (intermediário-baixo).

---

## 6. Monitoramento sob Inibidores da 5-Alfa-Redutase (5-ARIs) (`FORMULA-5ARI-001`)

### 6.1 Detecção do *Nadir* e Variação a partir do *Nadir*
Para pacientes em uso contínuo de finasterida ou dutasterida iniciado em $t_{\text{inicio}}$:
- Define-se o conjunto de exames válidos **pós-estabilização** (após $\ge 6\text{ meses}$ / `180 dias` de uso contínuo, sem interferência aguda):

$$
\mathcal{E}_{\text{estável}} = \left\{ e_i \in \text{Exames} \;\middle|\; (t_i - t_{\text{inicio}}) \ge 180\text{ dias} \;\land\; \neg\,\text{confundido}(e_i) \right\}
$$

- Quando $\mathcal{E}_{\text{estável}} \neq \emptyset$, o **nadir** é definido como o menor PSA total observado nessa fase:

$$
\text{PSA}_{\text{nadir}} = \min_{e_i \in \mathcal{E}_{\text{estável}}} P_i
$$

- Para qualquer exame posterior ao *nadir* ($t_{\text{atual}} > t_{\text{nadir}}$):

$$
\Delta_{\text{nadir}} = P_{\text{atual}} - \text{PSA}_{\text{nadir}} \quad (\text{ng/mL})
$$

- **Critério de elevação confirmada sobre o *nadir* (`RULE-PRE-003B`):** Existência de pelo menos **2 exames válidos consecutivos** pós-*nadir* com $P > \text{PSA}_{\text{nadir}}$ (preferencialmente com $\Delta_{\text{nadir}} \ge 0{,}3\text{ ng/mL}$ ou confirmação laboratorial em intervalo $\ge 4$ semanas para mitigar ruído analítico mínimo, sinalizando qualquer aumento confirmado ao urologista).

### 6.2 Fundamentação Matemática contra a Multiplicação Automática Cega (`×2`)
O motor **PROÍBE** exibir $P_{\text{ajustado}} = 2 \times P_{\text{observado}}$ como valor oficial de PSA ou gravá-lo no gráfico histórico pelos seguintes motivos documentados (`REF-04`, `REF-09`, `REF-28`, `REF-29`, `REF-30`):
1. **Erro de modelo populacional vs. individual:** A redução de ~50% é uma **média populacional** ($\mu \approx 0{,}50$), mas a variância interindividual é extrema (reduções individuais observadas de $< 20\%$ a $> 70\%$). Aplicar $2 \times P$ para alguém cuja redução real foi de 20% superestima o PSA em $+60\%$; para alguém com redução de 70%, subestima-o em $-40\%$.
2. **Não-estacionariedade temporal:** Antes de 6 meses ($t - t_{\text{inicio}} < 180$ dias), o fator real é $< 2{,}0$; após múltiplos anos de uso contínuo (como observado no ensaio PCPT, `REF-28`), o fator médio sobe para $\approx 2{,}3\text{–}2{,}5$.
3. **Superioridade do monitoramento pelo *nadir*:** Acompanhar a trajetória real a partir do *nadir* elimina o erro de escala interindividual e mantém a integridade da Camada 1 (valor real do laudo).

### 6.3 Exemplo Numérico Resolvido
- Início de dutasterida 0,5 mg/dia: `2025-01-10`
- Exame 1 (`2025-04-10`, 3 meses): `2,60 ng/mL` → fora de $\mathcal{E}_{\text{estável}}$ (`< 6 meses`, `RULE-PRE-002`).
- Exame 2 (`2025-09-15`, 8 meses): `1,20 ng/mL` → entra em $\mathcal{E}_{\text{estável}}$ → $\text{PSA}_{\text{nadir}} = 1{,}20\text{ ng/mL}$.
- Exame 3 (`2026-04-20`, 15 meses): `1,55 ng/mL` → $\Delta_{\text{nadir}} = +0{,}35\text{ ng/mL}$ (1ª elevação sobre *nadir* → confirmar).
- Exame 4 (`2026-06-15`, 17 meses): `1,70 ng/mL` → $\Delta_{\text{nadir}} = +0{,}50\text{ ng/mL}$ (**elevação confirmada sobre o *nadir*** → dispara `RULE-PRE-003B`, recomendando avaliação urológica prioritária, apesar de `1,70 ng/mL` ser inferior a `3,0 ng/mL`).
