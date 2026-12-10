# Relatório de Encerramento — Bloco A.2
## Correções Clínicas e Estruturais do Motor + Contrato Temporal Tipado

**Projeto:** Prostate Tracker  
**Diretório:** `D:\dev\projetos\antigravity\prostate_tracker`  
**Data:** 09/12/2026  
**Referência:** Decisões D1–D9 aprovadas após encerramento do Bloco A.1 (`docs/audits/block_a1/`)

---

## 1. Resumo Executivo

O Bloco A.2 concluiu todas as correções clínicas, estruturais e de persistência previstas nas decisões **D1–D9**, mantendo rigorosamente a separação arquitetural `Motor clínico → Contrato temporal → (Futura Agenda) → (Futuras Notificações)`:

- **Eliminação de prazos artificiais:** removidos os intervalos numéricos inventados de `BR_CONJUNTAS_2026` (D1), `RULE-ABS-001` na BR (D2), pisos/interpolações da `EAU_2026` (D3) e `2–4 anos` da `USPSTF_2018` (D4); alinhado `UK_NSC_NICE_2026` à fonte primária `service.gov.uk` exigindo `BRCA2 + 45–61a + histórico familiar` sem ampliar por inferência (D5).
- **Distinção 5-ARI (D6):** criada orientação informativa dedicada (`PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR`, P3) para a 1ª elevação isolada acima do *nadir*, distinta de `RULE-PRE-003B` (P1, elevação confirmada), sem introduzir corte de 14 dias sem fonte primária.
- **Resolução de interferências (D7):** adicionado `resolvedDate: LocalDate?` (e `eventDate: LocalDate?`) ao domínio, Room (`version = 2`, `MIGRATION_1_2` não destrutiva, schema `2.json` exportado), `DomainInputValidator` e sincronização retrocompatível (`SyncPreAnalyticalInterferenceRecord`).
- **Contrato temporal tipado (D8):** criado `TemporalFollowUpGuidance` (JVM puro em `:core:model`) + `TemporalGuidanceResolver` (`:core:clinical-engine`), estritamente opt-in, sem datas fictícias e 100% isolado de `USER-INDICATOR-001`.
- **Correções técnicas D9:** `MT-01` (supressão de `RULE-FREQ-001` sob `RULE-PRE-001`/`RULE-PRE-002`/alta isolada pós-nadir), `MT-02` (precedência `RULE-PRE-001 > RULE-ABS-001`), `MT-03` (sem dupla conversão de `detectionLimitNgMl` em `NG_DL`/`PG_ML`), `DA-02` (`inputDigestSha256` completo), `DA-03` (UUID v7 por linha evitando colisão `A → B → A` no mesmo dia), `toDomain()` completo e `ClinicalEvaluationResult` explícito sem `runCatching` silencioso.
- **Auditoria independente:** todos os **3 achados Altos (`A-01`, `A-02`, `A-03`)** e os achados Médios (`M-01`, `M-02`, `M-04`) apontados pelo auditor independente foram corrigidos e validados com novos testes de regressão.

---

## 2. Situação de Cada Item D1–D9

| Item | Status | Implementação Realizada |
| :--- | :---: | :--- |
| **D1 (`BR_CONJUNTAS_2026`)** | Concluído | Removidos `2..4` e `4..8` anos em `DefaultClinicalEngine.computeGuidelineInterval`; resultado qualitativo individualizado (`INFORMATIONAL_ONLY`, `allowsManualPhysicianDate = true`). |
| **D2 (`RULE-ABS-001`)** | Concluído | `BR_CONJUNTAS_2026` alterado para `"CONFIRM_REPEAT_QUALITATIVE"` em `GuidelineProfilesData.kt`; apenas `ACS_2026` (`cancer.org`, 2 sem–3m) gera janela condicional opt-in. |
| **D3 (`EAU_2026`)** | Concluído | Apenas marcos literais da EAU (`uroweb.org`): `2 anos` (`>1,0` aos `<=45a` ou `>2,0` aos `>=60a`) e `até 8 anos` (`minAmount = null, maxAmount = 8`, sem piso de 4a); ramo intermediário qualitativo. |
| **D4 (`USPSTF_2018`)** | Concluído | Removido `2..4` anos em `computeGuidelineInterval`; mantida recomendação qualitativa (`USPSTF_GRADE_C_SHARED_DECISION_QUALITATIVE`). |
| **D5 (`UK_NSC_NICE_2026`)** | Concluído | Fonte primária verificada em `view-health-screening-recommendations.service.gov.uk`: exige `BRCA2` + `45–61a` + `hasFamilyHistoryProstateCancer == true`; sem histórico familiar confirmado não gera prazo temporal. |
| **D6 (5-ARI / `RULE-PRE-003B`)** | Concluído | Adicionado `isIsolatedRiseAboveNadir` em `ClinicalMath.FiveAriNadirResult` e `RuleMessageKey.PRE_FIVE_ARI_ISOLATED_RISE_ABOVE_NADIR` (EN/PT-BR); `RULE-PRE-003B` preservada sem alteração silenciosa de critério. |
| **D7 (`resolvedDate` + Room v2)** | Concluído | `eventDate`/`resolvedDate` em `PreAnalyticalInterferenceEvent`, `PreAnalyticalInterferenceEntity`, `MIGRATION_1_2` (`version = 2`), `SyncPreAnalyticalInterferenceRecord` e `DomainInputValidator.validateInterferenceResolutionDate`. Sem `resolvedDate`, janela pós-infecção fica bloqueada (`MISSING_INTERFERENCE_RESOLUTION_DATE`). |
| **D8 (Contrato temporal)** | Concluído | `TemporalFollowUpGuidance` + `TemporalWindowSpec` (JVM puro, opt-in obrigatório, sem datas fictícias, `isPersonalIndicatorExcluded = true`). |
| **D9 (`MT-01..03`, `DA-02..03`)** | Concluído | Todas as 5 correções implementadas + `Mutex` no coordenador, `toDomain()` completo e `ClinicalEvaluationResult.Failure`. |

---

## 3. Resultados de Testes e Builds (Números Reais)

- **Suíte global unitária (JVM + Android local — 10 módulos, 23 arquivos XML):** **`211 / 211` aprovados (`0` falhas, `0` ignorados)**.
- **Teste instrumentado real no emulador `Pixel_7(AVD) - 16`:** `RoomMigration1To2InstrumentedTest` — **`1 / 1` aprovado** (`BUILD SUCCESSFUL`).
- **Builds Debug dos dois flavors:** `:app:assemblePersonalDebug` e `:app:assembleStoreNeutralDebug` — **`BUILD SUCCESSFUL`**.
- **Isolamento físico do flavor `storeNeutral`:** verificado via `storeNeutralDebugRuntimeClasspath` (zero dependência de `:core:clinical-engine`) e inspeção binária de todos os `.dex` de `app-storeNeutral-debug.apk` (**`0` ocorrências** de `clinicalengine`, `DefaultClinicalEngine` ou `TemporalGuidanceResolver`).
- **Versões e limites de escopo:** `versionCode = 1`, `versionName = "1.0.0-v1"` intactos; nenhuma agenda, notificação ou `WorkManager` clínico implementado.

---

## 4. Pendências e Riscos Conhecidos para a Futura Agenda (Bloco B)

1. **`M-01` (parcial — exibição visual de `clinicalEvaluationError`):** `MainUiState.clinicalEvaluationError` está preenchido e resetado no wipe, mas a renderização visual do banner de erro em `T04`/`T07` fica para a etapa de UI (este bloco não redesenhou telas).
2. **`M-03` (validação `MigrationTestHelper` completo com `1.json`/`2.json`):** `RoomMigration1To2InstrumentedTest` validou a migração real em SQLite Android preservando registros legados; recomenda-se adicionar `androidx.room:room-testing` (`MigrationTestHelper`) em etapa futura para validação automática de `TableInfo` contra todos os JSONs de schema.
3. **PDF integral de `BR_CONJUNTAS_2026`:** mantém-se como pendência documental externa caso o proprietário deseje reintroduzir `4–6 semanas` em `RULE-ABS-001` com citação literal.
4. **Campo específico de histórico familiar de mama/ovário/pâncreas (`UK_NSC_NICE_2026`):** o perfil atual modela `hasFamilyHistoryProstateCancer`; pacientes *BRCA2* com histórico apenas de mama/ovário/pâncreas ficam conservadoramente sem sugestão automática até eventual ampliação de cadastro.
