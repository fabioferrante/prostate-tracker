# Prostate Tracker — Onda 0: Auditoria de Estado Inicial e Proteção

**Data:** 09/12/2026  
**Diretório:** `D:\dev\projetos\antigravity\prostate_tracker`  
**Base de referência:** Auditoria Zero (READ-ONLY) + inspeção direta dos arquivos do repositório.  
**Escopo desta onda:** Inventário real e matriz de alterações previstas. Nenhum arquivo de código foi editado nesta onda.

---

## 1. Arquitetura e Build Confirmados

### 1.1 Os 10 Módulos Gradle (`settings.gradle.kts`)
1. `:core:model` (Kotlin JVM puro)
2. `:core:guidelines` (Kotlin JVM puro)
3. `:core:clinical-engine` (Kotlin JVM puro — empacotado exclusivamente em `personal`)
4. `:core:security` (Android Library — Keystore/StrongBox, Tink, Biometric, Proto DataStore)
5. `:core:database` (Android Library — Room 2.7.0, SQLCipher 4.6.1, schemas `1.json`–`4.json`)
6. `:core:sync` (Android Library — OkHttp 4.12.0, WorkManager 2.10.0, `play-services-auth:21.3.0`)
7. `:core:data` (Android Library — repositórios, coordenador clínico e agenda)
8. `:core:designsystem` (Android Library — Compose BoM `2025.02.00`, tokens Stitch v1)
9. `:core:ui` (Android Library — i18n PT-BR/EN, formatadores regionais)
10. `:app` (Android Application — `compileSdk=36`, `minSdk=30`, `targetSdk=36`, `versionCode=1`, `versionName="1.0.0-v1"`)

### 1.2 Flavors (`app/build.gradle.kts`)
| Flavor | `applicationId` | `versionName` | `CLINICAL_ENGINE_ENABLED` | Motor Clínico no DEX |
| :--- | :--- | :--- | :---: | :---: |
| `personal` | `com.prostatetracker.app.personal` | `1.0.0-v1-personal` | `true` | Sim (`:core:clinical-engine`) |
| `storeNeutral` | `com.prostatetracker.app.neutral` | `1.0.0-v1-neutral` | `false` | **Não (`STORE_NEUTRAL_DEX_HITS=0`)** |

### 1.3 Manifestos e Permissões
- Único `AndroidManifest.xml` em `app/src/main/AndroidManifest.xml`:
  - `allowBackup="false"`, `dataExtractionRules="@xml/data_extraction_rules"`, `localeConfig="@xml/locales_config"`.
  - Permissões: `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`.
  - Sem `AD_ID`, sem Firebase, sem `<queries>`.

### 1.4 Estado de Testes e Builds na Entrada
- 46 arquivos de teste (323 testes unitários debug, `2/2` `:core:database` instrumentados, `23/23` `personalDebug`, `23/23` `storeNeutralDebug`).
- Últimos builds `personalDebug` e `storeNeutralDebug`: `BUILD SUCCESSFUL`.
- Dispositivos físicos conectados via ADB: `0` (homologação física B.3.3 permanece pendente).

---

## 2. Classificação por Domínio

### 2.1 Já Implementado (Preservar integralmente)
- Motor clínico JVM puro (30 regras, `BigDecimal`, `RULE-GATE-001 / ONCOLOGY_BLOCKED`, `TemporalFollowUpGuidance`).
- Isolamento físico do flavor `storeNeutral` (`STORE_NEUTRAL_DEX_HITS=0`).
- Room v4 (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`) e `VaultBackupBundle` schema v3.
- Segurança: SQLCipher, Tink, BiometricPrompt + `SessionLockManager`, `FLAG_SECURE`, Dual-Wrap `vault_header.json`.
- Google Identity (`play-services-auth:21.3.0`) + `AuthorizationClient` (`drive.appdata`), renovação sob demanda, tratamento `401`/`403`, desconexão local.
- Agenda Opt-In (`T18`–`T21`), notificações neutras zero-PHI, `VersionVector` (`G1`–`G5`, `localInstallationDeviceId`), `USER-INDICATOR-001`.
- Design System Stitch v1 (Claro/Escuro/Sistema, zero botões destrutivos vermelhos) e i18n PT-BR/EN.

### 2.2 Parcialmente Implementado
- **Google Identity / OAuth de produção:** implementação funcional existe em `MainActivity.kt`, `SyncModels.kt`, `DriveAppDataClient.kt`, `DriveSyncOrchestrator.kt` e `DriveSyncWorker.kt`. Falta: documentação operacional completa para produção (`personal` e `storeNeutral`), cobertura de testes de ciclo OAuth/desconexão/preservação de `localInstallationDeviceId` e validação externa no Google Cloud Console.
- **Tela `T17` (`T17AboutTransparencyScreen`):** já existe em `ExportAndSettingsScreens.kt:1582-1694` com rota `Routes.T17_ABOUT_TRANSPARENCY = "about/transparency"`. Faltam: identificação de autor/desenvolvedor, licença PolyForm, licença comercial, contato comercial, licenças de terceiros, texto atualizado de Analytics opt-in e links externos seguros quando definitivos.

### 2.3 Não Implementado
- **Git / GitHub:** não há `.git`, branches, commits, tags, remotes, `README.md`, `README.en.md`, `LICENSE`, `NOTICE` ou `COMMERCIAL-LICENSE.md`.
- **Firebase Analytics opt-in:** zero dependências, zero controle de consentimento, zero fachada `AnalyticsTracker` com whitelist.
- **Documentação de pagamento manual (49 USDC / Arbitrum One):** inexistente.

### 2.4 Configuração Externa Pendente
- **Google Cloud Console:** OAuth 2.0 Android Client IDs para `com.prostatetracker.app.personal` e `com.prostatetracker.app.neutral` com SHA-1/SHA-256 de debug e release; publicação da tela de consentimento OAuth fora do modo *Testing*.
- **Firebase Console:** geração de `google-services.json` real (privado, fora do Git) para os dois `applicationId`.
- **GitHub:** criação do repositório remoto público `prostate-tracker` e autorização explícita antes de qualquer `git push`.
- **Decisões contratuais comerciais:** cláusulas pendentes da licença comercial (individual vs. empresarial, nº de instalações, prazo, atualizações, suporte, redistribuição, obras derivadas, transferência, reembolso).
- **Dispositivos físicos Android:** homologação física B.3.3.

---

## 3. Varredura de Arquivos Temporários, Locais e Sensíveis

| Categoria | Achado | Ação prevista na Onda 1 |
| :--- | :--- | :--- |
| Artefatos de build/IDE | `.gradle/`, `build/`, `**/build/`, `.idea/`, `.kotlin/`, `.tmp/`, `local.properties` | Garantir `.kotlin/` no `.gitignore`; nunca versionar artefatos ou `local.properties`. |
| Credenciais/Segredos | Nenhum `google-services.json`, `.env`, `*.jks`, `*.keystore`, `credentials.json`, `token.json` ou chave privada encontrado. | Manter regras de bloqueio no `.gitignore` e rodar secret scan completo antes do commit inicial. |
| E-mail pessoal não comercial | `0` ocorrências do e-mail pessoal vedado pelo proprietário. | Garantir uso exclusivo de `jovemalgoritmo@gmail.com`. |
| Pastas `.agents/` e `assets/` | `.agents/` contém regras internas de agentes; `assets/` contém protótipos Stitch (incluindo e-mail fictício `carlos.mendes@gmail.com` nos HTMLs de referência). | Revisar individualmente na Onda 1 e documentar claramente a política de versionamento no `.gitignore` sem excluir arquivos locais de trabalho. |

---

## 4. Riscos de Regressão e Arquivos Protegidos

### 4.1 Principais Riscos
1. **Build sem `google-services.json`:** o plugin `com.google.gms.google-services` falha o build se aplicado incondicionalmente sem o arquivo. **Mitigação:** aplicar o plugin apenas quando `app/google-services.json` existir, mantendo compilação 100% funcional para clones públicos e ambos os flavors.
2. **Coleta automática e `AD_ID` no Firebase Analytics:** SDK coleta por padrão e injeta `AD_ID`. **Mitigação:** `firebase_analytics_collection_enabled = false`, `google_analytics_adid_collection_enabled = false`, `google_analytics_default_allow_ad_personalization_signals = false` e `<uses-permission android:name="com.google.android.gms.permission.AD_ID" tools:node="remove" />` no `AndroidManifest.xml`, além de `setAnalyticsCollectionEnabled(false)` no bootstrap e whitelist fechada.
3. **Isolamento `storeNeutral`:** qualquer dependência nova não pode puxar `:core:clinical-engine` (`STORE_NEUTRAL_DEX_HITS=0`).
4. **Identidade causal `localInstallationDeviceId`:** login/desconexão Google ou toggle de Analytics nunca podem alterar `localInstallationDeviceId`.
5. **Restrição LGPD/GDPR:** `docs/compliance/lgpd.md` e documentos equivalentes **não** serão alterados.

### 4.2 Arquivos que NÃO Devem Ser Alterados
- Todo `:core:model`, `:core:guidelines`, `:core:clinical-engine`.
- `:core:database` (entidades, DAOs, migrações `1..4` e schemas `1.json`–`4.json`).
- `VaultCryptoEngine.kt`, `KeystoreManager.kt`, `VersionVector.kt`, `SyncConflictResolver.kt`.
- `docs/compliance/lgpd.md` (excluído pelo proprietário).
- `versionCode = 1` e `versionName = "1.0.0-v1"` em `app/build.gradle.kts`.
- Botões destrutivos (proibido estilo vermelho).

---

## 5. Matriz de Alterações Previstas

| Onda | Arquivos previstos para criação | Arquivos previstos para modificação |
| :--- | :--- | :--- |
| **Onda 0** | `docs/continuity/auditoria-estado-inicial.md` | Nenhum |
| **Onda 1** | `LICENSE`, `NOTICE`, `COMMERCIAL-LICENSE.md`, `README.md`, `README.en.md` | `.gitignore` (adição de `.kotlin/` e proteções de pastas locais internas, sem excluir arquivos) |
| **Onda 2** | `docs/continuity/oauth-producao.md`, testes unitários OAuth/desconexão | Nenhum arquivo funcional de OAuth se já íntegro (ou ajuste cirúrgico apenas se defeito comprovado) |
| **Onda 3** | `app/.../analytics/AnalyticsTracker.kt`, `docs/continuity/firebase-analytics-opt-in.md`, testes unitários de Analytics | `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `AppPreferences.kt` / `SecurePreferencesStore.kt`, `MainViewModel.kt`, `ProstateTrackerRoot.kt`, `ExportAndSettingsScreens.kt` (toggle em `T15`), `strings.xml` (PT-BR/EN) |
| **Onda 4** | `docs/continuity/pagamento-licenca-comercial-usdc.md` | Nenhum |
| **Onda 5** | Nenhum (evolução da `T17` existente) | `ExportAndSettingsScreens.kt` (`T17AboutTransparencyScreen`), `strings.xml` (PT-BR/EN) |
| **Onda 6** | Nenhum duplicado | `docs/README.md`, `docs/design/inventario-telas.md`, `docs/project/roadmap.md`, `D:\dev\projetos\devlog.md` |
| **Onda 7** | `docs/continuity/auditoria-independente-continuidade.md`, `docs/continuity/relatorio-final-continuidade.md` | Nenhum (exceto correção cirúrgica se auditoria apontar defeito) |
