# Telemetria Técnica, Versionamento e Proposta de Atualizações via GitHub Releases

- **Projeto:** Prostate Tracker
- **Data:** 2026-12-16
- **Versão padronizada:** `versionName = "v1.0.0"`, `versionCode = 1`
- **Escopo:** Etapa 1 (Telemetria Técnica), Etapa 2 (Versionamento SemVer `vMAJOR.MINOR.PATCH`) e Etapa 3 (Atualizador via GitHub Releases implementado exclusivamente no flavor `personal` e distribuição da Release `v1.0.0`).

---

## 1. Política de Telemetria Técnica (Firebase Analytics)

### 1.1. Decisão e Comportamento Padrão
- A chave seletora de consentimento estatístico foi **removida da interface** (`T15SettingsScreen`).
- A coleta de **estatísticas técnicas agregadas** é ativada por padrão na inicialização (`AndroidManifest.xml`, `ProstateTrackerApp.onCreate()`, `AppPreferences.DEFAULT_ANALYTICS_OPT_IN_ENABLED = true`, `AnalyticsTracker`).
- O controle técnico interno `AnalyticsTracker.applyOptInState(false)` permanece preservado no código (desativa a coleta e executa `resetAnalyticsData()`), caso seja necessário desligamento técnico futuro.

### 1.2. Auditoria Completa de Dados Coletados e Bloqueados

| Categoria | Estado | Detalhamento técnico |
|---|---|---|
| **Eventos automáticos do SDK** | Ativos quando `google-services.json` estiver presente | `first_open`, `session_start`, `user_engagement`, `screen_view` genérico e metadados técnicos básicos do aparelho/SO/versão do app. |
| **Eventos personalizados (whitelist fechada)** | Ativos (`AllowedAnalyticsEvent`) | Exclusivamente `pt_screen_open` (`screen_key`, `flavor`), `pt_theme_changed` (`theme_mode`, `flavor`), `pt_language_changed` (`language`, `flavor`) e `pt_export_pdf` (`flavor`). |
| **Dados clínicos (PSA, exames, laudos, histórico, perfil, agenda, diagnósticos)** | **ESTRITAMENTE PROIBIDO** | Nunca enviados; `AnalyticsSanitizer` descarta qualquer chave fora de `{screen_key, theme_mode, language, flavor}`. |
| **Identificadores Google (e-mail, conta, nome, `user_id`)** | **ESTRITAMENTE PROIBIDO** | `AnalyticsBackend` não expõe `setUserId`; `AnalyticsSanitizer` rejeita qualquer valor contendo `@` ou fora de `^[a-z0-9_\-]{1,32}$`. |
| **Dados de sincronização e cofre E2EE** | **ESTRITAMENTE PROIBIDO** | Nenhum evento ou parâmetro referencia tokens, chaves, cofre ou estado do Google Drive. |
| **Publicidade / `AD_ID` / AdServices** | **ESTRITAMENTE DESATIVADO** | Permissões `AD_ID`, `ACCESS_ADSERVICES_AD_ID` e `ACCESS_ADSERVICES_ATTRIBUTION` removidas com `tools:node="remove"` no `AndroidManifest.xml`; `AD_STORAGE`, `AD_USER_DATA` e `AD_PERSONALIZATION` fixados em `DENIED`/`false`. |

### 1.3. Pendência de Configuração do Firebase Console
- O repositório **não** contém `google-services.json` (`app/google-services.json` ausente).
- Enquanto o projeto não for associado no Firebase Console com um `google-services.json` privado (mantido no `.gitignore`), o plugin `com.google.gms.google-services` não é aplicado e `FirebaseAnalyticsBackend` opera de forma segura em modo *no-op* sem erros nem travamentos.
- **Política de Privacidade (`docs/privacy.html`):** atualizada em PT-BR e EN refletindo telemetria técnica ativa por padrão, lista real de eventos automáticos/personalizados, existência de identificador técnico de instância do SDK, ausência de `AD_ID`/`User ID`/conta Google/dados clínicos e inatividade em builds sem `google-services.json`.

---

## 2. Política de Versionamento (`vMAJOR.MINOR.PATCH`)

### 2.1. Padrão Adotado
- **`versionName`:** formato estrito `vMAJOR.MINOR.PATCH`, iniciando em **`v1.0.0`** (sem `versionNameSuffix` acoplado; a identificação do flavor permanece separada em `BuildConfig.DISTRIBUTION_FLAVOR_LABEL` e `applicationIdSuffix`).
- **`versionCode`:** inteiro estritamente crescente em cada futura distribuição pública, mantido em **`1`** nesta etapa (sem incremento até autorização expressa de lançamento).

### 2.2. Regras Semânticas
- **PATCH (`v1.0.x`):** correções de bugs, ajustes de segurança, estabilidade e melhorias pontuais sem alteração incompatível.
- **MINOR (`v1.x.0`):** novas funcionalidades compatíveis com versões anteriores (ex.: novas opções de interface, melhorias de fluxo mantendo compatibilidade de dados).
- **MAJOR (`vX.0.0`):** alterações arquiteturais ou incompatíveis relevantes.

### 2.3. Auditoria de Referências de Versão
- `app/build.gradle.kts`: atualizado para `versionName = "v1.0.0"`, `versionCode = 1`.
- `T17AboutTransparencyScreen`: exibe dinamicamente `BuildConfig.VERSION_NAME` e `BuildConfig.VERSION_CODE` (`Versão: v1.0.0 (build 1)`), com o flavor exibido em linha separada (`Variante de distribuição: Personal` / `Store Neutral`).
- `RuleCatalogVersion = "1.0.0-v1-2026.12"` (`:core:guidelines` / `:core:clinical-engine`): **preservado intencionalmente** — identifica a versão do catálogo científico de regras clínicas, independente do `versionName` do aplicativo.

---

## 3. Atualizador via GitHub Releases — Implementação Efetiva (Flavor `personal`)

### 3.1. Isolamento por Flavor e Permissões
- **Flavor `personal`:** possui a implementação completa em `app/src/personal/kotlin/com/prostatetracker/app/updater/`, a permissão `android.permission.REQUEST_INSTALL_PACKAGES` em `app/src/personal/AndroidManifest.xml`, o caminho `<cache-path name="updates" path="updates/" />` em `app/src/personal/res/xml/file_paths.xml` e os recursos de texto exclusivos em `app/src/personal/res/values*/strings.xml`.
- **Flavor `storeNeutral`:** recebe exclusivamente `StoreNeutralNoOpAppUpdateController` e `StoreNeutralNoOpAppUpdateUiSection` (vazios). **Não empacota** código funcional do atualizador, UI do atualizador, `REQUEST_INSTALL_PACKAGES` ou caminho `updates/` no `FileProvider` (`STORE_NEUTRAL_DEX_HITS = 0`, `REQUEST_INSTALL_PACKAGES = 0`).

### 3.2. Componentes Implementados
- `app/src/main/kotlin/com/prostatetracker/app/updater/AppUpdateContract.kt`: contrato neutro (`AppUpdateController`, `AppUpdateUiSection`, `AppUpdateUiState`, `AppUpdatePhase`, `AppUpdateErrorKind`).
- `app/src/personal/kotlin/com/prostatetracker/app/updater/ReleaseVersionComparator.kt`: parser estrito `^v(\d+)\.(\d+)\.(\d+)$`, comparação SemVer e validação de `versionCode` crescente (bloqueia downgrade e versão igual).
- `app/src/personal/kotlin/com/prostatetracker/app/updater/GitHubReleaseModels.kt`: DTOs `@Serializable` preservados sob R8 (`GitHubReleaseDto`, `GitHubAssetDto`) e `ChecksumsParser` para `SHA256SUMS.txt`.
- `app/src/personal/kotlin/com/prostatetracker/app/updater/GitHubReleaseClient.kt`: consulta `GET https://api.github.com/repos/fabioferrante/prostate-tracker/releases/latest` via OkHttp com timeouts explícitos, `ETag`/`If-None-Match` (`304 Not Modified`), rejeição de `draft`/`prerelease`/tag inválida/JSON incompleto e tratamento explícito de Offline, Timeout, HTTP `403`, `404`, `429` e `5xx`.
- `app/src/personal/kotlin/com/prostatetracker/app/updater/ApkDownloader.kt`: download assíncrono em `cacheDir/updates/` com progresso contínuo, cancelamento imediato, retomada segura via HTTP `Range` (`206 Partial Content`), validação de tamanho completo e limpeza automática de arquivos temporários/incompletos.
- `app/src/personal/kotlin/com/prostatetracker/app/updater/ApkIntegrityVerifier.kt`: calcula SHA-256 local em streaming (comparação *timing-safe* contra `SHA256SUMS.txt`) e valida `packageName`, `longVersionCode > installed`, `versionName == tagName` e correspondência de certificados de assinatura via `PackageManager.GET_SIGNING_CERTIFICATES` (API 28+). Qualquer divergência bloqueia a instalação e remove o APK baixado imediatamente.
- `app/src/personal/kotlin/com/prostatetracker/app/updater/PersonalAppUpdateController.kt` + `PersonalAppUpdateUiSection.kt`: integrados em `T17 — Sobre e transparência` (somente no flavor `personal`), exigindo confirmação explícita do usuário para abrir o instalador oficial do Android via `FileProvider` (nunca instalação silenciosa).

### 3.3. Procedimento para Futuras Releases
1. **Incrementar versão em `app/build.gradle.kts`:**
   - Incrementar `versionCode` em `+1` (inteiro estritamente crescente).
   - Atualizar `versionName` para `vMAJOR.MINOR.PATCH` seguindo as regras da Seção 2.2.
2. **Validar builds, testes e isolamento:**
   - Executar `:app:testPersonalDebugUnitTest`, `:app:testStoreNeutralDebugUnitTest`, `:app:assemblePersonalRelease` e `:app:assembleStoreNeutralRelease`.
   - Confirmar `STORE_NEUTRAL_DEX_HITS = 0`, `REQUEST_INSTALL_PACKAGES = 0` no `storeNeutral` e `AD_PERMS = 0` em ambos.
3. **Verificar assinatura e gerar `SHA256SUMS.txt`:**
   - Validar `app-personal-release.apk` com `apksigner verify --verbose --print-certs`.
   - Renomear cópia de distribuição para `prostate-tracker-vX.Y.Z-personal-release.apk` e gerar `SHA256SUMS.txt` no formato `<64-hex-minúsculo>  prostate-tracker-vX.Y.Z-personal-release.apk`.
4. **Publicar no GitHub Releases:**
   - Criar tag `vX.Y.Z` no commit final em `main` e publicar a Release estável (`draft = false`, `prerelease = false`) anexando o APK assinado, `SHA256SUMS.txt` e notas reais da versão.
