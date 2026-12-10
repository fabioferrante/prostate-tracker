# 01 — Análise Técnica da Concorrência Offline (`B3-AUD-MED-01`)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Etapa:** Bloco B.3.1 — Análise e Projeto (READ-ONLY — zero alteração de código ou banco)  
**Data:** 09/12/2026

---

## 1. Inspeção do Código Real Atual

A inspeção direta de `AgendaEntities.kt`, `AgendaRepository.kt`, `AgendaPolicyEngine.kt`, `SyncModels.kt`, `SyncConflictResolver.kt`, `DriveSyncOrchestrator.kt`, `DriveSyncWorker.kt` e `3.json` comprovou exatamente como o ciclo de revisões funciona hoje:

1. **Persistência (`agenda_event`, Room `v3`):**
   - `revision: Long = 1L` — contador escalar único incrementado (`current.revision + 1L`) em toda mutação em `DefaultAgendaRepository` (`AgendaRepository.kt:239,274,304,339,377,414,457,488,519`) e `AgendaPolicyEngine`.
   - `hlc_timestamp: String = ""` — permanece string vazia `""` em todas as mutações atuais (não existe gerador HLC populando o campo).
   - `origin_device_id: String = ""` — sobrescrito pelo `deviceId` do último aparelho que editou; **além disso**, quando o usuário ainda não habilitou o Google Drive, `syncDao.getSyncMetadata()?.deviceId.orEmpty()` retorna `""`, fazendo eventos offline pré-sync nascerem sem identidade de dispositivo.
   - **Ausência de ancestralidade causal:** não existe `baseSyncedRevision`, `parentRevisionId` nem `versionVector` em `agenda_event` (`3.json`) ou em `SyncAgendaEventRecord` (`VaultBackupBundle` `schemaVersion = 2`).

2. **Reconciliação (`SyncConflictResolver.resolveSingleAgendaEvent`, L549–558):**
   ```kotlin
   if (remote.revision > local.revision && remote.updatedAt >= local.updatedAt) {
       return remote to null
   }
   if (local.revision > remote.revision && local.updatedAt >= remote.updatedAt) {
       return local to null
   }
   ```

---

## 2. Causa Raiz Comprovada de `B3-AUD-MED-01`

Um inteiro escalar `revision` define uma **ordem total sobre quantidade de mutações**, **não** uma **relação causal (*happens-before*, $a \to b$)**.

### Demonstração do Cenário Assimétrico ($N \to N+2$ vs. $N \to N+1$)

1. Estado sincronizado em ambos os dispositivos: `ev-1`, `revision = N (1)`, `scheduledDate = 2027-02-01`.
2. **Dispositivo A (offline)** realiza **2 alterações** (ex.: reagenda para `2027-03-10` → `rev=2`, depois altera observação/data para `2027-03-20` → **`rev=3`**, `updatedAt = 6000`).
3. **Dispositivo B (offline)** parte da mesma revisão `rev=1` e realiza **1 alteração** (ex.: reagenda para `2027-04-15` ou **cancela** o evento → **`rev=2`**, `updatedAt = 5000`).
4. **Falha atual:** ao sincronizar, `SyncConflictResolver` observa `local.revision (3) > remote.revision (2)` e `local.updatedAt (6000) >= remote.updatedAt (5000)` — **presume indevidamente que `rev=3` é descendente de `rev=2`** e descarta silenciosamente a alteração de B (LWW efetivo!), inclusive se B tiver cancelado o evento (`SCHEDULED` em A vs. `CANCELLED` em B não é capturado pelo Passo 4, pois `SCHEDULED` não é terminal!).

### Problemas Secundários Revelados pela Mesma Causa Raiz
- **Clock skew (`B3-AUD-INFO-01`):** dependência de `updatedAt >= other.updatedAt` faz um relógio atrasado bloquear uma atualização sequencial legítima.
- **Tombstone em evento já terminal (`B3-AUD-BAIXO-01`):** sem prova de causalidade, o Passo 4 intercepta antes do Passo 5.5 e gera falso conflito quando um evento já `CANCELLED` sofre soft-delete linear.
- **Identidade de dispositivo vazia antes do primeiro sync:** `deviceId = ""` inviabilizaria qualquer rastreamento por dispositivo se não for corrigido com um `localDeviceId` estável gerado no primeiro boot.

---

## 3. Os 6 Casos de Causalidade que a Solução Precisa Distinguir

| # | Caso | Exemplo | Comportamento Obrigatório |
| :---: | :--- | :--- | :--- |
| **1** | **Alteração sequencial legítima** | A sincroniza $N$, B baixa $N$ e faz 1 ou 2 edições ($N \to N+1 \to N+2$), A recebe sem ter editado | Fast-forward limpo para a versão de B (zero falso conflito), independentemente do relógio físico |
| **2** | **Alteração concorrente independente** | A ($N \to N+2$) e B ($N \to N+1$) editam offline a partir do mesmo $N$ | **Conflito explícito `PENDING_USER_REVIEW`** (zero LWW silencioso), preservando ambas as versões |
| **3** | **Repetição da mesma operação / re-sync** | Mesmo estado reenviado ou mesma edição repetida com vetor igual | Idempotente (no-op, zero conflito) |
| **4** | **Alteração recebida fora de ordem** | Dispositivo em $N+2$ recebe snapshot antigo em $N$ ou $N+1$ (ancestral estrito) | Mantém a versão mais recente ($N+2$) sem gerar falso conflito |
| **5** | **Exclusão (tombstone) concorrente** | A edita ($N \to N+2$) enquanto B deleta ($N \to N+1$) — ou vice-versa | Conflito explícito `PENDING_USER_REVIEW` preservando o registro ativo até decisão do usuário (vs. deleção sequencial propagada limpo) |
| **6** | **Conflito entre estados terminais** | A marca `COMPLETED` ($N \to N+1$) e B marca `CANCELLED` ($N \to N+2$) | Conflito explícito `REASON_AGENDA_DIVERGENT_TERMINAL` (exceto fail-safe absoluto `BLOCKED_ONCOLOGY_GATE`) |
