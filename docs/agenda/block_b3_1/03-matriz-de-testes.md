# 03 — Matriz de Testes Obrigatórios para Implementação (Bloco B.3.1)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Etapa:** Bloco B.3.1 — Especificação de Testes (READ-ONLY — nenhum teste criado/alterado ainda)  
**Data:** 09/12/2026

---

## 1. Casos de Teste de Concorrência e Causalidade (`TC-CONC-001` a `TC-CONC-020`)

| ID | Cenário | Estado Dispositivo A | Estado Dispositivo B | Resultado Esperado |
| :--- | :--- | :--- | :--- | :--- |
| **`TC-CONC-001`** | **$N \to N+1$ sequencial** | `{A:1}` (`rev=1`, intocado) | `{A:1, B:1}` (`rev=2`, reagendado) | `REMOTE_DOMINATES` → fast-forward limpo para B, `0` conflitos |
| **`TC-CONC-002`** | **$N \to N+2$ sequencial** | `{A:1}` (`rev=1`, intocado) | `{A:1, B:2}` (`rev=3`, 2 edições) | `REMOTE_DOMINATES` → fast-forward limpo para B, `0` conflitos |
| **`TC-CONC-003`** | **$N \to N+1$ concorrente em 2 dispositivos** | `{A:2}` (`rev=2`, data `10/03`) | `{A:1, B:1}` (`rev=2`, data `20/04`) | `CONCURRENT` → `PENDING_USER_REVIEW` (`REASON_AGENDA_CONCURRENT_EDIT`), zero LWW |
| **`TC-CONC-004`** | **$N \to N+2$ vs. $N \to N+1$ concorrente assimétrico (`B3-AUD-MED-01`)** | `{A:3}` (`rev=3`, 2 edições offline, `updatedAt=6000`) | `{A:1, B:1}` (`rev=2`, 1 edição offline, `updatedAt=5000`) | **`CONCURRENT` → `PENDING_USER_REVIEW`** (A **não** sobrescreve B silenciosamente!) |
| **`TC-CONC-005`** | **Ordem inversa de sincronização ($N+2$ sobe antes de $N+1$ e vice-versa)** | Sync A→Drive→B e Sync B→Drive→A | Mesmo cenário assimétrico | Em **ambas** as ordens gera `PENDING_USER_REVIEW`; após resolução em qualquer aparelho (`join + 1`), o outro aparelho converge limpo sem novo conflito |
| **`TC-CONC-006`** | **Tombstone concorrente assimétrico** | `{A:3}` (`rev=3`, editado 2×) | `{A:1, B:1}` (`rev=2`, `deletedAt != null`) | `CONCURRENT` → `PENDING_USER_REVIEW` preservando o registro ativo até decisão explícita (`B3-AUD-BAIXO-02`) |
| **`TC-CONC-007`** | **Tombstone linear (ativo e sobre evento já terminal)** | `{A:1}` (`CANCELLED`, `deletedAt=null`) | `{A:1, B:1}` (`CANCELLED`, `deletedAt=5000`) | `REMOTE_DOMINATES` → propaga `deletedAt` sem falso conflito (`B3-AUD-BAIXO-01`) |
| **`TC-CONC-008`** | **Repetição de sincronização (idempotência)** | `{A:2, B:1}` | `{A:2, B:1}` (mesmo conteúdo) | `EQUAL` → no-op, `0` conflitos, `revision` inalterada |
| **`TC-CONC-009`** | **Pacote antigo / fora de ordem** | `{A:2, B:2}` (`rev=4`) | `{A:1, B:1}` (`rev=2`, snapshot atrasado) | `LOCAL_DOMINATES` → mantém local sem conflito |
| **`TC-CONC-010`** | **Reconexão após longo período offline (50+ edições)** | `{A:1}` (offline por meses) vs. `{A:1, B:52}` (sem edição em A) e `{A:2}` vs. `{A:1, B:52}` (com 1 edição em A) | Sem edição em A: fast-forward para B; com 1 edição em A: `CONCURRENT` → `PENDING_USER_REVIEW` |
| **`TC-CONC-011`** | **Conflito entre estados terminais assimétricos** | `{A:3}` (`COMPLETED`) | `{A:1, B:1}` (`CANCELLED`) | `CONCURRENT` → `REASON_AGENDA_DIVERGENT_TERMINAL` (`PENDING_USER_REVIEW`) |
| **`TC-CONC-012`** | **Fail-safe oncológico (`BLOCKED_ONCOLOGY_GATE`) sob concorrência** | `{A:5}` (`SCHEDULED`) | `{A:1, B:1}` (`BLOCKED_ONCOLOGY_GATE`) | Prevalece `BLOCKED` com vetor `join(vL, vR).increment(localDevice)` |
| **`TC-CONC-013`** | **Clock skew atrasado em atualização sequencial (`B3-AUD-INFO-01`)** | `{A:1}`, `updatedAt = 9000` | `{A:1, B:1}`, `updatedAt = 4000` (relógio atrasado) | `REMOTE_DOMINATES` → fast-forward limpo para B (independe de relógio físico!) |
| **`TC-CONC-014`** | **Compatibilidade com backup `schemaVersion 1` e `schemaVersion 2`** | Cliente `v3` com eventos locais | Backup `v1` (sem agenda) e backup `v2` (`versionVector = {}`) | `v1` não apaga agenda local; `v2` igual mantém `vLocal`, `v2` divergente de outro dispositivo abre `PENDING_USER_REVIEW` (fail-safe) |
| **`TC-CONC-015`** | **3 dispositivos (A, B, C) em grafos causais mistos** | A sincroniza com B (`{A:1, B:1}`), C offline desde `{A:1}` edita (`{A:1, C:1}`) | Ao C sincronizar com `{A:1, B:1}` | `CONCURRENT` detectado matematicamente; após resolução em C (`{A:1, B:1, C:2}`), A e B convergem limpo |
| **`TC-CONC-016`** | **Migração Room `v3 → v4` (`3.json → 4.json`)** | Banco v3 com dados reais sintéticos em 15 tabelas | `MigrationTestHelper` executa `MIGRATION_3_4` | Coluna `version_vector_json` criada com default `'{}'` (sem inventar vetores legados), 100% dos registros preservados e novos registros gravam JSON válido |
| **`TC-CONC-017`** | **`D-B31-03`: `SCHEDULED × SNOOZED` concorrente com mesma `scheduledDate`** | `{A:2}` (`SCHEDULED`, `10/03`) | `{A:1, B:1}` (`SNOOZED`, `10/03`) | **`CONCURRENT` → `PENDING_USER_REVIEW`** (conflito explícito mesmo com mesma `scheduledDate`; zero LWW) |
| **`TC-CONC-018`** | **`G2`: Limite de 64 entradas no *Version Vector* sem descarte** | Vetor com `64` entradas (válido) vs. `65` entradas (excedido) | Mutação ou importação remota com `65` entradas | `64` aceito; `65` **bloqueado com erro explícito** sem remover nenhuma entrada válida e sem corromper dados locais |
| **`TC-CONC-019`** | **`G1`: Identidade exclusiva por instalação (`localInstallationDeviceId`)** | Instalação A cria backup; Instalação B restaura backup; cenário de identidade inválida/vazia | Restauração em B e tentativa de mutação com ID vazio/corrompido | B mantém seu próprio UUID (não copia UUID de A); identidade inválida bloqueia mutação causal e sync (*fail-closed*) |
| **`TC-CONC-020`** | **`G3`: Preservação integral em `sync_conflict_log` + auditoria de conflito** | Conflito `CONCURRENT` detectado e posteriormente resolvido no dispositivo A | Inspecionar `sync_conflict_log` e `agenda_event_audit` | `localPayloadJson` e `remotePayloadJson` preservam vetores/estados/datas/tombstones completos; `agenda_event_audit` registra `SYNC_CONFLICT_DETECTED` e `SYNC_CONFLICT_RESOLVED_BY_USER`; vetor resolvido é `join(vL, vR).increment(A)` |
