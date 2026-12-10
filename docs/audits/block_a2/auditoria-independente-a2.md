# Auditoria Independente — Bloco A.2 (Registro e Resolução de Achados)

**Projeto:** Prostate Tracker  
**Data:** 09/12/2026  
**Auditor:** Subagente independente (`research` read-only)  
**Veredito Inicial:** `APROVADO COM RESSALVAS` (`0` Críticos, `3` Altos, `4` Médios, `4` Baixos, `2` Informativos)  
**Status Pós-Correções:** **Todos os `3` achados Altos (`A-01`, `A-02`, `A-03`) e `3` Médios (`M-01` parcial, `M-02`, `M-04`) + `B-02`/`B-04` corrigidos e validados com `211/211` testes unitários + builds `personalDebug` e `storeNeutralDebug` verdes.**

---

## Tabela de Achados e Resoluções

| ID | Severidade | Evidência (Arquivo / Linha) | Resumo do Achado | Ação Executada no Bloco A.2 | Status |
| :--- | :---: | :--- | :--- | :--- | :---: |
| **A-01** | **Alto** | `DefaultClinicalEngine.kt:1848–1949` | `snapshotIntegrityHash` não incluía `temporalGuidance`, `resolvedDate` nem `uses5AriStatus` | `TemporalGuidanceResolver.resolve` movido para antes do hash; incluídos `uses5AriStatus`, `interferenceEvents` (`eventDate`/`resolvedDate`) e campos canônicos de `temporalGuidance` no hash + teste `a01_snapshotIntegrityHashReflectsTemporalGuidanceAndResolvedDate` | **Resolvido** |
| **A-02** | **Alto** | `TemporalGuidanceResolver.kt:473–608` | Early-return ignorava biópsia simultânea a ITU resolvida e aceitava 1 evento resolvido quando outro do mesmo tipo estava sem `resolvedDate` | Refatorado para avaliar todas as categorias, exigir `resolvedDate` válida em **todos** os eventos clínicos do mesmo tipo e selecionar a janela mais conservadora (maior `earliestDate`) + teste `a02_multipleInterferencesChooseMostConservativeAndRequireAllResolved` | **Resolvido** |
| **A-03** | **Alto** | `DefaultClinicalEngine.kt:1337–1498`, `SyncModels.kt:497–512` | `validateInterferenceResolutionDate` não era chamada no Estágio 1 do motor nem na importação do Sync | Validação adicionada no Estágio 1 (`INVALID_INPUT` para `resolvedDate < eventDate` ou futura) e em `SyncPreAnalyticalInterferenceRecord.toEntity()` + teste `a03_invalidResolvedDateBeforeEventRejectedAtStage1` | **Resolvido** |
| **M-01** | **Médio** | `MainViewModel.kt:108, 1234–1251` | `clinicalEvaluationError` não resetado em `wipeAllLocalData()` e ainda não renderizado em tela | Reset em `wipeAllLocalData()` corrigido; renderização visual adiada por restrição de não redesenhar telas no Bloco A.2 | **Parcial (UI pendente para Bloco B)** |
| **M-02** | **Médio** | `ClinicalEvaluationCoordinator.kt`, `MainViewModel.kt:345` | Concorrência sem `Mutex` em `evaluateAndPersist` e `observeLatestSnapshot()` sem `toDomain()` | Adicionado `Mutex` em `ClinicalEvaluationCoordinator` e hidratação via `snapshotEntity.toDomain(...)` em `MainViewModel` | **Resolvido** |
| **M-03** | **Médio** | `RoomMigration1To2InstrumentedTest.kt` | Teste usa SQLite Android direto sem `MigrationTestHelper` completo do Room | Documentado como melhoria recomendada (`room-testing`) para próxima etapa; migração real validada em SQLite no `Pixel_7` | **Pendente (Baixo risco — schema `2.json` gerado pelo KSP)** |
| **M-04** | **Médio** | `TemporalGuidanceResolver.kt:332–348` | `RULE-FREQ-001` ausente de `suppressedRuleIds` em idosos e `RULE-EVO-001` não impedia janela de rotina P4 | Adicionado `"RULE-FREQ-001"` em `suppressedRuleIds` em `age >= individualizeAge` e tratamento explícito de `RULE-EVO-001` como `P2_CONFIRMATORY_REPEAT / INFORMATIONAL_ONLY` | **Resolvido** |
| **B-01** | **Baixo** | `TemporalGuidanceResolver.kt:273–281` | `ACS_2026` `maxAmount = 90 DAYS` vs. `plusMonths(3)` | Mantido intencionalmente para preservar `3 meses` calendário da ACS com `90` dias nominais | **Aceito** |
| **B-02** | **Baixo** | `TemporalGuidanceResolver.kt:177–180` | `suppressedRuleIds` omitia `RULE-PRE-002` sob `RULE-PRE-001` | Adicionado `if ("RULE-PRE-002" in triggeredIds) add("RULE-PRE-002")` | **Resolvido** |
| **B-03** | **Baixo** | `DefaultClinicalEngine.kt:442`, `ClinicalSnapshot.kt:83` | Reuso de `RULE-PRE-003` em 2 findings e `isIsolatedRiseAboveNadir` fora de `CalculatedIndicators` | Mantido para preservar exatamente as 30 regras catalogadas na v1 | **Aceito** |
| **B-04** | **Baixo** | `app/src/storeNeutral/.../FlavorModule.kt:81` | Expressão `false && BuildConfig.CLINICAL_ENGINE_ENABLED` redundante | Simplificado para `isClinicalInterpretationEnabled = false` | **Resolvido** |
