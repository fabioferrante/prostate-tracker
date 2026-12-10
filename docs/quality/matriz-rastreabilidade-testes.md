# Matriz de Rastreabilidade de Testes — Prostate Tracker (Etapa 2)

**Data:** 05/12/2026  
**Origem:** [plano-testes.md](plano-testes.md) (`TC-001` a `TC-088`) e [regras-clinicas.md](../clinical/regras-clinicas.md) (`RULE-*`)

---

## 1. Mapeamento por Fase de Implementação

| Faixa de Casos | Quantidade | Domínio | Fase | Módulo Gradle | Classe(s) de Teste Alvo |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **`TC-001` a `TC-037`** | 37 | 29 regras clínicas (`RULE-GATE-001`, `PRE`, `ABS`, `EVO`, `FREE`, `DENS`, `RISK`, `FREQ`, `DATA`) + subcondição `RULE-PRE-003B` | **Fase 2.1** | `:core:clinical-engine` | `ClinicalEngineRulesTest` (JUnit 5 JVM) |
| **`TC-038` a `TC-050`** | 13 | Fórmulas `BigDecimal`, indetectáveis, unidades (`ng/mL`, `µg/L`, `ng/dL`, `pg/mL`), elipsoide, valores limítrofes e janela PSAV/5-ARI | **Fase 2.1** | `:core:clinical-engine` | `ClinicalMathIndicatorsTest` (JUnit 5 JVM) |
| **`TC-051` a `TC-060`** | 10 | Sincronização Google Drive `appDataFolder`, E2EE AES-256-GCM + AAD 5 campos, Dual-Wrap, conflitos sem LWW silencioso e *Fail-Safe* oncológico | **Fase 2.4** | `:core:sync` / `:core:security` | `VaultCryptoTest`, `SyncConflictResolverTest`, `DriveSyncOrchestratorTest` |
| **`TC-061` a `TC-070`** | 10 | SQLCipher, Keystore StrongBox→TEE, Tink + Proto DataStore, `allowBackup=false`, `FLAG_SECURE`, sanitização, `FileProvider` e flavors `personal`/`storeNeutral` | **Fase 2.2 / 2.5 / 2.2-Ref** | `:app` (`androidTest`) | `SecurityAndPersistenceInstrumentedTest` *(8/8 PASS reais no `Pixel_7 Android 16`)* |
| **`TC-071` a `TC-077`** | 7 | Máquina de estados `SessionLockManager` / `BiometricPrompt` + `CryptoObject`, anti-loop, relógio monotônico, lockout e invalidação de chave | **Fase 2.2** | `:core:security` | `SessionLockManagerTest` *(7/7 PASS JVM)* |
| **`TC-078` a `TC-088`** | 11 | Internacionalização PT-BR/EN (`MessageKey`), aparência Claro/Escuro/Sistema nas 17 telas (`T01`–`T17`), anti-semáforo, WCAG AA, alvos `>= 48dp`, `fontScale 200%` e TalkBack | **Fase 2.3 / 2.5 / 2.2-Ref** | `:core:ui` / `:core:designsystem` / `:app` (`androidTest`) | `ClinicalMessageResolverTest` *(5/5)*, `LocaleFormattersTest` *(6/6)*, `DesignSystemTokensTest` *(4/4)*, `UiAccessibilityAndFunctionalInstrumentedTest` *(6/6 PASS reais no `Pixel_7 Android 16`)* |
| **Etapa 2.2 (`USER-INDICATOR-001` & Validação)** | 74+ | Indicador Pessoal (`enabled=false`/`threshold=null` por padrão, rejeição `<= 0`, isolamento do motor oficial), `DomainInputValidator`, validação pós-pull no Sync, `Stage22VisualEvidenceInstrumentedTest` (10 PNGs) | **Etapa 2.2** | `:core:model` / `:core:security` / `:core:sync` / `:app` | `PersonalAttentionEvaluatorTest` *(35/35)*, `DomainInputValidatorTest` *(12/12)*, `SecurePreferencesStoreTest` *(13/13)*, `InputMasksTest` *(8/8)*, `Stage22VisualEvidenceInstrumentedTest` *(1/1 — 10 PNGs PASS no `Pixel_7 Android 16`)* |

**Total:** **88 casos sintéticos (`TC-001` a `TC-088`)**, 100% fictícios, sem nenhum dado pessoal real.

---

## 2. Rastreabilidade Detalhada — Fase 2.1 (`TC-001` a `TC-050`)

- **Gate Oncológico:** `TC-001` (diagnóstico prévio CaP → `ONCOLOGY_BLOCKED`), `TC-002` (pós-prostatectomia/vigilância ativa → `ONCOLOGY_BLOCKED` com modo documental neutro liberado).
- **Pré-analíticas, 5-ARIs e Comparabilidade:** `TC-003` (prostatite/ITU/biópsia < 6 sem), `TC-004` (ejaculação/ciclismo < 48h), `TC-005` (5-ARI < 6 meses), `TC-006` (5-ARI ≥ 6 meses estável no *nadir*, sem `×2`), `TC-007` (5-ARI ≥ 6 meses com elevação confirmada sobre o *nadir* → `RULE-PRE-003B`), `TC-008` (troca de laboratório/calibração `WHO 96/670` vs `Hybritech`), `TC-009` (unidade `ng/dL` convertida corretamente), `TC-010` (`PSA_livre > PSA_total` → `INVALID_INPUT`).
- **PSA Absoluto e Diretrizes:** `TC-011` (`BR_CONJUNTAS_2026` 1ª elevação → repetição 4–6 sem), `TC-012` (elevação persistente confirmada → avaliação urológica), `TC-013` (`PSA > 10,0 ng/mL` → avaliação prioritária), `TC-014` (`PSA < 3,0 ng/mL` estável com ressalva de não-exclusão), `TC-015` (divergência explícita entre `BR_CONJUNTAS_2026` / `EAU_2026` / `AUA_SUO_2026` / `USPSTF_2018` / `MS_INCA_BR`), `TC-016` (`ACS_2026` 50–69 anos), `TC-017` (`NCCN_2026` início aos 45 anos), `TC-018` (`UK_NSC_NICE_2026` *BRCA2* 45–61 anos).
- **Evolução e Cinética:** `TC-019` (elevação abrupta > RCV 50% + Δ ≥ 0,5), `TC-020` (PSAV OLS válida com ≥ 3 pontos e ≥ 18 meses), `TC-021` (veto de biópsia por PSAV isolada com PSA absoluto baixo), `TC-022` (redução de PSA não exclui câncer).
- **%fPSA e PSAD / PI-RADS:** `TC-023` (`%fPSA` na zona cinzenta 4–10 ng/mL, baixo `< 15%`), `TC-024` (`%fPSA` fora da zona cinzenta), `TC-025` (`PSAD >= 0,15` com volume RM válido ≤ 12m), `TC-026` (`PSAD` com volume > 12m vencido / US vs RM), `TC-027` (matriz PI-RADS 3 × PSAD ≥ 0,15 vs < 0,10 e divergência força RMmp).
- **Risco, Periodicidade e Insuficiência:** `TC-028` (ancestralidade negra / histórico familiar → início precoce 45 anos), `TC-029` (mutação *BRCA2* / *HOXB13* / Lynch / PRS alto), `TC-030` (sintomas LUTS/hematúria ou DRE suspeito → avaliação presencial), `TC-031` (intervalo EAU 8 anos para PSA < 1,0 aos 40–59 vs 2 anos ACS), `TC-032` (idade ≥ 70 anos + alerta de expectativa de vida não estimável pelo app), `TC-033` (divergência DRE SBU vs AUA 2026), `TC-034` (PSAV bloqueada com apenas 2 exames → `INSUFFICIENT_DATA`), `TC-035` (PSAV bloqueada com intervalo < 18 meses → `INSUFFICIENT_DATA`), `TC-036` (ausência de método/laboratório → metadados faltantes), `TC-037` (exame único sem histórico prévio → sem variação/PSAV).
- **Precisão Matemática e Limítrofes (`TC-038` a `TC-050`):** `TC-038` (indetectável `< 0,01` sem divisão por zero), `TC-039` (indetectável `< 0,05` preservado sem coerção a zero), `TC-040` (volume elipsoide $L \times W \times H \times 0{,}52$), `TC-041` (`pg/mL` → `ng/mL`), `TC-042` (`BigDecimal` `HALF_UP` exato), `TC-043` (`2,99` vs `3,00`), `TC-044` (`3,99` vs `4,00`), `TC-045` (`9,99` vs `10,00`), `TC-046` (`PSA_livre == PSA_total` → `100,0%`), `TC-047` (idades limítrofes 44/45/49/50/69/70), `TC-048` (janela 13d vs 14d de repetição confirmatória), `TC-049` (janela 179d vs 180d de estabilização 5-ARI), `TC-050` (janela 547d vs 548d para PSAV + bloqueio de PSAV quando há transição de 5-ARI na janela).
