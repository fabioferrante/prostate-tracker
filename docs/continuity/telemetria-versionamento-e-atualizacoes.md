# Telemetria Técnica, Versionamento e Proposta de Atualizações via GitHub Releases

- **Projeto:** Prostate Tracker
- **Data:** 2026-12-16
- **Versão padronizada:** `versionName = "v1.0.0"`, `versionCode = 1`
- **Escopo:** Etapa 1 (Telemetria Técnica), Etapa 2 (Versionamento SemVer `vMAJOR.MINOR.PATCH`) e Etapa 3 (Análise Arquitetural de Atualizações via GitHub Releases — somente proposta, sem implementação de código).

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

## 3. Proposta Arquitetural — Atualizações via GitHub Releases (Apenas Estudo / Sem Implementação)

### 3.1. Princípios de Design
- Fonte única: **GitHub Releases API pública** (`GET https://api.github.com/repos/fabioferrante/prostate-tracker/releases/latest` ou `/releases?per_page=10`).
- **Nunca** usar commits da branch `main` como gatilho de atualização.
- **Ignorar** releases marcadas como `draft == true` ou `prerelease == true`.
- **Nunca** realizar instalação silenciosa — exigir confirmação explícita do usuário antes de abrir o instalador do Android.
- **Escopo de flavor:** mecanismo aplicável ao flavor `personal` (distribuição direta fora da Play Store); no `storeNeutral`, desabilitado arquiteturalmente para conformidade com políticas da Google Play.

### 3.2. Arquitetura Sugerida (Sem Novo Módulo Gradle)
Reutilizar `OkHttpClient` e `kotlinx.serialization` já presentes no projeto:

- `app/src/main/kotlin/com/prostatetracker/app/update/`:
  - `ReleaseVersionComparator.kt` — parser estrito de tags `^v(\d+)\.(\d+)\.(\d+)$` e comparador SemVer puro (testável em JVM).
  - `GitHubReleaseClient.kt` — consulta HTTPS à API pública do GitHub com `Accept: application/vnd.github+json`, timeout curto (10s) e cache de `ETag` para respeitar rate limit (60 req/h sem token).
  - `ApkIntegrityVerifier.kt` — verifica SHA-256 do APK baixado contra o asset de checksum (`SHA256SUMS.txt`), valida `packageName == BuildConfig.APPLICATION_ID`, `versionCode > BuildConfig.VERSION_CODE` e compara o certificado de assinatura do APK baixado (`PackageManager.GET_SIGNING_CERTIFICATES`) com o certificado do app atualmente instalado.
  - `AppUpdateCoordinator.kt` — orquestra verificação manual (em `T17` / `T15`) ou checagem discreta com cooldown (>= 24h), download em `cacheDir/updates/` e disparo do instalador via `FileProvider`.
- `app/src/main/res/xml/file_paths.xml`: adicionar `<cache-path name="updates" path="updates/" />` (somente quando for implementado).
- `app/src/main/AndroidManifest.xml`: permissão `REQUEST_INSTALL_PACKAGES` restrita ao source set `app/src/personal/AndroidManifest.xml` (nunca no `storeNeutral`!).

### 3.3. Fluxo de Verificação e Instalação
1. **Verificação:** consulta `releases/latest` (filtrando `!draft && !prerelease`), extrai `tag_name` (`vX.X.X`), `body` (changelog) e assets (`app-personal-release.apk` + `SHA256SUMS.txt`).
2. **Comparação:** compara `tag_name` contra a versão instalada (`BuildConfig.VERSION_NAME` normalizado sem sufixo `-personal`). Se `remote <= local`, encerra sem notificar o usuário.
3. **Apresentação:** exibe diálogo/card com nova versão, resumo do changelog e botões **Baixar atualização** / **Agora não**.
4. **Download & Validação:** baixa o APK e o `SHA256SUMS.txt` para `cacheDir/updates/`, valida:
   - SHA-256 real do arquivo == SHA-256 publicado na release;
   - `packageName` do APK == `com.prostatetracker.app.personal`;
   - `longVersionCode` do APK > `BuildConfig.VERSION_CODE`;
   - assinatura do APK == assinatura do app instalado (evita falha `INSTALL_FAILED_UPDATE_INCOMPATIBLE` e protege contra substituição de binário).
5. **Confirmação e Instalação:** solicita confirmação do usuário e abre `Intent(Intent.ACTION_VIEW)` com URI `FileProvider` (`application/vnd.android.package-archive`, `FLAG_GRANT_READ_URI_PERMISSION`). Em caso de falha em qualquer etapa, remove o arquivo temporário em `cacheDir/updates/`.

### 3.4. Tratamento de Erros e Modo Offline
- Sem rede (`IOException` / `UnknownHostException`): falha silenciosa em checagens automáticas e mensagem amigável em checagem manual, preservando 100% do uso offline.
- Rate limit HTTP `403`/`429`: respeita `Retry-After` / `X-RateLimit-Reset` e usa `ETag` (`304 Not Modified`).
- Divergência de SHA-256 ou assinatura: bloqueia a instalação, apaga o arquivo baixado imediatamente e informa erro de integridade ao usuário.
