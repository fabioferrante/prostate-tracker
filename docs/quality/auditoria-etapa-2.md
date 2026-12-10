# Auditoria Independente — Etapa 2 (Implementação Android)

**Projeto:** PROSTATE TRACKER  
**Escopo auditado:** Código-fonte real em disco (`:app`, `:core:*`), scripts Gradle, `AndroidManifest.xml`, schema Room `1.json`, bytecode de dependências críticas (`sqlcipher-android`), XMLs de relatórios de testes Gradle (`**/build/test-results/**/*.xml`), APKs gerados e integridade documental da Etapa 1.  
**Referência normativa:** Seção 11 (15 critérios de auditoria) do Master Execution Prompt e especificações aprovadas da Etapa 1 (`docs/`).  
**Data da auditoria:** 2026-12-06  

---

## 1. Veredito Executivo

> **VEREDITO FINAL (RODADA 3 — ETAPA 2.1 — 2026-12-06): `APROVADO COM RESSALVAS`**  
> *(Histórico: Rodada 1 = `REPROVADO — REQUER CORREÇÕES` → Rodada 2 = `APROVADO COM RESSALVAS` [0 críticos/altos/médios, 2 baixos] → Rodada 3 = `APROVADO COM RESSALVAS` [**0 achados de código abertos** — `A2-01` a `A2-11` todos fechados; ressalva estritamente operacional de execução dos 14 `androidTest` em dispositivo físico + `TC-052` OAuth real]).*

### Histórico da Rodada 1 (`REPROVADO — REQUER CORREÇÕES`)

**Justificativa objetiva:**  
A base algorítmica e de domínio da Etapa 2 (`:core:model`, `:core:guidelines`, `:core:clinical-engine`, `:core:designsystem`) apresenta excelente rigor técnico: 100% dos **101 testes unitários JVM** executados nos relatórios XML do Gradle passaram (`0` falhas, `0` erros, `0` ignorados), a camada pura tem zero dependências Android/Rust, todas as 29 regras + `RULE-PRE-003B` + `RULE-GATE-001` estão rastreadas e a matemática `BigDecimal` (`HALF_UP`) está íntegra.

Contudo, a auditoria independente do código de integração Android e segurança identificou **2 achados CRÍTICOS** e **4 achados ALTOS** que impedem a aprovação no estado atual:
1. **`A2-01` (CRÍTICA):** `DatabaseModule.kt` zera a `DB_DEK` em memória (`KeystoreManager.wipe(dbDek)`) antes da abertura *lazy* do banco Room+SQLCipher, enquanto `SupportOpenHelperFactory(byte[])` do `sqlcipher-android:4.6.1` **não copia** o `ByteArray` no construtor — resultando em abertura do banco com 32 bytes de zeros (`0x00`).
2. **`A2-02` (CRÍTICA):** `MainViewModel.observeClinicalData()` combina `observeLatestSnapshot()` com escrita incondicional em `ClinicalEvaluationCoordinator.evaluateAndPersist()` (sem deduplicação por `inputDigestSha256`), criando um **loop infinito de gravação no Room** em runtime assim que um perfil é criado.
3. **`A2-03` (ALTA):** A sincronização na camada `:app` (`MainViewModel`) é simulada (`delay(450)` e e-mail hardcoded), desconectada do `:core:sync` e do `WorkManager`; `ProstateTrackerApp` não configura `HiltWorkerFactory`; `AndroidManifest.xml` omite `INTERNET`; e `SyncDao.observePendingConflicts()` consulta `'PENDING_USER_REVIEW'` enquanto `SyncConflictResolver` grava `'OPEN'`.
4. **`A2-04` (ALTA):** A biometria na `MainActivity` é apenas um bloqueio de UI (sem `CryptoObject` vinculado ao Keystore, sem captura de `KeyPermanentlyInvalidatedException`, sem `onSessionLocked` e com bypass se `capability != AVAILABLE`).
5. **`A2-05` (ALTA):** No flavor `storeNeutral`, `:core:clinical-engine` ainda é empacotado transitivamente via `:core:data` e o `MainViewModel` continua executando `recalculateClinicalSnapshot()` em background mesmo com `isClinicalInterpretationEnabled == false`.
6. **`A2-06` (ALTA):** Dezenas de rótulos nas telas Compose e todos os cabeçalhos de seção/tabela do `PdfReportGenerator` estão hardcoded em Português, quebrando a experiência em Inglês (`en`).

---

## 2. Matriz dos 15 Critérios da Seção 11

| # | Critério | Status | Evidência Principal e Achados Associados |
|---:|---|---|---|
| **1** | Conformidade com a arquitetura aprovada | **PASS** | `0` imports `android.*`/`androidx.*` em `:core:model`, `:core:guidelines`, `:core:clinical-engine`; `0` usos de `EncryptedSharedPreferences` (apenas comentário proibitivo); `0` artefatos Rust/JNI. |
| **2** | Fidelidade ao Design System | **PASS COM RESSALVA** | `0` tokens `obsidian` no código de produção; contraste WCAG AA validado em `PtColors.kt` e `DesignSystemTokensTest`; `minTouchTarget = 48.dp`; política anti-semáforo preservada; `PtLongitudinalChart` sem projeção futura; `T10` sem taxa anualizada. Ressalva: fontes `.ttf` ainda em fallback de sistema (`A2-10`). |
| **3** | Rastreabilidade das regras clínicas | **PASS** | 30 regras no catálogo (`GuidelineRulesData.kt`: 29 + `RULE-PRE-003B`, incluindo `RULE-GATE-001`) e 30/30 implementadas no `DefaultClinicalEngine.kt`; 4 camadas separadas; `ExplainabilityRecord` preenchido; defaults `pt-BR → BR_CONJUNTAS_2026` e `en → EAU_2026` (`GuidelineDefaults.kt`). |
| **4** | Integridade matemática | **PASS COM RESSALVA** | `ClinicalMath.kt` usa estritamente `BigDecimal` (escala interna 12) + `RoundingMode.HALF_UP`; zero `PSADT` na v1; zero multiplicação `×2` em 5-ARIs. Ressalva menor de formatação de casas decimais de PSAD em `PdfReportContentBuilder` e `T11` (`A2-09`). |
| **5** | Cobertura dos casos de teste aplicáveis | **PASS COM RESSALVA** | `101/101` testes unitários JVM executados e aprovados nos XMLs do Gradle cobrindo `70/88` TCs (`TC-001`..`TC-051`, `TC-054`..`TC-060`, `TC-071`..`TC-081`, `TC-084`). Faltam `18` TCs (`17` instrumentados/OAuth + `TC-053` automatizável em JVM) (`A2-08`). |
| **6** | Persistência e integridade dos dados | **FAIL** | 12 tabelas Room, schema `1.json` exportado, `net.zetetic:sqlcipher-android:4.6.1`, zero `fallbackToDestructiveMigration()`, DAOs *append-only*. **FALHA CRÍTICA:** `A2-01` (wipe prematuro da `DB_DEK` antes da abertura *lazy*) e `A2-02` (loop infinito de gravação de snapshots em `MainViewModel`). |
| **7** | Segurança | **FAIL** | `FLAG_SECURE`, `allowBackup="false"`, `data_extraction_rules.xml`, `FileProvider` restrito a `cacheDir/exports/`, `KeystoreManager` StrongBox→TEE, Google Tink + DataStore, `proguard-rules.pro` com remoção de `Log.*`, zero segredos hardcoded. **FALHA:** `A2-01` (chave zerada no SQLCipher) e `A2-04` (biometria sem `CryptoObject`). |
| **8** | Funcionamento offline | **PASS** | Zero backend próprio; degradação limpa quando OAuth não está configurado (`DriveAuthState.NotConfigured`); PDF vetorial 100% offline. |
| **9** | Sincronização | **FAIL** | Motor `:core:sync` bem estruturado (AES-256-GCM + AAD 5 campos, Dual-Wrap, Write-Ahead + Commit-Last, Preserve-on-Conflict, Fail-Safe nas 5 flags oncológicas, HTTP 401/403). **FALHA:** `A2-03` (desconectado do `:app`, mock na UI, sem `HiltWorkerFactory`, sem `INTERNET`, status `'OPEN'` vs `'PENDING_USER_REVIEW'`) e `A2-07` (`VaultBackupBundle` incompleto). |
| **10** | Biometria | **FAIL** | `SessionLockManager` bem modelado e testado (relógio monotônico, anti-loop `autoPromptConsumed`, `RECOVERY_REQUIRED`). **FALHA:** `A2-04` (`MainActivity` sem `CryptoObject`, sem captura de `KeyPermanentlyInvalidatedException`, sem `onSessionLocked`, bypass em `UNAVAILABLE`). |
| **11** | Internacionalização | **FAIL** | `strings.xml` com paridade 100% (`27/27` em `:app` e `122/122` em `:core:ui`), `31/31` `RuleMessageKey` mapeadas, `AppCompatDelegate.setApplicationLocales` configurado. **FALHA:** `A2-06` (strings hardcoded em PT-BR nas telas Compose e nos cabeçalhos do PDF). |
| **12** | Acessibilidade | **PASS COM RESSALVA** | Contraste WCAG AA validado em testes, `minTouchTarget = 48.dp`, `tnum` em estilos numéricos, `contentDescription` TalkBack no `PtLongitudinalChart`. Ressalva: `TC-085`..`TC-088` ainda exigem validação instrumentada/dispositivo (`A2-08`). |
| **13** | Ausência de funcionalidades clínicas fora do escopo | **PASS** | Zero recidiva bioquímica, zero PSADT, zero diagnóstico/estadiamento de câncer, bloqueio `RULE-GATE-001` com precedência absoluta. |
| **14** | Ausência de regressões | **PASS** | Todos os `28` documentos `.md` em `docs/` (27 da Etapa 1 + `docs/README.md`) e `19` arquivos originais (`16` em `assets/` + `3` em `.agents/`) preservados intactos; ambos os APKs `app-personal-debug.apk` e `app-storeNeutral-debug.apk` presentes em `app/build/outputs/apk/`. |
| **15** | Integridade documental e build flavors | **FAIL** | Flavors `personal` e `storeNeutral` compilam e geram APKs distintos com `applicationIdSuffix`. **FALHA:** `A2-05` (`:core:clinical-engine` empacotado transitivamente no `storeNeutral` via `:core:data` + execução ativa do motor em background no `MainViewModel`). |

---

## 3. Contagem Exata de Testes (XMLs Reais do Gradle)

Contagem extraída diretamente dos **13 arquivos XML** em `**/build/test-results/**/*.xml`:

| Módulo / Variante | Suites XML | Executados | Passados | Falhados | Erros | Ignorados | TCs Referenciados |
|---|---:|---:|---:|---:|---:|---:|---|
| `:app` (`testPersonalDebugUnitTest`) | 1 | 5 | 5 | 0 | 0 | 0 | Arquitetura/Flavor/PDF |
| `:app` (`testStoreNeutralDebugUnitTest`) | 1 | 5 | 5 | 0 | 0 | 0 | Arquitetura/Flavor/PDF |
| `:core:clinical-engine` (`test`) | 2 | 50 | 50 | 0 | 0 | 0 | `TC-001`..`TC-050` |
| `:core:data` (`testDebugUnitTest`) | 1 | 2 | 2 | 0 | 0 | 0 | Fluxo append-only |
| `:core:database` (`testDebugUnitTest`) | 1 | 4 | 4 | 0 | 0 | 0 | UUIDv7 / Converters |
| `:core:designsystem` (`testDebugUnitTest`) | 1 | 4 | 4 | 0 | 0 | 0 | `TC-084` (WCAG AA, zero obsidian) |
| `:core:guidelines` (`test`) | 1 | 5 | 5 | 0 | 0 | 0 | Catálogo 8 perfis / 30 regras / SHA-256 |
| `:core:security` (`testDebugUnitTest`) | 2 | 13 | 13 | 0 | 0 | 0 | `TC-051`, `TC-054`, `TC-058`, `TC-059`, `TC-071`..`TC-077` |
| `:core:sync` (`testDebugUnitTest`) | 2 | 8 | 8 | 0 | 0 | 0 | `TC-055`..`TC-060` |
| `:core:ui` (`testDebugUnitTest`) | 1 | 5 | 5 | 0 | 0 | 0 | `TC-078`..`TC-081` |
| **TOTAL** | **13** | **101** | **101** | **0** | **0** | **0** | **70 TCs únicos (`TC-001`..`TC-088`)** |

### Classificação dos 18 TCs Não Cobertos em JVM (`TC-001`..`TC-088`)

- **Automatizável em JVM (gap real na Etapa 2 — 1 TC):**
  - `TC-053` (União de inserções distintas Device A + Device B): testável diretamente em `SyncConflictResolverTest` sem emulador.
- **Dependentes de testes instrumentados (`androidTest`) em emulador/dispositivo físico (16 TCs):**
  - `TC-061` (Room + SQLCipher criptografia física em disco)
  - `TC-062` (Android Keystore StrongBox → TEE em hardware/emulador)
  - `TC-063` (Bloqueio de backup nativo/ADB backup e `data_extraction_rules`)
  - `TC-064` (`FLAG_SECURE` e ocultação em Recents)
  - `TC-065` (Sanitização de logs e R8 em build `release`)
  - `TC-066` (Limpeza de memória e clipboard sensível com `EXTRA_IS_SENSITIVE`)
  - `TC-067` (Exportação PDF + Share Sheet + limpeza de cache em `T14`)
  - `TC-068` (Isolamento de componentes exportados e zero tráfego de rede não autorizado)
  - `TC-069` e `TC-070` (Compilação e verificação em `personalRelease` e `storeNeutralRelease`)
  - `TC-082` e `TC-083` (Paridade visual Claro/Escuro/Sistema e SplashScreen sem flash)
  - `TC-085`, `TC-086`, `TC-087`, `TC-088` (`AccessibilityChecks >= 48dp`, `fontScale = 2.0f`, TalkBack em Canvas)
- **Dependente de credenciais OAuth / Google Play Services reais (1 TC):**
  - `TC-052` (Opt-in E2EE real com escopo mínimo `drive.appdata` e fluxo OAuth Google).

---

## 4. Registro Detalhado de Achados

| ID | Severidade | Arquivo(s) | Evidência Factual | Correção Recomendada |
|---|---|---|---|---|
| **A2-01** | **CRÍTICA** | `core/database/src/main/kotlin/com/prostatetracker/core/database/di/DatabaseModule.kt` (L48–61) | `SupportOpenHelperFactory(dbDek)` é chamado e `KeystoreManager.wipe(dbDek)` roda imediatamente no `finally` após `Room.databaseBuilder(...).build()`. Inspeção via `javap -c` em `sqlcipher-android-4.6.1.aar` comprovou que `SupportOpenHelperFactory(byte[])` **não copia** o array (`putfield password:[B`). Como Room abre o SQLite de forma *lazy* na primeira query, `password` chega zerado (`0x00 * 32`) ao SQLCipher. | Não zerar `dbDek` antes da abertura do banco. Passar uma cópia ou delegar o wipe para `SQLiteDatabaseHook.postKey` / fechamento da sessão autenticada, e validar com teste instrumentado (`TC-061`) que o arquivo `.db` não abre com senha de zeros e exige a `DB_DEK` real. |
| **A2-02** | **CRÍTICA** | `app/src/main/kotlin/com/prostatetracker/app/state/MainViewModel.kt` (L167–198)<br>`core/data/src/main/kotlin/com/prostatetracker/core/data/coordinator/ClinicalEvaluationCoordinator.kt` (L73–78)<br>`core/data/src/main/kotlin/com/prostatetracker/core/data/repository/Repositories.kt` (L239–242) | `observeClinicalData()` inclui `interpretationRepository.observeLatestSnapshot(profile.id)` no `combine(...)` e dispara `recalculateClinicalSnapshot(bundle.profile.id)` a cada emissão. `appendInterpretationSnapshot()` sempre executa `clearLatestFlagForPatient` + `insert` sem deduplicação por `inputDigestSha256`, gerando **loop infinito de escrita no Room**. | Remover `observeLatestSnapshot` do `combine(...)` de `observeClinicalData()` (coletá-lo em fluxo separado apenas para atualizar `uiState.latestSnapshot`) e adicionar deduplicação por `inputDigestSha256` em `ClinicalEvaluationCoordinator.evaluateAndPersist()` antes de persistir novo snapshot. |
| **A2-03** | **ALTA** | `app/src/main/kotlin/com/prostatetracker/app/state/MainViewModel.kt` (L490–524)<br>`app/src/main/kotlin/com/prostatetracker/app/ProstateTrackerApp.kt` (L6–7)<br>`app/src/main/AndroidManifest.xml`<br>`core/database/src/main/kotlin/com/prostatetracker/core/database/dao/ProstateTrackerDaos.kt` (L285)<br>`core/sync/src/main/kotlin/com/prostatetracker/core/sync/SyncConflictResolver.kt` (L274, L326) | 1) `MainViewModel.setSyncEnabled` usa `"conta.pessoal@gmail.com"` hardcoded e `triggerManualSync()` simula sync com `delay(450)` sem acionar `WorkManager`/`DriveSyncWorker`/`DriveSyncOrchestrator`.<br>2) `ProstateTrackerApp` não implementa `Configuration.Provider` com `HiltWorkerFactory` (quebra `@HiltWorker`).<br>3) `AndroidManifest.xml` não declara `android.permission.INTERNET` nem `ACCESS_NETWORK_STATE`.<br>4) `SyncConflictResolver` grava `resolutionStatus = "OPEN"`, mas `SyncDao.observePendingConflicts()` filtra por `'PENDING_USER_REVIEW'`. | 1) Conectar `MainViewModel` ao `WorkManager` (`DriveSyncWorker.buildManualWorkRequest()`) e ao `DriveAuthorizationProvider`, removendo e-mail hardcoded e `delay(450)`.<br>2) Implementar `Configuration.Provider` com `HiltWorkerFactory` em `ProstateTrackerApp` e desabilitar o `WorkManagerInitializer` padrão no Manifest.<br>3) Declarar `INTERNET` e `ACCESS_NETWORK_STATE` no `AndroidManifest.xml`.<br>4) Padronizar o status de conflito (`"OPEN"` ou `"PENDING_USER_REVIEW"`) em `SyncConflictResolver` e `SyncDao`. |
| **A2-04** | **ALTA** | `app/src/main/kotlin/com/prostatetracker/app/MainActivity.kt` (L100–122)<br>`core/security/src/main/kotlin/com/prostatetracker/core/security/di/SecurityModule.kt` (L25–28) | `launchBiometricPrompt()` chama `biometricPromptCoordinator.authenticate(...)` **sem `cryptoObject`**; `LOCAL_KEK` usa `requireUserAuthentication = false`; `SessionLockManager` é criado sem callback `onSessionLocked`; `KeyPermanentlyInvalidatedException` não é tratada na `MainActivity`; e `capability != BiometricCapability.AVAILABLE` com `isUserInitiated = true` chama `onAuthSuccess()`, permitindo bypass em erro transitório `UNAVAILABLE`. | Vincular `BiometricPrompt.CryptoObject` à `LOCAL_BIOMETRIC_KEK_ALIAS` (`requireUserAuthentication = true`), capturar `KeyPermanentlyInvalidatedException` chamando `sessionLockManager.onKeyPermanentlyInvalidated()`, registrar `onSessionLocked` para limpar chaves em memória, e nunca chamar `onAuthSuccess()` quando `capability == UNAVAILABLE`. |
| **A2-05** | **ALTA** | `core/data/build.gradle.kts` (L42)<br>`app/build.gradle.kts` (L91)<br>`app/src/main/kotlin/com/prostatetracker/app/state/MainViewModel.kt` (L196–198, L254, L328, L429) | `:core:data` declara `implementation(project(":core:clinical-engine"))`, fazendo o bytecode do motor clínico entrar transitivamente no APK `app-storeNeutral-debug.apk`. Além disso, `MainViewModel` chama `recalculateClinicalSnapshot(...)` mesmo quando `distributionCapabilities.isClinicalInterpretationEnabled == false`, gerando e gravando snapshots interpretativos no banco do `storeNeutral`. | 1) Guardar `recalculateClinicalSnapshot()` atrás de `if (!distributionCapabilities.isClinicalInterpretationEnabled) return`.<br>2) Remover `implementation(project(":core:clinical-engine"))` de `:core:data` e injetar `ClinicalEngine` por flavor (`personalImplementation(project(":core:clinical-engine"))` no `:app` e `NoOpClinicalEngine` em `src/storeNeutral/`), garantindo ausência física do motor no APK `storeNeutral`. |
| **A2-06** | **ALTA** | `app/src/main/kotlin/com/prostatetracker/app/export/PdfReportGenerator.kt` (L362–400)<br>`app/src/main/kotlin/com/prostatetracker/app/ui/screens/*.kt` | Apesar da paridade 100% em `strings.xml`, todos os títulos de seção e cabeçalhos de coluna do `PdfReportGenerator.generateVectorPdf` (`"1. RESUMO DO PACIENTE"`, `"2. EXAMES OBSERVADOS (CAMADA 1)"`, `"Data"`, `"PSA Total"`, `"3. INDICADORES CALCULADOS (CAMADA 2)"`, etc.) e dezenas de rótulos nas telas Compose (`T01`, `T04`, `T05`, `T07`, `T08`, `T09`, `T10`, `T11`, `T14`, `T15`) estão hardcoded em Português. | Mover todos os textos visíveis de UI das telas Compose para `strings.xml` (`values/` e `values-pt-rBR/`) e incluir os cabeçalhos de seção/tabela localizados dentro de `PdfReportDocumentContent` no `PdfReportContentBuilder`. |
| **A2-07** | **MÉDIA** | `core/sync/src/main/kotlin/com/prostatetracker/core/sync/DriveSyncOrchestrator.kt` (L280–287)<br>`core/sync/src/main/kotlin/com/prostatetracker/core/sync/SyncModels.kt` | `VaultBackupBundle` serializa apenas `PatientProfile` e `PsaExam`, omitindo `Laboratory`, `MedicationRecord` (5-ARIs), `ClinicalCondition`, `PreAnalyticalInterferenceEvent` e `ComplementaryExam` (volume prostático/RM). | Expandir `VaultBackupBundle` e o `SyncConflictResolver` para incluir todas as entidades clínicas observadas, garantindo fidelidade integral na restauração multi-dispositivo. |
| **A2-08** | **MÉDIA** | `core/sync/src/test/.../SyncConflictResolverTest.kt` e ausência de `src/androidTest/` | `70/88` TCs validados em JVM (`101` testes). Faltam `TC-053` (viável em JVM unitário) e a suíte `androidTest` para os 16 TCs de emulador/dispositivo (`TC-061`..`TC-070`, `TC-082`, `TC-083`, `TC-085`..`TC-088`). | Adicionar teste unitário explícito para `TC-053` em `SyncConflictResolverTest` e estruturar a suíte instrumentada (`androidTest`) para execução em emulador/dispositivo antes de release. |
| **A2-09** | **MÉDIA** | `app/src/main/kotlin/com/prostatetracker/app/export/PdfReportGenerator.kt` (L204)<br>`app/src/main/kotlin/com/prostatetracker/app/ui/screens/ClinicalInfoScreens.kt` (L194) | `ClinicalMath.calculatePsad` armazena 3 casas decimais em `value` e arredonda `displayValue` para 2 casas decimais, mas tanto o PDF quanto `T11` formatam `calc.psad.displayValue!!` com `fractionDigits = 3`, produzindo um zero artificial na 3ª casa decimal. | Formatar `calc.psad.displayValue` com `fractionDigits = 2` (padrão de exibição definido em `indicadores-matematicos.md`) ou usar explicitamente `calc.psad.value` quando 3 casas decimais forem desejadas. |
| **A2-10** | **BAIXA** | `core/designsystem/src/main/kotlin/com/prostatetracker/core/designsystem/theme/PtTypography.kt` (L16–18) | `PtDisplayFontFamily`, `PtBodyFontFamily` e `PtMonoFontFamily` usam fallbacks de sistema (`FontFamily.SansSerif` / `FontFamily.Monospace`) em vez dos `.ttf` offline (Plus Jakarta Sans, Inter, Fira Code). | Empacotar os arquivos `.ttf` oficiais em `core/designsystem/src/main/res/font/` e referenciá-los em `PtTypography.kt`. |

---

## 5. Pontos Fortes Confirmados

- **Isolamento da camada clínica pura:** `:core:model`, `:core:guidelines` e `:core:clinical-engine` compilam em JVM pura sem nenhum import `android.*` ou `androidx.*` e zero dependências Rust.
- **Rigor clínico e matemático:** Todas as 30 regras (`29` + `RULE-PRE-003B`, incluindo `RULE-GATE-001`) estão presentes no catálogo e no motor, com 4 camadas separadas, `ExplainabilityRecord`, `BigDecimal` + `RoundingMode.HALF_UP`, zero `PSADT` e zero multiplicação `×2` para 5-ARIs. `TC-001`..`TC-050` passam 100%.
- **Design System e visualização ética:** Zero `obsidian`, contraste WCAG AA verificado, `minTouchTarget = 48.dp`, `tnum`, `PtLongitudinalChart` sem projeção futura e com semântica TalkBack, e `T10` sem taxa anualizada.
- **Integridade da Etapa 1:** Todos os 28 arquivos `.md` de `docs/`, 16 arquivos de `assets/` e 3 arquivos de `.agents/` estão intactos, sem regressões.

---

## 6. Condições Objetivas para Aprovação (Re-auditoria)

Para mudança de veredito para `APROVADO` (ou `APROVADO COM RESSALVAS` caso apenas os testes instrumentados de hardware fiquem pendentes para a fase de dispositivo físico):
1. Corrigir integralmente os 2 achados **CRÍTICOS** (`A2-01` e `A2-02`).
2. Corrigir integralmente os 4 achados **ALTOS** (`A2-03`, `A2-04`, `A2-05` e `A2-06`).
3. Reexecutar `./gradlew testDebugUnitTest test assembleDebug` garantindo 100% de aprovação nos XMLs de teste e ambos os APKs (`personal` e `storeNeutral`) gerados com `:core:clinical-engine` fisicamente ausente do `storeNeutral`.


---

## 7. Re-Auditoria Independente — Rodada 2 (Verificação das Correções)

**Data:** 2026-12-06  
**Escopo:** Verificação direta em disco das correções de `A2-01` a `A2-09`, re-parsing dos XMLs de teste do Gradle, inspeção física do bytecode DEX dos APKs `app-personal-debug.apk` e `app-storeNeutral-debug.apk`, e auditoria de paridade de `strings.xml`.

### 7.1 Veredito Final da Rodada 2

> **VEREDITO FINAL: `APROVADO COM RESSALVAS`**

- **Achados CRÍTICOS abertos:** `0` (`A2-01` e `A2-02` resolvidos e verificados)
- **Achados ALTOS abertos:** `0` (`A2-03`, `A2-04`, `A2-05` e `A2-06` resolvidos e verificados)
- **Achados MÉDIOS abertos:** `0` (`A2-07`, `A2-08` [parte JVM `TC-053`] e `A2-09` resolvidos)
- **Achados BAIXOS abertos (não bloqueantes):** `2` (`A2-10` fontes `.ttf` em fallback de sistema; `A2-11` 3 strings de `deltaPercentGuardReason` em `ExamComparisonCalculator` em PT-BR).
- **Ressalva de ambiente (esperada para Etapa de Dispositivo/Release):** `17` TCs (`TC-052`, `TC-061`..`TC-070`, `TC-082`, `TC-083`, `TC-085`..`TC-088`) dependem de emulador/dispositivo físico (`androidTest`) ou credenciais OAuth reais.

### 7.2 Matriz Atualizada dos 15 Critérios (Rodada 2)

| # | Critério | Rodada 1 | Rodada 2 | Evidência Verificada na Rodada 2 |
|---:|---|---|---|---|
| **1** | Conformidade com a arquitetura aprovada | PASS | **PASS** | `0` imports `android.*`/`androidx.*` em `:core:model`, `:core:guidelines`, `:core:clinical-engine`; `0` `EncryptedSharedPreferences`; `0` Rust. |
| **2** | Fidelidade ao Design System | PASS COM RESSALVA | **PASS COM RESSALVA** | `0` `obsidian`, WCAG AA, `>= 48dp`, anti-semáforo, `PtLongitudinalChart` sem projeção, `T10` sem taxa anualizada. Ressalva baixa: `A2-10`. |
| **3** | Rastreabilidade das regras clínicas | PASS | **PASS** | 30/30 regras (`29` + `RULE-PRE-003B`, incluindo `RULE-GATE-001`), 4 camadas, `ExplainabilityRecord`, defaults por idioma. |
| **4** | Integridade matemática | PASS COM RESSALVA | **PASS** | `BigDecimal` + `RoundingMode.HALF_UP`, zero `PSADT`, zero `×2` em 5-ARIs, e `A2-09` (PSAD 2 casas no PDF e `T11`) corrigido. |
| **5** | Cobertura dos casos de teste aplicáveis | PASS COM RESSALVA | **PASS COM RESSALVA** | `104/104` testes JVM aprovados (`0` falhas, `0` erros, `0` ignorados), cobrindo `71/88` TCs (`TC-053` incluído). `17` TCs pendentes de emulador/dispositivo/OAuth. |
| **6** | Persistência e integridade dos dados | FAIL | **PASS** | `A2-01` corrigido (`factoryKey = dbDek.copyOf()` em `DatabaseModule.kt` L52–65); `A2-02` corrigido (`observeLatestSnapshot` separado do `combine` + deduplicação por `inputDigestSha256` em `ClinicalEvaluationCoordinator.kt` L73–81). |
| **7** | Segurança | FAIL | **PASS** | `A2-01` e `A2-04` corrigidos; `FLAG_SECURE`, `allowBackup="false"`, `data_extraction_rules`, `FileProvider`, Keystore StrongBox→TEE, Tink + DataStore, `proguard-rules.pro`. |
| **8** | Funcionamento offline | PASS | **PASS** | Zero backend próprio, degradação limpa sem OAuth (`DriveAuthState.NotConfigured`), PDF vetorial offline. |
| **9** | Sincronização | FAIL | **PASS** | `A2-03` e `A2-07` corrigidos: `ProstateTrackerApp` com `HiltWorkerFactory`, `AndroidManifest.xml` com `INTERNET`/`ACCESS_NETWORK_STATE` e remoção de `WorkManagerInitializer`, `MainViewModel` integrado ao `DriveSyncWorker`/`DriveAuthorizationProvider` sem mocks, status alinhado para `"PENDING_USER_REVIEW"`, e `VaultBackupBundle` expandido com todas as entidades clínicas. |
| **10** | Biometria | FAIL | **PASS** | `A2-04` corrigido: `MainActivity.kt` L107–151 usa `BiometricPrompt.CryptoObject(cipher)` com `LOCAL_BIOMETRIC_KEK_ALIAS` (`requireUserAuthentication = true`), captura `KeyPermanentlyInvalidatedException` → `onKeyPermanentlyInvalidated()`, e removeu o bypass `onAuthSuccess()`. |
| **11** | Internacionalização | FAIL | **PASS COM RESSALVA** | `A2-06` corrigido: `strings.xml` com paridade `212/212` em `:app` e `122/122` em `:core:ui`; cabeçalhos/colunas do PDF e telas Compose localizados. Ressalva baixa: `A2-11` (3 mensagens de guarda em `ExamComparisonCalculator`). |
| **12** | Acessibilidade | PASS COM RESSALVA | **PASS COM RESSALVA** | WCAG AA, `>= 48dp`, `tnum`, TalkBack no Canvas; `TC-085`..`TC-088` pendentes de validação em dispositivo. |
| **13** | Ausência de funcionalidades clínicas fora do escopo | PASS | **PASS** | Zero recidiva bioquímica, zero PSADT, zero diagnóstico/estadiamento. |
| **14** | Ausência de regressões | PASS | **PASS** | `28` `.md` em `docs/` e `19` arquivos originais (`assets/` + `.agents/`) preservados; ambos APKs gerados. |
| **15** | Integridade documental e build flavors | FAIL | **PASS** | `A2-05` corrigido e **provado no bytecode DEX**: `app-storeNeutral-debug.apk` não contém `DefaultClinicalEngine`, `ClinicalMath` nem `com/prostatetracker/core/clinicalengine/` (contém apenas `StoreNeutralNoOpClinicalEngine`); `MainViewModel` também bloqueia recálculo quando `!isClinicalInterpretationEnabled`. |

### 7.3 Contagem Exata de Testes (XMLs Reais do Gradle — Rodada 2)

| Módulo / Variante | Suites XML | Executados | Passados | Falhados | Erros | Ignorados | Delta vs. Rodada 1 |
|---|---:|---:|---:|---:|---:|---:|---|
| `:app` (`testPersonalDebugUnitTest`) | 1 | 5 | 5 | 0 | 0 | 0 | `0` |
| `:app` (`testStoreNeutralDebugUnitTest`) | 1 | 5 | 5 | 0 | 0 | 0 | `0` |
| `:core:clinical-engine` (`test`) | 2 | 50 | 50 | 0 | 0 | 0 | `0` |
| `:core:data` (`testDebugUnitTest`) | 1 | 3 | 3 | 0 | 0 | 0 | `+1` (idempotência `A2-02`) |
| `:core:database` (`testDebugUnitTest`) | 1 | 4 | 4 | 0 | 0 | 0 | `0` |
| `:core:designsystem` (`testDebugUnitTest`) | 1 | 4 | 4 | 0 | 0 | 0 | `0` |
| `:core:guidelines` (`test`) | 1 | 5 | 5 | 0 | 0 | 0 | `0` |
| `:core:security` (`testDebugUnitTest`) | 2 | 14 | 14 | 0 | 0 | 0 | `+1` (`TC-053`) |
| `:core:sync` (`testDebugUnitTest`) | 2 | 9 | 9 | 0 | 0 | 0 | `+1` (`VaultBackupBundle` completo) |
| `:core:ui` (`testDebugUnitTest`) | 1 | 5 | 5 | 0 | 0 | 0 | `0` |
| **TOTAL** | **13** | **104** | **104** | **0** | **0** | **0** | **`+3` testes (`71/88` TCs em JVM)** |

### 7.4 Prova Física no Bytecode DEX (`personal` vs `storeNeutral`)

| Símbolo / Pacote Inspecionado no DEX | `app-personal-debug.apk` (97.400.558 B) | `app-storeNeutral-debug.apk` (97.400.562 B) |
|---|---|---|
| `DefaultClinicalEngine` | **PRESENTE** (`classes3.dex`, `classes14.dex`) | **AUSENTE** |
| `ClinicalMath` | **PRESENTE** (`classes3.dex`) | **AUSENTE** |
| `com/prostatetracker/core/clinicalengine/` | **PRESENTE** (`classes3.dex`, `classes14.dex`) | **AUSENTE** |
| `StoreNeutralNoOpClinicalEngine` | **AUSENTE** | **PRESENTE** (`classes14.dex`) |

### 7.5 Rastreamento de Fechamento dos Achados

| ID | Severidade | Status na Rodada 2 | Observação |
|---|---|---|---|
| `A2-01` | CRÍTICA | **FECHADO** | `factoryKey = dbDek.copyOf()` em `DatabaseModule.kt` L52–65. |
| `A2-02` | CRÍTICA | **FECHADO** | Observador read-only separado + deduplicação por `inputDigestSha256` com teste unitário. |
| `A2-03` | ALTA | **FECHADO** | `HiltWorkerFactory`, `INTERNET`/`ACCESS_NETWORK_STATE`, integração `DriveSyncWorker`/`DriveAuthorizationProvider`, status `"PENDING_USER_REVIEW"`. |
| `A2-04` | ALTA | **FECHADO** | `BiometricPrompt.CryptoObject(cipher)`, `KeyPermanentlyInvalidatedException`, remoção do bypass. |
| `A2-05` | ALTA | **FECHADO** | `:core:clinical-engine` fisicamente ausente do DEX de `storeNeutral` + guarda em `MainViewModel`. |
| `A2-06` | ALTA | **FECHADO** | `212/212` chaves em `:app` e `122/122` em `:core:ui`; PDF e telas localizados. |
| `A2-07` | MÉDIA | **FECHADO** | `VaultBackupBundle` completo com teste end-to-end. |
| `A2-08` | MÉDIA | **FECHADO (JVM) / RESSALVA (HARDWARE)** | `TC-053` coberto em JVM (`71/88`); `17` TCs de emulador/dispositivo/OAuth registrados para fase de validação física. |
| `A2-09` | MÉDIA | **FECHADO** | PSAD formatado com `fractionDigits = 2` no PDF e em `T11`. |
| `A2-10` | BAIXA | **ABERTO (RESSALVA)** | Empacotar `.ttf` oficiais em `res/font/` antes da publicação. |
| `A2-11` | BAIXA | **ABERTO (RESSALVA)** | 3 strings de `deltaPercentGuardReason` em `ExamEntryAndDetailScreens.kt` L107–111 (`ExamComparisonCalculator` pura JVM) ainda em PT-BR; converter para enum + `stringResource()` na próxima iteração. |


---

## 8. Auditoria Independente — Rodada 3 (Etapa 2.1 — Estabilização e Homologação)

**Data:** 2026-12-06  
**Escopo:** Verificação física em disco de `A2-10` (fontes `.ttf` offline), `A2-11` (i18n T10 e paridade `strings.xml`), validação dos APKs `release` com R8 (`personalRelease` e `storeNeutralRelease`) + `mapping.txt`, inspeção da suíte `androidTest` e APKs de teste compilados, e confirmação final dos XMLs de teste unitário.

### 8.1 Veredito Final da Rodada 3

> **VEREDITO FINAL: `APROVADO COM RESSALVAS`**

- **Achados de código abertos:** **`0`** (0 CRÍTICOS, 0 ALTOS, 0 MÉDIOS, 0 BAIXOS — todos os 11 achados `A2-01` a `A2-11` foram fechados e verificados no disco).
- **Critérios `PASS`:** **`13/15`** (Critérios `1, 2, 3, 4, 6, 7, 8, 9, 10, 11, 13, 14, 15`).
- **Critérios `PASS COM RESSALVA`:** **`2/15`** (Critérios `5` e `12` — ressalva exclusivamente operacional: `0/14` testes instrumentados executados em runtime nesta estação por ausência de dispositivo físico USB e deadlock do AVD local `Pixel_7`/`android-36.1` no hypervisor WHPX [`QEMU2 CPU0..3 thread hang`], além de `TC-052` dependente de credenciais OAuth Google reais).
- **Critérios `FAIL`:** **`0/15`**.

### 8.2 Evidências Verificadas na Rodada 3

1. **`A2-10` [FECHADO] — Fontes Tipográficas Offline Empacotadas:**
   - `9` arquivos `.ttf` TrueType válidos (`header = 00010000`) confirmados em `core/designsystem/src/main/res/font/`:
     - `plus_jakarta_sans_{regular,medium,semibold,bold}.ttf` (`63.336`–`63.412 B`)
     - `inter_{regular,medium,semibold}.ttf` (`324.820`–`326.048 B`)
     - `fira_code_{regular,medium}.ttf` (`178.748 B`)
   - Vinculação confirmada em `PtTypography.kt` (`PtDisplayFontFamily`, `PtBodyFontFamily`, `PtMonoFontFamily` via `R.font.*`).
   - Empacotamento físico confirmado: `9/9` `.ttf` presentes em `app-personal-debug.apk` (`res/font/*.ttf`), `9/9` `.ttf` presentes em `app-personal-release-unsigned.apk` (`res/*.ttf` após encurtamento AAPT2, tamanhos idênticos byte a byte) e `9/9` `.ttf` presentes em `app-storeNeutral-release-unsigned.apk`.

2. **`A2-11` [FECHADO] — Remoção das 3 Strings Hardcoded em T10 & Paridade `strings.xml`:**
   - `ExamEntryAndDetailScreens.kt`: `0` strings hardcoded em PT-BR; `DeltaPercentGuardReason` (`UNDETECTABLE_EXAM`, `MISSING_NUMERIC_VALUE`, `ZERO_BASELINE`) mapeado para `t10_guard_undetectable`, `t10_guard_missing_numeric`, `t10_guard_zero_baseline`.
   - Paridade `strings.xml`: `:app` = **`215/215`** (EN = PT-BR, `0` divergências); `:core:ui` = **`122/122`** (EN = PT-BR, `0` divergências).

3. **APKs Release com R8 & Isolamento de Bytecode (`personalRelease` vs `storeNeutralRelease`):**
   - `app-personal-release-unsigned.apk` (`27.344.317 B`, `1` DEX) e `app-storeNeutral-release-unsigned.apk` (`27.258.741 B`, `1` DEX) confirmados no disco.
   - Verificação nos arquivos `mapping.txt` gerados pelo R8:

| Símbolo / Pacote | `personalRelease` (`mapping.txt`) | `storeNeutralRelease` (`mapping.txt`) |
|---|---|---|
| `DefaultClinicalEngine` | **PRESENTE** | **AUSENTE** |
| `ClinicalMath` | **PRESENTE** | **AUSENTE** |
| `com.prostatetracker.core.clinicalengine` | **PRESENTE** | **AUSENTE** |
| `StoreNeutralNoOpClinicalEngine` | **AUSENTE** | **PRESENTE** |

4. **Suíte Instrumentada (`androidTest`) e Transparência sobre Homologação Física:**
   - `14` testes instrumentados (`@Test`) confirmados em `app/src/androidTest/kotlin/com/prostatetracker/app/`:
     - `SecurityAndPersistenceInstrumentedTest.kt`: `8` `@Test` (`TC-061`..`TC-070`)
     - `UiAccessibilityAndFunctionalInstrumentedTest.kt`: `6` `@Test` (`TC-082`, `TC-083`, `TC-085`..`TC-088`)
   - APKs de teste compilados e confirmados no disco:
     - `app-personal-debug-androidTest.apk` (`2.499.811 B`)
     - `app-storeNeutral-debug-androidTest.apk` (`2.397.738 B`)
   - **Estado de execução em runtime (transparência absoluta):** **`0/14` executados em runtime** nesta estação, pois não há dispositivo Android físico conectado via USB e o único AVD local (`Pixel_7` / `android-36.1`) entra em deadlock no hypervisor WHPX (`QEMU2 CPU0..3 thread hang`). A execução destes `14` testes em dispositivo físico (junto com `TC-052` com OAuth real) permanece como pré-requisito operacional antes da publicação em produção.

5. **Testes Unitários JVM (XMLs Reais do Gradle):**
   - **`13` suites XML | `104` executados | `104` passados | `0` falhados | `0` erros | `0` ignorados** (`71/88` TCs validados em JVM).
