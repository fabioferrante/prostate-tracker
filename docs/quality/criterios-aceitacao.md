# Critérios Objetivos de Aceitação — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão do Documento:** `1.0.0`  
**Data de Referência:** `05/12/2026`  
**Regra de Decisão:** Todos os critérios abaixo são **binários (`PASS` / `FAIL`)**, objetivos e auditáveis. Um Gate só é considerado **APROVADO** quando **100% dos critérios bloqueadores (`P0`)** obtêm `PASS` com evidência verificável registrada.

---

## 1. Gate da Etapa 1 — Documentação & Especificação (15 Critérios Obrigatórios)

Este gate valida a prontidão integral da Etapa 1 antes da autorização de escrita de código Android na Etapa 2.

| ID | Critério Objetivo (Binário) | Evidência Verificável Exigida | Severidade |
| :---: | :--- | :--- | :---: |
| **`AC-E1-01`** | **Pesquisa científica verificada e atualizada (até 12/2026):** Diretrizes oficiais (`BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`, `USPSTF_2018`, `UK_NSC_NICE_2026`) comparadas expondo divergências reais sem fabricar falso consenso. | `docs/research/pesquisa-cientifica.md`, `comparativo-diretrizes.md` e `referencias-bibliograficas.md` (`REF-01` a `REF-33`) presentes e consistentes. | Bloqueador (`P0`) |
| **`AC-E1-02`** | **Catálogo de regras clínicas versionado e determinístico:** Todas as regras possuem `RuleId`, camada de saída, condição booleana exata, parâmetros, fonte médica (`REF-*`), limitações, `MessageKey` e casos de teste vinculados (`TC-001` a `TC-037`). | [regras-clinicas.md](../clinical/regras-clinicas.md) completo (`RuleCatalogVersion = 1.0.0-v1-2026.12`). | Bloqueador (`P0`) |
| **`AC-E1-03`** | **Especificação matemática formal sem ambiguidade:** Fórmulas `FORMULA-UNIT-001`, `DELTA-001`, `PSAV-001` (OLS ≥ 3 pontos / ≥ 18m), `FPSA-001`, `PSAD-001` (elipsoide `0,52`), `5ARI-001` (*nadir* ≥ 6m, veto `×2` cego) com precisão, `HALF_UP`, divisão por zero e exemplos numéricos resolvidos. | [indicadores-matematicos.md](../clinical/indicadores-matematicos.md) completo. | Bloqueador (`P0`) |
| **`AC-E1-04`** | **Contrato do motor clínico puro e explicabilidade obrigatória:** Pipeline de 6 estágios, 4 camadas separadas (`OBSERVED`, `CALCULATED`, `INTERPRETATION`, `FOLLOW_UP`), `ExplainabilityRecord` obrigatório e versionamento imutável de snapshots. | [motor-clinico.md](../clinical/motor-clinico.md), `fluxogramas.md` e `limitacoes-clinicas.md`. | Bloqueador (`P0`) |
| **`AC-E1-05`** | **Gate Oncológico obrigatório especificado (`RULE-GATE-001`):** Bloqueio total do motor preventivo para diagnóstico prévio de câncer de próstata, vigilância ativa, prostatectomia, radioterapia ou ADT, presente em clínica, UI (`T02`), arquitetura e sync (`Fail-Safe`). | Consistência verificada em `regras-clinicas.md`, `especificacao-ui-ux.md`, `arquitetura-android.md` e `sincronizacao-google.md`. | Bloqueador (`P0`) |
| **`AC-E1-06`** | **Enquadramento regulatório ANVISA sem presunção indevida:** Análise separada para Fase Pessoal, Fase Pública (Caminho A documental vs Caminho B SaMD) e Fase Comercial, fundamentada em Lei 6.360/76, RDC 657/2022, RDC 751/2022 (Regra 11), RDC 848/2024 e RDC 665/2022. | [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md) completo. | Bloqueador (`P0`) |
| **`AC-E1-07`** | **Privacidade LGPD e conformidade Google Play especificadas:** Base legal Art. 11 LGPD (consentimento explícito), Resoluções ANPD nº 15/2024 e nº 18/2024, zero SDKs de analytics/ads, *Health Apps Declaration* e *Data Safety Form* documentados. | [lgpd.md](../compliance/lgpd.md) presente e coerente. | Bloqueador (`P0`) |
| **`AC-E1-08`** | **Matriz de riscos ISO 14971 completa:** Riscos `CLN-*`, `REG-*`, `SEC-*`, `TEC-*` e `UX-*` classificados (P × I = S), com controles arquiteturais e risco residual documentado. | [matriz-riscos.md](../compliance/matriz-riscos.md) completo. | Bloqueador (`P0`) |
| **`AC-E1-09`** | **Direção visual oficial consolidada (Obsidian rejeitado):** Primeiro design do Google Stitch preservado e refinado; conceito *Obsidian Clinical Intelligence* formalmente rejeitado; zero tokens `obsidian-*`; conflitos `C1`–`C10` resolvidos; política anti-semáforo oncológico definida. | [design-system.md](../design/design-system.md), [especificacao-ui-ux.md](../design/especificacao-ui-ux.md) e [inventario-telas.md](../design/inventario-telas.md) (`T01`–`T16`). | Bloqueador (`P0`) |
| **`AC-E1-10`** | **Arquitetura Android multimódulo e build flavors especificados:** Separação de módulos Kotlin/JVM puros (`:core:model`, `:core:guidelines`, `:core:clinical-engine`) de módulos Android; `minSdk = 30`; build flavors `personal` e `storeNeutral`; integração pragmática com `doe.md`. | [arquitetura-android.md](../architecture/arquitetura-android.md) e `modelo-dados.md` completos. | Bloqueador (`P0`) |
| **`AC-E1-11`** | **Arquitetura de segurança e biometria livre de APIs legadas:** Room + `net.zetetic:sqlcipher-android`, Proto DataStore + Google Tink (proibição explícita de `EncryptedSharedPreferences`), Keystore StrongBox/TEE, `BiometricPrompt` + `CryptoObject`, máquina de estados anti-loop, `FLAG_SECURE`, `allowBackup="false"`. | [seguranca.md](../architecture/seguranca.md) completo. | Bloqueador (`P0`) |
| **`AC-E1-12`** | **Sincronização E2EE Google Drive `appDataFolder` especificada:** 100% opt-in, escopo mínimo `drive.appdata`, AES-256-GCM + AAD, Dual-Wrap (Passphrase Argon2id/PBKDF2 + Recovery Key 256 bits), merge determinístico sem LWW silencioso, *Write-Ahead + Commit-Last*. | [sincronizacao-google.md](../architecture/sincronizacao-google.md) completo. | Bloqueador (`P0`) |
| **`AC-E1-13`** | **Plano de testes e catálogo sintético completos (`TC-001` a `TC-088`):** Cobertura de 100% dos 15 domínios críticos com dados 100% fictícios (zero dados pessoais reais). | [plano-testes.md](plano-testes.md) completo. | Bloqueador (`P0`) |
| **`AC-E1-14`** | **Plano de validação (V&V) e critérios de aceitação auditáveis:** Pirâmide de testes, cobertura alvo, OWASP MASVS-L2, checklist clínico e rastreabilidade Riscos ↔ Regras ↔ Testes. | [criterios-aceitacao.md](criterios-aceitacao.md) e [plano-validacao.md](plano-validacao.md) completos. | Bloqueador (`P0`) |
| **`AC-E1-15`** | **Isolamento de etapa respeitado (zero código Android na Etapa 1):** Nenhum arquivo `.kt`, `.java`, `build.gradle.kts` ou `AndroidManifest.xml` de aplicativo criado antes da aprovação formal do Gate da Etapa 1. | Verificação de árvore de diretórios do repositório na revisão de fechamento da Etapa 1. | Bloqueador (`P0`) |

---

## 2. Gates da Etapa 2 — Implementação Android v1

Cada gate abaixo representa um marco obrigatório de aprovação técnica na Etapa 2. Nenhuma release candidata (`personal` ou `storeNeutral`) pode ser promovida com qualquer item `P0` em estado `FAIL`.

### 2.1. Gate 2.1 — Motor Clínico JVM (`:core:model`, `:core:guidelines`, `:core:clinical-engine`)

| ID | Critério Binário de Aceitação | Método de Verificação | Severidade |
| :---: | :--- | :--- | :---: |
| **`AC-ENG-01`** | **Zero dependências Android:** Os módulos `:core:model`, `:core:guidelines` e `:core:clinical-engine` compilam exclusivamente com plugin `kotlin("jvm")`, sem qualquer import `android.*`, `androidx.*` ou anotação Hilt/Dagger. | Inspeção de `build.gradle.kts` + verificação estática de imports no CI. | `P0` |
| **`AC-ENG-02`** | **100% de aprovação na suíte clínica e limítrofe:** `TC-001` a `TC-050` executam e passam integralmente (`0` falhas, `0` testes ignorados). | Relatório JUnit 5 no CI (`./gradlew :core:clinical-engine:test`). | `P0` |
| **`AC-ENG-03`** | **100% branch coverage nas regras clínicas e fórmulas:** Cobertura de ramificações (`branch coverage`) igual a **100%** em todas as classes de `RULE-*` e `FORMULA-*` e `>= 95%` no módulo `:core:clinical-engine` como um todo. | Relatório JaCoCo/Kover com verificação automática de limiar mínimo no Gradle. | `P0` |
| **`AC-ENG-04`** | **Determinismo e integridade de snapshot:** Executar o motor 100 vezes com o mesmo `ClinicalEngineInput` + `Clock` fixo produz o mesmo `snapshotIntegrityHash` (SHA-256) bit a bit. | Teste automatizado de idempotência + teste de propriedades. | `P0` |
| **`AC-ENG-05`** | **Explicabilidade obrigatória não-nula:** 100% dos `ClinicalFinding` e `FollowUpGuidance` gerados em toda a suíte possuem `ExplainabilityRecord` completo (`ruleId`, `ruleCatalogVersion`, `referenceIds` não vazios, `analyzedDataRefs` não vazios). | Asserção estrutural global executada em todos os testes de `:core:clinical-engine`. | `P0` |
| **`AC-ENG-06`** | **Desacoplamento total de i18n:** Zero strings de interface em PT-BR ou EN dentro de `:core:clinical-engine` e `:core:guidelines`; toda saída usa `MessageKey` + argumentos tipados. | Revisão estática + script de auditoria em `execution/`. | `P0` |

### 2.2. Gate 2.2 — Persistência, SQLCipher e Migrações Room (`:core:database`)

| ID | Critério Binário de Aceitação | Método de Verificação | Severidade |
| :---: | :--- | :--- | :---: |
| **`AC-DB-01`** | **Artefato SQLCipher oficial atual:** Uso exclusivo de `net.zetetic:sqlcipher-android`; zero referência ao legado `android-database-sqlcipher`. | Auditoria de `libs.versions.toml` e árvore de dependências Gradle. | `P0` |
| **`AC-DB-02`** | **Banco ilegível sem `DB_DEK` (`TC-061`):** Arquivo `.db` no disco não contém texto claro de valores de PSA, datas ou nomes e rejeita abertura via SQLite padrão. | Teste instrumentado de leitura de bytes brutos e abertura sem chave. | `P0` |
| **`AC-DB-03`** | **Migrações Room testadas com `MigrationTestHelper`:** Todos os schemas exportados em JSON (`exportSchema = true`) e 100% dos caminhos de migração (`v1 -> vN`) validados sobre SQLCipher preservando integridade de `BigDecimal` e `ClinicalInterpretationSnapshot` imutáveis. | Suíte `MigrationTestHelper` executada em CI/emulador. | `P0` |
| **`AC-DB-04`** | **Atomicidade de mutação + `sync_outbox`:** Inserção/edição/exclusão de exame e gravação na `sync_outbox` ocorrem na mesma transação Room (`@Transaction` / `withTransaction`). | Teste de integração simulando falha no meio da transação (rollback total verificado). | `P0` |

### 2.3. Gate 2.3 — Segurança, Keystore/Tink e Biometria (`:core:security`, `:feature:lock`)

| ID | Critério Binário de Aceitação | Método de Verificação | Severidade |
| :---: | :--- | :--- | :---: |
| **`AC-SEC-01`** | **Proibição de `EncryptedSharedPreferences` / `EncryptedFile` (`TC-062`):** Preferências e metadados cifrados exclusivamente via Proto DataStore + Google Tink (`AES256_GCM`); anexos via Tink `StreamingAead`. | Auditoria de dependências Gradle + revisão de código. | `P0` |
| **`AC-SEC-02`** | **Hierarquia `LOCAL_KEK` (StrongBox/TEE) → `DB_DEK` + limpeza de memória:** Fallback automático para TEE quando StrongBox indisponível; `DB_DEK` e passphrases manipulados em `ByteArray`/`CharArray` zerados (`.fill(0)`) em bloco `finally`. | Testes unitários/instrumentados (`TC-062`, `TC-066`) + inspeção estática. | `P0` |
| **`AC-SEC-03`** | **`BiometricPrompt` vinculado a `CryptoObject` e máquina de estados sem loop (`TC-071`–`TC-077`):** Passa 100% dos cenários de cold start, cancelamento, rotação, Recents, relógio monotônico (`elapsedRealtime()`), fallback `DEVICE_CREDENTIAL`, lockout e `KeyPermanentlyInvalidatedException`. | Testes unitários da máquina de estados `SessionLockManager` + testes instrumentados em API 30 e API 35/36. | `P0` |
| **`AC-SEC-04`** | **Endurecimento de Manifest, `FLAG_SECURE` e Logs (`TC-063`–`TC-068`):** `allowBackup="false"`, `fullBackupContent="false"`, `dataExtractionRules` bloqueando cloud/USB, `exported="false"` em componentes internos, `FLAG_SECURE` em toda janela clínica, R8 removendo `Log.v/d/i`, `toString()` redactado e limpeza automática de `cacheDir/exports/`. | Script automatizado de auditoria de `merged AndroidManifest.xml` + teste em build `release` com `Logcat` monitorado. | `P0` |

### 2.4. Gate 2.4 — Sincronização E2EE Google Drive `appDataFolder` (`:core:sync`)

| ID | Critério Binário de Aceitação | Método de Verificação | Severidade |
| :---: | :--- | :--- | :---: |
| **`AC-SYN-01`** | **100% Opt-In e Offline-First (`TC-051`):** Aplicativo opera integralmente sem conta Google e sem permissão/tráfego de rede quando sync está `DISABLED`. | Teste E2E em modo avião + captura de tráfego de rede (`0` requisições). | `P0` |
| **`AC-SYN-02`** | **Escopo OAuth mínimo e nomes opacos (`TC-052`):** Solicita exclusivamente `https://www.googleapis.com/auth/drive.appdata` via Google Identity Services (`AuthorizationClient`); nenhum arquivo no Drive contém PHI/PII no nome ou em texto claro. | Teste de contrato + inspeção de payloads enviados ao mock/sandbox do Drive. | `P0` |
| **`AC-SYN-03`** | **E2EE AES-256-GCM + AAD + Dual-Wrap validados (`TC-058`, `TC-059`, `TC-060`):** Nonce único de 96 bits por upload; adulteração de ciphertext ou AAD falha com `AEADBadTagException`; recuperação funciona via Passphrase e via `RECOVERY_KEY` (256 bits). | Testes unitários criptográficos + testes de contrato Drive. | `P0` |
| **`AC-SYN-04`** | **Resolução determinística de conflitos sem LWW silencioso (`TC-053`–`TC-057`):** União de inserções distintas; conflitos clínicos registrados em `sync_conflict_log`; `Preserve-on-Conflict` em tombstone vs edição; `Fail-Safe` (`true` vence `false`) no gate oncológico; *Write-Ahead + Commit-Last* tolerante a falha parcial. | Suíte de testes determinísticos de merge + simulação de falha de rede no meio do upload. | `P0` |

### 2.5. Gate 2.5 — UI/UX Compose, i18n, Temas e Acessibilidade (`:core:designsystem`, `:core:ui`, `:feature:*`)

| ID | Critério Binário de Aceitação | Método de Verificação | Severidade |
| :---: | :--- | :--- | :---: |
| **`AC-UI-01`** | **Fidelidade ao Design System e rejeição do Obsidian (`TC-082`, `TC-083`):** Todas as 16 telas (`T01`–`T16`) implementadas sem tokens `obsidian-*`, sem pílulas M3 no `PtArchitecturalDock`, com fontes offline (`Plus Jakarta Sans`, `Inter`, `Fira Code` + `tnum`), sem semáforo oncológico e sem extrapolação futura no gráfico. | Testes de snapshot visual (Paparazzi/Roborazzi) + revisão de design. | `P0` |
| **`AC-UI-02`** | **Paridade Claro / Escuro / Sistema sem flash (`TC-081`, `TC-082`):** Todas as 16 telas validadas em Claro e Escuro; `ThemeMode` persistido em Proto DataStore; zero flash branco no cold start em modo escuro. | Testes instrumentados + snapshot visual nos dois temas. | `P0` |
| **`AC-UI-03`** | **Internacionalização PT-BR / EN completa (`TC-078`–`TC-080`):** 100% de paridade de chaves entre `values/strings.xml` e `values-pt-rBR/strings.xml`; troca instantânea em `T15`; fallback EN funcional; entrada decimal aceita `,` e `.`. | Script de paridade `strings.xml` em `execution/` + testes Compose nos dois locales. | `P0` |
| **`AC-UI-04`** | **Acessibilidade WCAG 2.1 AA, alvos `>= 48dp` e `fontScale` 200% (`TC-084`–`TC-088`):** Zero erros no `AccessibilityChecks` (contraste `>= 4.5:1` e alvos `>= 48dp × 48dp` em todas as 16 telas); layout sem cortes em `fontScale = 2.0f` (empilhamento em 1 coluna `>= 1.5f`); TalkBack lendo gráfico `Canvas`; movimento reduzido `0ms`. | `AccessibilityChecks` em testes instrumentados + validação manual com TalkBack ativo em dispositivo real. | `P0` |

### 2.6. Gate 2.6 — Build Flavors e Conformidade ANVISA (`personal` vs `storeNeutral`)

| ID | Critério Binário de Aceitação | Método de Verificação | Severidade |
| :---: | :--- | :--- | :---: |
| **`AC-ANV-01`** | **Isolamento em tempo de compilação (`TC-069`, `TC-070`):** APK/AAB `storeNeutralRelease` não contém classes de `PreventiveClinicalEngineImpl` nem regras interpretativas no bytecode DEX (verificado via `apkanalyzer`/`dexdump`), eliminando "feature flag oculta". | Script automatizado no CI inspecionando DEX do artefato `storeNeutralRelease`. | `P0` |
| **`AC-ANV-02`** | **Aderência documental da loja (pré-requisito para Fase 2):** Antes de qualquer submissão pública na Google Play, *Health Apps Declaration*, *Data Safety Form*, Política de Privacidade HTML e confirmação de enquadramento ANVISA (Caminho A ou regularização SaMD Caminho B) devem estar formalmente concluídos. | Checklist regulatório assinado (ver [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md)). | `P0` *(pré-publicação)* |

### 2.7. Gate 2.7 — Performance, Estabilidade e Qualidade de Código

| ID | Critério Binário de Aceitação | Meta Objetiva | Método de Verificação | Severidade |
| :---: | :--- | :--- | :--- | :---: |
| **`AC-PERF-01`** | **Tempo de inicialização (Cold Start até `T03`/`T04`):** | `<= 1.200 ms` (p95 em dispositivo intermediário Android 11+) | Macrobenchmark (`StartupTimingMetric`). | `P1` |
| **`AC-PERF-02`** | **Fluidez de renderização (Gráfico `PtLongitudinalChart` e Timeline com 100 exames):** | `>= 98%` dos frames abaixo de `16,6 ms` (60 fps; sem *frozen frames > 700 ms*) | Macrobenchmark (`FrameTimingMetric`). | `P1` |
| **`AC-PERF-03`** | **Tempo de avaliação do Motor Clínico (série de 50 exames):** | `<= 50 ms` na JVM / dispositivo | Benchmark unitário em `:core:clinical-engine`. | `P1` |
| **`AC-PERF-04`** | **Qualidade estática e zero vazamentos:** | `0` erros de `ktlint` / `detekt` / Android Lint (severidade `Error` ou `Security`); `0` memory leaks detectados em navegação `T01`–`T16`. | CI (`./gradlew check lintRelease`) + LeakCanary em debug. | `P0` |
| **`AC-PERF-05`** | **Geração local de PDF (`T14`) para histórico de 20 exames + gráfico:** | `<= 2.000 ms`, tamanho `< 2 MB`, texto selecionável/vetorial e rodapé não-diagnóstico presente. | Teste instrumentado de geração e inspeção do `PdfDocument`. | `P1` |
