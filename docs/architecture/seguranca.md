# Arquitetura Técnica de Segurança Android — Prostate Tracker

**Data de referência:** 05/12/2026  
**Plataforma:** Android nativo (Kotlin + Jetpack Compose) — **`minSdk = 30` (Android 11)** (fixado conforme `ADR-008` e `arquitetura-android.md`) para suporte nativo uniforme a `setUserAuthenticationParameters` com `AUTH_BIOMETRIC_STRONG | AUTH_DEVICE_CREDENTIAL` e `CryptoObject`.  
**Princípio fundamental:** *Local-First, Zero-Knowledge Cloud, Defense in Depth*. Nenhum dado clínico trafega em texto claro fora da memória volátil do dispositivo desbloqueado pelo titular.

---

## 1. Modelo de Ameaças (STRIDE Resumido)

| Ameaça (STRIDE) | Vetor no Prostate Tracker | Controle Arquitetural Primário |
| :--- | :--- | :--- |
| **Spoofing** (Falsificação de identidade) | Terceiro acessa o celular desbloqueado ou tenta burlar biometria fraca (Class 2). | `BiometricPrompt` exigindo `BIOMETRIC_STRONG` (Class 3) vinculado a `CryptoObject` no Android Keystore; fallback controlado via `DEVICE_CREDENTIAL`. |
| **Tampering** (Adulteração) | Modificação maliciosa do banco local ou de blobs sincronizados no Google Drive (`appDataFolder`) / ataque de replay ou substituição de arquivo. | SQLCipher com HMAC-SHA512 por página; E2EE no Drive usando **AES-256-GCM** (cifragem autenticada) com AAD vinculando `format_version || profile_uuid || key_version || upload_timestamp || file_role`. |
| **Repudiation** (Repúdio) | Usuário/auditoria questiona quando um exame foi alterado ou quando consentimentos foram aceitos. | Trilha local de metadados imutáveis (`createdAt`, `updatedAt`, versão de termo/consentimento aceito com timestamp). |
| **Information Disclosure** (Vazamento de dados) | Extração do SQLite via root/ADB, Auto Backup do Android, screenshots, miniatura do Recents, logs (`Logcat`), conta Google invadida ou arquivo PDF exportado esquecido em cache. | SQLCipher 256-bit + Keystore/StrongBox; Proto DataStore + Tink; `FLAG_SECURE`; `allowBackup="false"` + `dataExtractionRules`; E2EE no Drive; R8 stripping de logs; `FileProvider` + limpeza de cache + aviso de exportação consciente. |
| **Denial of Service** (Indisponibilidade / Lockout) | Loop infinito de `BiometricPrompt`; perda da chave de banco após troca de biometria; esquecimento da passphrase do Drive. | Máquina de estados finita do `BiometricPrompt`; estratégia de recuperação de chave (`KeyPermanentlyInvalidatedException`); Dual-Wrap (Passphrase + Recovery Key de 256 bits) no Drive. |
| **Elevation of Privilege** (Escalação de privilégio) | Dependência de terceiros ou componente exportado acessa dados do app ou solicita permissões indevidas. | Todos os `Activity`/`Service`/`ContentProvider` com `android:exported="false"` (exceto launcher); `FileProvider` restrito a diretório dedicado; zero SDKs de analytics/ads; escopo OAuth mínimo (`drive.appdata`). |

---

## 2. Armazenamento Local Criptografado

### 2.1. Decisões de Stack (Atualizado 2026)
- **Banco de Dados Relacional:** **Room** sobre **SQLCipher for Android (`net.zetetic:sqlcipher-android`)** — utilizando o artefato oficial atual (não o legado descontinuado `android-database-sqlcipher`).
- **Preferências, Metadados de Segurança e Flags:** **Jetpack Proto DataStore + Google Tink** (`com.google.crypto.tink:tink-android`, AEAD `AES256_GCM`).
  - **Proibição explícita:** **NÃO usar `EncryptedSharedPreferences` nem `EncryptedFile`** (`androidx.security:security-crypto`), oficialmente descontinuados pelo Google devido a corrupção de keysets em OEMs, I/O síncrono na main thread e falta de segurança multiprocesso.
- **Anexos de Laudos (PDFs/Imagens):** Armazenados no diretório interno privado (`context.filesDir/vault_attachments/`) cifrados em streaming via **Google Tink `StreamingAead` (`AES256_GCM_HKDF_4KB`)**, nunca em armazenamento externo compartilhado.

### 2.2. Hierarquia de Chaves Local (Envelope Encryption Local)
O SQLCipher exige material de chave em memória para abrir o banco. Para evitar derivação lenta repetida e proteger a chave em repouso:

1. **DB_DEK (Database Data Encryption Key):** 32 bytes (256 bits) gerados por `SecureRandom` na primeira inicialização.
   - Passada ao SQLCipher como chave hexadecimal bruta (`x'<64-hex-chars>'`), aproveitando entropia total de 256 bits e mantendo SQLCipher 4 defaults (AES-256-CBC + HMAC-SHA512 por página).
   - O `ByteArray` da `DB_DEK` é **zerado da memória** (`fill(0)`) imediatamente após a abertura da instância do banco.
2. **LOCAL_KEK (Key Encryption Key):** Chave simétrica **AES-256-GCM** gerada e mantida exclusivamente dentro do **Android Keystore**:
   - Tentativa prioritária de **StrongBox** (`setIsStrongBoxBacked(true)`). Caso o dispositivo lance `StrongBoxUnavailableException` ou apresente indisponibilidade de hardware, realiza **fallback automático e seguro para TEE** (Trusted Execution Environment).
   - Configurada com `setUserAuthenticationRequired(true)` (ver Seção 3.2 para integração com `BiometricPrompt` e tratamento de `KeyPermanentlyInvalidatedException`).
3. **Armazenamento da `DB_DEK` cifrada:** A `DB_DEK` cifrada pela `LOCAL_KEK` (junto com seu IV de 12 bytes gerado pelo Keystore) é persistida no Proto DataStore. O banco SQLCipher **só pode ser aberto** após a `LOCAL_KEK` decifrar a `DB_DEK` mediante autenticação do usuário.

---

## 3. Autenticação Biométrica (`BiometricPrompt`) e Proteção de Interface

### 3.1. Princípios Invioláveis
- O aplicativo **nunca** acessa, coleta ou armazena templates biométricos.
- Toda autenticação biométrica de desbloqueio do cofre deve ser **criptograficamente vinculada** via `BiometricPrompt.CryptoObject(cipher)` inicializado com a `LOCAL_KEK` do Android Keystore (impedindo bypass por instrumentação/Frida de callbacks puramente booleanos).
- **Garantia de API Android (`minSdk = 30` — `BIOMETRIC_STRONG` + `DEVICE_CREDENTIAL`):**
  - Com **`minSdk = 30` (Android 11)** fixado pela `ADR-008`, `setUserAuthenticationParameters(0, AUTH_BIOMETRIC_STRONG or AUTH_DEVICE_CREDENTIAL)` permite usar `CryptoObject` tanto com biometria Classe 3 quanto com fallback de PIN/Padrão/Senha do dispositivo de forma nativa e uniforme, eliminando completamente workarounds frágeis da API 29.

### 3.2. Tratamento de `KeyPermanentlyInvalidatedException` (Trade-off Crítico)
Se a `LOCAL_KEK` for criada com `setInvalidatedByBiometricEnrollment(true)`, **qualquer nova impressão digital cadastrada pelo usuário no Android destruirá permanentemente a `LOCAL_KEK`**, tornando o banco local irrecuperável caso o usuário não tenha backup E2EE no Drive!
- **Política recomendada para o Prostate Tracker (priorizando segurança + continuidade de dados de saúde):**
  1. Configurar `setInvalidatedByBiometricEnrollment(false)` na `LOCAL_KEK` (mantendo `setUserAuthenticationRequired(true)`), **OU** se `true` for desejado em modo de alta segurança, exigir que o backup E2EE esteja ativo e restaurar a `DB_DEK` via Passphrase/Recovery Key.
  2. Se o usuário remover completamente o bloqueio de tela do Android (o que invalida chaves `userAuthenticationRequired` no nível do SO), o app detecta `KeyPermanentlyInvalidatedException`, entra no estado `RECOVERY_REQUIRED` e guia o usuário para restaurar via Passphrase/Recovery Key (se sync ativo) ou reconfigurar o cofre com aviso claro — **nunca** apagando o banco silenciosamente.

### 3.3. Máquina de Estados do `BiometricPrompt` (Anti-Loop e Ciclo de Vida)

A máquina de estados reside em um controlador de sessão (`SessionLockManager` escopo de processo/application + `ProcessLifecycleOwner`), jamais acoplada diretamente ao `onResume` sem guarda de estado.

```mermaid
stateDiagram-v2
    [*] --> LOCKED: App cold start (cofre existente)
    LOCKED --> AUTHENTICATING: Ação explícita "Desbloquear"\nou 1º foreground automático
    AUTHENTICATING --> UNLOCKED: onAuthenticationSucceeded\n(CryptoObject decifra DB_DEK)
    AUTHENTICATING --> LOCKED: Cancelamento pelo usuário /\nErro recuperável / Lockout\n(NÃO re-disparar em loop)
    AUTHENTICATING --> RECOVERY_REQUIRED: KeyPermanentlyInvalidatedException
    UNLOCKED --> BACKGROUND_GRACE: ProcessLifecycle ON_STOP\n(grava elapsedRealtime())
    BACKGROUND_GRACE --> UNLOCKED: ProcessLifecycle ON_START\n(delta < lockTimeoutMs)
    BACKGROUND_GRACE --> LOCKED: ProcessLifecycle ON_START\n(delta >= lockTimeoutMs)\nFecha Room + limpa DB_DEK
    UNLOCKED --> LOCKED: Botão manual "Bloquear agora"
    RECOVERY_REQUIRED --> UNLOCKED: Restauração via Passphrase /\nRecovery Key
    RECOVERY_REQUIRED --> WIPED: Usuário escolhe redefinir cofre
```

**Regras anti-bug obrigatórias:**
1. **Guarda contra prompts sobrepostos:** Se o estado já for `AUTHENTICATING` (ex.: rotação de tela, troca de configuração ou evento duplicado de ciclo de vida), uma nova chamada de `authenticate()` é ignorada.
2. **Prevenção de loop infinito:** Se o usuário tocar em "Cancelar", pressionar Voltar ou atingir `ERROR_LOCKOUT`, o estado retorna para `LOCKED` com uma flag `autoPromptConsumed = true`. O app exibe uma tela neutra de bloqueio (sem dados clínicos) com botão manual **"Desbloquear"**. O prompt **não** reabre sozinho ao retornar ao `onResume`.
3. **Relógio Monotônico para Lock Timeout:** O tempo em background é medido exclusivamente com `SystemClock.elapsedRealtime()` (e **nunca** `System.currentTimeMillis()`), impedindo que o relógio do sistema seja atrasado para burlar o bloqueio.
   - Opções configuráveis de timeout: **Imediato (0s)**, **1 minuto (padrão recomendado)**, **5 minutos**.
4. **Proteção de Tela (`FLAG_SECURE`):** Todas as `Activity` e janelas/diálogos que exibem dados clínicos aplicam `WindowManager.LayoutParams.FLAG_SECURE` no `onCreate`, bloqueando capturas de tela, gravação de tela e ocultando o conteúdo na visão de apps recentes (*Recents/Overview*). Na transição para `ON_STOP`, a UI também oculta imediatamente a árvore sensível sob uma camada opaca de proteção.

---

## 4. Sincronização E2EE com Google Drive (`appDataFolder`)

### 4.1. Autenticação e Escopo Mínimo
- Integração via **Google Identity Services** (`AuthorizationClient` / Credential Manager) solicitando exclusivamente o escopo restrito:
  - `https://www.googleapis.com/auth/drive.appdata`
- O app **não** solicita acesso a arquivos visíveis do Drive do usuário. Os arquivos armazenados em `appDataFolder` são ocultos da interface padrão do Drive e acessíveis apenas ao próprio aplicativo autenticado pela conta do usuário.
- Sincronização é **100% opt-in** (desabilitada por padrão).

### 4.2. Arquitetura de Criptografia Client-Side (Envelope Encryption + Dual-Wrap)

Antes de qualquer byte ser enviado à Google Drive API, toda a cifragem ocorre localmente no dispositivo:

1. **Chave Mestra de Sincronização (`SYNC_DEK`):** Chave simétrica aleatória de **256 bits** (`SecureRandom`), usada exclusivamente para cifrar os payloads do Drive.
2. **Cifragem do Payload (Blob E2EE):**
   - Serialização canônica (JSON/Protobuf) + compressão opcional (cuidado: comprimir apenas payload homogêneo sem segredos misturados de terceiros; como é usuário único sem atacante injetando texto claro escolhido, compressão GZIP antes de cifrar é aceitável, ou omitir compressão se o volume de exames PSA for pequeno — alguns KB — privilegiando simplicidade e zero risco de side-channel).
   - Cifragem com **AES-256-GCM** usando `SYNC_DEK`, nonce/IV aleatório de **96 bits** único por upload e **AAD (Additional Authenticated Data)** contendo: `format_version || profile_uuid || key_version || upload_timestamp || file_role` (alinhado 100% a `sincronizacao-google.md`, impedindo ataques de substituição de arquivo ou downgrade de versão).
3. **Key Wrapping Duplo (Dual-Wrap) no Manifesto do Cofre (`vault_header.json` no `appDataFolder`):**
   - **Via 1 — Passphrase do Usuário:**
     - Usuário cria uma Passphrase de Sincronização (mínimo recomendado: 12 caracteres ou frase de 4+ palavras).
     - Derivação de `KEK_PASSPHRASE` (256 bits) via **Argon2id** (preferencial, parâmetros alinhados ao OWASP para mobile: ex.: `memory = 64 MiB` — ou `32 MiB` validado em dispositivos de entrada, `iterations = 3`, `parallelism = 1`, `salt = 16 bytes aleatórios`).
     - Fallback caso biblioteca Argon2id nativa não seja incluída: **PBKDF2-HMAC-SHA256** com no mínimo **600.000 iterações** (OWASP) e salt aleatório de 16 bytes.
     - `wrapped_dek_passphrase = AES-256-GCM(KEK_PASSPHRASE, SYNC_DEK, AAD="passphrase_wrap")`.
   - **Via 2 — Chave de Recuperação (`RECOVERY_KEY`):**
     - Gerada automaticamente pelo app com **256 bits de entropia** (`SecureRandom`), exibida **uma única vez** ao usuário em formato legível com checksum (ex.: 24 palavras BIP-39 ou 8 grupos Base32) para anotação física offline (papel guardado junto a documentos médicos).
     - Derivação via HKDF-SHA256 para `KEK_RECOVERY`.
     - `wrapped_dek_recovery = AES-256-GCM(KEK_RECOVERY, SYNC_DEK, AAD="recovery_wrap")`.

### 4.3. Matriz de Cenários de Recuperação vs. Perda de Chave

| Cenário | Resultado | Fluxo Técnico |
| :--- | :--- | :--- |
| **1. Troca/perda do celular; usuário lembra a Passphrase** | **Recuperação total** | Login Google -> baixa `vault_header.json` + blobs -> deriva `KEK_PASSPHRASE` -> decifra `SYNC_DEK` -> restaura banco SQLCipher local. |
| **2. Usuário esqueceu a Passphrase, mas ainda tem o celular original desbloqueado** | **Recuperação total + rotação** | App já detém `SYNC_DEK` (ou gera nova) localmente após `BiometricPrompt` -> usuário define nova Passphrase -> re-executa *wrap* da `SYNC_DEK` e atualiza `vault_header.json` no Drive. |
| **3. Troca/perda do celular E esqueceu a Passphrase, mas guardou a Recovery Key** | **Recuperação total** | Login Google -> usuário digita a `RECOVERY_KEY` -> deriva `KEK_RECOVERY` -> decifra `SYNC_DEK` -> restaura dados e solicita definição de nova Passphrase. |
| **4. Perdeu celular + esqueceu Passphrase + perdeu Recovery Key** | **Perda irrecuperável dos dados na nuvem** | **Invariante Zero-Knowledge:** nem o desenvolvedor nem o Google podem decifrar os blobs. O usuário só poderá apagar o cofre remoto corrompido/inacessível e iniciar um novo backup. Este risco deve ser aceito via checkbox explícito no opt-in de sincronização. |

---

## 5. Sanitização do Sistema, Backups Nativos, Logs e Exportações

### 5.1. Bloqueio de Backups Automáticos e Extração do Android
Para impedir que o Android copie o banco SQLCipher, DataStore ou anexos para o Google Auto Backup (fora do controle E2EE do app) ou via cabo USB (*device-to-device transfer*):
- `AndroidManifest.xml`:
  - `android:allowBackup="false"`
  - `android:fullBackupContent="false"` (compatibilidade API <= 30)
  - `android:dataExtractionRules="@xml/data_extraction_rules"` (API 31+) excluindo explicitamente `<exclude domain="root" path="." />` tanto em `<cloud-backup>` quanto em `<device-transfer>`.

### 5.2. Sanitização de Logs, Memória e Área de Transferência
- **Zero PHI/PII em Logs:** Proibido logar objetos de domínio clínico, valores de PSA, datas de exames, nomes ou e-mails em qualquer nível de log.
- **R8 / ProGuard (Build de Release):** Regras `-assumenosideeffects` removendo chamadas `android.util.Log.v`, `Log.d` e `Log.i` no binário de produção; sobrescrever `toString()` nas entidades clínicas para retornar apenas identificadores opacos (ex.: `PsaRecord(id=***)`), evitando vazamento em stack traces.
- **Limpeza de Memória:** Passphrases e chaves brutas manipuladas como `CharArray`/`ByteArray` (evitando `String` imutável no heap) com chamada obrigatória a `.fill(0)` em bloco `finally`.
- **Área de Transferência (Clipboard):** Não copiar valores clínicos para o clipboard. Caso o usuário copie a `RECOVERY_KEY`, marcar obrigatoriamente `ClipDescription.EXTRA_IS_SENSITIVE = true` (API 33+) para ocultar o conteúdo na pré-visualização visual do Android e alertar para limpar após o uso.

### 5.3. Proteção contra Vazamento em Relatórios Exportados (PDF / CSV / JSON)
A exportação para levar ao urologista é o ponto natural de saída do perímetro criptografado. Controles obrigatórios:
1. **Diálogo de Exportação Consciente:** Antes de gerar o arquivo, exibir aviso objetivo de que o arquivo exportado sairá da criptografia do aplicativo e ficará sujeito à segurança do destino escolhido (WhatsApp, e-mail, armazenamento do aparelho).
2. **Geração em Cache Privado Temporário:** Gerar o PDF/CSV exclusivamente em `context.cacheDir/exports/` (nunca gravar diretamente em `Downloads/` sem ação explícita via SAF `ACTION_CREATE_DOCUMENT`).
3. **Compartilhamento Restrito:** Usar `FileProvider` com `FLAG_GRANT_READ_URI_PERMISSION` de curta duração.
4. **Higienização Automática:** Executar limpeza do diretório `cacheDir/exports/` após o retorno do *Share Sheet* e em toda inicialização do aplicativo (garantindo que arquivos temporários não permaneçam indefinidamente no cache).
5. **Trava de Conteúdo Externo / IA:** Nenhuma biblioteca de rede além da Google Identity/Drive API (quando o sync estiver explicitamente ativado) é autorizada a transmitir dados. Não há envio de dados clínicos a APIs externas ou modelos de IA generativa na v1.
