# Validação Final do Bloco A.2 (Revisão READ-ONLY)

**Projeto:** Prostate Tracker  
**Diretório:** `D:\dev\projetos\antigravity\prostate_tracker`  
**Data:** 09/12/2026  
**Modo:** Revisão somente leitura (nenhum código, banco, versão, devlog ou documento pré-existente foi alterado).  
**Base inspecionada:** `docs/audits/block_a2/auditoria-independente-a2.md`, `MainViewModel.kt`, `ClinicalEvaluationCoordinator.kt`, `ProstateTrackerDatabase.kt`, `2.json`, `app/build.gradle.kts`, relatórios `TEST-*.xml` e timestamps dos artefatos de build.

---

## 1. Revisão da Auditoria Independente (`auditoria-independente-a2.md`)

A auditoria independente inicial (executada em `09/12/2026` pelo subagente `research` read-only) classificou **0 Críticos, 3 Altos, 4 Médios, 4 Baixos e 2 Informativos**.

### Classificação Final Real de Todos os Achados

| Categoria | IDs | Detalhamento |
| :--- | :--- | :--- |
| **Corrigidos e comprovados (código + testes unitários passando após correção)** | **A-01**, **A-02**, **A-03**, **M-04**, **B-02**, **B-04** | `A-01` (hash inclui `temporalGuidance`/`resolvedDate`/`uses5AriStatus`), `A-02` (múltiplas interferências + exigência de resolução em todos os eventos clínicos), `A-03` (validação de `resolvedDate` no Estágio 1 e Sync), `M-04` (`RULE-FREQ-001` em `suppressedRuleIds` em idosos + `RULE-EVO-001` como `P2/INFORMATIONAL_ONLY`), `B-02` (`RULE-PRE-002` em `suppressedRuleIds`), `B-04` (`isClinicalInterpretationEnabled = false`). *Ressalva de governança: comprovados por testes unitários após a correção, mas ainda sem 2ª rodada de reauditoria independente sobre o diff pós-correção.* |
| **Corrigidos parcialmente** | **M-01**, **M-02** | **`M-01`:** `wipeAllLocalData()` passou a limpar `clinicalEvaluationError = null`, mas **nenhuma tela exibe `clinicalEvaluationError`**. **`M-02`:** `Mutex` foi adicionado em `ClinicalEvaluationCoordinator`, mas a hidratação via `toDomain()` em `observeLatestSnapshot()` introduziu risco de re-hidratar snapshot anterior quando `clinicalEvaluationError != null` (ver Seção 2). |
| **Ainda abertos** | **M-03** (e novo risco colateral em `M-02`/`M-01` + `Migration1To2Test.kt` não executado em JUnit 5) | `M-03` permanece aberto (`MigrationTestHelper` não adotado). Além disso, a validação dos XMLs revelou que `Migration1To2Test.kt` (`:core:database`) usou `org.junit.Test` (JUnit 4) em módulo JUnit 5 e **não foi executado** no relatório XML. |
| **Aceitos como pendência futura / decisão de design** | **B-01**, **B-03**, **I-01**, **I-02** | `B-01` (`ACS_2026` 90 dias nominais vs. `plusMonths(3)`), `B-03` (reuso de `RULE-PRE-003` para preservar exatamente 30 regras v1), `I-02` (pré-ordenação em `ClinicalMath.evaluateFiveAriNadir`). `I-01` (testes negativos de borda de A-01/A-02/A-03) foi coberto pelos 3 novos testes em `BlockA2TemporalAndFixesTest`. |

### Confirmação sobre Achados Críticos e Altos
- **Críticos abertos:** **0**.
- **Altos abertos em código:** **0** (`A-01`, `A-02` e `A-03` foram corrigidos no código e cobertos por testes unitários que executaram às `11:40:16` com sucesso).
- **Ressalva de processo:** como não houve uma **2ª rodada do auditor independente** após a aplicação das correções de `A-01..A-03`, o fechamento formal desses achados baseia-se em inspeção de código + testes automatizados, não em reauditoria independente.

---

## 2. Análise Detalhada de `M-01` — Visibilidade de Erros (`clinicalEvaluationError`)

### Fluxo Completo Inspecionado
1. **Origem do erro:** `ClinicalEvaluationCoordinator.evaluateAndPersistResult(...)` (`ClinicalEvaluationCoordinator.kt:44–62`) captura exceções (exceto `CancellationException`) e retorna `ClinicalEvaluationResult.Failure(reason, cause)`.
2. **Chegada ao `MainUiState`:** `MainViewModel.recalculateClinicalSnapshot(...)` (`MainViewModel.kt:359–388`) trata `is ClinicalEvaluationResult.Failure` atualizando:
   - `latestSnapshot = null`
   - `clinicalEvaluationError = result.reason`
   E `wipeAllLocalData()` (`MainViewModel.kt:1259`) limpa `clinicalEvaluationError = null`.
3. **Apresentação na UI:** Busca em todo `app/src/main/kotlin/**/*.kt` confirmou **0 ocorrências** de leitura de `clinicalEvaluationError` em telas ou componentes Compose. O usuário não recebe nenhuma mensagem visual quando a avaliação falha.
4. **Risco de exibir avaliação anterior como se fosse atual:** **SIM — RISCO REAL CONFIRMADO.**
   - Em `MainViewModel.observeLatestSnapshot()` (`MainViewModel.kt:343–355`):
     ```kotlin
     latestSnapshot = when {
         snapshotEntity == null -> null
         current.latestSnapshot != null -> current.latestSnapshot
         else -> runCatching {
             snapshotEntity.toDomain(ruleCatalogProvider.rulesetSha256)
         }.getOrNull()
     }
     ```
   - Se `recalculateClinicalSnapshot` falhar (setando `latestSnapshot = null` e `clinicalEvaluationError = reason`), qualquer emissão subsequente do `Flow` `observeLatestSnapshot()` encontrará `current.latestSnapshot == null` e `snapshotEntity != null` (o snapshot **anterior** ainda gravado no Room) e **re-hidratará o snapshot antigo como se fosse a avaliação atual**, sem checar `current.clinicalEvaluationError != null`.
5. **Menor correção segura recomendada (para execução após aprovação):**
   - **Passo 1 (2 linhas em `MainViewModel.observeLatestSnapshot`):** adicionar `current.clinicalEvaluationError != null -> null` antes do ramo `else`, impedindo categoricamente a re-hidratação de snapshot desatualizado durante erro ativo.
   - **Passo 2 (UI mínima em `T04` / `T07`):** exibir `PtClinicalBanner(variant = PtBannerVariant.ATTENTION)` quando `uiState.clinicalEvaluationError != null`, com texto localizado PT-BR/EN informando que não foi possível atualizar a interpretação clínica e orientando revisar os dados ou tentar novamente (sem expor stacktrace).

---

## 3. Análise Detalhada de `M-03` — Migração Room `v1 → v2`

### O que já foi efetivamente comprovado
1. **Definição e registro:** `ProstateTrackerDatabase` está em `version = 2` (`exportSchema = true`), `MIGRATION_1_2` executa `ALTER TABLE pre_analytical_interference_event ADD COLUMN event_date TEXT DEFAULT NULL` e `ADD COLUMN resolved_date TEXT DEFAULT NULL`, e está registrada em `DatabaseModule.kt:61`.
2. **Schemas exportados:** `1.json` e `2.json` (`09/12/2026 11:24:24`, 46.046 bytes) existem em `core/database/schemas/.../ProstateTrackerDatabase/`.
3. **Execução em SQLite real Android (`Pixel_7(AVD) - 16`):** `RoomMigration1To2InstrumentedTest` (`1/1 PASS`) criou a tabela v1 com registro legado sem `event_date`/`resolved_date`, aplicou `MIGRATION_1_2.migrate(db)`, confirmou que o registro legado foi preservado intacto com `NULL` nas duas novas colunas e validou a inserção e leitura de um novo registro com `event_date` e `resolved_date`.

### O que ainda falta
1. **`MigrationTestHelper` (`androidx.room:room-testing`):** `RoomMigration1To2InstrumentedTest` cria apenas a tabela `pre_analytical_interference_event` manualmente via `FrameworkSQLiteOpenHelperFactory`, sem abrir `ProstateTrackerDatabase` via `MigrationTestHelper` contra `1.json` e `2.json`. Logo, ainda não há validação automatizada de `TableInfo` completo pelo motor de validação de schema do Room.
2. **Teste unitário `Migration1To2Test.kt` (`:core:database`):** o arquivo importou `org.junit.Test` (JUnit 4), enquanto `:core:database` executa JUnit 5 (`useJUnitPlatform()`), fazendo com que a classe **não tenha sido executada** na rodada de testes de `:core:database` (consta apenas `UuidV7AndConvertersTest.xml`).

---

## 4. Consistência do Encerramento

| Verificação | Resultado | Evidência Factual |
| :--- | :---: | :--- |
| **Os 211 testes correspondem aos relatórios XML gerados?** | **Sim, com ressalva** | Soma exata dos 23 arquivos `TEST-*.xml` encontrados: **`211` testes, `0` falhas, `0` ignorados**. **Ressalvas:** (1) os 14 testes de `:app` (`AppArchitectureAndFlavorTest` + `InputMasksTest`) são contabilizados 2 vezes porque executam em `personalDebug` (`11:40:36`) e `storeNeutralDebug` (`11:40:38`) — total de **197 testes únicos**; (2) `Migration1To2Test.kt` não gerou XML por usar JUnit 4 em módulo JUnit 5. |
| **Os dois flavors foram compilados após as últimas correções?** | **Sim** | Últimos arquivos Kotlin editados: `DefaultClinicalEngine.kt` (`11:39:10`), `TemporalGuidanceResolver.kt` (`11:38:25`), `ClinicalEvaluationCoordinator.kt` (`11:38:25`). Ambos os APKs foram gerados **depois**: `app-personal-debug.apk` (`11:40:39`) e `app-storeNeutral-debug.apk` (`11:40:39`). DEX `storeNeutral` confirmado com `0` ocorrências de `:core:clinical-engine`. |
| **A auditoria independente foi realizada sobre a versão final do código?** | **Não** | A auditoria independente rodou **antes** das correções de `A-01`, `A-02`, `A-03`, `M-01`, `M-02`, `M-04`, `B-02` e `B-04`. Não houve 2ª rodada de reauditoria independente sobre o código final pós-correções. |
| **A migração está registrada no schema correto?** | **Sim** | `ProstateTrackerDatabase` (`version = 2`), `MIGRATION_1_2` em `DatabaseModule.kt:61`, `2.json` gerado pelo KSP. |
| **`versionCode` e `versionName` permaneceram inalterados?** | **Sim** | `app/build.gradle.kts:20–21`: `versionCode = 1`, `versionName = "1.0.0-v1"`. |
| **Houve publicação ou deploy externo?** | **Não** | Nenhuma publicação, assinatura release, deploy ou alteração externa foi executada. |

---

## 5. Recomendação Objetiva Final

**Veredito: `A.2 APROVADO COM RESSALVAS`**

O núcleo clínico (D1–D9, `TemporalFollowUpGuidance`, isolamento `storeNeutral`, Room `v2` e correções `A-01..A-03`) está sólido, compilado nos dois flavors e validado por testes automatizados. Contudo, **não é recomendável declarar aprovação plena** antes de resolver 3 pontos objetivos de fechamento (todos pequenos e de baixo risco):
1. **Corrigir o risco de snapshot obsoleto em `M-01`/`M-02`:** adicionar guarda `current.clinicalEvaluationError != null -> null` em `MainViewModel.observeLatestSnapshot()` e exibir banner discreto na UI para `clinicalEvaluationError`.
2. **Corrigir `Migration1To2Test.kt` para JUnit 5** (`org.junit.jupiter.api.Test`) para que realmente execute no Gradle, e planejar `MigrationTestHelper` (`room-testing`) para validação estrita de `1.json → 2.json`.
3. **Executar uma 2ª rodada rápida de auditoria independente** especificamente sobre o diff pós-correções (`A-01`, `A-02`, `A-03`, `M-01`, `M-02`, `M-04`) para encerramento formal sem ressalvas.
