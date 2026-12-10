# Plano de Verificação e Validação (V&V) — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão do Documento:** `1.0.0`  
**Data de Referência:** `05/12/2026`  
**Normas e Referenciais de Engenharia:** Inspirado em **IEC 62304** (ciclo de vida de software médico), **ISO 14971** (gestão de riscos), **IEC 82304-1** (software de saúde independente), **IEC 62366-1** (usabilidade) e **OWASP MASVS-L2** (segurança mobile de alto rigor).  
**Documentos Relacionados:** [plano-testes.md](plano-testes.md), [criterios-aceitacao.md](criterios-aceitacao.md), [matriz-riscos.md](../compliance/matriz-riscos.md), [arquitetura-android.md](../architecture/arquitetura-android.md).

---

## 1. Estratégia Ponta a Ponta de Verificação e Validação (V&V)

Para evitar a confusão comum entre testar código e validar segurança clínica, este plano separa rigorosamente:
- **Verificação (*"Construímos o software corretamente?"*):** Comprovação objetiva e automatizada de que a implementação atende integralmente às especificações matemáticas (`FORMULA-*`), regras clínicas (`RULE-*`), arquitetura Android, segurança, sincronização e UI/UX.
- **Validação (*"Construímos o software correto para o uso pretendido?"*):** Comprovação de que o aplicativo, sob condições realistas de uso por pacientes (incluindo público 50–80+ anos), cumpre sua finalidade informativa/longitudinal com segurança clínica, sem induzir erro de interpretação, pânico indevido ou falsa tranquilidade.

---

## 2. Pirâmide de Testes e Metas de Cobertura

```mermaid
flowchart TD
    E2E["Topo (5%): Testes E2E & Dispositivos Reais<br/>Biometria física, TalkBack real, Drive Sandbox, Cold Start"]
    UI["Camada 4 (15%): Compose UI + AccessibilityChecks + Snapshots<br/>16 telas (T01–T16), Claro/Escuro, PT-BR/EN, fontScale 200%"]
    INT["Camada 3 (20%): Integração & Contrato<br/>Room+SQLCipher MigrationTestHelper, Drive MockWebServer, WorkManager, Tink"]
    PROP["Camada 2 (10%): Property-Based Testing & Fuzzing Matemático<br/>Invariantes algébricos, monotonicidade, zero NaN/Infinity, Gate Oncológico"]
    UNIT["Base (50%+): Testes Unitários JVM Puros (:core:clinical-engine, :core:guidelines, :core:model)<br/>META: 100% Branch Coverage em RULE-* e FORMULA-* | Execução < 5s sem Android"]

    E2E --> UI --> INT --> PROP --> UNIT
```

### 2.1. Base — Testes Unitários JVM Puros (`:core:model`, `:core:guidelines`, `:core:clinical-engine`)
- **Framework:** JUnit 5 + Truth/Kotest (sem Robolectric e sem emulador — execução em milissegundos na JVM pura).
- **Meta de Cobertura:**
  - **100% de *branch coverage*** em todas as regras clínicas (`RULE-GATE-001`, `RULE-PRE-001` a `005`, `RULE-ABS-001` a `005`, `RULE-EVO-001` a `004`, `RULE-FREE-001` a `002`, `RULE-DENS-001` a `003`, `RULE-RISK-001` a `003`, `RULE-FREQ-001` a `004`, `RULE-DATA-001` a `002`) e em todas as fórmulas (`FORMULA-*`).
  - **>= 95% de *line/branch coverage*** global no módulo `:core:clinical-engine`.
- **Escopo Obrigatório:** Execução determinística de `TC-001` a `TC-050`, com `Clock` fixo injetado (`2026-12-05`) e asserção obrigatória do `ExplainabilityRecord` e `snapshotIntegrityHash`.
- **Bloqueio de Regressão de Catálogo:** Toda alteração em `RuleCatalogVersion` exige execução integral da suíte e revisão explícita de qualquer mudança de saída esperada.

### 2.2. Testes de Propriedade (*Property-Based Testing*) e Fuzzing Matemático
Complementam os casos nominais testando milhares de entradas geradas aleatoriamente (com *seed* fixa para reprodutibilidade no CI) contra **invariantes universais**:
1. **Invariante de Gate Oncológico:** Para **qualquer** combinação gerada de exames, idades, medicações e diretrizes onde qualquer flag de `oncologyHistory == true`, o motor **sempre** retorna `engineStatus == ONCOLOGY_BLOCKED` e `layer3Interpretations` preventivas vazias.
2. **Invariante de Robustez Aritmética:** Para **qualquer** `BigDecimal` válido (`>= 0`, incluindo `0.000`, `0.001`, `9999.99`) e datas válidas, nenhuma fórmula lança exceção (`ArithmeticException`, `IllegalStateException`) nem produz `NaN`/`Infinity`.
3. **Invariante de Equivalência Dimensional:** Para qualquer `x >= 0`, `normalize(x, NG_ML) == normalize(x, UG_L) == normalize(x * 100, NG_DL) == normalize(x * 1000, PG_ML)`.
4. **Invariante de Limite Físico (`%fPSA`):** Sempre que `0 <= psaFree <= psaTotal` e `psaTotal > 0`, então `0.0 <= %fPSA <= 100.0`; sempre que `psaFree > psaTotal`, retorna `INVALID_INPUT`.
5. **Invariante de Determinismo:** Permutar a ordem de entrada de `psaExams` na lista gera exatamente o mesmo `ClinicalInterpretationSnapshot` (ordenação canônica no Estágio 1).
6. **Invariante de Veto 5-ARI (`×2`):** Em nenhum cenário com `uses5ARI == true`, o valor exibido na Camada 1 (`OBSERVED`) difere do valor normalizado real do exame.

### 2.3. Testes de Persistência e Migrações (`:core:database`)
- **Ferramenta:** `Room MigrationTestHelper` executando sobre `SupportOpenHelperFactory` do **`net.zetetic:sqlcipher-android`**.
- **Validações Obrigatórias:**
  - Exportação contínua de schemas JSON (`schemas/<version>.json`) sob controle de versão.
  - Teste de migração sequencial (`v1 -> v2 -> ... -> vN`) e salto direto (`v1 -> vN`) sobre banco cifrado preenchido com exames sintéticos, verificando preservação exata de `BigDecimal` (sem perda de escala), `LocalDate`, tombstones (`deleted_at`) e `ClinicalInterpretationSnapshot` imutáveis.
  - Verificação de atomicidade `withTransaction` entre gravação de exame e enfileiramento em `sync_outbox`.
  - Teste negativo confirmando falha ao abrir o arquivo `.db` com chave incorreta ou sem SQLCipher (`TC-061`).

### 2.4. Testes de Contrato da Sincronização Google Drive `appDataFolder` (`:core:sync`)
Executados em dois níveis complementares:
1. **Nível CI Determinístico (MockWebServer / FakeDriveApi):**
   - Valida o contrato exato da Google Drive REST API v3 (`spaces=appDataFolder`, multipart upload, `ETag`/`If-Match`, tratamento de HTTP `401`, `403`, `429`, `500–504`).
   - Valida cifragem/decifragem AES-256-GCM + AAD, unicidade de nonce por upload, rejeição de payload adulterado (`AEADBadTagException`), Dual-Wrap (Passphrase Argon2id/PBKDF2 + Recovery Key 256 bits), merge determinístico (`TC-053`–`TC-056`) e protocolo *Write-Ahead + Commit-Last* com injeção de falha no meio do upload (`TC-057`).
2. **Nível Sandbox Real (Pré-Release):**
   - Executado contra uma conta Google dedicada de QA (sem dados pessoais reais), validando o fluxo real de `Credential Manager` + `AuthorizationClient` (`drive.appdata`), confirmação visual de que os arquivos **não aparecem** na interface padrão do Google Drive do usuário, restauração ponta a ponta em um segundo dispositivo e revogação externa via console de segurança da conta Google.

### 2.5. Testes Instrumentados Compose, Snapshots Visuais e Acessibilidade (`:feature:*`, `:core:designsystem`)
- **Compose UI Test (`createComposeRule` / `createAndroidComposeRule`):** Fluxos completos `A`, `B` e `C` de `especificacao-ui-ux.md`, navegação de profundidade máxima 2 níveis, bloqueio nos Gates `T03 > T01 > T02`, troca dinâmica de idioma (`PT-BR` ↔ `EN`) e tema (`Claro` / `Escuro` / `Sistema`).
- **Accessibility Checks Automatizados:** Ativação de `AccessibilityChecks.enable()` (Espresso Accessibility / Compose Accessibility Test Framework) em **todas as 16 telas (`T01`–`T16`)**, falhando o build diante de qualquer erro de:
  - `TouchTargetSizeCheck` (`< 48dp × 48dp`);
  - `TextContrastCheck` (`< 4.5:1` texto normal / `< 3.0:1` grande);
  - `SpeakableTextPresentCheck` (rótulos ausentes no TalkBack).
- **Testes de Snapshot Visual (Paparazzi ou Roborazzi):** Matriz automatizada capturando as 16 telas em:
  - `Claro` vs `Escuro`;
  - `pt-BR` vs `en`;
  - `fontScale = 1.0f` vs `1.5f` (verificação de empilhamento em 1 coluna) vs `2.0f`;
  - Largura compacta estreita (`340dp`), compacta padrão (`411dp`) e expandida/tablet (`840dp`).
- **Validação Manual Obrigatória em Dispositivo Real:** Sessão guiada com **TalkBack ativado** e **"Remover animações"** ativado, validando leitura do gráfico `PtLongitudinalChart`, anúncios `LiveRegionMode.Polite`, `BiometricPrompt` físico (impressão digital/face), `FLAG_SECURE` no Recents e geração/compartilhamento do PDF (`T14`).

---

## 3. Auditoria de Segurança — OWASP MASVS-L2

Antes de qualquer liberação (mesmo na Fase Pessoal de uso real, e obrigatoriamente antes de qualquer distribuição pública), o aplicativo deve ser auditado contra os domínios **OWASP MASVS (nível L2 — dados sensíveis de saúde)**:

| Domínio OWASP MASVS | Controles Verificados no PROSTATE TRACKER | Método de Auditoria | Casos / Gates |
| :--- | :--- | :--- | :--- |
| **MASVS-STORAGE** | Room + SQLCipher (`net.zetetic:sqlcipher-android`); Proto DataStore + Tink; zero `EncryptedSharedPreferences`; `allowBackup="false"` + `dataExtractionRules`; limpeza de `cacheDir/exports/`; zero PHI em `Logcat` (R8) e clipboard (`EXTRA_IS_SENSITIVE`). | Inspeção estática + análise de filesystem em dispositivo root/emulador + auditoria de `Logcat` em release. | `TC-061`–`TC-067`, `AC-SEC-01/04` |
| **MASVS-CRYPTO** | `LOCAL_KEK` AES-256-GCM no Keystore (StrongBox com fallback TEE); `DB_DEK` e `SYNC_DEK` 256 bits (`SecureRandom`); E2EE AES-256-GCM + nonce 96 bits único + AAD; Argon2id (ou PBKDF2 `>= 600k`) + salt 16 bytes; HKDF-SHA256 para Recovery Key; `.fill(0)` em buffers sensíveis. | Revisão de código criptográfico + testes de adulteração (`AEADBadTagException`) + verificação de parâmetros KDF. | `TC-058`, `TC-059`, `TC-062`, `TC-066` |
| **MASVS-AUTH** | `BiometricPrompt` Classe 3 (`BIOMETRIC_STRONG`) vinculado a `CryptoObject` (anti-Frida bypass); fallback nativo `DEVICE_CREDENTIAL` (API 30+); relógio monotônico `elapsedRealtime()`; tratamento seguro de `KeyPermanentlyInvalidatedException`. | Testes de máquina de estados + teste dinâmico de bypass/ciclo de vida em dispositivo real. | `TC-071`–`TC-077`, `AC-SEC-03` |
| **MASVS-NETWORK** | Comunicação exclusiva via HTTPS/TLS 1.2+ apenas com Google Identity / Drive API v3 quando sync está explicitamente ativo; zero tráfego de rede quando `DISABLED`; escopo OAuth mínimo `drive.appdata`. | Captura de tráfego (proxy/MITM local) com sync `DISABLED` e `ENABLED`; verificação de `network_security_config.xml` (`cleartextTrafficPermitted="false"`). | `TC-051`, `TC-052`, `TC-068` |
| **MASVS-PLATFORM** | `android:exported="false"` em todos os componentes internos; `FileProvider` restrito a `cacheDir/exports/`; `FLAG_SECURE` em todas as telas clínicas; zero WebViews com conteúdo externo. | Auditoria automatizada do `merged AndroidManifest.xml` + teste de `screencap`/Recents. | `TC-064`, `TC-067`, `TC-068` |
| **MASVS-CODE** | Build release com R8/minificação ativa, remoção de `Log.v/d/i`, `toString()` redactado; zero dependências legadas/descontinuadas; verificação de vulnerabilidades em SOUP (dependências Gradle). | `./gradlew dependencyCheckAnalyze` (OWASP Dependency-Check) + inspeção DEX (`apkanalyzer`). | `TC-065`, `TC-070`, `AC-PERF-04` |
| **MASVS-PRIVACY** | Consentimento explícito Art. 11 LGPD; zero SDKs de analytics, ads ou crash reporting enviando PHI; política Zero-Knowledge comprovável; build flavor `storeNeutral` livre de bytecode SaMD. | Auditoria de dependências + inspeção de payloads do Drive + inspeção DEX de `storeNeutralRelease`. | `TC-052`, `TC-068`, `TC-070`, `AC-ANV-01` |

### 3.1. Automação Determinística de Auditoria (`execution/` — Integração com `doe.md`)
Em aderência à Seção 7 de [arquitetura-android.md](../architecture/arquitetura-android.md), os seguintes scripts determinísticos Python em `execution/` suportam o CI na Etapa 2 (nunca embarcados no APK):
1. `execution/check_strings_parity.py`: Valida 100% de paridade de chaves e placeholders entre `values/strings.xml` (EN) e `values-pt-rBR/strings.xml` (PT-BR), e confirma que todo `MessageKey` de `:core:clinical-engine` existe em ambos os idiomas.
2. `execution/audit_manifest_security.py`: Inspeciona o `merged AndroidManifest.xml` de release e falha o build se `allowBackup != false`, se houver componente indevidamente `exported="true"`, se faltar `dataExtractionRules` ou se houver permissão não autorizada.
3. `execution/verify_store_neutral_dex.py`: Inspeciona o bytecode DEX do artefato `storeNeutralRelease` garantindo ausência absoluta de classes de `:core:clinical-engine` (`PreventiveClinicalEngineImpl`).
4. `execution/generate_traceability_matrix.py`: Gera automaticamente a matriz de rastreabilidade Requisitos (`RULE-*`, `FORMULA-*`) ↔ Riscos (`CLN-*`, `SEC-*`) ↔ Casos de Teste (`TC-*`) em formato auditável (compatível com IEC 62304).

---

## 4. Checklist de Revisão Clínica com Urologista (Obrigatório para Distribuição Pública / Comercial)

> **Aplicabilidade:** Na **Fase 1 (Pessoal)**, a validação baseia-se estritamente nas diretrizes verificadas (`REF-01` a `REF-33`). Caso o projeto avance para a **Fase 2 (Pública)** ou **Fase 3 (Comercial)**, a revisão formal documentada por **urologista com CRM/RQE ativo** (e parecer regulatório ANVISA) é **pré-requisito obrigatório** antes da liberação.

| # | Item de Revisão Clínica com Especialista (Urologista) | Critério de Aprovação |
| :---: | :--- | :--- |
| **1** | **Validação do Gate Oncológico (`RULE-GATE-001` / `T02`):** Confirmar que as perguntas de triagem capturam adequadamente diagnóstico prévio, vigilância ativa, prostatectomia, radioterapia e ADT, e que o texto da tela `T02` é clinicamente seguro e empático. | Assinatura de conformidade clínica sem ressalvas críticas. |
| **2** | **Revisão dos Limiares e Divergências entre Diretrizes (`BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`):** Confirmar fidelidade dos pontos de corte, faixas etárias, periodicidade e notas de divergência (rastreamento populacional, DRE, RMmp). | 100% dos parâmetros de `regras-clinicas.md` validados contra edições vigentes. |
| **3** | **Revisão de Medicações 5-ARI (`RULE-PRE-002` / `003` / `003B`):** Confirmar que o monitoramento a partir do *nadir* (≥ 6 meses) e a proibição de exibição do valor multiplicado `×2` como dado oficial previnem atraso diagnóstico sem gerar confusão ao médico assistente. | Aprovação do comportamento de `TC-006`, `TC-007` e `TC-008`. |
| **4** | **Revisão de Interferências Pré-Analíticas e Comparabilidade (`RULE-PRE-001`, `RULE-PRE-004`):** Validar janelas de espera (4–6 semanas infecção/procedimento; 48h ejaculação/ciclismo) e comunicação sobre viés WHO vs Hybritech (15–25%). | Aprovação do checklist de preparo (`T13`) e banners de `T08`/`T09`. |
| **5** | **Revisão de Cinética (`PSAV`), `%fPSA` e `PSAD × PI-RADS v2.1`:** Validar veto de indicação de biópsia por `PSAV` isolada, janela mínima (≥ 3 exames / ≥ 18 meses), aviso de instabilidade *in vitro* do PSA livre e neutralidade da matriz PI-RADS × PSAD. | Aprovação de `TC-019` a `TC-028`. |
| **6** | **Revisão de Microcopy e Efeito Nocebo (`UX-03`):** Avaliar 100% dos textos de `T04`, `T11` e do relatório PDF exportado (`T14`) para garantir ausência de linguagem diagnóstica, alarmista ou tranquilizadora falsa ("normal / livre de câncer"). | Revisão completa de `strings.xml` (PT-BR e EN) e amostra real do PDF gerado. |
| **7** | **Teste de Usabilidade Clínica (IEC 62366-1 — Fase Comercial):** Sessão observada com amostra representativa de homens de 50–75 anos avaliando compreensão dos gráficos, preenchimento de exame (unidade/decimal) e leitura do aviso de 5-ARI. | Taxa de conclusão sem erro crítico de uso `>= 95%`. |

---

## 5. Matriz de Rastreabilidade (Riscos ↔ Controles ↔ Casos de Teste ↔ Gates)

| Risco (`matriz-riscos.md`) | Severidade Inicial | Controle Técnico / Clínico | Casos de Teste (`plano-testes.md`) | Gate de Aceitação (`criterios-aceitacao.md`) |
| :--- | :---: | :--- | :--- | :--- |
| **`CLN-01`** (Pós-diagnóstico CaP) | Alta (8) | `RULE-GATE-001`, Tela `T02`, Fail-Safe Sync | `TC-001`, `TC-002`, `TC-003`, `TC-054` | `AC-E1-05`, `AC-ENG-02`, `AC-SYN-04` |
| **`CLN-02`** (Efeito mascarador 5-ARI) | **Crítica (12)** | `RULE-PRE-002`, `RULE-PRE-003/003B`, `FORMULA-5ARI-001`, veto `×2` | `TC-006`, `TC-007`, `TC-008`, `TC-027`, `TC-048`, `TC-050` | `AC-ENG-02`, `AC-ENG-03` |
| **`CLN-03`** (Confundidores / troca lab) | **Crítica (9)** | `RULE-PRE-001`, `RULE-PRE-004`, `CONFOUNDED_PREANALYTICAL` | `TC-004`, `TC-005`, `TC-009`, `TC-010`, `TC-049` | `AC-ENG-02`, `AC-ENG-03` |
| **`CLN-04`** (Falsa segurança PSA baixo) | **Crítica (12)** | `RULE-ABS-004`, `RULE-EVO-004`, `RULE-RISK-003`, linguagem não-diagnóstica | `TC-017`, `TC-022`, `TC-031`, `TC-083` | `AC-ENG-02`, `AC-UI-01` |
| **`CLN-05`** (Erro de cálculo / cinética) | Alta (6) | `FORMULA-*` em `BigDecimal`, `HALF_UP`, divisão por zero, janela `PSAV` | `TC-020`, `TC-021`, `TC-036`, `TC-038`–`TC-050` | `AC-ENG-02`, `AC-ENG-03`, `AC-ENG-04` |
| **`REG-01`** (ANVISA SaMD) | **Crítica (12)** | Build flavors `personal` vs `storeNeutral`, inspeção DEX | `TC-069`, `TC-070` | `AC-E1-06`, `AC-ANV-01`, `AC-ANV-02` |
| **`REG-02`** (Google Play Health) | Alta (6) | Auditoria de manifest, escopo mínimo, checklist loja | `TC-052`, `TC-063`, `TC-068`, `TC-070` | `AC-E1-07`, `AC-ANV-02` |
| **`REG-03`** (LGPD Art. 11 / SDKs) | Alta (8) | Consentimento explícito, zero SDKs analytics/ads, Zero-Knowledge | `TC-051`, `TC-052`, `TC-068` | `AC-E1-07`, `AC-SYN-01`, `AC-SEC-04` |
| **`REG-04`** (Incidente ANPD) | Moderada (4) | Arquitetura Local-First + E2EE (sem servidor central) | `TC-051`, `TC-058`, `TC-061` | `AC-SYN-03`, `AC-DB-02` |
| **`SEC-01`** (Acesso físico indevido) | **Crítica (9)** | `BiometricPrompt` + `CryptoObject`, timeout monotônico, `FLAG_SECURE` | `TC-064`, `TC-071`–`TC-076` | `AC-SEC-03`, `AC-SEC-04` |
| **`SEC-02`** (Extração root/ADB/backup) | Alta (8) | SQLCipher, Keystore StrongBox/TEE, Proto DataStore + Tink, `allowBackup="false"` | `TC-061`, `TC-062`, `TC-063` | `AC-DB-01/02`, `AC-SEC-01/02/04` |
| **`SEC-03`** (Conta Google invadida) | Alta (8) | E2EE AES-256-GCM + AAD, nomes opacos, `drive.appdata` | `TC-052`, `TC-058` | `AC-SYN-02`, `AC-SYN-03` |
| **`SEC-04`** (Perda de Passphrase) | **Crítica (9)** | Dual-Wrap (Passphrase + Recovery Key 256 bits) + rotação | `TC-059`, `TC-060` | `AC-SYN-03` |
| **`SEC-05`** (Vazamento PDF/cache) | **Crítica (9)** | Diálogo consciente, `FileProvider`, limpeza `cacheDir/exports/` | `TC-067` | `AC-SEC-04`, `AC-PERF-05` |
| **`SEC-06`** (Vazamento logs/clipboard) | Alta (6) | R8 strip `Log.v/d/i`, `toString()` redactado, `EXTRA_IS_SENSITIVE`, `.fill(0)` | `TC-065`, `TC-066` | `AC-SEC-02`, `AC-SEC-04` |
| **`TEC-01`** (Loop `BiometricPrompt`) | Alta (6) | `SessionLockManager`, `AUTHENTICATING` guard, `autoPromptConsumed` | `TC-072`, `TC-073`, `TC-076` | `AC-SEC-03` |
| **`TEC-02`** (Invalidação Keystore) | Alta (8) | Estado `RECOVERY_REQUIRED`, política `setInvalidatedByBiometricEnrollment` | `TC-077` | `AC-SEC-03` |
| **`TEC-03`** (Bugs OEM / `EncryptedSP`) | Alta (6) | Proibição `EncryptedSharedPreferences`, Tink + fallback TEE | `TC-062` | `AC-SEC-01`, `AC-SEC-02` |
| **`TEC-04`** (Conflito/corrupção Drive) | Alta (6) | UUID v7 + HLC, `sync_conflict_log`, *Write-Ahead + Commit-Last* | `TC-053`–`TC-057` | `AC-SYN-04` |
| **`UX-01`** (Erro digitação / unidade) | **Crítica (9)** | `RULE-PRE-005`, vírgula/ponto decimal, `PSA_livre <= PSA_total` | `TC-011`, `TC-012`, `TC-041`, `TC-045`, `TC-079` | `AC-ENG-02`, `AC-UI-03` |
| **`UX-02`** (Fricção público 50–80+a) | Alta (6) | WCAG AA, alvos `>= 48dp`, `fontScale` 200%, TalkBack, offline-first | `TC-051`, `TC-081`, `TC-084`–`TC-088` | `AC-UI-02`, `AC-UI-04` |
| **`UX-03`** (Ansiedade / efeito nocebo) | **Crítica (9)** | Política anti-semáforo oncológico, sem extrapolação futura, microcopy neutro | `TC-082`, `TC-083` | `AC-UI-01` |
