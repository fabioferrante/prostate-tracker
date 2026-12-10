# 05 — Garantias de Integridade Causal e Critérios de Implementação (Bloco B.3.1.1)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Etapa:** Bloco B.3.1.1 — Consolidação das Garantias de Integridade Causal (READ-ONLY — sem código)  
**Data:** 09/12/2026  
**Veredito Documental:** **APROVADO PARA IMPLEMENTAÇÃO** *(aguardando autorização explícita do proprietário para iniciar o Bloco B.3.2)*

---

## 1. Decisões Aprovadas e Formalizadas

- **`D-B31-01` (APROVADA):** Alternativa D — *Version Vector* (`Map<String, Long>`) + `revision` preservada + Room `v3 → v4` + `VaultBackupBundle` `schemaVersion 2 → 3`.
- **`D-B31-02` (APROVADA):** *Version Vector* aplicado **exclusivamente** a `agenda_event` (zero alteração em `psa_exam` ou motor clínico).
- **`D-B31-03` (APROVADA):** `SCHEDULED × SNOOZED` concorrente permanece **conflito explícito (`PENDING_USER_REVIEW`)**, mesmo quando `scheduledDate` é igual.

---

## 2. Garantias Técnicas Obrigatórias (`G1` a `G5`)

### G1 — Identidade Estável por Instalação (`localInstallationDeviceId`)
Inspeção real de `SecurePreferencesStore.kt`, `AppPreferences.kt` e `AndroidManifest.xml`:
- `AndroidManifest.xml:15-16` já declara `android:allowBackup="false"` e `android:dataExtractionRules="@xml/data_extraction_rules"`, bloqueando cópia da identidade via Android Auto Backup / transferência D2D.
- `SecurePreferencesStore` já persiste `AppPreferences` em Jetpack DataStore cifrado via **Google Tink AEAD (`AES256_GCM`)** com master key não-exportável no Android Keystore (`AndroidKeysetManager`) — **nenhuma dependência externa nova é necessária**.
- **Contrato obrigatório para o B.3.2:**
  1. Adicionar `val localInstallationDeviceId: String? = null` em `AppPreferences`, inicializado com `UUID.randomUUID().toString()` uma única vez no primeiro acesso (`getOrCreateLocalDeviceId()`), garantindo disponibilidade **antes** da primeira sincronização.
  2. Validação estrita: UUID válido e não-vazio (`isBlank()` estritamente proibido em qualquer incremento de vetor ou sync).
  3. **Nunca incluir `localInstallationDeviceId` no `VaultBackupBundle`:** restaurar um backup em outra instalação preserva integralmente o `localInstallationDeviceId` da instalação receptora (nunca copia a identidade causal do aparelho original).
  4. **Reinstalação, clonagem e `wipeAllLocalData()`:** reinstalação gera novo UUID e nova chave Keystore; em clonagem de arquivos de DataStore para outro aparelho, a decifragem Tink falha com `CorruptionException` (impedindo uso da identidade clonada); em `wipeAllLocalData()`, gera-se um **novo** `localInstallationDeviceId` válido.
  5. **Falha de validação (`fail-closed`):** se `localInstallationDeviceId` não puder ser lido ou validado, o app **bloqueia mutações causais de `agenda_event` e a sincronização** até recuperar/gerar uma identidade local segura, sem jamais gravar chave vazia `""`.

### G2 — *Version Vector* Sem Perda de Causalidade
- **Incremento exclusivo:** toda mutação local no dispositivo $d$ incrementa apenas `vector[d] = (vector[d] ?: 0L) + 1L`.
- **Comparação causal formal (`VersionVectorRelation`):**
  - `BEFORE` ($V_L < V_R$, ou seja, `remote` domina causalmente `local` → fast-forward para `remote`)
  - `AFTER` ($V_L > V_R$, ou seja, `local` domina causalmente `remote` → mantém `local`)
  - `EQUAL` ($V_L = V_R$)
  - `CONCURRENT` ($V_L \parallel V_R$ → conflito explícito `PENDING_USER_REVIEW`)
- **Uso de `join()`:** aplicado **somente** para combinar históricos causalmente identificados (convergência de conteúdo idêntico, fail-safe `BLOCKED_ONCOLOGY_GATE` ou resolução explícita pelo usuário).
- **Limite de 64 entradas SEM descarte:** nunca podar ou remover entradas válidas de um *Version Vector* para caber no limite. O teto de `64` entradas atua exclusivamente como guarda de validação contra corrupção/abuso: se `vector.size > 64` (na leitura, mutação ou importação), a operação é **bloqueada com erro explícito** (`VersionVectorLimitExceededException` / rejeição de importação), preservando os dados intactos.
- **Preservação em conflitos:** os vetores originais `localVector` e `remoteVector` são preservados integralmente sem mutação até a resolução explícita.

### G3 — Preservação Integral dos Conflitos (`sync_conflict_log` + `agenda_event_audit`)
Inspeção real de `AgendaEntities.kt:144-168` e `SyncConflictResolver.kt:606-621`:
- `agenda_event_audit` é um log leve append-only de transições (sem colunas de payload JSON) — **não precisa de alteração de schema**.
- A tabela **`sync_conflict_log`** (`SyncConflictLogEntity`) **já existe** e constitui o mecanismo complementar que preserva integralmente ambas as versões concorrentes (`localPayloadJson` e `remotePayloadJson`, serializando todo o `SyncAgendaEventRecord`: status, datas, tombstones, metadados clínicos e **`versionVector`**).
- **Regras obrigatórias de G3:**
  1. Nenhuma versão é sobrescrita antes da resolução explícita; `updatedAt` e `revision` **nunca** são usados como substitutos de causalidade quando houver `CONCURRENT`.
  2. Na detecção do conflito: grava `SyncConflictLogEntity` (`STATUS_PENDING_USER_REVIEW`) + registra entrada em `agenda_event_audit` com `reason = SYNC_CONFLICT_DETECTED`, `actor = SYNC_MERGE`.
  3. Na resolução explícita pelo usuário no dispositivo $d$:
     `resolvedVector = VersionVector.join(localVector, remoteVector).increment(localDeviceId)`
     Grava o estado escolhido com `resolvedVector` (causalmente `AFTER` ambas as versões), atualiza `SyncConflictLogEntity` (`RESOLVED_KEEP_LOCAL` / `RESOLVED_KEEP_REMOTE`) e registra entrada em `agenda_event_audit` com `reason = SYNC_CONFLICT_RESOLVED_BY_USER`, `actor = USER`.

### G4 — Compatibilidade e Migração (`Room v3 → v4` e `schemaVersion 2 → 3`)
- **Room `v3 → v4`:** `ALTER TABLE agenda_event ADD COLUMN version_vector_json TEXT NOT NULL DEFAULT '{}'`. **Nunca inventar vetores sintéticos** para registros antigos durante a migração.
- **Falha de migração:** qualquer falha na `MIGRATION_3_4` interrompe a abertura do banco com segurança (sem `fallbackToDestructiveMigration`, sem apagar ou sobrescrever dados).
- **Backup `v1`:** mantém integralmente a regra anti-apagamento de `agenda_event` locais.
- **Backup `v2` (`versionVector` ausente / vazio):** tratado como **causalidade desconhecida**:
  - Se `hasSameAgendaContent(local, remote)` → sem conflito, preserva o `localVector` existente (idempotente).
  - Se conteúdo divergente sem causalidade demonstrável (dispositivos distintos) → **conflito explícito `PENDING_USER_REVIEW`** (nunca LWW silencioso).

### G5 — Isolamento Estrito de Escopo
O *Version Vector* aplica-se **exclusivamente** a `agenda_event`. Permanecem **100% intactos** nesta etapa: `psa_exam`, `:core:clinical-engine`, `:core:guidelines`, `USER-INDICATOR-001`, interface clínica fora da resolução de conflitos da Agenda em `T15` e arquitetura geral de sincronização E2EE.

---

## 3. Critérios de Aceitação para Liberar e Encerrar o Bloco B.3.2

| # | Critério Obrigatório | Status Documental (B.3.1.1) | Validação Exigida no B.3.2 |
| :---: | :--- | :---: | :--- |
| **1** | Identidade exclusiva por instalação (`G1`), não sincronizada no backup, fail-closed se inválida | **Confirmado** | Testes unitários em `:core:security` + `:core:sync` |
| **2** | Comparação causal `BEFORE`/`AFTER`/`EQUAL`/`CONCURRENT` (`G2`) | **Confirmado** | `TC-CONC-001` a `TC-CONC-015` |
| **3** | Preservação integral de ambas as versões concorrentes em `sync_conflict_log` + auditoria (`G3`) | **Confirmado** | `TC-CONC-003`, `004`, `006`, `011`, `017`, `019` |
| **4** | Resolução causal convergente (`join(local, remote).increment(localDeviceId)`) | **Confirmado** | `TC-CONC-005`, `TC-CONC-015` |
| **5** | Migração Room `v3 → v4` não destrutiva sem inventar vetores legados (`G4`) | **Confirmado** | `MigrationTestHelper` (`3.json → 4.json`) no Android 16 |
| **6** | Compatibilidade de backups `v1`, `v2` e `v3` + idempotência (`G4`) | **Confirmado** | `TC-CONC-008`, `TC-CONC-014` |
| **7** | Limite de 64 entradas bloqueando com erro explícito sem descartar entradas (`G2`) | **Confirmado** | `TC-CONC-018` |
| **8** | Zero regressões em tombstones, estados terminais, `D-B31-03`, `storeNeutral` e motor clínico (`G5`) | **Confirmado** | Suíte global unitária + instrumentada + DEX `storeNeutral` |
