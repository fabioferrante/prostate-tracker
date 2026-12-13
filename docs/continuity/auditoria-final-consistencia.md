# Prostate Tracker — Auditoria Final de Consistência (READ-ONLY)

**Data:** 09/12/2026  
**Diretório:** `D:\dev\projetos\antigravity\prostate_tracker`  
**Modo de execução:** READ-ONLY estrito (nenhum arquivo alterado, movido, excluído ou commitado; única criação autorizada: este relatório).

---

## Quadro-Resumo de Classificação

| Área Auditada | Classificação | Síntese |
| :--- | :---: | :--- |
| **1. Git e integridade da publicação** | **PASS** | Branch `main`, 2 commits limpos (`6b59f78`, `3592078`), `297` arquivos rastreados, `0` remotes, `0` segredos, `0` ocorrências do e-mail vedado, `.agents/` e `assets/` preservados no disco e excluídos do Git. |
| **2. Firebase Analytics (código, manifest, testes)** | **PASS COM RESSALVA** | Opt-in fail-closed, 6 `<meta-data>` `false`, `0` permissões `AD_ID`/`ADSERVICES`, whitelist fechada, `4/4` testes unitários PASS. **Validação de rede real e Firebase Console: PENDENTE.** |
| **3. Google Identity / OAuth** | **PASS COM RESSALVA** | Implementação `play-services-auth:21.3.0` (`drive.appdata`) preservada sem Firebase Auth; `56/56` testes `:core:sync` PASS. **Publicação da tela de consentimento e clientes release no Google Cloud: PENDENTE.** |
| **4. Licenças e pagamento USDC** | **PASS** | Texto integral PolyForm 1.0.0 (`131` linhas, SHA-256 verificado), coerência `LICENSE`/`NOTICE`/`COMMERCIAL-LICENSE.md`, 10 cláusulas pendentes explícitas, contrato Circle USDC Arbitrum One verificado, `0` código de pagamento no app. |
| **5. Tela `T17` e documentação** | **PASS** | `T17` única evoluída in-place, paridade `453/453` EN/PT-BR, status dinâmico Analytics, `0` URLs GitHub fictícias, `docs/compliance/lgpd.md` intocado, devlog mantendo B.3.3 físico como `PENDENTE`. *(Nota menor: leve redundância de resumo B.3.2/B.3.3 no devlog.)* |
| **6. Preservação arquitetural** | **PASS** | 10 módulos, 2 flavors, Room v4, Backup v3, Version Vector, Agenda, motor clínico, `STORE_NEUTRAL_DEX_HITS=0`, `versionCode=1`, `versionName="1.0.0-v1"` 100% preservados. |

---

## 1. Git e Integridade da Publicação — **PASS**

- **Branch atual:** `main` (`git status` limpo antes da geração deste relatório; `git remote -v` vazio — nenhum remote configurado e nenhum `git push` realizado).
- **Commits locais:**
  1. `6b59f78` — `chore: initial sanitized baseline with PolyForm 1.0.0, notices, and READMEs` (`289` arquivos).
  2. `3592078` — `feat: add opt-in Firebase Analytics, T17 evolution, OAuth/USDC continuity docs, and audit` (`22` arquivos alterados/criados, `+1037/-9` linhas).
- **Total de arquivos rastreados:** `297` arquivos.
- **Preservação local vs. exclusão do repositório público:**
  - `.agents/`: presente no disco (`True`), rastreado no Git = `0`.
  - `assets/`: presente no disco (`True`), rastreado no Git = `0`.
  - `.gradle/`, `.kotlin/`, `build/`, `.idea/`, `.tmp/`, `local.properties`: ignorados corretamente pelo `.gitignore`.
- **Varredura de segredos e e-mail vedado em toda a árvore Git (`git grep` / `git ls-files`):**
  - `0` ocorrências de `google-services.json`, `local.properties`, `.env`, `*.jks`, `*.keystore`, `credentials.json`, `token.json` (único match de nome `keystore` é o código-fonte `KeystoreManager.kt`).
  - `0` ocorrências de padrões de chaves privadas, `AIza...`, `ghp_...` ou `ya29...`.
  - `0` ocorrências do e-mail comercial proibido em todo o histórico/árvore rastreada.
- **Primeiro commit (`6b59f78`):** confirmado como árvore sanitizada sem histórico anterior inventado.

---

## 2. Firebase Analytics — Prioridade Máxima — **PASS COM RESSALVA**

### 2.1 Fluxo Inspecionado (`FirebaseInitProvider` → `ProstateTrackerApp.onCreate()` → `MainViewModel` → `AnalyticsTracker`)
1. **Pré-`onCreate()` (Merged Manifests de `personalDebug` e `storeNeutralDebug`):**
   - `com.google.firebase.provider.FirebaseInitProvider` está presente no Merged Manifest (L191) e executa antes de `Application.onCreate()`, juntamente com os componentes `AppMeasurementReceiver` (L149), `AppMeasurementService` (L155) e `AppMeasurementJobService` (L159).
   - Para bloquear coleta durante essa janela inicial, os 6 `<meta-data>` estão em `false` em ambos os flavors (L47–62): `firebase_analytics_collection_enabled`, `google_analytics_adid_collection_enabled`, `google_analytics_default_allow_ad_personalization_signals`, `google_analytics_default_allow_ad_storage`, `google_analytics_default_allow_ad_user_data`, `google_analytics_default_allow_analytics_storage`.
   - Permissões `AD_ID`, `ACCESS_ADSERVICES_AD_ID` e `ACCESS_ADSERVICES_ATTRIBUTION` ausentes dos dois Merged Manifests (`0` permissões de publicidade; resta apenas a declaração padrão do Android SDK `<uses-library android:name="android.ext.adservices" android:required="false" />`).
2. **Bootstrap (`ProstateTrackerApp.onCreate()`):** chama `analyticsTracker.applyOptInState(false)` antes da criação de qualquer Activity.
3. **Persistência (`AppPreferences.kt` / `SecurePreferencesStore.kt`):** `analyticsOptInEnabled` inicia em `false` (`DEFAULT_ANALYTICS_OPT_IN_ENABLED = false`), persistido em DataStore cifrado com Google Tink AEAD.
4. **Opt-in e revogação (`MainViewModel.kt` / `T15SettingsScreen` / `AnalyticsTracker.kt`):**
   - `observePreferencesAndLock()` sincroniza `analyticsTracker.applyOptInState(prefs.analyticsOptInEnabled)`.
   - `setAnalyticsOptInEnabled(enabled)` persiste e aplica imediatamente.
   - Na revogação (`true → false`), `FirebaseAnalyticsBackend` aplica `ConsentStatus.DENIED` (todos os 4 tipos), chama `setAnalyticsCollectionEnabled(false)` e executa `resetAnalyticsData()`.
5. **Eventos e parâmetros:**
   - Whitelist fechada (`AllowedAnalyticsEvent`): `pt_screen_open`, `pt_theme_changed`, `pt_language_changed`, `pt_export_pdf`.
   - Parâmetros permitidos (`AnalyticsSanitizer`): `screen_key`, `theme_mode`, `language`, `flavor` (regex `^[a-z0-9_\-]{1,32}$`, bloqueia `@` e texto livre).
   - Zero chamadas a `setUserId` e zero dados clínicos/Google.
6. **Sem `google-services.json`:** o plugin `com.google.gms.google-services` não é aplicado (`app/build.gradle.kts:157-165`), `FirebaseApp.getApps(context)` permanece vazio e `FirebaseAnalyticsBackend` retorna no-op sem exceção em ambos os flavors.

### 2.2 Separação Rigorosa de Evidência (Obrigatória)
| Nível de Comprovação | Status | Detalhamento |
| :--- | :---: | :--- |
| **1. Comprovado por código, manifest e testes unitários** | **PASS** | Default `false`, bloqueio de envio pré-opt-in, whitelist fechada, sanitização anti-PII/PHI, revogação com `resetLocalData()`, ausência de `AD_ID`/`ADSERVICES` nos Merged Manifests e compilação/testes nos dois flavors sem `google-services.json` (`AnalyticsOptInPolicyTest` 4/4 PASS). |
| **2. Execução com instrumentação de rede (com `google-services.json` real)** | **PENDENTE** | Não houve captura de tráfego HTTP/HTTPS (ex.: proxy/Network Inspector) em build com `google-services.json` real comprovando em runtime que `AppMeasurementService`/`FirebaseInitProvider` não emitem pacotes antes do opt-in nem após a revogação. **Não se declara ausência de tráfego de rede comprovada em runtime apenas pelos `<meta-data>`.** |
| **3. Verificação no Firebase Console (DebugView / eventos reais)** | **PENDENTE** | Depende de projeto Firebase configurado, `google-services.json` real para `.personal` e `.neutral`, e validação no DebugView confirmando chegada exclusiva dos eventos da whitelist após opt-in e silêncio após revogação. |

---

## 3. Google Identity / OAuth — **PASS COM RESSALVA**

- **Comprovado em código e testes (`PASS`):**
  - Escopo único `https://www.googleapis.com/auth/drive.appdata` e acesso restrito a `spaces=appDataFolder`.
  - Renovação sob demanda em `GoogleDriveAuthorizationBridge` (sem persistir `accessToken` em disco).
  - Tratamento de `401`/`403` retornando `AuthRequired` sem corromper dados locais e retomada limpa com novo token (`OAuthContinuityAndRevocationTest`, `:core:sync` `56/56` PASS).
  - **Distinção entre desconexão local e revogação remota:** `MainViewModel.disconnectGoogleAccount()` realiza desconexão **local** (cancela os 3 WorkManagers, limpa `inMemorySyncKeySession`, grava `SyncStatus.DISABLED` e limpa e-mail/sync local), **sem** revogação OAuth remota automática; revogação remota ocorre via Conta Google do usuário e é tratada via `401/403 → ERROR_AUTH_REQUIRED` na próxima tentativa.
  - **Preservação de `localInstallationDeviceId`:** `disconnectGoogleAccount()` não toca em `localInstallationDeviceId` nem em `localInstallationIdentityInitialized` (garantia `G1` preservada).
  - **Documentação:** `docs/continuity/oauth-producao.md` registra ambos os `applicationId` (`com.prostatetracker.app.personal` e `com.prostatetracker.app.neutral`), SHA-1/SHA-256 de debug reais via `keytool` e sinaliza fingerprints de release como pendentes.
- **Pendente de configuração externa (`PENDENTE`):**
  - Cadastro dos clientes OAuth Android de **release** (SHA-1/SHA-256) no Google Cloud Console.
  - Publicação da tela de consentimento OAuth fora do modo *Testing* e validação real com contas externas à lista de testadores (incluindo expiração real de token > 1h e retorno do consentimento sob `SessionLockManager`).

---

## 4. Licenças e Pagamento — **PASS**

- **`LICENSE`:** texto oficial integral da **PolyForm Noncommercial License 1.0.0** (`131` linhas, SHA-256 `FFCCA38841ADB694B6F380647E15F17C446A4D1656FED51A1E2041D064C94CC8`).
- **Coerência `LICENSE` × `NOTICE` × `COMMERCIAL-LICENSE.md`:** alinhados sem contradições; `NOTICE` esclarece uso *source-available* (não OSI), marcas e dependências terceiras; `COMMERCIAL-LICENSE.md` é explicitamente marcado como **rascunho** e lista todas as **10 cláusulas comerciais pendentes** sem inventar termos.
- **Exatidão dos dados comerciais (`docs/continuity/pagamento-licenca-comercial-usdc.md`):**
  - Valor: `49 USDC` (`49000000`, 6 casas decimais).
  - Rede / Chain ID: **Arbitrum One** / `42161`.
  - Token / Contrato: USDC nativo Circle `0xaf88d065e77c8cC2239327C5EDb3A432268e5831` (rejeitando `USDC.e`).
  - Destinatário: `0x805579b20bd3ad531e88a06230b1e8873c6eea6f`.
  - Contato comercial: `jovemalgoritmo@gmail.com`.
- **Zero integração financeira no aplicativo:** `git grep` em `app/` e `core/` confirmou `0` ocorrências de endereços `0xaf88d065`/`0x805579b2`, `WalletConnect`, `MetaMask` ou `49 USDC`.

---

## 5. Tela `T17` e Documentação — **PASS**

- **Tela única:** apenas `T17AboutTransparencyScreen` (`Routes.T17_ABOUT_TRANSPARENCY = "about/transparency"`), sem duplicação de tela ou rota.
- **Paridade de strings:** `453` chaves em `values/strings.xml` e `453` em `values-pt-rBR/strings.xml` (`0` divergências).
- **Links, contatos e status dinâmico:** link clicável seguro para PolyForm 1.0.0 (`runCatching { uriHandler.openUri(...) }`), cópia do e-mail `jovemalgoritmo@gmail.com` via `LocalClipboardManager`, status dinâmico de Analytics (`Ativadas (opt-in)` / `Desativadas (padrão)`), e **0 URLs `github.com` fictícias** em `app/` e `core/`.
- **Consistência documental:** `README.md`, `README.en.md`, `docs/README.md` e `docs/continuity/*` coerentes entre si; `docs/compliance/lgpd.md` intacto (`0` linhas alteradas).
- **Devlog (`D:\dev\projetos\devlog.md`):** registra explicitamente a homologação física B.3.3 como **PENDENTE** (sem afirmar conclusão física). *Observação informativa (não bloqueante):* o append `prostate-tracker-bloco-b-agenda-version-vector` (L3745) repete parcialmente o resumo dos Blocos B.3.2/B.3.3 que já constava nas linhas 3710–3730, sem alterar nem perder histórico.

---

## 6. Preservação Arquitetural — **PASS**

Comparação direta entre commit `6b59f78` e `3592078` + inspeção do APK `storeNeutralDebug`:
- **10 módulos Gradle:** inalterados em `settings.gradle.kts`.
- **2 flavors (`personal` e `storeNeutral`):** intactos; **`STORE_NEUTRAL_DEX_HITS=0`** em `26` arquivos `.dex`.
- **`versionCode = 1` e `versionName = "1.0.0-v1"`:** inalterados (`app/build.gradle.kts:20-21`).
- **Módulos e arquivos protegidos com `0` linhas alteradas:** `:core:model`, `:core:guidelines`, `:core:clinical-engine`, `:core:database` (Room v4 + schemas `1..4.json`), `:core:data`, `:core:designsystem`, `:core:ui`, `VaultCryptoEngine.kt`, `VersionVector.kt`, `AgendaScreens.kt`, `Routes.kt`, `docs/compliance/lgpd.md`.
- **Alterações fora do escopo detectadas:** nenhuma.

---

## 7. Separação Final: Pendências do Proprietário vs. Problemas Técnicos

### A) Eventuais Problemas Técnicos Encontrados
- **Nenhum defeito crítico, alto ou médio em aberto (`0 FAIL`).**
- **Observações técnicas menores (não bloqueantes):**
  1. Em `emulator-5554`, o `/data` do AVD está próximo do limite (`INSTALL_FAILED_INSUFFICIENT_STORAGE` na última reinstalação após `AUD-C-03`); não é defeito do app, mas exige liberar espaço no AVD caso queira reinstalar o APK mais recente nesse emulador.
  2. Leve redundância de resumo do Bloco B.3.2/B.3.3 no final de `D:\dev\projetos\devlog.md` (informativo, sem perda de dados).
  3. Validação empírica de rede do Firebase Analytics (captura de tráfego com `google-services.json` real) permanece `PENDENTE` até existir `google-services.json` local do projeto Firebase.

### B) Itens que Dependem Exclusivamente do Proprietário
1. **GitHub (Publicação):** criar o repositório remoto público `prostate-tracker` e autorizar explicitamente `git remote add` + `git push` (e, após publicado, informar a URL definitiva para incluir na `T17` e `README`).
2. **Firebase Console:** criar/configurar o projeto Firebase para `com.prostatetracker.app.personal` e `com.prostatetracker.app.neutral`, baixar `google-services.json` (mantido fora do Git) e autorizar o teste com instrumentação de rede + DebugView.
3. **Google Cloud Console (OAuth Produção):** cadastrar clientes OAuth Android de **release** (SHA-1/SHA-256 após criação segura da keystore de release), publicar a tela de consentimento fora do modo *Testing* e validar com contas externas.
4. **Licença Comercial (`COMMERCIAL-LICENSE.md`):** decidir formalmente as 10 cláusulas contratuais pendentes (individual/empresarial, nº de instalações, prazo, atualizações, suporte, redistribuição, modificações, obras derivadas, transferência, cancelamento/reembolso).
5. **Homologação Física (Bloco B.3.3):** conectar dispositivo(s) Android físico(s) real(is) via ADB para fechar os testes pendentes de OEM, biometria real e sincronização multi-dispositivo.
