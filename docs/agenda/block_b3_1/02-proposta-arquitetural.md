# 02 — Proposta Arquitetural e Comparativo de Alternativas (Bloco B.3.1)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Etapa:** Bloco B.3.1 — Projeto Arquitetural (READ-ONLY — sem alteração de código)  
**Data:** 09/12/2026

---

## 1. Avaliação Formal das Alternativas

| Critério | Alt. A: `baseSyncedRevision` (escalar local) | Alt. B: Cadeia de Revisões (`parentRevisionId` / DAG estilo CouchDB) | Alt. C: *Version Vector* puro (`Map<deviceId, Long>`) | **Alt. D (RECOMENDADA): *Version Vector* + `revision` mantida + `localDeviceId` estável** |
| :--- | :---: | :---: | :---: | :---: |
| **Resolve $N \to N+2$ vs. $N \to N+1$ (2 dispositivos)** | Sim (se repo central único) | Sim | Sim | **Sim (com prova matemática)** |
| **Resolve 3+ dispositivos e ordem inversa de sync** | **Frágil** (perde ancestralidade parcial entre 3 nós) | Sim (enquanto janela de ancestrais não truncar) | Sim | **Sim** |
| **Dispositivos offline por longos períodos (meses/100+ edições)** | Sim | **Risco de poda** (truncamento da cadeia gera falsos conflitos) | **Sim ($O(\text{dispositivos})$, não cresce com edições!)** | **Sim ($O(\text{dispositivos})$)** |
| **Elimina dependência de relógio físico (clock skew)** | Não (ainda depende de `updatedAt` em empates) | Sim | **Sim (100% lógico)** | **Sim (100% lógico)** |
| **Tamanho no banco e no JSON E2EE** | 8 bytes | Cresce com histórico ($k \times 36$ bytes) | ~40–120 bytes (1–5 dispositivos) | ~40–120 bytes |
| **Retrocompatibilidade com `v1`/`v2` e apps antigos** | Boa | Média | Quebraria ordenação simples sem `revision` | **Excelente** (`revision` preservada + `versionVector = emptyMap()` fallback fail-safe) |
| **Exige Room `v3 → v4`?** | Sim | Sim | Sim | **Sim** (1 coluna aditiva `TEXT NOT NULL DEFAULT '{}'`) |

### Por que a Alternativa D (*Version Vector* + `revision` mantida) é superior
1. **Ordem parcial exata (Lamport/Fidge/Mattern):** prova causalidade sem depender do relógio do aparelho (`updatedAt`), eliminando `B3-AUD-MED-01`, `B3-AUD-INFO-01` e `B3-AUD-BAIXO-01` de uma só vez.
2. **Custo constante em edições:** um paciente com 2 ou 3 dispositivos que faça 500 edições em 5 anos continua com apenas 2 ou 3 entradas no mapa (ex.: `{"dev-a": 312, "dev-b": 188}`).
3. **Sem poda de histórico:** um dispositivo pode ficar 2 anos offline e sincronizar sem jamais perder a relação causal.

---

## 2. Algoritmo Formal do *Version Vector* na Agenda

### 2.1. Identidade Estável do Dispositivo (`localDeviceId`)
- **Pré-requisito obrigatório:** gerar um UUID v4/v7 uma única vez na inicialização do app e persisti-lo em `AppPreferences` / `SyncMetadataEntity.deviceId` (garantindo que **nunca** seja vazio `""`, mesmo em uso 100% offline antes de conectar o Google Drive).
- Ao criar um `AgendaEvent` no dispositivo $d$: `versionVector = mapOf(d to 1L)`, `revision = 1L`.
- A cada mutação local no dispositivo $d$:
  ```kotlin
  val nextVector = current.versionVector.toMutableMap()
  nextVector[d] = (nextVector[d] ?: 0L) + 1L
  val nextRevision = current.revision + 1L
  ```

### 2.2. Relação de Ordem Causal (`VersionVector.compare(vLocal, vRemote)`)
Sejam $K = \text{keys}(V_L) \cup \text{keys}(V_R)$, com $V[k] = 0$ se ausente:
- **`EQUAL`:** $\forall k \in K,\; V_L[k] == V_R[k]$
- **`AFTER` ($V_L > V_R$ — `local` domina causalmente `remote`):** $\forall k \in K,\; V_L[k] \ge V_R[k]$ e $\exists k,\; V_L[k] > V_R[k]$
- **`BEFORE` ($V_L < V_R$ — `remote` domina causalmente `local`):** $\forall k \in K,\; V_R[k] \ge V_L[k]$ e $\exists k,\; V_R[k] > V_L[k]$
- **`CONCURRENT` ($V_L \parallel V_R$):** $\exists k_1,\; V_L[k_1] > V_R[k_1]$ **e** $\exists k_2,\; V_R[k_2] > V_L[k_2]$

### 2.3. Ordem de Decisão em `SyncConflictResolver.resolveSingleAgendaEvent`
1. **Validação de limite (`G2`):** se `vLocal.size > 64 || vRemote.size > 64`, bloquear a operação com erro explícito (nunca descartar entradas válidas).
2. **Conteúdo idêntico (`hasSameAgendaContent`):** sem conflito; se ambos possuem vetores válidos, retorna `join(vL, vR)`; se `vRemote` é vazio (backup legado `v2`), **preserva `vLocal` intacto** (`G4`).
3. **Fail-safe oncológico absoluto (`BLOCKED_ONCOLOGY_GATE`):** sempre prevalece, gerando `join(vL, vR).increment(localDeviceId)`.
4. **Verificação de presença de *Version Vector* (`G2` / `G4`):**
   - Se `vLocal.isNotEmpty() && vRemote.isNotEmpty()`:
     - `EQUAL` com conteúdo diferente → `PENDING_USER_REVIEW` (anomalia/corrupção sem LWW silencioso).
     - `BEFORE` ($V_L < V_R$) → **fast-forward para `remote`** (cobre $N \to N+1$, $N \to N+2$, tombstone linear sobre ativo **ou** sobre terminal — resolvendo `B3-AUD-BAIXO-01`!).
     - `AFTER` ($V_L > V_R$) → **mantém `local`** (pacote remoto antigo / fora de ordem).
     - `CONCURRENT` ($V_L \parallel V_R$) → **conflito explícito `PENDING_USER_REVIEW`** em `sync_conflict_log` (preservando integralmente ambos os payloads e vetores originais) + registro `SYNC_CONFLICT_DETECTED` em `agenda_event_audit` (`G3`). Inclui obrigatoriamente:
       - `REASON_AGENDA_DIVERGENT_TERMINAL` se ambos terminais;
       - `REASON_AGENDA_SNOOZE_DATE_DIVERGENCE` ou `REASON_AGENDA_CONCURRENT_EDIT` para **`SCHEDULED × SNOOZED` concorrente, mesmo quando `scheduledDate` é igual (`D-B31-03` aprovada)**;
       - `REASON_AGENDA_CONCURRENT_EDIT` para $N+2$ vs. $N+1$ e tombstone concorrente (preservando o registro ativo em tela até decisão do usuário — `B3-AUD-BAIXO-02`).
   - Se `vLocal.isEmpty() || vRemote.isEmpty()` *(causalidade desconhecida — registro legado `v2`)*:
     - Se `sameOriginDevice` → avanço linear por `revision`/`updatedAt`.
     - Caso contrário (conteúdo divergente sem causalidade demonstrável) → **conflito explícito `PENDING_USER_REVIEW`** (`G4`, zero LWW silencioso).

### 2.4. Resolução Explícita de Conflito pelo Usuário (`resolveAgendaConflictSelection`)
Quando o usuário escolhe `keepLocal` ou `keepRemote` no dispositivo $d$:
```kotlin
val mergedVector = VersionVector.join(local.versionVector, remote.versionVector)
    .increment(d)
```
Como $V_{\text{resolved}} > V_L$ e $V_{\text{resolved}} > V_R$, **ambos os dispositivos** convergirão automaticamente via `REMOTE_DOMINATES` no próximo sync, sem loop de conflito!

---

## 3. Impacto em Room, `VaultBackupBundle` e Plano de Migração

### 3.1. Room `v3 → v4` (Necessário e 100% Não Destrutivo)
- **Alteração única:**
  ```sql
  ALTER TABLE agenda_event ADD COLUMN version_vector_json TEXT NOT NULL DEFAULT '{}'
  ```
- **Dados legados (`G4`):** registros já existentes recebem `'{}'` na migração — **nunca inventar vetores sintéticos para registros antigos**. Enquanto o vetor permanecer vazio `'{}'`, o resolver trata o registro como causalidade desconhecida (preservando vetor local quando conteúdo é equivalente e abrindo conflito explícito se houver divergência entre dispositivos distintos).
- **Validação obrigatória:** `MigrationTestHelper` (`3.json → 4.json`) no SQLite real Android 16.

### 3.2. `VaultBackupBundle` (`schemaVersion = 2 → 3`)
- Em `SyncAgendaEventRecord`: adicionar `val versionVector: Map<String, Long> = emptyMap()`.
- **Compatibilidade com backups antigos (`v1` e `v2`):**
  - `v1`: regra anti-apagamento preservada (não apaga `agenda_event` locais).
  - `v2`: decifra normalmente via `ignoreUnknownKeys = true` com `versionVector = emptyMap()`, entrando no caminho conservador fail-safe (zero LWW silencioso).
- **Sincronização entre versões diferentes do app (`v2` vs. `v3`):**
  - Cliente `v2` ignora o campo `versionVector` via `ignoreUnknownKeys = true` ao ler bundle `v3`.
  - Se cliente `v2` reenviar o bundle sem `versionVector`, cliente `v3` vê `remote.versionVector.isEmpty()`: se o conteúdo for idêntico (`hasSameAgendaContent`), preserva `local.versionVector` sem conflito; se houver divergência real, abre `PENDING_USER_REVIEW` sem sobrescrever silenciosamente!

### 3.3. Histórico Imutável da Agenda
- `agenda_event_audit` continua *append-only* (set-union por UUID v7) e **não sofre alteração de schema**.
