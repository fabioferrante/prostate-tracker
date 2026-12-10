# Arquitetura de Sincronização E2EE com Google Drive — Prostate Tracker

> **Status:** Oficial — Especificação de Sincronização Offline-First (Etapa 1)  
> **Data de referência:** 05/12/2026  
> **Modelo:** *100% Opt-In, 100% Offline-First, Serverless (sem backend próprio), Zero-Knowledge Cloud via Google Drive `appDataFolder`.*  
> **Referências cruzadas:** [seguranca.md](seguranca.md), [modelo-dados.md](modelo-dados.md), [especificacao-ui-ux.md](../design/especificacao-ui-ux.md).

---

## 1. Princípios Fundamentais

1. **Operação Completa sem Nuvem:** O aplicativo funciona indefinidamente 100% offline sem conta Google vinculada. A sincronização é desabilitada por padrão e só é ativada mediante opt-in explícito em **Ajustes (`T15`)** ou **Restauração no Primeiro Acesso (`T05`)**.
2. **Zero Servidor Próprio:** O cliente Android comunica-se diretamente com a **Google Drive REST API v3**. Não existe servidor intermediário, banco em nuvem do desenvolvedor ou serviço de telemetria.
3. **Zero-Knowledge Real:** Todos os registros clínicos e anexos são cifrados localmente com **AES-256-GCM** antes de saírem do dispositivo. Nem o Google nem o desenvolvedor possuem acesso à `SYNC_DEK`, à Passphrase ou à `RECOVERY_KEY`.
4. **Escopo Mínimo e Isolamento:** O aplicativo solicita **exclusivamente** o escopo `https://www.googleapis.com/auth/drive.appdata`, acessando apenas a pasta privada oculta **`appDataFolder`** (invisível na interface padrão do Drive do usuário e inacessível a outros apps). Nomes de arquivos e metadados do Drive jamais contêm PHI/PII.
5. **Proteção contra Perda Clínica:** Conflitos em dados clínicos nunca sofrem sobrescrita silenciosa (*Last-Write-Wins* cego é proibido para exames).

---

## 2. Autenticação, Autorização e Desconexão (Google Identity Services)

### 2.1. Fluxo de Conexão e Escopo Mínimo
Não se utiliza o legado `GoogleSignInClient` (descontinuado). A integração utiliza a stack oficial moderna:
1. **Seleção/Identificação da Conta (quando aplicável):** **Android Credential Manager** (`androidx.credentials`) para selecionar a conta Google do usuário.
2. **Autorização OAuth 2.0 (`drive.appdata`):** **`Identity.getAuthorizationClient(context)`** (`play-services-auth`) com `AuthorizationRequest.Builder().setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.appdata")))`.
   - Caso `hasResolution() == true`, o app lança o `PendingIntent` de consentimento oficial do Google.
   - Em caso de sucesso, obtém-se o `accessToken` de curta duração (mantido apenas em memória durante o ciclo de sync; renovado via `AuthorizationClient` sem armazenar segredos OAuth em texto claro).
3. **Consentimento Zero-Knowledge (Opt-In):** Antes do primeiro upload, o usuário deve:
   - Definir sua **Passphrase de Sincronização** (mín. 12 caracteres / 4+ palavras);
   - Anotar/salvar offline a **`RECOVERY_KEY` de 256 bits** gerada localmente (exibida uma única vez, com confirmação de leitura);
   - Marcar checkbox explícito reconhecendo a invariante Zero-Knowledge (perder celular + Passphrase + Recovery Key torna o cofre remoto irrecuperável).

### 2.2. Revogação, Troca de Conta e Desconexão
- **Revogação Externa (Conta Google / Segurança):** Se a Drive API retornar `401 Unauthorized` ou `403 insufficientPermissions`, o worker **não** entra em loop de retry. Ele transita `sync_metadata.status` para `ERROR_AUTH_REQUIRED`, exibe aviso discreto em `T15` / `T06` e aguarda reautorização explícita do usuário.
- **Desconectar Conta (`T15`):**
  1. Cancela todos os trabalhos agendados no WorkManager (`cancelUniqueWork`).
  2. Revoga o token OAuth local e limpa `SYNC_DEK` em memória / referência de conta em `sync_metadata` (status volta para `DISABLED`).
  3. **Preserva 100% do banco SQLCipher local intacto.**
  4. Oferece opção secundária explícita (com dupla confirmação): *"Também apagar o cofre criptografado no Google Drive"*, que exclui os arquivos em `appDataFolder` antes de revogar o acesso.

---

## 3. Estrutura do Cofre E2EE no `appDataFolder` (Drive REST API v3)

A comunicação usa cliente HTTP leve (**OkHttp / Ktor**) diretamente sobre os endpoints REST v3 (`https://www.googleapis.com/drive/v3/files` e `https://www.googleapis.com/upload/drive/v3/files`), evitando o peso de SDKs legados.

### 3.1. Layout de Arquivos no `appDataFolder` (Nomes 100% Opacos)

| Arquivo no `appDataFolder` | Cifrado? | Conteúdo e Finalidade |
| :--- | :---: | :--- |
| `vault_header.json` | Não (metadado criptográfico público) | Cabeçalho do cofre contendo `format_version`, `key_version`, `profile_uuid`, parâmetros KDF (`Argon2id` ou fallback `PBKDF2-HMAC-SHA256`), `salt` (16 bytes), e o **Dual-Wrap da `SYNC_DEK`**: `wrapped_dek_passphrase` (AES-256-GCM com `KEK_PASSPHRASE`, AAD=`"passphrase_wrap"`) e `wrapped_dek_recovery` (AES-256-GCM com `KEK_RECOVERY`, AAD=`"recovery_wrap"`). Conforme [seguranca.md](seguranca.md). |
| `sync_manifest.json.enc` | **Sim (AES-256-GCM)** | Manifesto central cifrado com `SYNC_DEK`. Contém: `schema_version`, `manifest_revision`, `base_snapshot_file_id`, `base_snapshot_sha256`, lista ordenada de `delta_files` (ID, HLC, `device_hash`, SHA-256), índice de `attachments` (`sha256 -> drive_file_id`) e lista de `obsolete_file_ids` para limpeza segura. |
| `base_snapshot_<rev>.enc` | **Sim (AES-256-GCM)** | Snapshot completo canônico (JSON UTF-8) de todas as entidades sincronizáveis (incluindo tombstones recentes e snapshots imutáveis de interpretação). Compactado periodicamente (ex.: a cada 25 deltas) para manter restauração rápida. |
| `delta_<hlc>_<devHash>.enc` | **Sim (AES-256-GCM)** | Pacote incremental contendo apenas as entidades inseridas, atualizadas ou marcadas com tombstone desde o último sync bem-sucedido deste dispositivo. |
| `att_<sha256>.enc` | **Sim (Tink `StreamingAead` / AES-256-GCM)** | Anexos de laudos (PDF/imagem) cifrados sob chave derivada de `SYNC_DEK` + `sha256`. Deduplicados por conteúdo: nunca enviados duas vezes. |

### 3.2. Envelope Criptográfico por Payload (`.enc`)
Cada blob `.enc` é estruturado com cabeçalho de envelope fixo + ciphertext + tag GCM (128 bits):
- **Nonce/IV:** 96 bits (12 bytes) gerados via `SecureRandom` **único por upload** (nunca reutilizado).
- **AAD (Additional Authenticated Data):** `format_version || profile_uuid || key_version || upload_timestamp || file_role` — impede ataques de substituição de arquivo (ex.: trocar `delta_A` por `sync_manifest`) ou downgrade de versão.

---

## 4. Agendamento, WorkManager e Estados de Interface

### 4.1. Gatilhos e Políticas do WorkManager
- **Sync Automático Reativo (após mutação local):**
  - Ao salvar/editar/excluir exame, perfil, medicação ou exame complementar, a transação Room grava a entidade **e** insere entrada na `sync_outbox` atomicamente.
  - Enfileira `OneTimeWorkRequest` único (`pt_sync_reactive`, `ExistingWorkPolicy.REPLACE`, delay de debounce de **15 segundos** para agrupar edições rápidas) com `Constraints`: `NetworkType.CONNECTED`.
- **Sync Automático Periódico:**
  - `PeriodicWorkRequest` único (`pt_sync_periodic`, intervalo de **12 horas**, flex **2 horas**) com `Constraints`: `NetworkType.CONNECTED` e `setRequiresBatteryNotLow(true)`.
- **Sync Manual (`Sincronizar agora` em `T15` / `Tentar novamente` em `T06`):**
  - `OneTimeWorkRequest` imediato (`pt_sync_manual`, `ExistingWorkPolicy.KEEP`, `OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST`).
- **Política de Retry e Backoff:**
  - **Erros transitórios** (sem rede, timeout, HTTP `429`, `500–504`): `Result.retry()` com `BackoffPolicy.EXPONENTIAL` (inicial 30s, teto 1h, máximo de 5 tentativas por ciclo).
  - **Erros permanentes** (HTTP `401`/`403`, `AEADBadTagException`, `UnsupportedSchemaVersion`): `Result.failure()`, atualiza `sync_metadata.last_error_code` e interrompe retries até ação do usuário.

### 4.2. Mapeamento de Estados para a UI (`PtSyncBadge` e `T06`)

| `SyncStatus` | Exibição no `PtSyncBadge` | Comportamento na UI |
| :--- | :--- | :--- |
| `DISABLED` | Chip neutro `Offline` (`cloud_off`) | Operação 100% local; sem erro. |
| `IDLE_SYNCED` | Chip `secondary` (`cloud_done`) + horário (`16:48`) | Tudo sincronizado. |
| `SYNCING` | Chip com indicador circular `14dp` + `Sincronizando…` | Operação em andamento; app permanece 100% utilizável. |
| `OFFLINE_PENDING` | Chip neutro `Pendente` (`cloud_off`) | Há itens na `sync_outbox` aguardando conexão; será enviado automaticamente ao reconectar. |
| `ERROR_TRANSIENT` / `ERROR_AUTH_REQUIRED` | Chip com borda `error` | Exibe `PtClinicalBanner` variante `Error` (`T06`) garantindo que os dados locais estão intactos + CTA `Tentar novamente` / `Reconectar`. |
| `CONFLICT_PENDING` | Chip `caution` (`Revisar conflito`) | Banner contextual direcionando o usuário a revisar os registros divergentes registrados em `sync_conflict_log`. |

---

## 5. Estratégia Determinística de Resolução de Conflitos

A sincronização multi-dispositivo utiliza **UUID v7** (identidade global), **HLC (Hybrid Logical Clock)** (ordenação causal tolerante a desvios de relógio do celular), `origin_device_id` e **tombstones (`deleted_at`)**.

### 5.1. Matriz de Resolução por Cenário (Regra Clínico-Segura)

| Cenário | Regra Determinística Aplicada | Justificativa Clínica |
| :--- | :--- | :--- |
| **1. Inserções distintas em dispositivos A e B** | **União automática por UUID.** Ambos os registros são preservados. | Sem conflito; exames de datas diferentes ou inseridos em aparelhos distintos coexistem. |
| **2. Edição em A vs. Inalterado em B** | **Fast-forward:** versão com `revision` / `hlc` mais recente aplica-se automaticamente. | Atualização linear sem divergência. |
| **3. Exclusão (Tombstone) em A vs. Inalterado em B** | **Tombstone vence:** `deleted_at` propaga para B. | Garante que exclusões intencionais não ressuscitem. |
| **4. Edição concorrente no mesmo `PsaExam` ou `ComplementaryExam` (campos clínicos divergentes)** | **PROIBIDO LWW silencioso.** O sistema mantém a versão local ativa, registra ambas as versões em `sync_conflict_log` (`PENDING_USER_REVIEW`) e notifica o usuário para escolher: *(a) Manter versão deste aparelho*, *(b) Usar versão da nuvem*, ou *(c) Manter ambos como exames separados*. | Sobrescrever silenciosamente um valor de PSA ou data de coleta pode mascarar tendência clínica real. |
| **5. Exclusão (Tombstone) em A vs. Edição concorrente em B no mesmo `PsaExam`** | **Preserve-on-Conflict:** a versão editada permanece visível e o conflito é registrado em `sync_conflict_log` para confirmação do usuário. | Em dados médicos, preservar um dado editado é sempre mais seguro do que apagá-lo silenciosamente. |
| **6. Edição concorrente em `PatientProfile`** | Merge campo a campo por HLC para campos descritivos (`display_name`, etc.). **Exceção crítica (`has_prior_prostate_cancer_diagnosis`):** regra **Fail-Safe (`true` vence `false`)** — se qualquer dispositivo declarou diagnóstico prévio de câncer, o modo bloqueado oncológico (`T02`) prevalece até revisão explícita do usuário. | Evita que um dispositivo desatualizado reative o motor preventivo indevidamente. |
| **7. `ClinicalInterpretationSnapshot` e `RuleCatalogSnapshot`** | **Append-Only (União por UUID).** Nunca há conflito de edição. Após qualquer merge que altere exames/medicações/perfil, o motor clínico local reavalia o histórico consolidado e grava novo snapshot se o `input_digest_sha256` mudou. | Preserva rastreabilidade histórica completa e garante consistência dos cálculos locais. |

---

## 6. Atomicidade e Recuperação de Falhas Parciais

O protocolo de upload adota **Write-Ahead + Commit-Last** para impedir corrupção do cofre remoto caso a conexão caia ou o processo Android seja encerrado no meio da sincronização:

1. **Fase Pull & Merge:** Baixa `sync_manifest.json.enc` (capturando seu `ETag` / `version` do Drive), baixa apenas os `delta_*.enc` ainda não aplicados localmente (filtrados por HLC/ID) e executa o merge determinístico dentro de uma **transação única Room** (`withTransaction`).
2. **Fase Upload de Payloads:** Se a `sync_outbox` não estiver vazia:
   - Faz upload primeiro de eventuais anexos pendentes (`att_<sha256>.enc`).
   - Gera e faz upload do novo `delta_<hlc>_<devHash>.enc` (e, se o número de deltas atingir o limiar de compactação, gera também novo `base_snapshot_<rev>.enc`).
3. **Fase Commit Atômico do Manifesto:** Atualiza `sync_manifest.json.enc` incluindo os novos IDs de arquivo **condicionalmente** (validando que a revisão remota não mudou durante o upload; se outro dispositivo tiver feito commit concorrente, reexecuta a Fase 1 — pull/merge — antes de tentar novo commit).
4. **Limpeza Local e Garbage Collection Remoto:** Somente após HTTP `200 OK` no commit do manifesto é que a `sync_outbox` é limpa e arquivos obsoletos/órfãos (mais antigos que 2 revisões e não referenciados pelo manifesto) são removidos do `appDataFolder`.
5. **Falha no Meio do Processo:** Se o app morrer na Fase 2, o `sync_manifest.json.enc` remoto permanece intacto apontando para o estado consistente anterior; os itens permanecem na `sync_outbox` e serão retomados no próximo ciclo.

---

## 7. Fluxo de Restauração em Novo Dispositivo

```mermaid
sequenceDiagram
    actor User as Usuário (Novo Dispositivo)
    participant App as Prostate Tracker (:core:sync / :core:security)
    participant GIS as Google Identity Services
    participant Drive as Google Drive API v3 (appDataFolder)
    participant DB as Room + SQLCipher Local

    User->>App: Toca "Restaurar da conta Google" (T05 / T15)
    App->>GIS: AuthorizationClient (escopo drive.appdata)
    GIS-->>App: accessToken OAuth 2.0
    App->>Drive: files.list(spaces=appDataFolder)
    Drive-->>App: Localiza vault_header.json + sync_manifest.json.enc
    App->>Drive: Download vault_header.json
    Drive-->>App: KDF params + wrapped_dek_passphrase + wrapped_dek_recovery

    App->>User: Solicita Passphrase (ou opção "Usar Chave de Recuperação")
    User->>App: Digita Passphrase (CharArray) ou Recovery Key
    App->>App: Deriva KEK (Argon2id ou HKDF) e decifra SYNC_DEK
    Note over App: Zera CharArray/KEK da memória (.fill(0))

    App->>Drive: Download sync_manifest.json.enc + base_snapshot + deltas
    Drive-->>App: Blobs cifrados (.enc)
    App->>App: Valida SHA-256 + AAD + decifra AES-256-GCM com SYNC_DEK
    App->>DB: Inicializa cofre local (LOCAL_KEK + DB_DEK) e importa em transação única
    App->>App: Revalida trava oncológica (T02) e snapshots clínicos
    App-->>User: Restauração concluída -> Dashboard (T04) ou Bloqueio Oncológico (T02)
```

Caso a senha digitada esteja incorreta, a tag de autenticação **GCM** falha instantaneamente (`AEADBadTagException`) sem revelar qualquer informação parcial, permitindo ao usuário tentar novamente ou acionar o fluxo alternativo pela **`RECOVERY_KEY` de 256 bits** (Cenário 3 de [seguranca.md](seguranca.md)).
