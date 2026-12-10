# 04 — Achados, Correções da Fase 3 e Itens Residuais (Bloco B.3)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Data:** 09/12/2026

---

## 1. Achados Encontrados na Fase 2 e Corrigidos na Fase 3

### `B3-ALTO-01` — Falso conflito `CONFLICT_PENDING` em evolução sequencial multi-dispositivo (CORRIGIDO)
- **Componente:** `core/sync/src/main/kotlin/com/prostatetracker/core/sync/SyncConflictResolver.kt` (`resolveSingleAgendaEvent`).
- **Severidade:** **Alto**.
- **Reprodução:** Dispositivo A cria evento (`rev=1`, `originDeviceId="device-A"`), sincroniza; Dispositivo B baixa, reagenda a data (`rev=2`, `originDeviceId="device-B"`) e sincroniza; ao Dispositivo A sincronizar sem ter editado localmente, o passo 3 exigia `sameOriginDevice == true` e caía em falso conflito `REASON_AGENDA_CONCURRENT_EDIT`.
- **Correção mínima aplicada:** Passo 6 em `SyncConflictResolver.kt` (L549–558) aceita avanço sequencial quando `remote.revision > local.revision && remote.updatedAt >= local.updatedAt` (e simétrico), mantendo proteção integral contra LWW silencioso para edições concorrentes na mesma revisão (`rev=2` vs `rev=2`), terminais divergentes (Passo 4) e `SCHEDULED x SNOOZED` com datas divergentes (Passo 5).
- **Revalidação:** `homolog45_deviceBReschedulesEventCreatedByA_deviceAReceivesSequentialUpdateWithoutFalseConflict` (**PASS**) + `tb034...` (**PASS**).

### `B3-MÉDIO-01` — Ausência de tratamento dedicado para tombstones lineares de `AgendaEventEntity` (CORRIGIDO)
- **Componente:** `core/sync/src/main/kotlin/com/prostatetracker/core/sync/SyncConflictResolver.kt` (`resolveSingleAgendaEvent`).
- **Severidade:** **Médio**.
- **Correção mínima aplicada:** Adicionado Passo 5.5 (L520–547) propagando deleção linear (`deletedAt != null` com `revision` estritamente maior e `updatedAt >=`) enquanto preserva conflito explícito `STATUS_PENDING_USER_REVIEW` em deleção concorrente na mesma revisão (`rev=2` vs `rev=2`).
- **Teste de regressão:** `b3Medio01LinearTombstonePropagatesWhileConcurrentDeleteRaisesConflict` em `AgendaSyncAndConflictTest.kt` (**PASS**).

---

## 2. Achados Residuais e Limitações Conhecidas (Não-Bloqueantes / Próximos Ciclos)

| ID | Origem | Severidade | Descrição |
| :--- | :---: | :---: | :--- |
| **`B3-AUD-MED-01`** | Auditoria B.3 | Médio *(limitação arquitetural)* | **Concorrência offline assimétrica (`N+2` vs `N+1`):** sem `baseSyncedRevision` ou *version vector*, se Dispositivo A editar 2× offline (`rev=3`) enquanto Dispositivo B edita 1× offline (`rev=2`), `3 > 2` fará fast-forward. Solução definitiva requer evolução de schema (`v4`). |
| **`B3-AUD-MED-02`** | Auditoria B.3 | Médio *(ambiente emulador)* | Re-execução de `:app:connectedStoreNeutralDebugAndroidTest` na Fase 4 foi interrompida por `/data` do AVD atingir 96% (`286M` livres), derrubando `package` service. O flavor já havia passado `23/23` na Fase 2, `33/33` unitários na Fase 4 e `0` refs clínicas no DEX final. |
| **`B2-FIN-BAIXO-01`** | B.2 (item conhecido) | Baixo | `onFailure` defensivo de `completeAgendaEventManually()` escreve em `uiState.statusMessage` (renderizado em `T15`, não em `T18`). Nenhum impacto funcional observado na homologação pois `T18` filtra exames elegíveis antes do clique. |
| **`B2-FIN-BAIXO-02`** | B.2 (item conhecido) | Baixo | Ampliar testes unitários diretos com fakes em `MainViewModel` (`resolveSyncConflict`/`completeAgendaEventManually`) e ramo `else` em `observeSyncMetadata()`. |
| **`B3-AUD-BAIXO-01`** | Auditoria B.3 | Baixo | Tombstone linear sobre evento já terminal cai no Passo 4 antes do Passo 5.5 (impacto baixo pois a UI não expõe soft-delete de eventos terminais). |
| **`B3-AUD-BAIXO-02`** | Auditoria B.3 | Baixo | Em conflito `localDeleted && !remoteDeleted` na mesma revisão, preserva `local` (tombstone) enquanto aguarda revisão do usuário. |
| **`B3-AUD-INFO-01`** | Auditoria B.3 | Info | Clock skew atrasado em atualização sequencial cai no Passo 7 (*fail-safe* sem perda de dados). |
