# Prostate Tracker — Google Identity e Configuração OAuth de Produção

**Escopo:** Preparação operacional e técnica para Google Identity / Google Drive (`appDataFolder`) em produção, preservando integralmente a implementação existente (`play-services-auth:21.3.0`).

> **Decisão arquitetural preservada:** Firebase Authentication **NÃO** é utilizado. A autorização do Google Drive permanece exclusivamente sobre Google Identity (`Identity.getAuthorizationClient`) com o escopo mínimo necessário.

---

## 1. O Que Já Está Implementado e Preservado no Código

- **SDK:** `com.google.android.gms:play-services-auth:21.3.0` (`app/build.gradle.kts`, `core/sync/build.gradle.kts`).
  - *Nota sobre `androidx.credentials`:* declarado no `gradle/libs.versions.toml`, porém não utilizado em nenhum módulo; mantido sem uso para não introduzir segunda camada de autenticação.
- **Escopo único:** `https://www.googleapis.com/auth/drive.appdata` (`SyncModels.kt`). Nenhum acesso ao Drive completo é solicitado.
- **Espaço REST:** `spaces=appDataFolder` (`DriveAppDataClient.kt`).
- **Autorização interativa:** `MainActivity.launchGoogleDriveAuthorization()` via `AuthorizationClient.authorize(...)` + `StartIntentSenderForResult`.
- **Renovação silenciosa sob demanda:** `GoogleDriveAuthorizationBridge` consulta o `accessToken` sob demanda sem gravar tokens em disco.
- **Tratamento de expiração/revogação (HTTP 401/403):** `DriveAppDataClient` lança `DriveAuthRevokedException` → `DriveSyncOrchestrator` retorna `SyncResult.AuthRequired` → `DriveSyncWorker` grava `SyncStatus.ERROR_AUTH_REQUIRED` sem corromper dados locais.
- **Desconexão local:** `MainViewModel.disconnectGoogleAccount()` cancela os 3 WorkManagers (`MANUAL`, `REACTIVE`, `PERIODIC`), limpa `inMemorySyncKeySession`, grava `SyncStatus.DISABLED` e limpa `googleAccountEmail`/`syncEnabled`, **preservando intacto `localInstallationDeviceId`** (causalidade do `VersionVector`).
- **Zero segredos no APK/Git:** nenhum `client_secret`, nenhum OAuth Client ID hardcoded e nenhum token persistido em arquivo.

---

## 2. Configuração Obrigatória no Google Cloud Console (Externa)

> **Status atual:** **CONFIGURAÇÃO EXTERNA PENDENTE.** O OAuth de produção **não** pode ser declarado concluído enquanto os passos abaixo não forem executados no Google Cloud Console e validados com contas externas à lista de testadores.

### 2.1 Projeto e API
1. Selecionar o projeto oficial do **Prostate Tracker** no Google Cloud Console.
2. Em **APIs e Serviços → Biblioteca**, confirmar que a **Google Drive API** está ativada.

### 2.2 Tela de Consentimento OAuth (OAuth Consent Screen)
1. Tipo de usuário: **Externo** (para permitir uso por contas Google além da organização).
2. Preencher nome do app (*Prostate Tracker*), e-mail de suporte (`jovemalgoritmo@gmail.com`), domínio autorizado e links oficiais de política de privacidade / termos quando publicados.
3. Adicionar exclusivamente o escopo:
   - `https://www.googleapis.com/auth/drive.appdata` (escopo não sensível/restrito de dados ocultos do app).
4. **Publicação:** enquanto o app permanecer em modo **Testing**, apenas contas cadastradas manualmente em *Test users* conseguirão autorizar. Para produção, clicar em **Publicar aplicativo** (*Publish App*) e concluir eventual revisão solicitada pelo Google.

### 2.3 Clientes OAuth 2.0 (Android) — Dois `applicationId`
Criar clientes **Android** separados (nunca usar Client Secret no APK):

| Flavor | `applicationId` | Ambiente | SHA-1 / SHA-256 |
| :--- | :--- | :--- | :--- |
| `personal` | `com.prostatetracker.app.personal` | Debug local | SHA-1 e SHA-256 do `debug.keystore` local (ver comando abaixo) |
| `personal` | `com.prostatetracker.app.personal` | Release | **Pendente:** extrair do `release.keystore` / Google Play App Signing |
| `storeNeutral` | `com.prostatetracker.app.neutral` | Debug local | SHA-1 e SHA-256 do `debug.keystore` local |
| `storeNeutral` | `com.prostatetracker.app.neutral` | Release | **Pendente:** extrair do `release.keystore` / Google Play App Signing |

Comando para consultar SHA-1 e SHA-256 de qualquer keystore sem expor a chave privada:
```powershell
keytool -list -v -keystore "<caminho-do-keystore>" -alias "<alias>"
```
*(No ambiente local de desenvolvimento atual, o `debug.keystore` padrão apresenta `SHA-1: 33:F9:43:BF:DB:7B:8F:30:0C:A1:24:57:B3:57:41:4C:9E:F4:79:BC` e `SHA-256: 6A:A9:33:ED:AB:D3:04:16:2E:8E:24:E2:20:3C:57:C8:B2:0C:24:30:7F:04:3E:C9:58:02:5C:A0:24:BE:6A:4E`. Fingerprints de release não devem ser inventados e só devem ser registrados após geração segura da chave de assinatura de release.)*

---

## 3. Comportamento de Ciclo de Vida, Biometria e Revogação

- **Bloqueio biométrico (`SessionLockManager`):** ao abrir o consentimento do Google Play Services via `StartIntentSenderForResult`, a `MainActivity` entra em pausa temporária. Caso o timeout configurado de biometria expire durante o consentimento interativo, o retorno solicita reautenticação biométrica antes de expor a UI — comportamento seguro (fail-closed) que não perde o callback do `ActivityResult`. Em validações reais com timeout imediato, confirmar que o usuário consegue concluir o desbloqueio e que o estado de sincronização reflete a conta conectada.
- **Revogação remota:** a desconexão dentro do app limpa imediatamente o estado local e cancela os workers. Caso o usuário deseje revogar também a permissão na conta Google, pode fazê-lo em *Conta Google → Segurança → Apps de terceiros com acesso* — na próxima tentativa, a Drive API retorna `401/403` e o app transita com segurança para `ERROR_AUTH_REQUIRED`.

---

## 4. Separação: Testes Automatizados vs. Validação Externa Real

### Coberto por Testes Automatizados (`MockWebServer` / JVM)
- Escopo restrito a `drive.appdata` e requisições apenas em `spaces=appDataFolder`.
- Respostas HTTP `401` e `403` retornando `SyncResult.AuthRequired` sem perda ou corrupção de dados locais.
- Retomada bem-sucedida após renovação do token (`Bearer`).
- Recuperação de cofre Dual-Wrap (`DualWrapVaultRecoveryTest`).
- Preservação de `localInstallationDeviceId` após desconexão/reconexão.

### Pendente de Validação Externa Real (Dispositivos + Google Cloud)
1. Autorização inicial em `personal` e `storeNeutral` com conta Google **fora** da lista de testadores após publicação da tela de consentimento.
2. Renovação silenciosa após expiração real do token (> 1 hora).
3. Revogação na Conta Google seguida de tentativa de sync confirmando transição limpa para `ERROR_AUTH_REQUIRED` e reconexão bem-sucedida.
4. Validação do fluxo completo com biometria habilitada e timeout curto.
