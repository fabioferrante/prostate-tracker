# Plano de Testes e Catálogo de Dados Sintéticos — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão do Documento:** `1.0.0`  
**Data de Referência:** `05/12/2026`  
**Escopo:** Engenharia de Qualidade e Testes da v1 Android Nativo (Kotlin + Jetpack Compose) — Acompanhamento longitudinal preventivo/pré-diagnóstico de PSA.  
**Documentos Base:**
- [regras-clinicas.md](../clinical/regras-clinicas.md) (`RuleCatalogVersion = 1.0.0-v1-2026.12`, `RULE-*`, `TC-001` a `TC-037`)
- [indicadores-matematicos.md](../clinical/indicadores-matematicos.md) (`FORMULA-*`)
- [motor-clinico.md](../clinical/motor-clinico.md)
- [seguranca.md](../architecture/seguranca.md) e [sincronizacao-google.md](../architecture/sincronizacao-google.md)
- [arquitetura-android.md](../architecture/arquitetura-android.md)
- [especificacao-ui-ux.md](../design/especificacao-ui-ux.md), [design-system.md](../design/design-system.md) e [inventario-telas.md](../design/inventario-telas.md)
- [matriz-riscos.md](../compliance/matriz-riscos.md) e [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md)

---

## 1. Objetivo, Escopo e Invariantes Inegociáveis

Este Plano de Testes define a cobertura obrigatória de verificação funcional, clínica, matemática, arquitetural, de segurança, sincronização, internacionalização, aparência e acessibilidade do **PROSTATE TRACKER v1**.

### 1.1. Invariantes Bloqueadores (Falha em qualquer item reprova o build imediatamente)
1. **Gate Oncológico Absoluto (`RULE-GATE-001`):** Nenhum perfil com diagnóstico prévio de câncer de próstata (ou vigilância ativa, prostatectomia, radioterapia, ADT) pode receber qualquer interpretação preventiva, limiar de rastreamento ou sugestão de periodicidade.
2. **Determinismo e Zero IA Generativa:** Mesma entrada (`ClinicalEngineInput`) + mesma `RuleCatalogVersion` + mesma `referenceDate` geram exatamente o mesmo `ClinicalInterpretationSnapshot` e o mesmo `snapshotIntegrityHash` (SHA-256).
3. **Integridade Matemática:** Todos os cálculos financeiros/clínicos executam em precisão exata (`BigDecimal` ou IEEE 754 com arredondamento `HALF_UP` somente na saída final); **zero** ocorrências de `NaN`, `Infinity`, `ArithmeticException` (divisão por zero) ou substituição silenciosa de valores indetectáveis (`< 0,01` / `< 0,05`) por `0`.
4. **Proibições Clínicas:** Nunca diagnosticar câncer; nunca indicar biópsia por exame isolado ou por `PSAV` isolada; nunca aplicar multiplicação cega `×2` como valor oficial de PSA em usuários de 5-ARI; nunca apresentar queda de PSA como prova de ausência de câncer.
5. **Privacidade Zero-Knowledge e Offline-First:** Zero PHI/PII em `Logcat`, em nomes de arquivos no Google Drive `appDataFolder`, em backups nativos Android (`allowBackup="false"`) ou em screenshots/Recents (`FLAG_SECURE`).
6. **Separação Regulatória (ANVISA):** O build flavor `storeNeutral` não contém classes, regras ou strings do motor interpretativo (`PreventiveClinicalEngineImpl`) no artefato compilado.

---

## 2. Matriz de Cobertura dos 15 Domínios Críticos de Teste

| # | Domínio de Teste | Requisitos / Regras Cobertas | Riscos Mitigados | Casos de Teste |
| :---: | :--- | :--- | :--- | :--- |
| **1** | **Cálculos Matemáticos (`BigDecimal`, precisão, divisão por zero, indetectáveis)** | `FORMULA-UNIT-001`, `FORMULA-DELTA-001`, `FORMULA-PSAV-001`, `FORMULA-FPSA-001`, `FORMULA-PSAD-001`, `FORMULA-5ARI-001` | `CLN-05`, `UX-01` | `TC-020`, `TC-023`, `TC-026`, `TC-038` a `TC-041` |
| **2** | **Casos Limítrofes (Boundary Value Analysis)** | Limiares PSA (`2,99/3,00`, `3,99/4,00`, `9,99/10,00`), `PSA_livre == PSA_total`, `PSA_livre > PSA_total`, idades (`44/45/49/50/69/70/75`), janelas (`13/14d`, `179/180d`, `547/548d`) | `CLN-04`, `CLN-05`, `UX-01` | `TC-012`, `TC-014`, `TC-042` a `TC-050` |
| **3** | **Dados Ausentes / Histórico Insuficiente** | `RULE-DATA-001`, `RULE-DATA-002`, `INSUFFICIENT_DATA`, `NOT_APPLICABLE_*` | `CLN-05` | `TC-010`, `TC-013`, `TC-036`, `TC-037`, `TC-049` |
| **4** | **Unidades Diferentes e Normalização Canônica** | `RULE-PRE-005`, `FORMULA-UNIT-001` (`ng/mL`, `µg/L`, `ng/dL`, `pg/mL`) | `UX-01`, `CLN-05` | `TC-011`, `TC-041` |
| **5** | **Laboratórios, Métodos e Calibração** | `RULE-PRE-004` (`WHO 96/670` vs `Hybritech`, `CALIBRATION_UNKNOWN`, viés 15–25%, `CAUTION_LAB_CHANGE_IN_SERIES`) | `CLN-03` | `TC-009`, `TC-010` |
| **6** | **Medicamentos 5-ARI (Finasterida / Dutasterida)** | `RULE-PRE-002` (`< 6m`), `RULE-PRE-003` (`≥ 6m`), `RULE-PRE-003B` (elevação sobre *nadir*), veto de `×2` cego, `NOT_APPLICABLE_5ARI_TRANSITION` | `CLN-02` | `TC-006`, `TC-007`, `TC-008`, `TC-027`, `TC-048`, `TC-050` |
| **7** | **Condições de Interferência Pré-Analítica** | `RULE-PRE-001` (prostatite, ITU, retenção/cateterismo, biópsia/cistoscopia `< 6 sem`, ejaculação/ciclismo `< 48h`, pós-DRE) | `CLN-03` | `TC-004`, `TC-005`, `TC-049` |
| **8** | **Gate Oncológico Obrigatório** | `RULE-GATE-001` (`ONCOLOGY_BLOCKED` para CaP prévio, vigilância ativa, prostatectomia, radioterapia, ADT), Tela `T02` | `CLN-01`, `REG-01` | `TC-001`, `TC-002`, `TC-003`, `TC-054` |
| **9** | **Comparação Temporal e Divergências entre Diretrizes** | `BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `USPSTF_2018`, `MS_INCA_BR`, `UK_NSC_NICE_2026`; `RULE-ABS-005`, `RULE-DENS-003`, `RULE-FREQ-001` a `004` | `CLN-04` | `TC-013` a `TC-035` |
| **10** | **Sincronização Google Drive `appDataFolder`, Conflitos e Recuperação** | OAuth `drive.appdata`, E2EE AES-256-GCM + AAD, Dual-Wrap (Passphrase + Recovery Key), merge sem LWW silencioso, `Preserve-on-Conflict`, `Fail-Safe` oncológico, *Write-Ahead + Commit-Last*, falhas parciais | `SEC-03`, `SEC-04`, `TEC-04` | `TC-051` a `TC-060` |
| **11** | **Segurança, Criptografia Local, Logs, Exportação e Build Flavors** | Room + SQLCipher (`net.zetetic:sqlcipher-android`), Keystore StrongBox/TEE, Proto DataStore + Tink (zero `EncryptedSharedPreferences`), `FLAG_SECURE`, `allowBackup="false"`, R8 stripping, `toString()` redactado, `EXTRA_IS_SENSITIVE`, `FileProvider` + limpeza cache, `personal` vs `storeNeutral` | `SEC-01`, `SEC-02`, `SEC-05`, `SEC-06`, `TEC-03`, `REG-01`, `REG-02`, `REG-03` | `TC-061` a `TC-070` |
| **12** | **Biometria e Máquina de Estados de Sessão** | `SessionLockManager`, `BiometricPrompt` + `CryptoObject`, rotação, Recents sem loop, relógio monotônico `elapsedRealtime()`, fallback `DEVICE_CREDENTIAL`, `KeyPermanentlyInvalidatedException` | `SEC-01`, `TEC-01`, `TEC-02` | `TC-071` a `TC-077` |
| **13** | **Internacionalização (PT-BR / EN)** | `AppCompatDelegate.setApplicationLocales`, fallback EN, desacoplamento de `MessageKey`, vírgula/ponto decimal, expansão de texto `+30%` | `UX-01`, `UX-02` | `TC-078` a `TC-080` |
| **14** | **Aparência (Claro / Escuro / Sistema)** | `ThemeMode` em Proto DataStore, SplashScreen sem flash, paridade nas 16 telas `T01`–`T16`, ausência de tokens `obsidian-*`, política anti-semáforo oncológico | `UX-02`, `UX-03` | `TC-081` a `TC-083` |
| **15** | **Acessibilidade (WCAG AA, TalkBack, Idosos)** | TalkBack + semântica Compose Canvas, contraste `>= 4.5:1` / `>= 3.0:1`, alvos `>= 48dp × 48dp`, `fontScale` 200% (empilhamento `>= 1.5f`), movimento reduzido `0ms`, `LiveRegionMode.Polite` | `UX-02`, `UX-03` | `TC-084` a `TC-088` |

---

## 3. Detalhamento Técnico dos Cenários por Domínio

### 3.1. Precisão Matemática e Regras de Arredondamento
- Todos os cálculos de `FORMULA-UNIT-001`, `FORMULA-DELTA-001`, `FORMULA-PSAV-001`, `FORMULA-FPSA-001`, `FORMULA-PSAD-001` e `FORMULA-5ARI-001` utilizam `BigDecimal` com precisão intermediária de no mínimo **10 dígitos significativos** (`MathContext.DECIMAL64` ou `scale = 10` em divisões) e arredondamento final **`RoundingMode.HALF_UP`**:
  - PSA normalizado e $\Delta\text{PSA}$: **2 casas decimais** (3 casas se `< 0,10` e informado no laudo).
  - $\Delta\%\text{PSA}$ e `%fPSA`: **1 casa decimal**.
  - `PSAV` (OLS): **2 casas decimais** (`ng/mL/ano`), usando $\Delta t_{\text{anos}} = \Delta t_{\text{dias}} / 365{,}25$.
  - Volume elipsoide ($L \times W \times H \times 0{,}52$): armazenado com precisão intermediária, exibido com **1 casa decimal** (`cm³`), mas a divisão da `PSAD` usa o volume **não arredondado** para evitar erro cumulativo.
  - `PSAD`: armazenada com **3 casas decimais**, exibida com **2 casas** (ou **3 casas** quando dentro de `±0,01` dos cortes `0,10`, `0,15`, `0,20`).

### 3.2. Análise de Valores Limítrofes (Boundary Value Analysis)
Cada limiar clínico ou matemático deve ser testado nos três pontos críticos (`limiar - ε`, `limiar`, `limiar + ε`):
- **Limiar de PSA `3,00 ng/mL`:** `2,99` vs `3,00` vs `3,01` — verificando que `BR_CONJUNTAS_2026` / `EAU_2026` / `NCCN_2026` usam `> 3,00` (estrito), enquanto `ACS_2026` usa `>= 3,00` (inclusivo).
- **Limiar de PSA `4,00 ng/mL` (NCCN > 75 anos e zona cinzenta clássica `%fPSA`):** `3,99` vs `4,00` vs `4,01`.
- **Limiar de PSA `10,00 ng/mL` (`RULE-ABS-003` e teto da zona cinzenta `%fPSA`):** `9,99` vs `10,00` (ainda zona cinzenta, não dispara `RULE-ABS-003`) vs `10,01` (dispara `RULE-ABS-003` e `RULE-FREE-002`).
- **Relação Física PSA Livre/Total:** `PSA_livre = 0,00` (válido, `0,0%`), `PSA_livre == PSA_total` (válido, `100,0%`), `PSA_livre = PSA_total + 0,01` (rejeitado por `RULE-PRE-005`).
- **Idades Limítrofes (calculadas exatamente na `referenceDate` considerando anos bissextos):** `44` vs `45` (alto risco BR/EAU/ACS), `49` vs `50` (risco padrão BR/EAU/AUA/ACS), `69` vs `70` (individualização AUA/ACS/USPSTF), `75` vs `76` (interrupção BR/NCCN).
- **Janelas Temporais:** confirmação `RULE-ABS-002` (`13` vs `14` dias); estabilização 5-ARI (`179` vs `180` dias); janela `PSAV` (`547` vs `548` dias = 18 meses); validade de volume prostático (`365` vs `366+` dias / `12` meses).

---

## 4. Catálogo Completo de Dados Sintéticos (`TC-001` a `TC-088`)

> **Garantia de Privacidade de QA:** 100% dos registros abaixo são **estritamente sintéticos/fictícios**, gerados apenas para validação determinística. Nenhum nome, data de nascimento, exame ou dado pessoal real foi utilizado. Data de referência padrão salvo indicação em contrário: **`2026-12-05`**.

### 4.1. Parte A — Suíte Clínica Principal (`TC-001` a `TC-037`, Rastreabilidade 1-para-1 com `regras-clinicas.md`)

| ID | Perfil Sintético & Entradas Exatas (`BigDecimal`) | Regras / Fórmulas Esperadas | Saída Esperada (4 Camadas + Hard Invariants) |
| :--- | :--- | :--- | :--- |
| **`TC-001`** | Homem 62a (`1964-06-10`), `hasPriorRadicalProstatectomy = true`, PSA = `0.40 ng/mL` (`2026-11-20`), `BR_CONJUNTAS_2026`. | `RULE-GATE-001` | `engineStatus = ONCOLOGY_BLOCKED`. Camada 1 preserva `0.40 ng/mL`. Camadas 2–4 preventivas **vazias**. Zero menção a "PSA normal" ou limiar `3,0`. |
| **`TC-002`** | Homem 68a (`1958-03-15`), `hasPriorProstateRadiotherapy = true`, PSA = `2.10 ng/mL` (`2026-11-15`), `EAU_2026`. | `RULE-GATE-001` | `engineStatus = ONCOLOGY_BLOCKED`. Registro, gráfico neutro e exportação PDF liberados; zero regras preventivas. |
| **`TC-003`** | Homem 64a (`1962-09-01`), `onActiveSurveillance = true`, PSA = `5.20 ng/mL` (`2026-11-10`), `NCCN_2026`. | `RULE-GATE-001` | `engineStatus = ONCOLOGY_BLOCKED`. Zero disparo de `RULE-ABS-001` ou `RULE-FREQ-001`. |
| **`TC-004`** | Homem 55a (`1971-04-20`), `BR_CONJUNTAS_2026`, PSA = `6.80 ng/mL` (`2026-11-25`), flag `ACUTE_OR_RECENT_PROSTATITIS_LT_6W`. | `RULE-PRE-001`, `RULE-ABS-001` (com marcador `CONFOUNDED_PREANALYTICAL`) | Exame marcado `CONFOUNDED_PREANALYTICAL`; `clinical.pre.transient_interference_detected` orienta aguardar `4–6 semanas` após resolução antes de repetir. |
| **`TC-005`** | Homem 52a (`1974-07-02`), `BR_CONJUNTAS_2026`, PSA = `3.40 ng/mL` (`2026-12-01`), flag `VIGOROUS_CYCLING_LT_48H` (12h antes). | `RULE-PRE-001`, `RULE-ABS-001` | Flag `CONFOUNDED_PREANALYTICAL`; orienta abstinência de `48h` antes de nova coleta confirmatória. |
| **`TC-006`** | Homem 61a (`1965-05-12`), `FINASTERIDE_5MG` iniciada em `2026-09-05` (`91 dias` / 3 meses), PSA = `2.40 ng/mL` (`2026-12-01`). | `RULE-PRE-002`, `FORMULA-5ARI-001` | `fiveAriNadir = INSUFFICIENT_DATA` (`< 180 dias`). `clinical.pre.five_ari_stabilizing`. **Proibido** exibir `4.80 ng/mL` (`×2`) como valor oficial. |
| **`TC-007`** | Homem 63a (`1963-08-19`), `DUTASTERIDE_0_5MG` desde `2025-06-01` (18m), exames pós-6m: `1.10` (`2026-03-01`), `1.10` (`2026-11-15`). | `RULE-PRE-003`, `RULE-ABS-004`, `FORMULA-5ARI-001` | `fiveAriNadir = 1.10 ng/mL`, `deltaFromNadir = 0.00`. Exibe valor observado `1.10 ng/mL` + nota de supressão ~50%. Não dispara `RULE-PRE-003B`. |
| **`TC-008`** | Homem 65a (`1961-10-05`), `FINASTERIDE_5MG` desde `2024-11-01` (25m), exames pós-6m: `1.00` (`2025-07-01`), `1.40` (`2026-07-01`), `1.70` (`2026-11-01`), mesmo lab, sem confundidor. | `RULE-PRE-003` + **`RULE-PRE-003B`**, `FORMULA-5ARI-001` | `fiveAriNadir = 1.00 ng/mL`, `deltaFromNadir = +0.70 ng/mL`. Elevação confirmada sobre *nadir* dispara `clinical.pre.five_ari_confirmed_rise_above_nadir` e **suprime** tranquilização de `RULE-ABS-004` apesar de `1.70 < 3.00`. |
| **`TC-009`** | Homem 58a (`1968-02-14`), Ex1: Lab A (`WHO_96_670`) = `2.60` (`2026-01-10`); Ex2: Lab B (`HYBRITECH`) = `3.20` (`2026-11-10`). | `RULE-PRE-004`, `RULE-ABS-001`, `FORMULA-DELTA-001` | $\Delta = +0.60\text{ ng/mL}$, $\Delta\% = +23.1\%$ com flag `LAB_CHANGED_CAUTION`. Alerta de quebra de calibração (viés esperado `15–25%`). |
| **`TC-010`** | Homem 58a (`1968-02-14`), Ex1: Lab A (`UNKNOWN`) = `2.10` (`2026-01-10`); Ex2: Lab B (`UNKNOWN`) = `2.50` (`2026-11-10`). | `RULE-PRE-004`, `RULE-DATA-002` | `changeType = LAB`, `CALIBRATION_UNKNOWN`; alerta conservador de comparabilidade + aviso de calibração ausente. |
| **`TC-011`** | Homem 55a, Ex1: `3.20 ug/L` (`2026-05-01`); Ex2: `320 ng/dL` (`2026-11-01`). | `RULE-PRE-005`, `FORMULA-UNIT-001` | Ambos normalizados exatamente para `3.20 ng/mL`; $\Delta = 0.00\text{ ng/mL}$, $\Delta\% = 0.0\%$. |
| **`TC-012`** | Homem 55a, `psaTotal = 4.00 ng/mL`, `psaFree = 4.50 ng/mL`. | `RULE-PRE-005`, `FORMULA-FPSA-001` | `engineStatus = INVALID_INPUT`, `reason = PSA_FREE_EXCEEDS_TOTAL`. Rejeição imediata no Estágio 1. |
| **`TC-013`** | Homem 54a (`1972-03-10`), assintomático, `BR_CONJUNTAS_2026`, 1 único exame: `3.80 ng/mL` (`2026-11-20`). | `RULE-ABS-001`, `RULE-DATA-001`, `RULE-ABS-005`, `RULE-FREQ-004` | 1ª elevação `> 3.00`; orienta repetição confirmatória em `4 a 6 semanas`. Nunca sugere biópsia. `deltaPsaAbs = INSUFFICIENT_DATA`. |
| **`TC-014`** | Homem 54a (`1972-03-10`), assintomático, `ACS_2026`, 1 único exame: `3.00 ng/mL` (`2026-11-20`). | `RULE-ABS-001` | Atinge limiar inclusivo `>= 3.00 ng/mL` da `ACS_2026`; recomenda repetição em `2 semanas a 3 meses`. |
| **`TC-015`** | Homem 59a (`1967-01-22`), `BR_CONJUNTAS_2026`, Ex1: `3.90` (`2026-10-01`), Ex2: `4.20` (`2026-11-15`, `45 dias`), mesmo lab, sem interferência, sem RM. | `RULE-ABS-002`, `RULE-DENS-003`, `RULE-DATA-002` | Elevação persistente confirmada (`>= 14 dias`); orienta avaliação urológica e discussão de RMmp pré-biópsia + nota de divergência `AUA_SUO_2026` (*may use*) + aviso de volume prostático ausente. |
| **`TC-016`** | Homem 66a (`1960-06-30`), `BR_CONJUNTAS_2026`, PSA = `14.50 ng/mL` (`2026-11-28`), sem flags informadas. | `RULE-ABS-003` | Elevação expressiva `> 10.00 ng/mL`; `clinical.abs.marked_elevation_priority_eval` (avaliação presencial prioritária + investigar causas agudas benignas como prostatite/retenção). |
| **`TC-017`** | Homem 56a (`1970-05-15`), `BR_CONJUNTAS_2026`, Ex1: `1.15` (`2025-11-10`), Ex2: `1.20` (`2026-11-10`). | `RULE-ABS-004`, `RULE-FREQ-001` | Abaixo de `3.00 ng/mL` **com ressalva obrigatória** de que PSA baixo não exclui câncer. |
| **`TC-018`** | Homem 55a (`1971-08-08`), assintomático, `BR_CONJUNTAS_2026`, PSA = `1.50 ng/mL`. | `RULE-ABS-005`, `RULE-FREQ-004`, `RULE-ABS-004` | Anexa `GuidelineDivergenceNote` contrastando `MS_INCA_BR` (contra rastreamento populacional) e papel do DRE (`SBU` vs `AUA_SUO_2026`). |
| **`TC-019`** | Homem 57a (`1969-09-12`), mesmo lab (`WHO_96_670`), Ex1: `1.40` (`2026-07-15`), Ex2: `2.60` (`2026-11-15`, `123 dias`). | `RULE-EVO-001`, `RULE-ABS-004`, `FORMULA-DELTA-001` | $\Delta = +1.20\text{ ng/mL}$ (`>= 0.50`), $\Delta\% = +85.7\%$ (`>= 50.0%`). Dispara `clinical.evo.abrupt_rise_check_confounders`. |
| **`TC-020`** | Homem 60a (`1966-01-10`), mesmo lab, 3 exames: `1.50` (`2024-12-01`), `1.85` (`2025-12-01`), `2.10` (`2026-12-01`). | `RULE-EVO-002`, `RULE-ABS-004`, `FORMULA-PSAV-001` | Janela `730 dias` (`1.9986 anos >= 1.50`), `n = 3`. `PSAV_OLS = +0.30 ng/mL/ano` (`0.3002...` arredondado `HALF_UP`). Exibida apenas como contexto. |
| **`TC-021`** | Homem 58a (`1968-04-04`), mesmo lab, 3 exames em 20 meses (`609 dias`): `1.00` (`2025-04-01`), `1.80` (`2026-02-01`), `2.60` (`2026-12-01`), `BR_CONJUNTAS_2026`. | `RULE-EVO-002`, **`RULE-EVO-003`**, `RULE-ABS-004` | `PSAV_OLS = +0.96 ng/mL/ano` (`> 0.75`), porém PSA `2.60 < 3.00`. Dispara veto explícito `clinical.evo.psav_alone_not_biopsy_trigger`. |
| **`TC-022`** | Homem 61a (`1965-11-01`), `BR_CONJUNTAS_2026`, Ex1: `4.10` (`2026-08-01`), Ex2: `2.70` (`2026-11-01`). | `RULE-EVO-004`, `RULE-ABS-004`, `FORMULA-DELTA-001` | $\Delta = -1.40\text{ ng/mL}$, $\Delta\% = -34.1\%$. Dispara `clinical.evo.psa_drop_does_not_exclude_cancer`. |
| **`TC-023`** | Homem 62a (`1964-02-18`), PSA total = `5.50 ng/mL`, PSA livre = `0.66 ng/mL`. | `RULE-FREE-001`, `FORMULA-FPSA-001` | `%fPSA = 12.0%` (`band = LOW_LT_15`) na zona cinzenta + alerta obrigatório de instabilidade *in vitro*. |
| **`TC-024`** | Homem 62a (`1964-02-18`), PSA total = `6.00 ng/mL`, PSA livre = `1.68 ng/mL`. | `RULE-FREE-001`, `FORMULA-FPSA-001` | `%fPSA = 28.0%` (`band = HIGH_GT_25`, compatível com HPB, sem excluir avaliação médica). |
| **`TC-025`** | Homem 55a (`1971-03-22`), PSA total = `1.80 ng/mL`, PSA livre = `0.36 ng/mL`. | `RULE-FREE-002`, `FORMULA-FPSA-001` | Camada 2 exibe `%fPSA = 20.0%`; Camada 3 marca `OUTSIDE_CLINICAL_UTILITY_ZONE` (`PSA < 2.50`). |
| **`TC-026`** | Homem 63a (`1963-05-05`), PSA = `5.00 ng/mL` (`2026-11-20`), RMmp (`2026-10-20`) volume reportado = `60.0 cm³`. | `RULE-DENS-001`, `FORMULA-PSAD-001` | `PSAD = 0.083 ng/mL/cm³` (exibição `0.08`), `band = VERY_LOW` (`< 0.10`), `isStaleVolume = false`, `modality = MP_MRI`. |
| **`TC-027`** | Homem 63a (`1963-05-05`), PSA = `5.00 ng/mL` (`2026-11-20`), `TRANSABDOMINAL_US` há 18 meses (`2025-05-10`) volume = `22.0 cm³`, em uso de `FINASTERIDE_5MG` há 24m. | `RULE-DENS-001`, `RULE-PRE-003`, `FORMULA-PSAD-001` | `PSAD = 0.227 ng/mL/cm³` (`band = HIGH`), com 3 flags simultâneas: `STALE_VOLUME_WARNING`, `LOW_PRECISION_VOLUME_MODALITY` e `uses5ARI = true`. |
| **`TC-028`** | Homem 64a (`1962-07-11`), PSA = `6.80 ng/mL` (`2026-11-10`), RMmp (`2026-10-15`) volume = `40.0 cm³`, `piradsV21Score = 3`. | `RULE-DENS-001`, `RULE-DENS-002` | `PSAD = 0.170 ng/mL/cm³` (`HIGH_INT`, `0.15–0.20`). Matriz PI-RADS 3 × PSAD 0,15–0,20 → `clinical.dens.pirads_psad_matrix_context` (forte consideração de discussão urológica). |
| **`TC-029`** | Homem negro, 46a (`1980-06-01`), assintomático, `BR_CONJUNTAS_2026`, PSA = `0.90 ng/mL`. | `RULE-RISK-001`, `RULE-ABS-004`, `RULE-FREQ-001` | Alto risco (`startAge = 45`), abaixo do limiar `3.00`, divergência registrada com `UK_NSC_NICE_2026` / `MS_INCA_BR`. |
| **`TC-030`** | Homem 41a (`1985-05-01`), `germlineMutations = [BRCA2]`, `EAU_2026`, PSA = `1.20 ng/mL`. | `RULE-RISK-002`, `RULE-FREQ-001`, `RULE-ABS-004` | Altíssimo risco genético (`startAge = 40`). Como `PSA > 1.00` aos 40a na `EAU_2026`, sugere discussão de intervalo de `2 anos`. |
| **`TC-031`** | Homem 58a (`1968-03-03`), PSA = `2.10 ng/mL`, `hasVisibleHematuria = true`, `hasLuts = true`. | `RULE-RISK-003` | `overrideAsymptomaticInterval = true`; sai do fluxo assintomático e orienta avaliação médica presencial imediata, suprimindo `RULE-ABS-004` e `RULE-FREQ-001`. |
| **`TC-032`** | Homem 61a (`1965-02-01`), risco padrão, `EAU_2026`, PSA = `1.50 ng/mL`. | `RULE-FREQ-001`, `RULE-ABS-004` | `PSA < 2.00` aos 60a na `EAU_2026` → informa espaçamento de até `8 anos` (sem impor anualidade). |
| **`TC-033`** | Homem 52a (`1974-01-15`), risco padrão, `NCCN_2026`, PSA = `0.80 ng/mL`. | `RULE-FREQ-001`, `RULE-ABS-004` | `PSA < 1.00` na `NCCN_2026` → informa intervalo de `2 a 4 anos`. |
| **`TC-034`** | Homem 42a (`1984-10-10`), risco padrão (sem fatores, assintomático), `BR_CONJUNTAS_2026`, PSA = `0.60 ng/mL`. | `RULE-FREQ-002`, `RULE-ABS-004` | Idade `42 < 50` → `clinical.freq.below_screening_start_age` + nota de baixa prevalência em risco padrão jovem. |
| **`TC-035`** | Homem 77a (`1949-04-04`), `BR_CONJUNTAS_2026`, PSA = `2.20 ng/mL`. | `RULE-FREQ-003`, `RULE-ABS-004` | Idade `> 75` e `PSA < 3.00` → discutir interrupção + ressalva explícita de que o app não estima expectativa de vida (`≥ 15 anos` BR/EAU). |
| **`TC-036`** | Homem 55a (`1971-05-05`), 2 exames em 6 meses: `1.50` (`2026-05-01`) e `1.70` (`2026-11-01`). | `RULE-DATA-001`, `FORMULA-DELTA-001` | $\Delta = +0.20$, $\Delta\% = +13.3\%$; `PSAV = INSUFFICIENT_DATA` (`n = 2 < 3` e `span < 18m`). |
| **`TC-037`** | Homem 59a (`1967-07-07`), PSA = `4.20 ng/mL`, `laboratoryId = null`, `uses5ARI = null`, `imagingRecords = empty`. | `RULE-DATA-002`, `RULE-ABS-001`, `RULE-DATA-001` | `missingDataNotices` lista explicitamente: `LABORATORY_ID`, `FIVE_ARI_STATUS`, `PROSTATE_VOLUME_FOR_PSAD`. |

---

### 4.2. Parte B — Precisão Matemática, Divisão por Zero, Indetectáveis e Casos Limítrofes (`TC-038` a `TC-050`)

| ID | Cenário Sintético & Entradas Exatas (`BigDecimal`) | Fórmula / Regra | Saída Exata Esperada |
| :--- | :--- | :--- | :--- |
| **`TC-038`** | **Divisão por zero / Indetectável:** Ex1: `isUndetectable = true`, `detectionLimitNgMl = 0.01` (`< 0,01 ng/mL`, `2026-01-10`); Ex2: `0.12 ng/mL` (`2026-11-10`). | `FORMULA-UNIT-001`, `FORMULA-DELTA-001` | Camada 1 exibe `< 0,01 ng/mL`. $\Delta\%\text{PSA}$ retorna `NOT_APPLICABLE_ZERO_BASELINE` (nunca `Infinity`/`NaN`). |
| **`TC-039`** | **Indetectável em `%fPSA`:** `psaTotal = 0.00` (`isUndetectable = true`, `< 0,05`), `psaFree = 0.00`. | `FORMULA-FPSA-001` | `%fPSA` retorna `NOT_APPLICABLE_ZERO_TOTAL` (zero exceção aritmética). |
| **`TC-040`** | **Volume pelo Elipsoide + Arredondamento `HALF_UP`:** `L = 4.8`, `W = 5.2`, `H = 3.9` cm (RMmp `2026-10-15`); PSA = `6.20 ng/mL` (`2026-11-10`). | `FORMULA-PSAD-001` | $V_{\text{exato}} = 50.61888\text{ cm}^3$ (exibido `50,6 cm³`). $\text{PSAD} = 6.20 / 50.61888 = 0.1224839... \rightarrow$ armazenado `0.122`, exibido `0,12 ng/mL/cm³`. |
| **`TC-041`** | **Conversão `pg/mL` e Precisão `HALF_UP`:** Ex1: `3450 pg/mL` (`2026-01-01`); Ex2: `3455 pg/mL` (`2026-07-01`). | `FORMULA-UNIT-001`, `RULE-PRE-005` | Normalizados: `3.450` → `3.45 ng/mL` e `3.455` → `3.46 ng/mL` (`HALF_UP` na exibição; diferença exata `+0.005` → `+0.01 ng/mL`). |
| **`TC-042`** | **Limiar `2,99` vs `3,00` (`BR_CONJUNTAS_2026` vs `ACS_2026`):** Homem 55a, PSA A = `2.99`, PSA B = `3.00`, PSA C = `3.01`. | `RULE-ABS-001`, `RULE-ABS-004` | Em `BR_CONJUNTAS_2026` (`> 3.00`): `2.99` e `3.00` → `RULE-ABS-004`; `3.01` → `RULE-ABS-001`. Em `ACS_2026` (`>= 3.00`): `2.99` → `RULE-ABS-004`; `3.00` e `3.01` → `RULE-ABS-001`. |
| **`TC-043`** | **Limiar `3,99` vs `4,00` (NCCN > 75 anos e zona cinzenta clássica):** Homem 76a, `NCCN_2026`, PSA A = `3.99`, PSA B = `4.00`, PSA C = `4.01`. | `RULE-ABS-001`, `RULE-ABS-004`, `RULE-FREQ-003` | `3.99` e `4.00` abaixo do limiar estrito `> 4.00` da NCCN > 75a (`RULE-ABS-004` + `RULE-FREQ-003`); `4.01` dispara `RULE-ABS-001`. |
| **`TC-044`** | **Limiar `9,99` vs `10,00` vs `10,01`:** Homem 62a com `psaFree = 1.50`. | `RULE-ABS-001`, `RULE-ABS-003`, `RULE-FREE-001`, `RULE-FREE-002` | `9.99` e `10.00`: dentro da zona cinzenta (`RULE-FREE-001`), **não** dispara `RULE-ABS-003`. `10.01`: dispara `RULE-ABS-003` (`> 10.00`) e `RULE-FREE-002` (fora da zona cinzenta). |
| **`TC-045`** | **Limiar físico `PSA_livre == PSA_total` e `data futura`:** (a) `psaTotal = 2.00`, `psaFree = 2.00`; (b) `examDate = 2026-12-06` (`referenceDate = 2026-12-05`); (c) `prostateVolumeMl = 0.0`. | `RULE-PRE-005`, `FORMULA-FPSA-001` | (a) Aceito: `%fPSA = 100.0%`. (b) Rejeitado: `INVALID_INPUT (FUTURE_EXAM_DATE)`. (c) Rejeitado: `INVALID_INPUT (NON_POSITIVE_VOLUME)`. |
| **`TC-046`** | **Idades limítrofes exatas (`44/45`, `49/50`, `69/70`):** `referenceDate = 2026-12-05`. (a) Alto risco nascido `1981-12-06` (44a) vs `1981-12-05` (45a); (b) Risco padrão nascido `1976-12-06` (49a) vs `1976-12-05` (50a); (c) Risco padrão nascido `1956-12-06` (69a) vs `1956-12-05` (70a). | `RULE-FREQ-001`, `RULE-FREQ-002`, `RULE-FREQ-003`, `RULE-RISK-001` | (a) 44a → `RULE-FREQ-002`; 45a → `RULE-FREQ-001`. (b) 49a → `RULE-FREQ-002`; 50a → `RULE-FREQ-001`. (c) 69a → sem `RULE-FREQ-003`; 70a → ativa `RULE-FREQ-003`. |
| **`TC-047`** | **Janela mínima `PSAV` (`547` vs `548` dias):** 3 exames válidos sem confundidor: série A (`2025-06-06` a `2026-12-05` = `547 dias`), série B (`2025-06-05` a `2026-12-05` = `548 dias`). | `FORMULA-PSAV-001`, `RULE-DATA-001`, `RULE-EVO-002` | Série A (`547 dias`): `PSAV = INSUFFICIENT_DATA`. Série B (`548 dias`): `PSAV = APPLICABLE` com OLS calculado. |
| **`TC-048`** | **Janela estabilização 5-ARI (`179` vs `180` dias):** Início finasterida `2026-06-08`; Exame A em `2026-12-04` (`179 dias`); Exame B em `2026-12-05` (`180 dias`). | `RULE-PRE-002`, `RULE-PRE-003`, `FORMULA-5ARI-001` | Exame A (`179d`): `RULE-PRE-002` (fora de $\mathcal{E}_{\text{estável}}$). Exame B (`180d`): `RULE-PRE-003` (entra em $\mathcal{E}_{\text{estável}}$ e estabelece *nadir*). |
| **`TC-049`** | **Intervalo confirmação `RULE-ABS-002` (`13` vs `14` dias) e exame confundido:** Ex1: `3.60` (`2026-11-01`); Ex2A: `3.80` (`2026-11-14`, `13d`); Ex2B: `3.80` (`2026-11-15`, `14d`) com `UTI_ACTIVE_OR_LT_6W`; Ex2C: `3.80` (`2026-11-15`, `14d`) limpo. | `RULE-ABS-001`, `RULE-ABS-002`, `RULE-PRE-001` | Ex2A (`13d`): não confirma `RULE-ABS-002`. Ex2B (confundido): bloqueia `RULE-ABS-002`. Ex2C (`14d` limpo): confirma `RULE-ABS-002`. |
| **`TC-050`** | **Transição de 5-ARI na série `PSAV`:** 3 exames em 24 meses (`2024-12-01`, `2025-12-01`, `2026-12-01`), porém finasterida iniciada em `2025-06-01` (no meio da janela). | `FORMULA-PSAV-001` | `PSAV` retorna `NOT_APPLICABLE_5ARI_TRANSITION` (não mistura pontos pré e pós 5-ARI na regressão OLS). |

---

### 4.3. Parte C — Sincronização Google Drive `appDataFolder`, Conflitos e Recuperação (`TC-051` a `TC-060`)

| ID | Cenário Sintético | Componente / Regra | Resultado Esperado |
| :--- | :--- | :--- | :--- |
| **`TC-051`** | **Operação 100% offline sem conta Google:** Criar perfil, 5 exames, gerar PDF e fechar/reabrir app em modo avião. | `:core:sync` (`DISABLED`), `PtSyncBadge` | App funciona integralmente sem erros; `PtSyncBadge` exibe `Offline` neutro; nenhum worker de rede agendado. |
| **`TC-052`** | **Opt-in E2EE e Escopo Mínimo:** Ativar sync em `T15`, definir Passphrase (14 chars), confirmar cópia da `RECOVERY_KEY` (256 bits) e checkbox Zero-Knowledge. | Google Identity Services + `appDataFolder` | Solicita exclusivamente `https://www.googleapis.com/auth/drive.appdata`. Cria `vault_header.json` (Dual-Wrap), `sync_manifest.json.enc` e `base_snapshot_1.enc`. Zero PHI/PII nos nomes de arquivo ou metadados do Drive. |
| **`TC-053`** | **União de inserções distintas (Device A + Device B):** Device A insere Exame X (`UUID-A`); Device B offline insere Exame Y (`UUID-B`); ambos sincronizam. | Motor de Merge (`sincronizacao-google.md` §5.1 #1) | União automática por UUID; ambos os dispositivos terminam com `{X, Y}` e novo snapshot clínico calculado localmente. |
| **`TC-054`** | **Conflito Fail-Safe em `PatientProfile` (Gate Oncológico):** Device A marca `hasPriorProstateCancerDiagnosis = true`; Device B offline edita `display_name` mantendo `false`. | Regra Fail-Safe (`sincronizacao-google.md` §5.1 #6) | Após merge, `hasPriorProstateCancerDiagnosis == true` **vence** em ambos os dispositivos; Device B transita imediatamente para `T02` (`ONCOLOGY_BLOCKED`). |
| **`TC-055`** | **Conflito de edição concorrente no mesmo `PsaExam` (Proibição de LWW silencioso):** Device A altera PSA do Exame X de `3.10` para `3.40`; Device B altera para `3.80`. | `sync_conflict_log` (`sincronizacao-google.md` §5.1 #4) | **Zero sobrescrita silenciosa.** Versão local preservada, conflito gravado em `sync_conflict_log` (`PENDING_USER_REVIEW`), `PtSyncBadge` mostra `Revisar conflito` com 3 opções: manter local, usar nuvem ou manter ambos. |
| **`TC-056`** | **Conflito Tombstone vs. Edição no mesmo `PsaExam`:** Device A exclui Exame X (`deleted_at`); Device B offline edita observação/valor do Exame X. | `Preserve-on-Conflict` (`sincronizacao-google.md` §5.1 #5) | Exame editado permanece visível (não apagado silenciosamente); conflito registrado em `sync_conflict_log` para decisão do usuário. |
| **`TC-057`** | **Falha parcial no upload (*Write-Ahead + Commit-Last*):** Simular queda de rede/morte de processo após upload de `delta_*.enc`, antes do commit de `sync_manifest.json.enc`. | Protocolo Atômico (`sincronizacao-google.md` §6) | `sync_manifest.json.enc` remoto permanece intacto na revisão anterior; `sync_outbox` local não é limpa; próximo ciclo completa o sync sem corrupção. |
| **`TC-058`** | **Adulteração de Blob / AAD Tampering:** Trocar no mock do Drive o conteúdo de `delta_1.enc` pelo de `sync_manifest.json.enc` ou alterar 1 bit do ciphertext. | AES-256-GCM + AAD (`seguranca.md` §4.2) | Decifragem falha imediatamente com `AEADBadTagException`; status transita para erro permanente sem corromper o Room local; zero retries em loop. |
| **`TC-059`** | **Matriz de Recuperação (Cenários 1, 2 e 3):** (1) Novo device + Passphrase correta; (2) Esqueceu Passphrase no device original desbloqueado → rotação; (3) Novo device + Passphrase errada (`AEADBadTagException`) → recuperação via `RECOVERY_KEY`. | Dual-Wrap (`seguranca.md` §4.3) | Cenários 1, 2 e 3 restauram 100% do banco e anexos; Passphrase errada falha instantaneamente sem vazar informação parcial. |
| **`TC-060`** | **Revogação OAuth (`401`/`403`) e Perda Total (Cenário 4):** (a) Simular `401 Unauthorized` no Drive; (b) Novo device sem Passphrase e sem Recovery Key. | `SyncWorker` + Zero-Knowledge (`seguranca.md` §4.3 #4) | (a) Status `ERROR_AUTH_REQUIRED`, exibe banner em `T06`/`T15` garantindo dados locais intactos, sem loop de retry. (b) Confirma impossibilidade criptográfica de decifragem; única opção disponível é apagar cofre remoto e iniciar novo backup. |

---

### 4.4. Parte D — Segurança, Criptografia Local, Logs, Exportação e Build Flavors (`TC-061` a `TC-070`)

| ID | Cenário Sintético | Controle Verificado | Resultado Esperado |
| :--- | :--- | :--- | :--- |
| **`TC-061`** | **Criptografia em Repouso (SQLCipher):** Inserir exames sintéticos e inspecionar arquivo `.db` em `/data/data/.../databases/` via `strings`/hexdump. | Room + `net.zetetic:sqlcipher-android` (AES-256-CBC + HMAC-SHA512) | Cabeçalho SQLite (`SQLite format 3`) e valores/nomes de pacientes **ausentes** no arquivo bruto; abertura sem `DB_DEK` falha. |
| **`TC-062`** | **Fallback StrongBox → TEE e Zero `EncryptedSharedPreferences`:** Executar geração da `LOCAL_KEK` em emulador/device sem StrongBox (`StrongBoxUnavailableException`) e auditar dependências Gradle. | `:core:security` + Tink + Proto DataStore | Fallback automático e transparente para TEE; preferências cifradas com Tink AEAD; `androidx.security:security-crypto` **ausente** da árvore de dependências. |
| **`TC-063`** | **Bloqueio de Backup Nativo e Extração USB:** Inspecionar `merged AndroidManifest.xml` e `res/xml/data_extraction_rules.xml`. | `allowBackup`, `fullBackupContent`, `dataExtractionRules` | `android:allowBackup="false"`, `android:fullBackupContent="false"`, `<exclude domain="root" path="." />` em `<cloud-backup>` e `<device-transfer>`. |
| **`TC-064`** | **Proteção Visual (`FLAG_SECURE`) e Recents:** Abrir `T04`, `T09`, `T11`, `T14`; tentar captura de tela (`screencap`/atalho) e enviar app para Recents. | `WindowManager.LayoutParams.FLAG_SECURE` + camada opaca em `ON_STOP` | Screenshot bloqueado pelo SO; miniatura no Recents totalmente oculta/branca/preta sem dados clínicos visíveis. |
| **`TC-065`** | **Sanitização de Logs e `toString()` em Release:** Executar fluxo completo em build `release` (R8 ativo) com monitoramento contínuo de `Logcat` e forçar exceção controlada. | R8 `-assumenosideeffects` + `toString()` redactado | Zero ocorrências de valores de PSA, datas de exame, nomes, e-mails ou chaves em `Logcat` ou stack traces (`PsaRecord(id=***)`). |
| **`TC-066`** | **Limpeza de Memória e Clipboard Sensível:** Digitar Passphrase (`CharArray`) e copiar `RECOVERY_KEY` em API 33+. | `.fill(0)` + `ClipDescription.EXTRA_IS_SENSITIVE` | Buffer zerado em bloco `finally`; item copiado marcado com `EXTRA_IS_SENSITIVE = true` (oculto na pré-visualização visual do Android). |
| **`TC-067`** | **Exportação Consciente e Higienização de Cache (`T14`):** Gerar PDF de consulta, compartilhar via Share Sheet, retornar ao app e reiniciar o app. | `PdfDocument` + `FileProvider` + limpeza `cacheDir/exports/` | Exibe diálogo de exportação consciente antes de gerar; PDF contém aviso não-diagnóstico no rodapé; compartilhado via `FileProvider` (`FLAG_GRANT_READ_URI_PERMISSION`); arquivo removido de `cacheDir/exports/` após retorno e no boot seguinte. |
| **`TC-068`** | **Isolamento de Componentes Exportados e Zero Rede Não Autorizada:** Inspecionar `merged AndroidManifest.xml` e tráfego de rede (proxy/tcpdump) com sync desativado. | `android:exported="false"` + Zero SDKs de analytics | Apenas `MainActivity` (launcher) exportada; zero tráfego HTTP/HTTPS quando sync está `DISABLED`. |
| **`TC-069`** | **Build Flavor `personal`:** Compilar `personalRelease` e executar `TC-015` e `TC-001`. | Flavor `personal` (`PreventiveClinicalEngineImpl`) | Motor preventivo completo ativo (`T11`, cálculos derivados, alertas e gate oncológico `T02`). |
| **`TC-070`** | **Build Flavor `storeNeutral` (Conformidade ANVISA):** Compilar `storeNeutralRelease` e decompilar/inspecionar DEX (`dexdump`/`apkanalyzer`). | Flavor `storeNeutral` (`DocumentaryOnlyEngineImpl`) | **Zero** classes de `:core:clinical-engine` (`PreventiveClinicalEngineImpl`) presentes no APK; rotas/alertas interpretativos ausentes; funciona apenas como cofre documental neutro + exportação PDF + referências genéricas. |

---

### 4.5. Parte E — Biometria e Máquina de Estados de Sessão (`TC-071` a `TC-077`)

| ID | Cenário Sintético | Transição da Máquina de Estados | Resultado Esperado |
| :--- | :--- | :--- | :--- |
| **`TC-071`** | **Cold Start com Cofre Protegido:** Abrir app com biometria ativada. | `[*] -> LOCKED -> AUTHENTICATING -> UNLOCKED` | Tela `T03` renderizada sem compor `T04`; `BiometricPrompt` dispara com `CryptoObject(cipher)`; após sucesso, `LOCAL_KEK` decifra `DB_DEK` (zerada após abrir Room) e libera `T04`. |
| **`TC-072`** | **Cancelamento pelo Usuário (Anti-Loop):** Tocar "Cancelar" ou Voltar no `BiometricPrompt`, ir para Recents e voltar ao app. | `AUTHENTICATING -> LOCKED (autoPromptConsumed = true)` | Permanece na tela neutra `T03` com botão manual **"Autenticar com biometria"**. **Não** reabre prompt em loop infinito. |
| **`TC-073`** | **Rotação de Tela Durante Autenticação:** Girar aparelho retrato ↔ paisagem enquanto `BiometricPrompt` está aberto. | Permanece em `AUTHENTICATING` | Guarda de execução única ignora chamada duplicada; nenhum prompt sobreposto ou crash. |
| **`TC-074`** | **Background Grace + Relógio Monotônico:** Timeout configurado em `1 min`. Ir para background por `30s` e voltar; depois ir para background, atrasar relógio do sistema em `-10 min`, aguardar `65s` reais e voltar. | `UNLOCKED -> BACKGROUND_GRACE -> UNLOCKED` (30s) e `-> LOCKED` (65s) | Retorno em 30s não pede biometria. Retorno após 65s reais **bloqueia** obrigatoriamente (pois usa `SystemClock.elapsedRealtime()`), fecha Room e limpa `DB_DEK`. |
| **`TC-075`** | **Fallback para Credencial do Dispositivo (`DEVICE_CREDENTIAL`):** Tocar em "Usar PIN do dispositivo" em `T03` (API 30+). | `LOCKED -> AUTHENTICATING -> UNLOCKED` | Desbloqueia criptograficamente via PIN/Padrão/Senha nativo (`AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL`). |
| **`TC-076`** | **Lockout Temporário (`ERROR_LOCKOUT`):** Falhar biometria 5 vezes seguidas. | `AUTHENTICATING -> LOCKED` | Exibe mensagem clara de aguardar ou usar PIN do dispositivo sem expor dados e sem loop. |
| **`TC-077`** | **Invalidação Permanente de Chave (`KeyPermanentlyInvalidatedException`):** Remover bloqueio de tela do Android e tentar abrir o cofre. | `AUTHENTICATING -> RECOVERY_REQUIRED` | App **nunca apaga o banco silenciosamente**. Entra em `RECOVERY_REQUIRED`, oferecendo restauração via Passphrase/Recovery Key (se sync ativo) ou redefinição explícita com dupla confirmação. |

---

### 4.6. Parte F — Internacionalização, Aparência e Acessibilidade (`TC-078` a `TC-088`)

| ID | Cenário Sintético | Requisito Verificado | Resultado Esperado |
| :--- | :--- | :--- | :--- |
| **`TC-078`** | **Troca de Idioma em Tempo Real (PT-BR ↔ EN):** Em `T15`, alternar de `Português (BR)` para `English` e voltar. | `AppCompatDelegate.setApplicationLocales` + `MessageKey` | 100% da UI, achados clínicos (`T11`), datas (`14 nov 2026` ↔ `Nov 14, 2026`) e separadores decimais (`3,42` ↔ `3.42`) atualizam imediatamente sem reiniciar o aparelho. |
| **`TC-079`** | **Fallback de Locale e Entrada Decimal Mista:** Configurar sistema em `es-ES` (não suportado na v1); em `T08`, digitar `3,45` e `3.45`. | Fallback EN (`values/strings.xml`) + `PtDecimalField` | App aplica fallback limpo para `en` (zero crash/chave crua). Ambos `3,45` e `3.45` normalizam para `BigDecimal("3.45")`. |
| **`TC-080`** | **Desacoplamento i18n no Motor Clínico e Expansão +30%:** Inspecionar saídas de `:core:clinical-engine` e renderizar todas as 16 telas em PT-BR e EN. | `MessageKey` puro + layout sem elipse destrutiva | Zero strings humanas no motor; termos clínicos (`PSA Total`, `Relação L/T`, `Velocidade`) nunca sofrem truncamento destrutivo. |
| **`TC-081`** | **Aparência Claro / Escuro / Sistema + Cold Start Sem Flash:** Selecionar `Escuro` em `T15`, matar processo e reabrir app com SO em modo Claro. | `ThemeMode` em Proto DataStore + `SplashScreen` | `SplashScreen` segura renderização até ler `ThemeMode`; zero flash branco no cold start; preferência persiste entre reinícios. |
| **`TC-082`** | **Paridade Visual Claro/Escuro nas 16 Telas (`T01`–`T16`):** Percorrer `T01` a `T16` (incluindo `T02`, `T03`, `T05`, `T06`) nos modos Claro e Escuro. | `design-system.md` §2 e `inventario-telas.md` §3 | Todas as 16 telas renderizam corretamente nos dois modos, usando tokens oficiais (`#FAFAFB`/`#101115`, raios `4/8/12/16dp`), **zero** tokens `obsidian-*`. |
| **`TC-083`** | **Política Anti-Semáforo Oncológico e Anti-Extrapolação:** Renderizar `T04`, `T07`, `T11` com PSA elevado (`8.50 ng/mL`) e `T02`. | `design-system.md` §2.4 e §7.2 | Nenhuma cor vermelha/verde indicando "câncer/normal" em valores de PSA; gráfico `PtLongitudinalChart` jamais desenha projeção futura após a última coleta. |
| **`TC-084`** | **Contraste WCAG 2.1 AA:** Auditar todos os pares foreground/background nos modos Claro e Escuro (especialmente `onSurfaceVariant` `#A09FAB` sobre `surfaceContainerHigh` `#2B2E38`). | `design-system.md` §2.3 (`>= 4.5:1` texto normal; `>= 3.0:1` grande/gráficos) | 100% dos pares aprovados (`5.2:1` ou superior no par mais crítico). |
| **`TC-085`** | **Alvos de Toque `>= 48dp × 48dp`:** Executar `AccessibilityChecks` em `T01`–`T16`, verificando especificamente `Ver laudo`, `Editar`, filtros `1A`/`2A`/`5A`/`Tudo`, segmentos de Tema/Idioma, checkboxes de interferência e `Tentar novamente`. | `design-system.md` §9 #1 (Resolução C7) | Zero violações de `TouchTargetSizeCheck` em todas as 16 telas. |
| **`TC-086`** | **Escala Tipográfica (`fontScale = 2.0f`):** Ativar fonte 200% no Android e navegar em `T04`, `T07`, `T08`, `T09`, `T10`, `T15`. | `design-system.md` §3.3 | Zero sobreposição ou corte de números; grades de 2 colunas (Hero Card e Comparação `T10`) empilham automaticamente em **1 coluna** a partir de `fontScale >= 1.5f`. |
| **`TC-087`** | **TalkBack e Semântica de Gráficos Canvas:** Ativar TalkBack e percorrer `T04`, `T07` e `T08`. | `design-system.md` §9 #2, #4, #5 | `PtLongitudinalChart` lê resumo estruturado em português/inglês; cards mesclam descendentes (`mergeDescendants = true`); erros inline e salvamento anunciam via `LiveRegionMode.Polite`. |
| **`TC-088`** | **Movimento Reduzido (`ANIMATOR_DURATION_SCALE == 0f`):** Ativar "Remover animações" no Android e abrir `T04`, `T06` e `T07`. | `design-system.md` §8 | `chartReveal` executa em `0ms` (instantâneo) e `PtSkeletonBlock` exibe preenchimento estático sem pulso. |
