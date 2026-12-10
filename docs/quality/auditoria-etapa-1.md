# Relatório de Auditoria Independente — Etapa 1 (QA, Segurança Clínica e Arquitetura)

**Projeto:** PROSTATE TRACKER  
**Auditor:** Agente 6 — Auditor Independente de QA, Segurança Clínica e Arquitetura  
**Data da Auditoria:** 05/12/2026  
**Escopo Auditado:** 100% dos 26 documentos da Etapa 1 em `docs/` + verificação de árvore do repositório (confirmação de zero código Android).  

---

## 1. Veredito Geral da Auditoria

> **VEREDITO FINAL (Rodada 2 — 05/12/2026):** **`APROVADO`**  
> *(Histórico: Rodada 1 em 05/12/2026 — `REPROVADO — REQUER CORREÇÕES` com 11 NCs; todas as 11 NCs verificadas e encerradas na Rodada 2.)*

### Síntese Executiva
A base científica (`docs/research/*`), a especificação matemática (`indicadores-matematicos.md`), o catálogo de regras clínicas (`regras-clinicas.md`), a análise regulatória ANVISA/LGPD e o Design System (`design-system.md`) atingiram nível técnico elevado — todos os exemplos matemáticos foram recalculados em Python com **0 erros aritméticos**, todas as 33 referências (`REF-01` a `REF-33`) e todos os 37 casos de teste clínicos (`TC-001` a `TC-037`) são 100% rastreáveis, os 5 fluxogramas Mermaid não apresentam erros de sintaxe, e **zero código Android** foi criado.

Contudo, o cruzamento implacável entre camadas detectou **11 não-conformidades** — sendo **3 CRÍTICAS**, **3 ALTAS**, **4 MÉDIAS** e **1 BAIXA** — concentradas na **interface entre a camada clínica (`docs/clinical/*`) e as camadas de arquitetura/dados/UI (`docs/architecture/*`, `docs/design/*`, `docs/quality/*`)**:
- O schema Room (`modelo-dados.md`) **não persiste campos obrigatórios** exigidos pelas regras clínicas (sintomas/DRE suspeito, detalhamento do histórico oncológico, alto PRS, valores indetectáveis `< 0,01`, unidades `ng/dL`/`pg/mL`, dimensões $L \times W \times H$ da próstata e perfil de diretriz).
- Cinco documentos de arquitetura e compliance ainda citam **`PSADT`** (tempo de duplicação tumoral) e **`ajuste conceitual de 5-ARI`**, que são **expressamente proibidos na v1** pelas regras clínicas.
- Existe **contradição direta de requisitos** sobre o que o **Modo Bloqueado Oncológico (`T02` / `RULE-GATE-001`)** permite ou bloqueia.
- A tela `T10` em `especificacao-ui-ux.md` solicita exibir **"taxa anualizada entre 2 pontos"**, violando diretamente `indicadores-matematicos.md` §3.2.

Essas falhas impedem a aprovação imediata da Etapa 1 e devem ser corrigidas no **Marco 8** antes da entrega final ao proprietário.

---

## 2. Verificação de Integridade do Repositório (Zero Código Android)

- **Arquivos `.kt`, `.java`, `build.gradle*`, `AndroidManifest.xml` encontrados:** **0** (`PASS`).
- **Total de documentos Markdown auditados em `docs/`:** **26 arquivos** (`research/`: 3, `clinical/`: 5, `architecture/`: 5, `design/`: 3, `compliance/`: 3, `quality/`: 3, `project/`: 3, raiz: `README.md`).

---

## 3. Resumo dos 15 Critérios de Conclusão (Seção 15 / Gate Etapa 1)

| ID | Critério Objetivo | Resultado | Evidência / Motivo |
| :---: | :--- | :---: | :--- |
| **`AC-E1-01`** | Pesquisa científica verificada (até 12/2026), 8 diretrizes comparadas sem falso consenso e `REF-01`–`REF-33` consistentes | **PASS** | 33/33 `REF-XX` citadas existem em `referencias-bibliograficas.md`; 6 divergências reais expostas; separação estrita pré-diagnóstico vs. pós-tratamento oncológico. |
| **`AC-E1-02`** | Catálogo de regras clínicas versionado, determinístico, todos os campos obrigatórios e `TC-001`–`TC-037` | **PASS** *(com ressalva NC-08)* | **29 regras** completas (100% com todos os campos obrigatórios) e 37/37 `TC-001`–`TC-037` rastreados; porém `README.md` e `roadmap.md` ainda dizem "24 regras" (`NC-08`). |
| **`AC-E1-03`** | Especificação matemática formal sem ambiguidade e exemplos recalculados | **PASS** | Todos os 5 exemplos de `indicadores-matematicos.md` e 9 cálculos dos `TC-*` recalculados em Python (`Decimal`, `ROUND_HALF_UP`) com **100% de exatidão**. |
| **`AC-E1-04`** | Contrato do motor clínico puro, 4 camadas, `ExplainabilityRecord`, fluxogramas Mermaid válidos | **PASS** *(com ressalva NC-01)* | 5 fluxogramas Mermaid sem erros de sintaxe; pipeline 6 estágios e `ExplainabilityRecord` completos. Apenas unidade `PG_ML` ausente em `motor-clinico.md` L61 e `RULE-PRE-005` L177. |
| **`AC-E1-05`** | Gate Oncológico (`RULE-GATE-001`) consistente em clínica, UI (`T02`), arquitetura e sync | **FAIL** | Contradição direta (`NC-03`): clínica/`TC-002` liberam registro/gráfico neutro em `ONCOLOGY_BLOCKED`, enquanto `especificacao-ui-ux.md` (§5.5) e `arquitetura-android.md` (§4.2) bloqueiam tudo exceto exportação de existentes. Além disso, `modelo-dados.md` omite 4 das 5 flags oncológicas (`NC-01`). |
| **`AC-E1-06`** | Enquadramento regulatório ANVISA separado (Pessoal / Pública / Comercial) sem dispensa leviana | **PASS** *(com ressalva NC-02)* | Separação impecável das 3 fases sob Lei 6.360/76, RDC 657/2022, RDC 751/2022 (Regra 11), RDC 848/2024 e RDC 665/2022. Ressalva: L89 cita `PSADT` e ajuste conceitual 5-ARI (`NC-02`). |
| **`AC-E1-07`** | Privacidade LGPD e Google Play especificadas e referenciadas corretamente | **FAIL** | Conteúdo de `docs/compliance/lgpd.md` é excelente, mas `criterios-aceitacao.md` (`AC-E1-07`, L22) aponta para dois arquivos **inexistentes**: `privacidade-lgpd.md` e `google-play-compliance.md` (`NC-05`). |
| **`AC-E1-08`** | Matriz de riscos ISO 14971 completa (`CLN`, `REG`, `SEC`, `TEC`, `UX`) | **PASS** *(com ressalva NC-02)* | 20 riscos classificados com mitigações e risco residual. Ressalva: `CLN-05` cita `PSADT` (`NC-02`). |
| **`AC-E1-09`** | Direção visual oficial (1º design Stitch aprovado; Obsidian rejeitado), `T01`–`T16` e coerência clínica | **FAIL** | Correção Oficial (rejeição do Obsidian, zero tokens `obsidian-*`) respeitada e `T01`–`T16` batem com `:feature:*`. Porém `especificacao-ui-ux.md` viola `indicadores-matematicos.md` ao exigir "taxa anualizada entre 2 pontos" em `T10` (`NC-04`), contradiz `T02` (`NC-03`) e lista 15 telas com rotas em PT (`NC-09`). |
| **`AC-E1-10`** | Arquitetura Android multimódulo, `modelo-dados.md`, `decisao-rust-kotlin.md` e flavors coerentes com o motor clínico | **FAIL** | `modelo-dados.md` omite 7 grupos de campos exigidos pelas regras clínicas (`NC-01`); `arquitetura-android.md`, `modelo-dados.md` e `decisao-rust-kotlin.md` citam `PSADT` e ajuste conceitual 5-ARI proibidos na v1 (`NC-02`); divergência de enums/versão (`NC-06`). |
| **`AC-E1-11`** | Segurança e biometria livres de APIs legadas (`minSdk 30`, proibição `EncryptedSharedPreferences`) | **PASS** *(com ressalva NC-07)* | Proibição de `EncryptedSharedPreferences`, SQLCipher oficial, Keystore StrongBox/TEE, Tink e máquina de estados anti-loop presentes. Ressalva: `seguranca.md` L4 ainda menciona "API 29 ou 30" e omite `file_role` no AAD (`NC-07`). |
| **`AC-E1-12`** | Sincronização E2EE Google Drive `appDataFolder` coerente com `seguranca.md` | **FAIL** | Arquivos do cofre, Dual-Wrap, escopo `drive.appdata` e resolução de conflitos batem, mas há divergência de contrato criptográfico no **AAD** entre `seguranca.md` L101 (4 campos) e `sincronizacao-google.md` L60 (5 campos, com `|| file_role`) (`NC-07`). |
| **`AC-E1-13`** | Plano de testes e catálogo sintético (`TC-001`–`TC-088`) coerentes com `regras-clinicas.md` | **PASS** | 100% de correspondência 1-para-1 de `TC-001` a `TC-037` com `regras-clinicas.md`, expandido com `TC-038` a `TC-088` (dados 100% sintéticos). |
| **`AC-E1-14`** | Plano de validação (V&V), critérios de aceitação e links documentais íntegros | **PASS** *(com ressalvas NC-05, NC-10, NC-11)* | Pirâmide, MASVS-L2, checklist urológico e rastreabilidade sólidos; corrigir `AC-E1-07` (`NC-05`), `roadmap.md` (`NC-11`) e links `file:///` em 14 arquivos (`NC-10`). |
| **`AC-E1-15`** | Isolamento de etapa respeitado (zero código Android criado) | **PASS** | Verificado via PowerShell recursivo: 0 arquivos `.kt`, `.java`, `build.gradle*` ou `AndroidManifest.xml`. |

**Placar dos 15 critérios:** **10 PASS** (5 com ressalvas) | **5 FAIL** (`AC-E1-05`, `AC-E1-07`, `AC-E1-09`, `AC-E1-10`, `AC-E1-12`).

---

## 4. Tabela Detalhada de Não-Conformidades (`NC-01` a `NC-11`)

| ID | Severidade | Eixo | Arquivos Afetados | Evidência Exata | Ação Corretiva Recomendada |
| :---: | :---: | :--- | :--- | :--- | :--- |
| **`NC-01`** | **CRÍTICA** | Eixo 3 (Clínica × Dados) | `docs/architecture/modelo-dados.md` (§3.1, §3.3, §3.7, §3.9); `docs/clinical/motor-clinico.md` (L61); `docs/clinical/regras-clinicas.md` (L177) | Faltam no schema Room 7 entradas obrigatórias do motor clínico: **(1)** sintomas/DRE suspeito (`has_luts`, `has_visible_hematuria`, `has_suspicious_dre`) de `RULE-RISK-003`; **(2)** 4 flags oncológicas (`on_active_surveillance`, `has_prior_radical_prostatectomy`, `has_prior_prostate_radiotherapy`, `on_androgen_deprivation_therapy`) de `RULE-GATE-001`; **(3)** `high_polygenic_risk_score` de `RULE-RISK-002`; **(4)** `is_undetectable` e `detection_limit_ng_ml` em `psa_exam` (que hoje exige `psa_total_original > 0`, L214, quebrando `TC-038`/`TC-039`); **(5)** `NG_DL` e `PG_ML` em `psa_exam.original_unit` (L213 só tem `NG_ML`, `UG_L`; `PG_ML` também falta em `motor-clinico.md` L61 e `RULE-PRE-005` L177); **(6)** dimensões `length_cm`, `width_cm`, `height_cm` em `complementary_exam` para o elipsoide (`FORMULA-PSAD-001`); **(7)** `guideline_profile` em `patient_profile` e `clinical_interpretation_snapshot`. | Adicionar todas as colunas/enums ausentes em `modelo-dados.md` (incluindo diagrama ER), ajustar a restrição de `psa_total_original` para `>= 0` (com `is_undetectable` + `detection_limit_ng_ml`) e incluir `PG_ML` em `motor-clinico.md` e `regras-clinicas.md` (`RULE-PRE-005`). |
| **`NC-02`** | **CRÍTICA** | Eixo 3 (Escopo Clínico × Arquitetura) | `docs/architecture/arquitetura-android.md` (L14, L110, L192); `docs/architecture/modelo-dados.md` (L20, L342); `docs/architecture/decisao-rust-kotlin.md` (L14, L58); `docs/compliance/enquadramento-anvisa.md` (L89); `docs/compliance/matriz-riscos.md` (L39) | `regras-clinicas.md` (§1, L22 e L26) e `indicadores-matematicos.md` (§6.2) **proíbem** estimar tempo de duplicação tumoral (`PSADT`) na v1 e **proíbem** multiplicação/ajuste conceitual `×2` em 5-ARIs (adotando monitoramento pelo *nadir*). Contudo, os 5 arquivos listados ainda incluem `PSADT` (até com menção a logaritmo natural `ln`) e `FIVE_ARI_CONCEPTUAL_ADJUSTMENT` como indicadores da v1. | Remover `PSADT` de todos os indicadores da v1 nesses 5 documentos (registrando-o apenas como eventual v2 oncológica) e substituir "ajuste conceitual de 5-ARI" por "monitoramento a partir do *nadir* sob 5-ARI (`FIVE_ARI_NADIR`)". |
| **`NC-03`** | **CRÍTICA** | Eixo 3 & 4 (Gate Oncológico) | `docs/clinical/regras-clinicas.md` (L55); `docs/clinical/motor-clinico.md` (L94); `docs/clinical/fluxogramas.md` (L20); `docs/quality/plano-testes.md` (`TC-002`, L84); `docs/project/decisoes-arquiteturais.md` (`ADR-003`, L42) **vs.** `docs/design/especificacao-ui-ux.md` (§5.5, L116–124); `docs/architecture/arquitetura-android.md` (§4.2, L148) | Contradição direta de especificação: os 5 primeiros documentos determinam que `ONCOLOGY_BLOCKED` bloqueia 100% do motor preventivo mas **mantém liberados registro de novos exames, histórico cronológico, gráficos neutros e exportação**. Já `especificacao-ui-ux.md` (§5.5) e `arquitetura-android.md` (L148) determinam que `T02` bloqueia todas as rotas (sem gráficos/sem novos exames), permitindo apenas exportar registros prévios, revisar resposta do perfil e ler referências (`T16`). | Unificar o contrato de `T02`: atualizar `especificacao-ui-ux.md` (§5.5) e `arquitetura-android.md` (§4.2) para permitir o modo documental neutro (registro, histórico, gráfico neutro sem limiares preventivos e exportação) com o motor preventivo 100% bloqueado — alinhando 100% a `RULE-GATE-001`, `ADR-003` e `TC-002`. |
| **`NC-04`** | **ALTA** | Eixo 2 & 4 (Matemática × UI) | `docs/design/especificacao-ui-ux.md` (§7, Tela 6 — Comparação Entre Exames, L151) | `especificacao-ui-ux.md` L151 exige exibir na tela `T10` *"taxa anualizada entre os pontos (`Calculado`)"*. Isso viola diretamente `indicadores-matematicos.md` (§3.2, L79–80) e `RULE-DATA-001` (L610), que proíbem a taxa anualizada de 2 pontos ($\frac{P_2-P_1}{\Delta t}$) por amplificar ruído biológico ($CV_I \approx 15\text{–}20\%$). | Remover *"e taxa anualizada entre os pontos"* da especificação de `T10` em `especificacao-ui-ux.md`, mantendo apenas $\Delta\text{PSA}$, $\Delta\%\text{PSA}$ (com guarda de zero/indetectável) e intervalo exato. |
| **`NC-05`** | **ALTA** | Eixo 5 (Qualidade / Compliance) | `docs/quality/criterios-aceitacao.md` (§1, `AC-E1-07`, L22) | `AC-E1-07` lista como evidências obrigatórias `docs/compliance/privacidade-lgpd.md` e `docs/compliance/google-play-compliance.md`, arquivos que **não existem** no repositório (o conteúdo real reside em `docs/compliance/lgpd.md`). | Atualizar `AC-E1-07` em `criterios-aceitacao.md` para referenciar `docs/compliance/lgpd.md`. |
| **`NC-06`** | **ALTA** | Eixo 3 (Contrato Dados × Motor) | `docs/architecture/modelo-dados.md` (§3.8 L320/L323, §3.9 L340); `docs/architecture/arquitetura-android.md` (L17, L109) | Inconsistência de contratos entre documentos: (a) `catalog_version_id` em `modelo-dados.md` cita `"2026.1.0"` em vez de `"1.0.0-v1-2026.12"`; (b) `eligibility_status` (`ELIGIBLE_PREVENTIVE`, `BLOCKED_PRIOR_CANCER`, etc.) diverge de `engineStatus` em `motor-clinico.md` (`EVALUATED`, `ONCOLOGY_BLOCKED`, `INVALID_INPUT`, `INSUFFICIENT_DATA`); (c) lista de diretrizes cita apenas 4 (`SBU, AUA, EAU, USPSTF`) em vez dos 8 perfis de `regras-clinicas.md`. | Alinhar `catalog_version_id` (`1.0.0-v1-2026.12`), os nomes de enum de `engineStatus` e a lista completa dos 8 perfis de diretrizes em `modelo-dados.md` e `arquitetura-android.md`. |
| **`NC-07`** | **MÉDIA** | Eixo 3 (Segurança × Sync) | `docs/architecture/seguranca.md` (L4, L101) vs. `docs/architecture/sincronizacao-google.md` (L60) | (a) Divergência no AAD do AES-256-GCM: `seguranca.md` L101 usa 4 campos (`format_version \|\| profile_uuid \|\| key_version \|\| upload_timestamp`), enquanto `sincronizacao-google.md` L60 usa 5 campos (`... \|\| file_role`); implementar ambos causaria `AEADBadTagException` na sincronização. (b) `seguranca.md` L4 mantém `minSdk` ambíguo ("API 29 ou preferencialmente API 30") enquanto `arquitetura-android.md` e `ADR-008` fixam `minSdk = 30`. | Padronizar `seguranca.md` L101 para incluir `\|\| file_role` no AAD e fixar `minSdk = 30` na L4 conforme `ADR-008`. |
| **`NC-08`** | **MÉDIA** | Eixo 2 & 5 (Contagem de Regras) | `docs/README.md` (L18); `docs/project/roadmap.md` (L34); `docs/clinical/regras-clinicas.md` | `README.md` e `roadmap.md` afirmam que o catálogo possui **"24 regras"**, mas `regras-clinicas.md` contém **29 regras** (`1 GATE + 5 PRE + 5 ABS + 4 EVO + 2 FREE + 3 DENS + 3 RISK + 4 FREQ + 2 DATA = 29`, além da subcondição `RULE-PRE-003B`). | Atualizar para **29 regras** em `docs/README.md` e `docs/project/roadmap.md`. |
| **`NC-09`** | **MÉDIA** | Eixo 4 (Design / Inventário) | `docs/design/especificacao-ui-ux.md` (L45, §3.2–§3.3, §7 L144–160) vs. `docs/design/inventario-telas.md` (§3) | `especificacao-ui-ux.md` cita "15 telas" (agrupando `T03` e `T02` na linha 15) e rotas em PT (`exame/form`, `gate/biometria`), enquanto `inventario-telas.md` e `arquitetura-android.md` definem **16 telas (`T01`–`T16`)** e rotas em EN (`exam/form`, `gate/biometric_lock`). Em `T08` (L149), faltam as unidades `ng/dL`/`pg/mL`, padrão de calibração (`WHO 96/670`/`Hybritech`) e opção de valor indetectável (`< X`). | Atualizar `especificacao-ui-ux.md` para 16 telas (`T01`–`T16`), alinhar rotas às de `inventario-telas.md` e incluir os campos clínicos faltantes em `T08`. |
| **`NC-10`** | **MÉDIA** | Eixo 5 (Portabilidade Documental) | 14 arquivos em `docs/` (`arquitetura-android.md`, `modelo-dados.md`, `sincronizacao-google.md`, `fluxogramas.md`, `limitacoes-clinicas.md`, `motor-clinico.md`, `regras-clinicas.md`, `enquadramento-anvisa.md`, `lgpd.md`, `matriz-riscos.md`, `inventario-telas.md`, `criterios-aceitacao.md`, `plano-testes.md`, `plano-validacao.md`) | Embora `docs/README.md` e `docs/project/decisoes-arquiteturais.md` usem links relativos válidos (0 links quebrados), esses 14 arquivos usam URIs absolutas dependentes da máquina (`file:///d:/dev/projetos/antigravity/prostate_tracker/...`), que quebram no GitHub, Linux/macOS ou outros diretórios. | Converter todos os links `file:///d:/...` nos 14 arquivos para caminhos relativos Markdown portáveis (`../architecture/seguranca.md`, etc.). |
| **`NC-11`** | **BAIXA** | Eixo 5 (Roadmap × Qualidade) | `docs/project/roadmap.md` (L35) | O critério de saída da Fase 2.1 em `roadmap.md` exige `TC-001` a `TC-037`, omitindo `TC-038` a `TC-050` (divisão por zero, indetectáveis e boundary values) exigidos por `criterios-aceitacao.md` (`AC-ENG-02`) e `plano-validacao.md` (§2.1). | Atualizar `roadmap.md` L35 para `TC-001` a `TC-050`. |

---

## 5. Pontos Fortes Verificados (Sem Não-Conformidades)

Para registro equilibrado de QA, os seguintes eixos passaram integralmente na auditoria independente:
1. **Rigor Científico (`docs/research/*`):** Todas as 33 referências (`REF-01`–`REF-33`) existem, estão corretamente citadas e hierarquizadas; 6 divergências reais entre diretrizes são expostas sem fabricar falso consenso; fronteira pré-diagnóstico vs. pós-tratamento oncológico é cristalina.
2. **Aritmética e Fórmulas (`indicadores-matematicos.md`):** 100% dos cálculos (ΔPSA, Δ%PSA, PSAV OLS, `%fPSA`, elipsoide `0,52`, PSAD, *nadir* 5-ARI e os 9 cálculos em `TC-019`–`TC-027`) conferidos via Python (`Decimal`, `ROUND_HALF_UP`) sem nenhum erro.
3. **Sintaxe Mermaid (`fluxogramas.md`):** Todos os 5 fluxogramas possuem rótulos com parênteses corretamente entre aspas e zero conexões quebradas.
4. **Correção Oficial do Design System (`design-system.md` / `inventario-telas.md`):** Primeiro design do Google Stitch preservado e refinado; conceito *Obsidian Clinical Intelligence* formalmente rejeitado; zero tokens `obsidian-*`; política anti-semáforo oncológico e contraste WCAG AA (`>= 4.5:1`) documentados; 16 telas (`T01`–`T16`) alinhadas 1-para-1 aos módulos `:feature:*`.
5. **Conformidade Regulatória (`enquadramento-anvisa.md` / `lgpd.md`):** Separação rigorosa entre Fase Pessoal, Fase de Distribuição Pública (Caminho A vs. Caminho B) e Fase Comercial, sem declarar dispensa leviana; LGPD Art. 11 e Resoluções ANPD 15/2024 e 18/2024 corretamente aplicados.
6. **Rastreabilidade de Testes (`plano-testes.md`):** Correspondência exata 1-para-1 de `TC-001` a `TC-037` com `regras-clinicas.md`, ampliada para `TC-088` com dados 100% sintéticos.
---

## 6. Rodada 2 — Re-Auditoria Independente (Pós-Marco 8)

**Data da Re-Auditoria:** 05/12/2026  
**Escopo:** Verificação objetiva (script automatizado + leitura direta dos arquivos modificados) do fechamento de 100% das não-conformidades `NC-01` a `NC-11`, integridade de links relativos nos 27 arquivos de `docs/` e ausência de código Android.

### 6.1. Matriz de Encerramento das Não-Conformidades (`NC-01` a `NC-11`)

| ID | Severidade Original | Status Rodada 2 | Evidência Objetiva Verificada nos Arquivos |
| :---: | :---: | :---: | :--- |
| **`NC-01`** | CRÍTICA | **FECHADA (PASS)** | Todos os 16 campos/tokens (`has_luts`, `has_visible_hematuria`, `has_suspicious_dre`, 4 flags oncológicas adicionais, `high_polygenic_risk_score`, `is_undetectable`, `detection_limit_ng_ml`, `NG_DL`, `PG_ML`, `length_cm`, `width_cm`, `height_cm`, `guideline_profile`) verificados presentes em [modelo-dados.md](../architecture/modelo-dados.md); `PG_ML` / `pg/mL` confirmados em [motor-clinico.md](../clinical/motor-clinico.md) e [regras-clinicas.md](../clinical/regras-clinicas.md). |
| **`NC-02`** | CRÍTICA | **FECHADA (PASS)** | Inspecionadas 100% das ocorrências nos 5 arquivos ([arquitetura-android.md](../architecture/arquitetura-android.md), [modelo-dados.md](../architecture/modelo-dados.md), [decisao-rust-kotlin.md](../architecture/decisao-rust-kotlin.md), [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md), [matriz-riscos.md](../compliance/matriz-riscos.md)): `PSADT` e ajuste multiplicativo `×2` de 5-ARI constam exclusivamente como **excluídos da v1** (`PSADT` restrito a eventual v2 oncológica; 5-ARI tratado via `FIVE_ARI_NADIR`). |
| **`NC-03`** | CRÍTICA | **FECHADA (PASS)** | [especificacao-ui-ux.md](../design/especificacao-ui-ux.md) (§5.5 e §7 `T02`/`T04`/`T07`/`T11`/`T14`) e [arquitetura-android.md](../architecture/arquitetura-android.md) (§4.2 Gate 3) 100% alinhados a `RULE-GATE-001`, `ADR-003` e `TC-002`: motor preventivo 100% bloqueado + modo documental neutro liberado com banner permanente não-dispensável. |
| **`NC-04`** | ALTA | **FECHADA (PASS)** | [especificacao-ui-ux.md](../design/especificacao-ui-ux.md) (§7 `T10`, L155) removeu o cálculo de taxa anualizada entre 2 pontos e passou a declarar expressamente sua proibição conforme `indicadores-matematicos.md` §3.2 e `RULE-DATA-001`. |
| **`NC-05`** | ALTA | **FECHADA (PASS)** | [criterios-aceitacao.md](criterios-aceitacao.md) (`AC-E1-07`) corrigido para referenciar [lgpd.md](../compliance/lgpd.md); zero referências aos arquivos inexistentes. |
| **`NC-06`** | ALTA | **FECHADA (PASS)** | [modelo-dados.md](../architecture/modelo-dados.md) e [arquitetura-android.md](../architecture/arquitetura-android.md) alinhados a `1.0.0-v1-2026.12`, `engineStatus` (`EVALUATED`, `ONCOLOGY_BLOCKED`, `INVALID_INPUT`, `INSUFFICIENT_DATA`) e aos 8 perfis de diretrizes. |
| **`NC-07`** | MÉDIA | **FECHADA (PASS)** | [seguranca.md](../architecture/seguranca.md) atualizado com AAD de 5 campos (`|| file_role`, idêntico a [sincronizacao-google.md](../architecture/sincronizacao-google.md)) e `minSdk = 30` fixado na L4 conforme `ADR-008`. |
| **`NC-08`** | MÉDIA | **FECHADA (PASS)** | [README.md](../README.md) e [roadmap.md](../project/roadmap.md) atualizados para **29 regras** (`0` ocorrências restantes de "24 regras"). |
| **`NC-09`** | MÉDIA | **FECHADA (PASS)** | [especificacao-ui-ux.md](../design/especificacao-ui-ux.md) alinhado para **16 telas (`T01`–`T16`)**, rotas em EN de [inventario-telas.md](../design/inventario-telas.md) e campos completos em `T08` (`ng/dL`, `pg/mL`, calibração `WHO 96/670`/`Hybritech`, resultado indetectável). |
| **`NC-10`** | MÉDIA | **FECHADA (PASS)** | Verificado via script em todos os 27 arquivos de `docs/`: **0** URIs `file:///` e **0** links relativos quebrados. |
| **`NC-11`** | BAIXA | **FECHADA (PASS)** | [roadmap.md](../project/roadmap.md) Fase 2.1 atualizado para exigir `TC-001` a `TC-050`. |

### 6.2. Placar Final dos 15 Critérios do Gate Etapa 1 (Rodada 2)

| Critérios | Rodada 1 | Rodada 2 (Final) |
| :--- | :---: | :---: |
| **`AC-E1-01` a `AC-E1-15`** | 10 PASS / 5 FAIL | **15 PASS / 0 FAIL (100%)** |
| **Código Android no Repositório** | 0 arquivos | **0 arquivos (`PASS`)** |
| **Links Relativos Quebrados / URIs `file:///`** | 0 quebrados / 14 com `file:///` | **0 quebrados / 0 `file:///` (`PASS`)** |

### 6.3. Parecer Final do Auditor Independente

> **VEREDITO FINAL:** **`APROVADO`**  
> O pacote documental da **Etapa 1** do projeto **PROSTATE TRACKER** está íntegro, matematicamente exato, clinicamente seguro, regulatoriamente rigoroso e arquiteturalmente consistente de ponta a ponta. O projeto está **liberado no Gate de Qualidade da Etapa 1**, aguardando exclusivamente a aprovação explícita do proprietário (`DEC-01` em [pendencias.md](../project/pendencias.md)) antes do início de qualquer código Android na Etapa 2.
