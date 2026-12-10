# Prostate Tracker — Firebase Analytics com Opt-In

**Decisão do proprietário:** Firebase Analytics habilitado **exclusivamente mediante opt-in explícito**, iniciando **desativado por padrão**, sem Firebase Authentication, sem `User ID`, sem `AD_ID` e sem coleta de qualquer dado clínico ou identificador Google.

---

## 1. Garantias de Inicialização e Desativação por Padrão

1. **AndroidManifest (`app/src/main/AndroidManifest.xml`):**
   - `firebase_analytics_collection_enabled = false`
   - `google_analytics_adid_collection_enabled = false`
   - `google_analytics_default_allow_ad_personalization_signals = false`
   - `google_analytics_default_allow_ad_storage = false`
   - `google_analytics_default_allow_ad_user_data = false`
   - `google_analytics_default_allow_analytics_storage = false`
   - `<uses-permission android:name="com.google.android.gms.permission.AD_ID" tools:node="remove" />`
2. **Bootstrap (`ProstateTrackerApp.onCreate`):** chama `analyticsTracker.applyOptInState(false)` antes da abertura de qualquer tela.
3. **Preferência cifrada (`AppPreferences.analyticsOptInEnabled`):** inicia em `false` (`DEFAULT_ANALYTICS_OPT_IN_ENABLED = false`), persistida localmente em Jetpack DataStore + Google Tink AEAD.
4. **Controle em Ajustes (`T15SettingsScreen`):** o usuário decide voluntariamente ativar ou revogar o compartilhamento de estatísticas anônimas de uso.
5. **Revogação:** ao desativar, o `FirebaseAnalyticsBackend` aplica `ConsentStatus.DENIED`, chama `setAnalyticsCollectionEnabled(false)` e executa `resetAnalyticsData()`, impedindo qualquer envio posterior.

---

## 2. Integração Condicional no Gradle (Build Sem Credenciais Privadas)

- Em `app/build.gradle.kts`, o plugin `com.google.gms.google-services` é aplicado **condicionalmente** apenas se `google-services.json` existir em `app/`, `app/src/personal/` ou `app/src/storeNeutral/`.
- Em clones públicos sem `google-services.json`, ambos os flavors (`personalDebug` e `storeNeutralDebug`) compilam normalmente e `FirebaseAnalyticsBackend` atua em modo no-op seguro (`FirebaseApp.getApps(context).isEmpty()`).
- Quando configurado localmente pelo proprietário, `google-services.json` permanece ignorado pelo `.gitignore` e deve conter ambos os pacotes (`com.prostatetracker.app.personal` e `com.prostatetracker.app.neutral`).

---

## 3. Política de Eventos e Parâmetros

### 3.1 Eventos Automáticos do SDK
- **Com opt-in desativado (padrão):** **nenhum** evento automático ou personalizado é coletado ou enviado (bloqueado por Manifest + `ConsentStatus.DENIED` + `setAnalyticsCollectionEnabled(false)`).
- **Com opt-in ativado:** eventos agregados padrão do ciclo de vida do SDK (`first_open`, `session_start`, `screen_view` genérico) sem `AD_ID`, sem `User ID` e sem sinais de publicidade.

### 3.2 Eventos Personalizados Permitidos (Whitelist Fechada — `AllowedAnalyticsEvent`)
| Evento | Parâmetros permitidos | Conteúdo |
| :--- | :--- | :--- |
| `pt_screen_open` | `screen_key` (`summary`, `history`, `agenda`, `settings`, `about`, `export`, `references`, `factors_guide`), `flavor` (`personal` \| `store_neutral`) | Abertura de tela genérica |
| `pt_theme_changed` | `theme_mode` (`system` \| `light` \| `dark`), `flavor` | Alteração de aparência |
| `pt_language_changed` | `language` (`pt_br` \| `en`), `flavor` | Alteração de idioma |
| `pt_export_pdf` | `flavor` | Disparo de exportação PDF (sem conteúdo ou resultado) |

### 3.3 Dados Estritamente Proibidos (Nunca Coletados)
- Valores de PSA, frações livre/total, densidade, velocidade, PI-RADS, volume prostático ou resultados de exames.
- Histórico clínico, diagnósticos, status `ONCOLOGY_BLOCKED`, sintomas, uso de 5-ARI, idade ou perfil clínico.
- Limiar ou acionamentos do Indicador Pessoal (`USER-INDICATOR-001`).
- Conteúdo da Agenda (datas, títulos, notas ou motivos clínicos).
- Nome, e-mail, token ou qualquer identificador da conta Google, ou `localInstallationDeviceId`.
- Texto livre digitado pelo usuário, conteúdo de backups ou metadados de sincronização.
