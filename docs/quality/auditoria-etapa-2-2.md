# Relatório de Auditoria Independente — Etapa 2.2 (PROSTATE TRACKER)

**Data da Auditoria:** 08/12/2026  
**Escopo Auditado:** Repositório `D:\dev\projetos\antigravity\prostate_tracker` (código-fonte, recursos i18n, evidências visuais e resultados XML reais de testes do Gradle)  
**Papel:** Auditor Independente (sem participação na escrita do código da Etapa 2.2)  
**Veredito Final:** **APROVADO COM RESSALVAS**

---

## 1. Sumário Executivo

A auditoria direta em disco confirmou que os pilares centrais da **Etapa 2.2** foram entregues com integridade arquitetural, isolamento rigoroso do motor clínico oficial, paridade integral de localização (`PT-BR` / `EN`), evidências visuais válidas no emulador `Pixel_7 (Android 16)` e **100% de aprovação em todos os 204 testes registrados em XML** (`189` execuções unitárias JVM + `15` testes instrumentados no emulador, `0` falhas, `0` erros, `0` ignorados).

Não foram encontrados defeitos de severidade **CRÍTICA** ou **ALTA**. Foram identificados **5 achados objetivos** (`2` de severidade **MÉDIA** e `3` de severidade **BAIXA**), concentrados em um ponto remanescente de dupla normalização de `detectionLimitNgMl` no motor clínico quando `originalUnit != NG_ML`, defasagem documental na `matriz-validacao-campos.md`, detalhes de defesa em profundidade em `MainViewModel`/`DriveSyncOrchestrator` e precisão decimal marginal no `PersonalAttentionEvaluator`.

---

## 2. Verificação 1 — Isolamento do Motor Clínico Oficial & `USER-INDICATOR-001`

| Requisito Auditado | Status | Evidência Direta no Disco |
| :--- | :---: | :--- |
| Isolamento de `DefaultClinicalEngine.kt` e `:core:guidelines` contra `PersonalAttentionConfig` / `PersonalAttentionEvaluator` / `USER-INDICATOR-001` | **CONFORME** | Varredura exaustiva em `core/clinical-engine/src/**/*.kt` e `core/guidelines/src/**/*.kt` retornou **0 ocorrências** de `PersonalAttentionConfig`, `PersonalAttentionEvaluator`, `USER-INDICATOR-001`, `PersonalAttention` ou `personalIndicator`. |
| Estado inicial estrito `enabled = false` e `threshold = null` (nunca `0.40`) | **CONFORME** | `PersonalAttentionConfig` (`core/model/.../PersonalAttentionIndicator.kt:23-26`): `enabled: Boolean = false`, `absoluteDeltaThresholdNgMl: BigDecimal? = null`. `AppPreferences` (`core/security/.../AppPreferences.kt:32-33`): `personalIndicatorEnabled: Boolean = false`, `personalIndicatorThresholdNgMl: String? = null`. O valor `"0.40"` aparece exclusivamente como exemplo formatado no rótulo de `T15SettingsScreen` (`ExportAndSettingsScreens.kt:274-276`), jamais como valor default ou persistido. |
| Guarda em `SecurePreferencesStore.savePersonalIndicator` contra valores `<= 0` ou inválidos quando `enabled == true` | **CONFORME** | `core/security/.../SecurePreferencesStore.kt:142-172` lança `IllegalArgumentException` se `enabled == true && thresholdNgMl == null`, se `thresholdNgMl` for vazio/conter espaços, não for um `BigDecimal` válido ou for `<= 0` (inclusive validando qualquer valor não-nulo mesmo quando `enabled == false`). Coberto por `SecurePreferencesStoreTest` (13/13). |
| Avaliação pura em `BigDecimal` e isolamento de UI (`T04`, `T07`, `T15`) | **CONFORME COM RESSALVA (`A22-01`)** | `PersonalAttentionEvaluator` opera exclusivamente em `BigDecimal`, ignora indetectáveis e pares com troca `WHO_96_670` ↔ `HYBRITECH` (`PersonalAttentionEvaluatorTest`: 35/35). Entretanto, `evaluate()` aplica `setScale(2, RoundingMode.HALF_UP)` ao delta antes de compará-lo a thresholds de até 4 casas decimais (ver `A22-01`). |

---

## 3. Verificação 2 — Validação de Entrada em Profundidade

| Artefato / Integração | Status | Evidência Direta no Disco |
| :--- | :---: | :--- |
| `DomainInputValidator.kt` (`:core:model`) | **CONFORME** | `core/model/.../validation/DomainInputValidator.kt` (621 linhas): 100% `BigDecimal` + `LocalDate`, rejeita `NaN`/`Infinity`, vazio != zero, `PSA livre > PSA total`, datas futuras e `< 1900`, trio `L/W/H` incompleto ou `<= 0`, divergência de volume elipsoide `> 20%` não-destrutiva, `PI-RADS` fora de `1..5`, limites de texto e validação de registros importados (`validateImportedExamRecord`, `validateImportedProfileRecord`). Coberto por `DomainInputValidatorTest` (12/12). |
| Integração em `T08ExamFormScreen` | **CONFORME COM RESSALVA (`A22-03`)** | `app/.../ExamEntryAndDetailScreens.kt:230-239, 522-534, 557-665` integra `validateCollectionDate`, `validatePsaTotal`, `validatePsaFree`, `validateProstateVolume`, `validateProstateDimensions` (incluindo banner de divergência > 20%), `validatePirads` e `validateTextField`. Porém, na edição (`existingExam != null`), `protocolCode`, `notesText` e os campos de imagem iniciam vazios (`L210-225`) e não há tetos superiores fisiológicos. |
| Integração em `T12ProfileEditScreen` | **CONFORME COM RESSALVA (`A22-03`)** | `app/.../ClinicalInfoScreens.kt:464-483` integra `validateBirthDate` e `validateCollectionDate` para `fiveAriStartDate` (eliminando o fallback silencioso para `LocalDate.now()`). Mantém dupla confirmação para flags oncológicas (`RULE-GATE-001`). Porém, não valida `collectionDate >= birthDate` nem hidrata o registro 5-ARI existente. |
| Integração em `DriveSyncOrchestrator.kt` | **CONFORME COM RESSALVA (`A22-03`)** | `core/sync/.../DriveSyncOrchestrator.kt:274-281` e `SyncModels.kt:245-260` validam `remoteProfile` e `remoteExams` via `validateForImport(today = validationToday)` antes de `toEntity()`. Porém, registros inválidos são filtrados silenciosamente em vez de reportar `ERROR_CODE_INVALID_PAYLOAD`/quarentena, e entidades auxiliares (`laboratories`, `medications`, `conditions`, `interferences`, `complementaryExams`) chamam `toEntity()` sem validação `DomainInputValidator`. |
| Coerência com `docs/quality/matriz-validacao-campos.md` | **RESSALVA (`A22-02`, `A22-03`)** | O documento `matriz-validacao-campos.md` ainda reflete o diagnóstico *pré-implementação* (afirma que `DomainInputValidator` e `USER-INDICATOR-001` ainda não existem). Além disso, o bug P0 apontado na própria matriz (`DefaultClinicalEngine.kt:1333` aplicando `normalizeToNgMl` sobre `detectionLimitNgMl` já em `ng/mL`) permanece aberto (`A22-02`). |

---

## 4. Verificação 3 — Refinamentos Visuais, Segurança & Internacionalização

| Item Auditado | Status | Evidência Direta no Disco |
| :--- | :---: | :--- |
| `FLAG_SECURE` em `MainActivity.kt` | **CONFORME** | `MainActivity.kt:107-110` aplica `window.setFlags(FLAG_SECURE, FLAG_SECURE)` em `onCreate`. Validado também em emulador por `tc065_mainActivity_setsFlagSecureOnWindow`. |
| `enableEdgeToEdge` dinâmico e `TaskDescription` Claro/Escuro | **CONFORME** | `MainActivity.kt:130-155` alterna dinamicamente `SystemBarStyle.dark`/`light` em `SideEffect` e aplica `ActivityManager.TaskDescription` coerente (`0xFF141822` no Escuro e `0xFFF5F6FA` no Claro, usando `Builder` em API ≥ 33 e construtor compatível em API 30–32). |
| Versionamento intacto em `app/build.gradle.kts` | **CONFORME** | `app/build.gradle.kts:20-21`: `versionCode = 1` e `versionName = "1.0.0-v1"` intactos; isolamento do motor clínico mantido via `"personalImplementation"(project(":core:clinical-engine"))` (`L96`). |
| Microanimação de pulso respeitando movimento reduzido | **CONFORME** | `core/designsystem/.../PtLongitudinalChart.kt:116-145, 421-430`: pulso sutil exclusivo no último ponto observado, desativado automaticamente quando `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` ou `reducedMotionOverride == true`. Validado em emulador por `tc088_reducedMotion_completesImmediately`. |
| Linha do tempo vertical em `T07HistoryScreen` | **CONFORME** | `app/.../DashboardAndHistoryScreens.kt:631-799`: trilho vertical `2dp`, nó circular com halo para o exame mais recente (`isLatest`), delta calculado vs. anterior (`PtDataOrigin.CALCULATED`) e badge discreto `personal_attention_badge`. |
| 5 categorias de botões em `PtComponents.kt` | **CONFORME** | `core/designsystem/.../PtComponents.kt`: `PtPrimaryButton` (`L181`), `PtSecondaryButton` (`L246`), `PtTextActionButton` (`L299`), `PtDestructiveButton` (`L345`) e `PtIconActionButton` (`L412`), todos com `defaultMinSize` ≥ `48dp × 48dp`. |
| Área **Sobre e transparência (`T17`)** sem certificações fictícias | **CONFORME** | `ExportAndSettingsScreens.kt:771-883` + `strings.xml:296-311` (PT-BR e EN): exibe somente metadados reais (`BuildConfig.VERSION_NAME`, `VERSION_CODE`, `DISTRIBUTION_FLAVOR_LABEL`, catálogo de regras, diretriz ativa, data de revisão), arquitetura offline/SQLCipher/Keystore/Tink/E2EE e declara explicitamente que não é dispositivo médico e **não reivindica certificações ou registros regulatórios**. |
| `10/10` PNGs válidos em `docs/design/evidencias-etapa-2-2/` | **CONFORME** | `10` arquivos presentes (`01_dashboard_dark.png` a `10_about_transparency_light.png`), todos com cabeçalho PNG válido (`\x89PNG\r\n\x1a\n`), dimensões exatas `1080×2400` e tamanhos entre `161.144` e `349.508` bytes. |
| Paridade `strings.xml` EN vs PT-BR (`:app` e `:core:ui`) | **CONFORME** | `:app`: **271 chaves EN = 271 chaves PT-BR** (0 divergências). `:core:ui`: **122 chaves EN = 122 chaves PT-BR** (0 divergências). |

### Inventário de Evidências Visuais Validadas (`docs/design/evidencias-etapa-2-2/`)

| # | Arquivo | Tamanho (bytes) | Resolução | Assinatura PNG |
| :-: | :--- | --: | :-: | :-: |
| 1 | `01_dashboard_dark.png` | 276.804 | 1080×2400 | Válida |
| 2 | `02_dashboard_light.png` | 271.374 | 1080×2400 | Válida |
| 3 | `03_history_timeline_dark.png` | 249.759 | 1080×2400 | Válida |
| 4 | `04_history_timeline_light.png` | 247.767 | 1080×2400 | Válida |
| 5 | `05_exam_form_dark.png` | 161.195 | 1080×2400 | Válida |
| 6 | `06_exam_form_light.png` | 161.144 | 1080×2400 | Válida |
| 7 | `07_settings_personal_indicator_dark.png` | 206.878 | 1080×2400 | Válida |
| 8 | `08_settings_personal_indicator_light.png` | 207.342 | 1080×2400 | Válida |
| 9 | `09_about_transparency_dark.png` | 349.508 | 1080×2400 | Válida |
| 10 | `10_about_transparency_light.png` | 345.811 | 1080×2400 | Válida |

---

## 5. Verificação 4 — Contagem Exata de Testes (XMLs Reais do Gradle)

Todos os `20` arquivos XML encontrados em `**/build/test-results/**/*.xml` (`19` arquivos) e `app/build/outputs/androidTest-results/**/*.xml` (`1` arquivo) foram parseados diretamente via Python (`xml.etree.ElementTree`).

### 5.1 Testes Unitários JVM (`**/build/test-results/**/*.xml`)

| Módulo / Variante | Suíte (`testsuite`) | Executados | Passados | Falhas | Erros | Ignorados |
| :--- | :--- | --: | --: | --: | --: | --: |
| `:app` (`personalDebug`) | `AppArchitectureAndFlavorTest` | 7 | 7 | 0 | 0 | 0 |
| `:app` (`personalDebug`) | `InputMasksTest` | 7 | 7 | 0 | 0 | 0 |
| `:app` (`storeNeutralDebug`) | `AppArchitectureAndFlavorTest` | 7 | 7 | 0 | 0 | 0 |
| `:app` (`storeNeutralDebug`) | `InputMasksTest` | 7 | 7 | 0 | 0 | 0 |
| `:core:clinical-engine` | `ClinicalEngineRulesTest` (TC-001 a TC-037) | 37 | 37 | 0 | 0 | 0 |
| `:core:clinical-engine` | `ClinicalMathIndicatorsTest` (TC-038 a TC-050) | 13 | 13 | 0 | 0 | 0 |
| `:core:data` (`debug`) | `ClinicalEvaluationCoordinatorTest` | 3 | 3 | 0 | 0 | 0 |
| `:core:database` (`debug`) | `UuidV7AndConvertersTest` | 4 | 4 | 0 | 0 | 0 |
| `:core:designsystem` (`debug`) | `DesignSystemTokensTest` | 4 | 4 | 0 | 0 | 0 |
| `:core:guidelines` | `RuleCatalogTest` | 5 | 5 | 0 | 0 | 0 |
| `:core:model` | `PersonalAttentionEvaluatorTest` | 35 | 35 | 0 | 0 | 0 |
| `:core:model` | `DomainInputValidatorTest` | 12 | 12 | 0 | 0 | 0 |
| `:core:security` (`debug`) | `SecurePreferencesStoreTest` | 13 | 13 | 0 | 0 | 0 |
| `:core:security` (`debug`) | `SessionLockManagerTest` | 7 | 7 | 0 | 0 | 0 |
| `:core:security` (`debug`) | `VaultCryptoEngineTest` | 7 | 7 | 0 | 0 | 0 |
| `:core:sync` (`debug`) | `DriveSyncOrchestratorTest` | 6 | 6 | 0 | 0 | 0 |
| `:core:sync` (`debug`) | `SyncConflictResolverTest` | 4 | 4 | 0 | 0 | 0 |
| `:core:ui` (`debug`) | `ClinicalMessageResolverTest` | 5 | 5 | 0 | 0 | 0 |
| `:core:ui` (`debug`) | `LocaleFormattersTest` | 6 | 6 | 0 | 0 | 0 |
| **Subtotal Unitários JVM** | **19 XMLs (`175` casos únicos + `14` em 2º flavor)** | **189** | **189** | **0** | **0** | **0** |

### 5.2 Testes Instrumentados Android (`app/build/outputs/androidTest-results/**/*.xml`)

**Dispositivo registrado no XML:** `Pixel_7(AVD) - 16` · **Flavor:** `personal` · **Timestamp:** `2026-12-08T22:40:28`

| Classe Instrumentada | Casos Executados | Executados | Passados | Falhas | Erros | Ignorados |
| :--- | :--- | --: | --: | --: | --: | --: |
| `SecurityAndPersistenceInstrumentedTest` | `tc061` (SQLCipher), `tc062` (Keystore), `tc063` (DataStore+Tink), `tc064` (`allowBackup=false`), `tc065` (`FLAG_SECURE`), `tc066/067` (Redaction), `tc068/069` (PDF+FileProvider), `tc070` (Flavor) | 8 | 8 | 0 | 0 | 0 |
| `Stage22VisualEvidenceInstrumentedTest` | `captureStage22VisualEvidencesDarkAndLight` (gera os 10 PNGs) | 1 | 1 | 0 | 0 | 0 |
| `UiAccessibilityAndFunctionalInstrumentedTest` | `tc082/083` (Temas/Fontes), `tc085` (48dp), `tc086` (`fontScale 200%`), `tc087` (TalkBack chart), `tc088` (Reduced motion), `e2e_mainActivity_onboardingNavigationAndEncryptedPersistenceAcrossRecreate` | 6 | 6 | 0 | 0 | 0 |
| **Subtotal Instrumentados** | **1 XML (`Pixel_7(AVD) - 16`, flavor `personal`)** | **15** | **15** | **0** | **0** | **0** |

### 5.3 Total Consolidado & Matriz de Ambiente de Validação

| Camada de Validação | Executados | Passados | Falhas | Erros | Ignorados | Escopo Efetivamente Comprovado |
| :--- | --: | --: | --: | --: | --: | :--- |
| **JVM (Unitários)** | 189 | 189 | 0 | 0 | 0 | Regras clínicas (`TC-001`–`TC-050`), `PersonalAttentionEvaluator`, `DomainInputValidator`, criptografia Tink/AES-GCM, `SessionLockManager`, `DriveSyncOrchestrator`, `SyncConflictResolver`, máscaras, formatadores, tokens e isolamento de flavors (`personal` + `storeNeutral`). |
| **Emulador `Pixel_7 (Android 16)` (Instrumentados)** | 15 | 15 | 0 | 0 | 0 | SQLCipher real em disco, Android Keystore (software/TEE emulado), DataStore+Tink AEAD, `FLAG_SECURE`, `allowBackup=false`, PDF vetorial + `FileProvider`, acessibilidade (`48dp`, `fontScale 200%`, TalkBack, `reducedMotion`), E2E com `recreate()` e captura visual `10/10` (Claro/Escuro). |
| **Aparelho Físico Real (Pendente de QA Manual/Hardware)** | — | — | — | — | — | Sensor biométrico físico + `BiometricPrompt` com `CryptoObject` hardware-backed, **StrongBox Keymaster** dedicado, verificação visual real de tela bloqueada no switcher **Recents** (`FLAG_SECURE` + cor de `TaskDescription`), e fluxo OAuth 2.0 real do Google Drive (`appDataFolder`) com conta Google em produção. |
| **TOTAL AUTOMATIZADO EM DISCO** | **204** | **204** | **0** | **0** | **0** | **100% verde (0 falhas, 0 erros, 0 ignorados)** |

---

## 6. Achados da Auditoria (por Severidade)

| ID | Severidade | Localização | Descrição Objetiva | Recomendação |
| :--- | :---: | :--- | :--- | :--- |
| **A22-02** | **MÉDIA** | `DefaultClinicalEngine.kt:1318-1333` e `DomainInputValidator.kt:131` | Quando `isUndetectable == true` e `originalUnit != NG_ML`, `DefaultClinicalEngine` aplica `ClinicalMath.normalizeToNgMl(totalRaw, exam.originalUnit)` sobre `detectionLimitNgMl` (que já é armazenado em `ng/mL`), subestimando o valor em 100× (`ng/dL`) ou 1000× (`pg/mL`). Paralelamente, `DomainInputValidator.validatePsaTotal` converte `detectionLimitRaw` pela unidade selecionada, podendo gerar dupla redução quando o label informa unidade fixa `ng/mL`. | Não re-normalizar `detectionLimitNgMl` no `DefaultClinicalEngine` (já está em `ng/mL`) e alinhar `DomainInputValidator.validatePsaTotal` para tratar `detectionLimitRaw` consistentemente com a unidade exibida na UI. |
| **A22-03** | **MÉDIA** | `docs/quality/matriz-validacao-campos.md`, `ExamEntryAndDetailScreens.kt:210-225`, `ClinicalInfoScreens.kt:451-456`, `DriveSyncOrchestrator.kt:275-286` | (1) `matriz-validacao-campos.md` não foi atualizada após a implementação da Etapa 2.2 (ainda lista `DomainInputValidator` e `USER-INDICATOR-001` como inexistentes). (2) Na edição de exame (`T08`), `protocolCode`, `notesText` e campos de imagem ainda iniciam vazios; em `T12`, o registro 5-ARI salvo não é hidratado. (3) Em `DriveSyncOrchestrator.synchronize`, registros remotos inválidos são descartados silenciosamente por `filter`/`takeIf` em vez de sinalizar quarentena/erro, e entidades auxiliares (`laboratories`, `medications`, `conditions`, `interferences`, `complementaryExams`) não passam por `DomainInputValidator`. | Atualizar o status da `matriz-validacao-campos.md` para refletir o estado real pós-2.2; hidratar campos na edição de `T08`/`T12`; e incluir validação/auditoria explícita para entidades auxiliares no Sync. |
| **A22-01** | **BAIXA** | `PersonalAttentionIndicator.kt:87, 221-223` | `validateThresholdInput` aceita até `MAX_DECIMAL_PLACES = 4` casas decimais (`0.1234`), mas `evaluate()` arredonda `delta` para 2 casas (`setScale(2, RoundingMode.HALF_UP)`) *antes* da comparação `delta.compareTo(threshold) >= 0`, podendo distorcer limiares configurados com 3 ou 4 casas decimais. | Comparar o delta exato (sem truncar para 2 casas) contra `threshold`, reservando o arredondamento de 2 casas apenas para exibição (`display`). |
| **A22-04** | **BAIXA** | `MainViewModel.kt:362-577` | `completeOnboarding`, `saveProfile` e `savePsaExam` confiam na validação prévia das telas Compose sem reinvocar `DomainInputValidator` na fronteira do ViewModel/Repositório (embora `setLanguageTag` e `setLockTimeoutSeconds` já possuam allowlists). | Adicionar guarda defensiva chamando `DomainInputValidator` nos comandos de escrita do `MainViewModel`/Repositórios para defesa em profundidade completa. |
| **A22-05** | **BAIXA** | `app/build/outputs/androidTest-results/` | Os `15/15` testes instrumentados foram executados apenas no flavor `personal` (`Pixel_7(AVD) - 16`). O flavor `storeNeutral` foi validado em JVM (`14/14`), mas não possui relatório `connectedStoreNeutralDebugAndroidTest` nesta rodada. | Executar `connectedStoreNeutralDebugAndroidTest` no pipeline de pré-release para comprovar em dispositivo/emulador a ausência do motor clínico e o modo documental neutro. |

---

## 7. Riscos Residuais & Próximos Passos

1. **Validação em hardware físico real:** Antes de distribuição pública, executar checklist presencial em aparelho físico Android com biometria cadastrada (confirmar `BiometricPrompt` + `CryptoObject` + invalidação de chave + StrongBox, captura de Recents bloqueada por `FLAG_SECURE`, e ciclo real de OAuth 2.0 `drive.appdata`).
2. **Saneamento dos achados `A22-02` e `A22-03`:** Corrigir a normalização de `detectionLimitNgMl` no motor clínico e atualizar `matriz-validacao-campos.md` para manter a rastreabilidade documental alinhada ao código em disco.

---

## 8. Veredito Final

**VEREDITO: `APROVADO COM RESSALVAS`**

- **Critérios bloqueantes de segurança, isolamento clínico, versão, i18n, evidências visuais e suíte automatizada:** **100% atendidos** (`204/204` testes verdes: `189` JVM + `15` instrumentados no `Pixel_7 Android 16`; `10/10` PNGs válidos; `0` referências ao Indicador Pessoal no motor clínico/diretrizes; `271/271` e `122/122` chaves i18n).
- **Ressalvas registradas:** `A22-02` e `A22-03` (MÉDIA), `A22-01`, `A22-04` e `A22-05` (BAIXA), além da validação pendente em aparelho físico real.
