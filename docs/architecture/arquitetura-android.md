# Arquitetura Android Nativa — Prostate Tracker

> **Status:** Oficial — Especificação Arquitetural da Etapa 1  
> **Data de referência:** 05/12/2026  
> **Plataforma:** Android nativo (Kotlin + Jetpack Compose)  
> **Princípios estruturantes:** *Offline-First, Zero-Knowledge Cloud, Motor Clínico Puro e Versionado, Modularização Orientada a Conformidade Regulatória.*

---

## 1. Visão Geral e Princípios Arquiteturais

O **Prostate Tracker** é um aplicativo Android nativo de acompanhamento longitudinal preventivo de PSA (Antígeno Prostático Específico), projetado para operar integralmente sem servidor próprio e sem depender de conectividade. A arquitetura segue cinco invariantes técnicos inegociáveis:

1. **Desacoplamento Absoluto do Motor Clínico:** Toda regra médica, cálculo derivado da v1 (variações $\Delta\text{PSA}$/$\Delta\%\text{PSA}$, Relação `%fPSA`, Velocidade de PSA — `PSAV` via OLS, Densidade de PSA — `PSAD` com elipsoide, e monitoramento a partir do *nadir* sob 5-ARI; excluindo expressamente `PSADT`, restrito a eventual v2 oncológica, e ajuste multiplicativo `×2` de 5-ARI) e detecção de interferências reside em módulos **Kotlin/JVM puros** (`:core:model`, `:core:guidelines`, `:core:clinical-engine`), sem qualquer importação de `android.*` ou `androidx.*`.
2. **Separação Estrita entre Dado Observado e Indicador Derivado:** Valores provenientes do laudo laboratorial (observados) nunca são misturados no modelo ou na UI com indicadores calculados (derivados), garantindo transparência clínica e rastreabilidade.
3. **Offline-First com Criptografia por Padrão:** O banco local cifrado (Room + SQLCipher) é a única fonte de verdade (*Single Source of Truth*). A sincronização com o Google Drive (`appDataFolder`) é 100% opt-in e protegida por criptografia ponta a ponta (E2EE), conforme especificado em [seguranca.md](seguranca.md) e [sincronizacao-google.md](sincronizacao-google.md).
4. **Versionamento Imutável de Análises:** Atualizar diretrizes médicas dos 8 perfis suportados (`BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`, `USPSTF_2018`, `UK_NSC_NICE_2026`, sob `catalog_version_id` no formato `1.0.0-v1-2026.12`) no futuro jamais altera retroativamente interpretações já registradas no histórico do paciente.
5. **Modularização Preparada para Enquadramento ANVISA:** Em aderência ao [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md), o motor interpretativo é isolado atrás de contrato de módulo e controlado por *build flavor* em tempo de compilação.

---

## 2. Stack Tecnológica Recomendada (2026)

| Camada | Tecnologia Adotada | Justificativa Técnica |
| :--- | :--- | :--- |
| **Linguagem & Compilador** | **Kotlin 2.1+ (K2)** + **KSP** | Tipagem forte, null-safety, compilação incremental rápida; KSP substitui integralmente o legado KAPT (Room, Hilt). |
| **UI Declarativa** | **Jetpack Compose** + **Compose Canvas** | Controle total sobre o Design System proprietário (`PtTheme`, `PtArchitecturalDock`, grade `4dp`, raios `4/8/12/16dp`), sem dependência visual de bolhas Material 3. Gráficos clínicos renderizados diretamente em **Compose Canvas** para precisão visual, zero bloat de libs externas e acessibilidade TalkBack customizada. |
| **Concorrência & Fluxo** | **Kotlin Coroutines + `StateFlow` / `Flow`** | Integração nativa com Room, DataStore, WorkManager e ciclo de vida Compose (`collectAsStateWithLifecycle`). |
| **Injeção de Dependências** | **Hilt (Dagger via KSP)** | **Escolha formal sobre Koin:** validação do grafo de dependências em **tempo de compilação** (elimina crashes de DI em runtime em app de saúde), suporte oficial de primeira classe a `HiltWorker` (WorkManager) e `hiltViewModel()` (Navigation Compose). *Restrição:* `:core:model`, `:core:guidelines` e `:core:clinical-engine` permanecem **100% livres de anotações Hilt/Dagger** (injeção por construtor puro), preservando portabilidade KMP futura. |
| **Banco Relacional Local** | **Room (KSP)** sobre **SQLCipher for Android (`net.zetetic:sqlcipher-android`)** | SQL tipado em compilação, suporte maduro a `Flow` e migrações testáveis (`MigrationTestHelper`), protegido por criptografia AES-256-CBC + HMAC-SHA512 por página (artefato oficial atual, vedado o legado `android-database-sqlcipher`). |
| **Preferências & Cofre de Chaves** | **Jetpack Proto DataStore** + **Google Tink (`tink-android`)** | Armazenamento assíncrono, tipado (Protobuf) e cifrado com AEAD `AES256_GCM`. Anexos cifrados com Tink `StreamingAead`. **Proibido** `EncryptedSharedPreferences`/`EncryptedFile` (descontinuados). |
| **Autenticação Local** | **AndroidX Biometric** (`BiometricPrompt` + `CryptoObject`) + **Android Keystore (StrongBox / TEE)** | Autenticação criptograficamente vinculada à chave `LOCAL_KEK` via `SessionLockManager` + `ProcessLifecycleOwner`. |
| **Navegação** | **Jetpack Navigation Compose (Type-Safe `@Serializable`)** | Rotas fortemente tipadas em compilação para `T01`–`T16`, sem strings frágeis de query/path. |
| **Sincronização & Rede** | **WorkManager** + **Google Identity Services (`AuthorizationClient` / Credential Manager)** + **OkHttp / Ktor Client** (REST v3 direto) | Sincronização resiliente em background com `Constraints` e backoff exponencial, comunicando-se diretamente com a Google Drive REST API v3 (`appDataFolder`) sem SDKs legados pesados. |
| **Relatório PDF Offline** | **Android `PdfDocument` (`android.graphics.pdf.PdfDocument`)** | Geração 100% local e vetorial (texto nítido + gráfico desenhado em `Canvas` vetorial + paginação determinística), sem bibliotecas proprietárias/AGPL e sem captura rasterizada de tela. |
| **Internacionalização** | **`AppCompatDelegate.setApplicationLocales`** + **`LocaleManager` (API 33+)** | Troca de idioma PT-BR / EN em tempo real dentro do app (Tela `T15`), persistida automaticamente pelo SO no Android 13+ e via `AppLocalesMetadataHolderService` no Android 11–12. |
| **Testes & Qualidade** | **JUnit 5**, **Kotest/Truth**, **Turbine**, **Room MigrationTestHelper**, **Compose UI Test**, **Robolectric** | Pirâmide sólida: >90% de cobertura unitária pura no `:core:clinical-engine` executando na JVM em milissegundos. |

---

## 3. Estrutura Multimódulo Gradle

A arquitetura adota modularização por **camada core + feature**, com grafo estritamente acíclico. Módulos `:feature:*` **nunca** dependem uns dos outros; toda navegação entre features ocorre por contratos de rota declarados em `:core:navigation` (ou no `:app`).

```mermaid
flowchart TD
    app[":app<br/>MainActivity, NavHost, DI Root, Flavors"]

    subgraph Features["Camada de Features (UI + ViewModels)"]
        f_onb[":feature:onboarding<br/>T01, T02"]
        f_lock[":feature:lock<br/>T03"]
        f_dash[":feature:dashboard<br/>T04, T05, T06"]
        f_hist[":feature:history<br/>T07"]
        f_entry[":feature:exam-entry<br/>T08"]
        f_detail[":feature:exam-detail<br/>T09, T10"]
        f_interp[":feature:interpretation<br/>T11, T13, T16"]
        f_prof[":feature:profile<br/>T12"]
        f_exp[":feature:export<br/>T14"]
        f_set[":feature:settings<br/>T15"]
    end

    subgraph CoreAndroid["Camada Core Android"]
        c_ds[":core:designsystem<br/>PtTheme, Dock, Canvas Charts"]
        c_ui[":core:ui<br/>Formatters, Finding->String, A11y"]
        c_db[":core:database<br/>Room + SQLCipher + DAOs"]
        c_sec[":core:security<br/>Keystore, Tink, SessionLock"]
        c_sync[":core:sync<br/>Drive appDataFolder + WorkManager"]
        c_data[":core:data<br/>Repositories + UseCases"]
    end

    subgraph CoreJvm["Camada Core Kotlin/JVM Pura (Zero Android)"]
        c_model[":core:model<br/>Domínio, Enums, FindingCodes"]
        c_guide[":core:guidelines<br/>8 Perfis de Diretrizes (1.0.0-v1-2026.12)"]
        c_eng[":core:clinical-engine<br/>Cálculos + Interpretação Pura"]
    end

    app --> Features
    app --> CoreAndroid
    app --> c_eng

    Features --> c_ds
    Features --> c_ui
    Features --> c_data
    Features --> c_model

    c_ui --> c_model
    c_data --> c_db
    c_data --> c_sec
    c_data --> c_sync
    c_data --> c_eng
    c_data --> c_model

    c_db --> c_model
    c_db --> c_sec
    c_sync --> c_sec
    c_sync --> c_db
    c_sync --> c_model

    c_eng --> c_model
    c_eng --> c_guide
    c_guide --> c_model
```

### 3.1. Responsabilidades por Módulo

| Módulo | Tipo Gradle | Responsabilidade Exclusiva |
| :--- | :--- | :--- |
| `:core:model` | `kotlin("jvm")` | Modelos de domínio imutáveis (`PsaExam`, `PatientProfile`, `ClinicalInterpretationSnapshot`), enums canônicos, códigos `ClinicalFindingCode` / `RuleMessageKey`, contrato `ClinicalEngine`. Zero dependências Android. |
| `:core:guidelines` | `kotlin("jvm")` | Catálogos versionados (`catalog_version_id` no formato `1.0.0-v1-2026.12`) com os 8 perfis de diretrizes de `regras-clinicas.md` (`BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`, `USPSTF_2018`, `UK_NSC_NICE_2026`), limiares por faixa etária, regras de interferência pré-analítica, referências bibliográficas estruturadas e cálculo de `rulesetSha256`. Zero dependências Android. |
| `:core:clinical-engine` | `kotlin("jvm")` | Implementação determinística e pura do motor clínico da v1: variações $\Delta\text{PSA}$/$\Delta\%\text{PSA}$, Relação `%fPSA`, `PSAV` (OLS), Densidade de PSA (`PSAD` com elipsoide), monitoramento a partir do *nadir* sob 5-ARI (`FIVE_ARI_NADIR`, sem multiplicação `×2`), detecção de mudança de laboratório/método, trava de inelegibilidade oncológica (`RULE-GATE-001`) e geração de `ClinicalInterpretationSnapshot` (`engineStatus`: `EVALUATED`, `ONCOLOGY_BLOCKED`, `INVALID_INPUT`, `INSUFFICIENT_DATA`). *(PSADT excluído da v1 — eventual v2 oncológica.)* Zero I/O, zero relógio implícito (`Clock` injetado), zero Android. |
| `:core:security` | `com.android.library` | Hierarquia de chaves (`LOCAL_KEK` StrongBox/TEE, `DB_DEK`, `SYNC_DEK`), Google Tink AEAD/StreamingAead, Proto DataStore cifrado, Argon2id/HKDF, `SessionLockManager` e wrapper de `BiometricPrompt`. |
| `:core:database` | `com.android.library` | Schema Room, Entities, DAOs, TypeConverters (`BigDecimal`, `LocalDate`, UUID v7), factory SQLCipher, migrações versionadas e schemas exportados. |
| `:core:sync` | `com.android.library` | Integração Google Identity Services (`AuthorizationClient`), cliente REST v3 para `appDataFolder`, empacotamento E2EE (`vault_header.json`, snapshots, deltas), motor determinístico de resolução de conflitos e Workers do WorkManager. |
| `:core:data` | `com.android.library` | Repositórios que coordenam `:core:database`, `:core:clinical-engine`, `:core:security` e `:core:sync`, expondo `Flow`s reativos de domínio para as features. |
| `:core:designsystem` | `com.android.library` | Tokens de cor (Claro/Escuro/Sistema), tipografia offline (`Plus Jakarta Sans`, `Inter`, `Fira Code` com `tnum`), `PtArchitecturalDock`, `PtCard`, `PtClinicalBanner`, `PtSyncBadge`, `PtSkeletonBlock`, `PtLongitudinalChart`. |
| `:core:ui` | `com.android.library` | Resolvedor de `ClinicalFindingCode` / `RuleMessageKey` para `strings.xml`, formatadores numéricos e de data conscientes de `Locale` (PT-BR / EN), utilitários de acessibilidade TalkBack. |
| `:feature:onboarding` | `com.android.library` | Telas `T01` (Onboarding & Triagem de Elegibilidade) e `T02` (Modo Bloqueado Oncológico). |
| `:feature:lock` | `com.android.library` | Tela `T03` (Bloqueio Biométrico) integrada ao `SessionLockManager`. |
| `:feature:dashboard` | `com.android.library` | Telas/estados `T04` (Dashboard), `T05` (Estado Vazio) e `T06` (Carregamento / Sync / Erro Inline). |
| `:feature:history` | `com.android.library` | Tela `T07` (Histórico Cronológico e Gráfico Longitudinal interativo). |
| `:feature:exam-entry` | `com.android.library` | Tela `T08` (Registrar / Editar Exame com validação inline). |
| `:feature:exam-detail` | `com.android.library` | Telas `T09` (Detalhes do Exame) e `T10` (Comparação Lado a Lado). |
| `:feature:interpretation` | `com.android.library` | Telas `T11` (Painel de Interpretação, Explicabilidade e Alertas), `T13` (Guia de Fatores de Risco/Interferência) e `T16` (Referências Médicas e Limitações). |
| `:feature:profile` | `com.android.library` | Tela `T12` (Perfil Clínico e Fatores de Risco, incluindo gatilho da trava oncológica). |
| `:feature:export` | `com.android.library` | Tela `T14` (Configuração, pré-visualização, geração local de PDF via `PdfDocument`, diálogo de exportação consciente e Share Sheet via `FileProvider`). |
| `:feature:settings` | `com.android.library` | Tela `T15` (Configurações: tema, idioma, biometria, timeout de bloqueio, conta Google/sync, atalhos). |
| `:app` | `com.android.application` | `MainActivity` (Single-Activity com `FLAG_SECURE`), grafo de navegação global, interceptores de Gate (`T03` > `T01` > `T02`), composição de Hilt e configuração de *build flavors*. |

---

## 4. Padrão de Apresentação, Navegação e Gerenciamento de Estado

### 4.1. Padrão UDF: MVVM + `StateFlow` com Contrato de Eventos (MVI Leve)
Adota-se **Unidirectional Data Flow (UDF)** implementado com `ViewModel` + `StateFlow<UiState>` único por tela + eventos tipados (`sealed interface UiEvent`) + efeitos únicos (`Channel<UiEffect>`):

- **Por que não MVI rígido completo (com Reducer/Middleware/Store)?** Reduz boilerplate desnecessário em telas CRUD/formulário (`T08`, `T12`, `T15`) mantendo 100% da previsibilidade de estado único imutável.
- **Por que não MVVM solto com múltiplos `MutableStateFlow` públicos?** Evita estados intermediários inconsistentes (ex.: exibir `isLoading = false` com lista antiga antes do novo cálculo clínico completar).
- **Contrato por tela:**
  - `val uiState: StateFlow<ScreenUiState>` — imutável, `@Immutable` para estabilidade de recomposição no Compose.
  - `fun onEvent(event: ScreenUiEvent)` — único ponto de entrada de ações do usuário.
  - `val effects: Flow<ScreenUiEffect>` — eventos efêmeros (navegar, abrir Share Sheet, anunciar no TalkBack, disparar `BiometricPrompt`).

### 4.2. Arquitetura de Navegação e Gates Invioláveis
Conforme [especificacao-ui-ux.md](../design/especificacao-ui-ux.md) e [inventario-telas.md](../design/inventario-telas.md), a `MainActivity` aplica uma hierarquia de **Gates prioritários** antes de renderizar qualquer rota clínica:

1. **Gate 1 — Bloqueio Biométrico (`T03`):** Observa `SessionLockManager.lockState`. Enquanto o estado for `LOCKED`, `AUTHENTICATING` ou `RECOVERY_REQUIRED`, a árvore Compose **não compõe** nenhuma tela clínica (evitando vazamento em memória visual ou screenshot de transição).
2. **Gate 2 — Onboarding & Triagem (`T01`):** Se não houver `PatientProfile` persistido após desbloqueio, redireciona obrigatoriamente para `T01`.
3. **Gate 3 — Modo Bloqueado Oncológico (`T02` / `ONCOLOGY_BLOCKED`):** Alinhado a `RULE-GATE-001`, `ADR-003` e `TC-002`: se **qualquer** uma das 5 flags oncológicas do `patientProfile` (`hasPriorProstateCancerDiagnosis`, `onActiveSurveillance`, `hasPriorRadicalProstatectomy`, `hasPriorProstateRadiotherapy` ou `onAndrogenDeprivationTherapy`) for `true`, o app exibe o aviso/tela explícita `T02` e **bloqueia 100% do motor preventivo** (interceptando `T11`, suprimindo alertas preventivos, limiares de rastreamento 3,0/4,0 ng/mL e recomendações de intervalo). Contudo, **mantém liberado o modo documental neutro**: registro de novos exames (`T08`), histórico cronológico e gráfico neutro sem limiares preventivos (`T04`/`T07`), visualização de detalhes (`T09`), exportação para levar ao oncologista/urologista (`T14`), revisão do perfil com dupla confirmação (`T12`) e leitura de referências/limitações (`T16`), sempre exibindo **banner persistente** informando que o motor preventivo está desativado para acompanhamento pós-diagnóstico/tratamento oncológico.
4. **Destinos Raiz com `PtArchitecturalDock` (3 destinos):** `main/dashboard` (`T04`/`T05`/`T06`), `main/history` (`T07`) e `main/settings` (`T15`).
5. **Fluxos Contextuais sem Dock:** `T08`, `T09`, `T10`, `T11`, `T12`, `T13`, `T14`, `T16`, com retorno direto ao destino de origem e profundidade máxima de 2 níveis.

---

## 5. Internacionalização (PT-BR / EN), Aparência e Acessibilidade

### 5.1. Desacoplamento Total entre Lógica Clínica e Idioma
- O módulo `:core:clinical-engine` **jamais** produz strings legíveis para humanos. Ele retorna códigos canônicos e argumentos tipados:
  - `ClinicalFindingCode` (ex.: `PSAV_ELEVATED_ATTENTION`, `FREE_TOTAL_RATIO_LOW_ZONE`, `ASSAY_METHOD_CHANGED`, `FIVE_ARI_ACTIVE_EXPECTED_SUPPRESSION`, `PRE_ANALYTICAL_INTERFERENCE_DETECTED`).
  - `RuleMessageKey` + `List<RuleMessageArg>` (números `BigDecimal`, datas `LocalDate`, enum de fator interferente, unidade).
- A camada `:core:ui` resolve cada `RuleMessageKey` contra `res/values/strings.xml` (EN) e `res/values-pt-rBR/strings.xml` (PT-BR), formatando números e datas pelo `Locale` ativo (`3,42 ng/mL` em PT-BR vs `3.42 ng/mL` em EN).
- A entrada de valores em `T08` aceita tanto vírgula quanto ponto decimal e normaliza internamente para `BigDecimal` canônico antes de validar ou persistir.

### 5.2. Aparência (Claro / Escuro / Sistema)
- Enum `ThemeMode` (`LIGHT`, `DARK`, `SYSTEM`) persistido em Proto DataStore.
- Leitura inicial coordenada com `androidx.core:core-splashscreen` (`setKeepOnScreenCondition`) até o primeiro valor de `ThemeMode` e `SessionLockManager` ser resolvido, eliminando *flash* branco em modo escuro no cold start.
- Paridade completa Claro/Escuro exigida em **todas as 16 telas/estados (`T01`–`T16`)**, incluindo estados vazio, erro de sync, biometria e modo bloqueado oncológico.

### 5.3. Acessibilidade (WCAG AA + TalkBack + Idosos)
Como o público-alvo inclui homens acima de 50–70 anos:
- **Alvos de toque:** `>= 48dp × 48dp` em 100% dos controles interativos.
- **Escala tipográfica:** Suporte fluido até `fontScale = 2.0f`; grades de 2 colunas (como comparação `T10` e métricas do Hero Card) empilham automaticamente em coluna única quando `fontScale >= 1.5f`.
- **Gráficos Canvas acessíveis:** `PtLongitudinalChart` expõe `semantics` estruturada com resumo da tendência e nós virtuais/navegação por ponto para leitura no TalkBack.
- **Movimento reduzido:** Verifica `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` e desliga automaticamente a animação de `300ms` do gráfico.
- **Feedback de estado:** Atualizações de salvamento, sync e validação inline usam `LiveRegionMode.Polite` / `Assertive`.

---

## 6. Compatibilidade de Dispositivos e Build Flavors (ANVISA)

### 6.1. Matriz de SDK e Telas
- **`minSdk = 30` (Android 11):** Alinhado ao [seguranca.md](seguranca.md). Garante suporte uniforme e nativo a `KeyGenParameterSpec.Builder.setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL)` com `BiometricPrompt.CryptoObject`, eliminando workarounds frágeis da API 29.
- **`compileSdk = 36` / `targetSdk = 35` (ou `36` conforme janela da Google Play em 2026):** Suporte nativo a Edge-to-Edge (`enableEdgeToEdge()`), `dataExtractionRules` (API 31+), `EXTRA_IS_SENSITIVE` no clipboard (API 33+) e `LocaleManager` nativo (API 33+).
- **Tablets e Foldables:** Uso de `WindowSizeClass`:
  - Compact (`< 600dp`): margens `16dp` (`< 360dp`) ou `20dp` (`360–599dp`), Dock inferior fixo.
  - Medium / Expanded (`>= 600dp`): margens `24dp`, largura máxima de conteúdo textual/formulário limitada a `840dp` centralizado (ou layout mestre-detalhe no Histórico `T07` + `T09`), preservando legibilidade clínica.

### 6.2. Build Flavors e Conformidade ANVISA
Para cumprir diretamente a recomendação do [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md), define-se a dimensão de produto `distribution` no Gradle:

| Build Flavor | Módulo de Motor Injetado | Funcionalidades Ativas | Cenário Regulatório |
| :--- | :--- | :--- | :--- |
| **`personal`** | `PreventiveClinicalEngineImpl` (`:core:clinical-engine` + `:core:guidelines`) | Registro longitudinal + cálculos derivados da v1 (`%fPSA`, `PSAV` OLS, `PSAD`, monitoramento do *nadir* sob 5-ARI; sem `PSADT`, restrito a eventual v2 oncológica) + painel de interpretação/alertas (`T11`) + trava oncológica (`T02`). | **Fase 1 (Uso estritamente pessoal/familiar)** — fora de distribuição pública; ou **Fase 3** somente após regularização formal como SaMD na ANVISA. |
| **`storeNeutral`** | `DocumentaryOnlyEngineImpl` (sem inferência clínica) | Cofre criptografado de laudos PSA, gráfico cronológico neutro com referência do próprio laudo, anotações pessoais, exportação PDF e biblioteca educativa genérica (`T13`, `T16`). Oculta alertas de risco, semáforos e cálculos interpretativos em tempo de compilação. | **Fase 2 (Caminho A — Distribuição pública gratuita documental)** — candidato a não-SaMD (ainda sujeito a confirmação formal de enquadramento junto à ANVISA antes de publicar na Google Play). |

**Garantia arquitetural:** Como o flavor `storeNeutral` **não compila** a implementação interpretativa no APK (via `personalImplementation` no Gradle), não existe "flag oculta" desbloqueável por engenharia reversa que exponha funcionalidade SaMD não regularizada na loja.

---

## 7. Avaliação Crítica e Integração com `.agents/rules/doe.md`

O projeto possui a regra de workspace [doe.md](../../.agents/rules/doe.md), que define a arquitetura **DOE (Directive — Orchestration — Execution)** com diretivas em `directives/`, scripts determinísticos Python em `execution/` e arquivos temporários em `.tmp/`.

### 7.1. Análise Direta (Onde DOE NÃO se aplica)
Tentar encaixar um aplicativo Android nativo em Kotlin dentro de `execution/*.py` seria um **erro arquitetural grave**:
- O código de produção do aplicativo **não** é um script de automação em Python nem produz entregáveis em Google Sheets/Slides; ele é um binário Android compilado (`.apk`/`.aab`) com módulos Gradle (`app/`, `core/`, `feature/`).
- A lógica determinística de produção do produto vive em **Kotlin puro** (`:core:clinical-engine` e `:core:guidelines`), executando localmente no celular do usuário com testes unitários JVM.

### 7.2. Convivência Pragmática (Onde DOE agrega valor real)
Os princípios centrais do `doe.md` (*empurrar lógica determinística para código testável, manter diretivas vivas e aplicar self-annealing*) integram-se perfeitamente ao fluxo de engenharia do Prostate Tracker da seguinte forma:

| Camada DOE | Papel no Repositório Prostate Tracker | Localização |
| :--- | :--- | :--- |
| **Layer 1 — Directives (O que fazer)** | Especificações arquiteturais, regras clínicas, procedimentos de atualização de diretrizes médicas, checklists de release, privacidade e validação de UI/UX. | `docs/` e `directives/` |
| **Layer 2 — Orchestration (Decisão)** | Engenheiros e agentes de IA leem as diretivas antes de alterar código Android, regras clínicas ou schema Room, atualizando os documentos quando surgirem novos aprendizados. | Fluxo de trabalho do time/agentes |
| **Layer 3 — Execution (Automação Determinística de Engenharia/QA)** | Scripts Python determinísticos de **suporte à engenharia, auditoria e CI** (nunca embarcados no APK): validador de paridade `strings.xml` (PT-BR vs EN), validador de integridade/hash do catálogo de regras clínicas, gerador de matriz de rastreabilidade (requisitos ↔ código ↔ testes para IEC 62304), auditoria de dependências/SOUP e checagem automática de regras de segurança no manifest/ProGuard. | `execution/` (e temporários descartáveis em `.tmp/`) |

Essa separação evita dogmatismo, preserva 100% dos padrões da indústria Android e aproveita o melhor da filosofia DOE na automação de qualidade e rastreabilidade.
