# Modelo de Dados e Persistência Local — Prostate Tracker

> **Status:** Oficial — Especificação de Schema Room/SQLCipher (Etapa 1)  
> **Data de referência:** 05/12/2026  
> **Engine:** Room (KSP) sobre SQLCipher for Android (`net.zetetic:sqlcipher-android`, AES-256-CBC + HMAC-SHA512 por página).  
> **Referências cruzadas:** [arquitetura-android.md](arquitetura-android.md), [seguranca.md](seguranca.md), [sincronizacao-google.md](sincronizacao-google.md).

---

## 1. Convenções Estruturais de Modelagem

Para sustentar operação **100% offline-first**, **sincronização multi-dispositivo sem servidor**, **precisão clínica** e **auditabilidade histórica**, o schema impõe seis convenções obrigatórias:

1. **Chaves Primárias em UUID v7 (`TEXT`, 36 caracteres):** Todas as entidades sincronizáveis utilizam UUID v7 (RFC 9562), eliminando colisões entre dispositivos offline e mantendo ordenação cronológica aproximada (evitando fragmentação severa de índices B-Tree no SQLite).
2. **Datas Clínicas vs. Timestamps de Auditoria:**
   - **Datas civis/clínicas** (`collection_date`, `birth_date`, `start_date`, `end_date`, `exam_date`): armazenadas como `TEXT` ISO-8601 (`YYYY-MM-DD`, mapeadas para `java.time.LocalDate`). **Proibido** usar epoch millis em datas de coleta, pois mudanças de fuso horário deslocam o dia do exame.
   - **Timestamps técnicos/auditoria** (`created_at`, `updated_at`, `deleted_at`, `evaluated_at`): armazenados como `INTEGER` (`Long`, epoch milliseconds em UTC).
3. **Precisão Numérica Decimal (`BigDecimal` como `TEXT` canônico):**
   - **Proibido** persistir valores clínicos de PSA, volume prostático ou doses como `REAL` (`Float`/`Double`) devido a imprecisões de ponto flutuante binário IEEE-754 (ex.: `0.1 + 0.2 != 0.3`), que corrompem comparações exatas, hashes de integridade e serialização de sync.
   - Todos os valores numéricos clínicos são persistidos como `TEXT` decimal canônico (ex.: `"3.42"`, `"0.7200"`, sem zeros supérfluos na entrada ou escala fixa padronizada nas saídas calculadas) e convertidos via `TypeConverter` para `java.math.BigDecimal`. Cálculos derivados da v1 (regressão linear OLS na `PSAV`, `%fPSA`, `PSAD` com volume elipsoide, variações $\Delta\text{PSA}$/$\Delta\%\text{PSA}$ e monitoramento do *nadir* sob 5-ARI) utilizam `BigDecimal` com arredondamento explícito (`RoundingMode.HALF_UP`) ao persistir. *(Nota de escopo v1: o Tempo de Duplicação do PSA — `PSADT` — e o ajuste multiplicativo `×2` para 5-ARIs são expressamente excluídos da v1; eventual suporte a `PSADT` pertence apenas a uma futura v2 oncológica.)*
4. **Soft-Delete (Tombstones) para Sincronização Segura:** Nenhuma entidade sincronizável sofre `DELETE` físico direto na interação do usuário. Exclusões gravam `deleted_at = <utc_millis>` e incrementam `revision`, permitindo que o motor de sincronização propague o *tombstone* aos demais dispositivos sem ressuscitar exames apagados.
5. **Preservação Histórica Imutável (*Append-Only*):** As tabelas `rule_catalog_snapshot` e `clinical_interpretation_snapshot` são estritamente **imutáveis**. Quando novas diretrizes são adotadas ou um exame é editado, gera-se um **novo** snapshot — análises passadas permanecem intactas para auditoria clínica e comparação temporal.
6. **Proteção contra Vazamento em Logs:** Todas as `@Entity` do Room sobrescrevem `toString()` para emitir apenas identificadores opacos (ex.: `PsaExamEntity(id=***)`), em conformidade com [seguranca.md](seguranca.md).

---

## 2. Diagrama Entidade-Relacionamento (ER)

```mermaid
erDiagram
    PATIENT_PROFILE ||--o{ PSA_EXAM : "possui"
    PATIENT_PROFILE ||--o{ MEDICATION_RECORD : "utiliza"
    PATIENT_PROFILE ||--o{ CLINICAL_CONDITION : "registra"
    PATIENT_PROFILE ||--o{ COMPLEMENTARY_EXAM : "realiza"
    PATIENT_PROFILE ||--o{ CLINICAL_INTERPRETATION_SNAPSHOT : "recebe"

    LABORATORY ||--o{ PSA_EXAM : "executa"
    PSA_EXAM ||--o{ PRE_ANALYTICAL_INTERFERENCE_EVENT : "contem"
    PSA_EXAM ||--o{ CLINICAL_INTERPRETATION_SNAPSHOT : "dispara"
    RULE_CATALOG_SNAPSHOT ||--o{ CLINICAL_INTERPRETATION_SNAPSHOT : "versiona"

    PATIENT_PROFILE {
        text id PK
        text display_name
        text birth_date
        text guideline_profile
        integer high_polygenic_risk_score
        integer has_luts
        integer has_visible_hematuria
        integer has_suspicious_dre
        integer has_prior_prostate_cancer_diagnosis
        integer on_active_surveillance
        integer has_prior_radical_prostatectomy
        integer has_prior_prostate_radiotherapy
        integer on_androgen_deprivation_therapy
        text prior_cancer_diagnosis_date
        text lgpd_consent_version
        integer updated_at
        integer deleted_at
    }

    LABORATORY {
        text id PK
        text name
        text normalized_name
        text default_assay_method
        text calibration_standard
        integer deleted_at
    }

    PSA_EXAM {
        text id PK
        text patient_id FK
        text laboratory_id FK
        text collection_date
        text original_unit
        integer is_undetectable
        text detection_limit_ng_ml
        text psa_total_ng_ml
        text psa_free_ng_ml
        text assay_method_snapshot
        integer revision
        integer deleted_at
    }

    PRE_ANALYTICAL_INTERFERENCE_EVENT {
        text id PK
        text exam_id FK
        text interference_type
        integer hours_before_collection
        integer deleted_at
    }

    MEDICATION_RECORD {
        text id PK
        text patient_id FK
        text medication_class
        text start_date
        text end_date
        text status
        integer deleted_at
    }

    CLINICAL_CONDITION {
        text id PK
        text patient_id FK
        text condition_type
        text onset_date
        text resolution_date
        integer is_active
        integer deleted_at
    }

    COMPLEMENTARY_EXAM {
        text id PK
        text patient_id FK
        text exam_type
        text exam_date
        text prostate_volume_ml
        text length_cm
        text width_cm
        text height_cm
        integer pirads_score
        text biopsy_result_category
        integer deleted_at
    }

    RULE_CATALOG_SNAPSHOT {
        text catalog_version_id PK
        text engine_version
        text effective_date
        text ruleset_sha256
        integer created_at
    }

    CLINICAL_INTERPRETATION_SNAPSHOT {
        text id PK
        text patient_id FK
        text trigger_exam_id FK
        text rule_catalog_version_id FK
        text guideline_profile
        integer evaluated_at
        text engine_status
        text input_digest_sha256
        integer is_latest_for_trigger
    }

    SYNC_METADATA {
        text key PK
        text account_hash
        text last_manifest_etag
        text last_hlc
        integer last_sync_at
        text status
    }

    SYNC_OUTBOX {
        text id PK
        text entity_type
        text entity_id
        text operation
        text hlc_timestamp
        integer created_at
    }

    SYNC_CONFLICT_LOG {
        text id PK
        text entity_type
        text entity_id
        text local_payload_json
        text remote_payload_json
        text resolution_status
        integer detected_at
    }
```

---

## 3. Especificação Detalhada das Tabelas Room/SQLite

### 3.1. `patient_profile` (`PatientProfileEntity`)
Armazena o perfil clínico do titular (na v1 há 1 perfil principal, mas modelado com UUID para suportar restauração e eventual multi-perfil familiar futuro sem quebrar o schema).

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7 do perfil. |
| `display_name` | `TEXT` | Sim | Nome de saudação opcional exibido no Dashboard (`T04`). |
| `birth_date` | `TEXT` | Não | Data de nascimento ISO-8601 (`YYYY-MM-DD`). Base para idade exata na data de cada coleta. |
| `guideline_profile` | `TEXT` | Não | Enum do perfil de diretriz clínica ativo (8 perfis de `regras-clinicas.md`): `BR_CONJUNTAS_2026` (padrão no Brasil), `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`, `USPSTF_2018`, `UK_NSC_NICE_2026`. |
| `family_history_first_degree` | `TEXT` | Não | Enum: `NONE`, `FATHER`, `BROTHER`, `MULTIPLE_FIRST_DEGREE`, `UNKNOWN`. |
| `family_history_min_age_at_dx` | `INTEGER` | Sim | Idade mínima do familiar de 1º grau ao diagnóstico (se conhecida; relevante para risco precoce < 65 anos). |
| `hereditary_mutations_json` | `TEXT` | Não | Array JSON de enums: `BRCA1`, `BRCA2`, `LYNCH_SYNDROME`, `HOXB13`, `OTHER_DNA_REPAIR`, `NONE`, `UNKNOWN`. |
| `high_polygenic_risk_score` | `INTEGER` | Sim | Boolean nullable (`0`/`1`/`NULL` — `NULL` = não informado). Alimenta estratificação de alto risco genético (`RULE-RISK-002`). |
| `ancestry_risk_factor` | `TEXT` | Não | Enum: `STANDARD`, `AFRICAN_DESCENT_HIGHER_RISK`, `NOT_DECLARED`. |
| `has_luts` | `INTEGER` | Sim | Boolean nullable (`0`/`1`/`NULL`). Presença de sintomas do trato urinário inferior (`RULE-RISK-003`). |
| `has_visible_hematuria` | `INTEGER` | Sim | Boolean nullable (`0`/`1`/`NULL`). Presença de hematúria macroscópica/visível (`RULE-RISK-003`). |
| `has_suspicious_dre` | `INTEGER` | Sim | Boolean nullable (`0`/`1`/`NULL`). Toque retal suspeito relatado por médico (`RULE-RISK-003`). |
| `has_prior_negative_biopsy` | `INTEGER` | Não | Boolean (`0`/`1`). |
| `has_prior_prostate_cancer_diagnosis` | `INTEGER` | Não | **Flag oncológica crítica 1/5 (`RULE-GATE-001`).** `1` bloqueia 100% do motor preventivo (`ONCOLOGY_BLOCKED` / `T02`). Regra **Fail-Safe (`true` vence `false`)** no sync. |
| `on_active_surveillance` | `INTEGER` | Não | **Flag oncológica crítica 2/5 (`RULE-GATE-001`).** Boolean (`0`/`1`, padrão `0`). Em vigilância ativa por câncer de próstata. Regra **Fail-Safe (`true` vence `false`)** no sync. |
| `has_prior_radical_prostatectomy` | `INTEGER` | Não | **Flag oncológica crítica 3/5 (`RULE-GATE-001`).** Boolean (`0`/`1`, padrão `0`). Histórico de prostatectomia radical. Regra **Fail-Safe (`true` vence `false`)** no sync. |
| `has_prior_prostate_radiotherapy` | `INTEGER` | Não | **Flag oncológica crítica 4/5 (`RULE-GATE-001`).** Boolean (`0`/`1`, padrão `0`). Histórico de radioterapia prostática. Regra **Fail-Safe (`true` vence `false`)** no sync. |
| `on_androgen_deprivation_therapy` | `INTEGER` | Não | **Flag oncológica crítica 5/5 (`RULE-GATE-001`).** Boolean (`0`/`1`, padrão `0`). Em terapia de privação androgênica (ADT). Regra **Fail-Safe (`true` vence `false`)** no sync. |
| `prior_cancer_diagnosis_date` | `TEXT` | Sim | Data ISO-8601 (`YYYY-MM-DD`), preenchida quando qualquer uma das flags oncológicas acima for `1` (se conhecida). |
| `lgpd_consent_version` | `TEXT` | Não | Versão do termo informativo e aviso de privacidade aceito no onboarding (`T01`). |
| `lgpd_consent_accepted_at` | `INTEGER` | Não | Epoch ms UTC do aceite. |
| `created_at` / `updated_at` / `deleted_at` | `INTEGER` | Não/Não/Sim | Auditoria e tombstone. |
| `revision` / `hlc_timestamp` / `origin_device_id` | `INTEGER`/`TEXT`/`TEXT` | Não | Controle de concorrência para sync. |

---

### 3.2. `laboratory` (`LaboratoryEntity`)
Catálogo local de laboratórios utilizados pelo paciente (alimenta autocomplete em `T08` e detecção de mudança de método/calibração entre exames consecutivos).

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7. |
| `name` | `TEXT` | Não | Nome exibido (ex.: `"Fleury"`, `"Albert Einstein"`). |
| `normalized_name` | `TEXT` | Não | Nome normalizado (lowercase, sem acentos) para busca/deduplicação. **Índice:** `idx_lab_normalized_name`. |
| `default_assay_method` | `TEXT` | Não | Enum: `CHEMILUMINESCENCE`, `ECLIA`, `ELISA`, `IMMUNOFLUORESCENCE`, `OTHER`, `UNKNOWN`. |
| `calibration_standard` | `TEXT` | Não | Enum: `WHO_96_670`, `HYBRITECH`, `OTHER`, `UNKNOWN`. (A diferença entre calibração WHO e Hybritech pode alterar o PSA em ~10–20%.) |
| `notes` | `TEXT` | Sim | Observações opcionais sobre o laboratório. |
| `created_at` / `updated_at` / `deleted_at` | `INTEGER` | Não/Não/Sim | Auditoria e tombstone. |
| `revision` / `hlc_timestamp` / `origin_device_id` | `INTEGER`/`TEXT`/`TEXT` | Não | Metadados de sync. |

---

### 3.3. `psa_exam` (`PsaExamEntity`)
Entidade central de exames laboratoriais de PSA. Armazena estritamente **dados observados** do laudo.

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7. |
| `patient_id` | `TEXT` (FK) | Não | Referência a `patient_profile(id)` (`ON DELETE RESTRICT`). |
| `laboratory_id` | `TEXT` (FK) | Sim | Referência a `laboratory(id)` (`ON DELETE SET NULL`). |
| `collection_date` | `TEXT` | Não | Data da coleta ISO-8601 (`YYYY-MM-DD`). |
| `original_unit` | `TEXT` | Não | Enum: `NG_ML`, `UG_L`, `NG_DL`, `PG_ML` (fatores para `ng/mL`: `NG_ML = ×1`, `UG_L = ×1`, `NG_DL = ×0,01`, `PG_ML = ×0,001`; preservado para fidelidade ao laudo conforme `RULE-PRE-005`). |
| `is_undetectable` | `INTEGER` | Não | Boolean (`0`/`1`, padrão `0`). Indica resultado abaixo do limite de quantificação do ensaio (ex.: `< 0,01 ng/mL`, atendendo `TC-038`/`TC-039`). |
| `detection_limit_ng_ml` | `TEXT` | Sim | `BigDecimal` canônico normalizado em `ng/mL` (`> 0`). Obrigatório quando `is_undetectable = 1` (ex.: `"0.01"` para laudo `< 0,01 ng/mL`); nulo quando `is_undetectable = 0`. |
| `psa_total_original` | `TEXT` | Sim | `BigDecimal` canônico exatamente como digitado pelo usuário. Restrição: `> 0` quando `is_undetectable = 0`; permite `NULL` ou `"0"` quando `is_undetectable = 1` (com `detection_limit_ng_ml > 0`). |
| `psa_total_ng_ml` | `TEXT` | Sim | `BigDecimal` canônico normalizado em `ng/mL` (consumido pelo motor clínico). `> 0` quando `is_undetectable = 0`; `NULL` ou `"0"` quando `is_undetectable = 1` (caso em que o motor usa `is_undetectable = true` + `detection_limit_ng_ml`). |
| `psa_free_original` | `TEXT` | Sim | `BigDecimal` canônico opcional (`>= 0` e `<= psa_total_original`). |
| `psa_free_ng_ml` | `TEXT` | Sim | `BigDecimal` canônico normalizado em `ng/mL`. |
| `assay_method_snapshot` | `TEXT` | Não | Enum do método analítico usado neste exame específico (desacoplado de alterações futuras no cadastro do laboratório). |
| `calibration_snapshot` | `TEXT` | Não | Enum da calibração (`WHO_96_670`, `HYBRITECH`, `UNKNOWN`) neste exame. |
| `lab_ref_range_min_ng_ml` | `TEXT` | Sim | Limite inferior de referência impresso no laudo (`BigDecimal`). |
| `lab_ref_range_max_ng_ml` | `TEXT` | Sim | Limite superior de referência impresso no laudo (`BigDecimal`). |
| `lab_protocol_code` | `TEXT` | Sim | Número de protocolo/laudo opcional (ex.: `"#4029"`). |
| `clinical_event_tag` | `TEXT` | Sim | Enum opcional para marcador visual no gráfico longitudinal (`T07`): `FIVE_ARI_STARTED`, `FIVE_ARI_STOPPED`, `BIOPSY_PERFORMED`, `MRI_PERFORMED`, `PROSTATITIS_EPISODE`, `LAB_CHANGED`, `OTHER`. |
| `notes` | `TEXT` | Sim | Notas livres do paciente (podem ser omitidas seletivamente no PDF `T14`). |
| `attachment_ref_id` | `TEXT` | Sim | Referência ao arquivo cifrado em `filesDir/vault_attachments/<ref>.enc` (Tink `StreamingAead`). |
| `attachment_sha256` | `TEXT` | Sim | SHA-256 do anexo original em texto claro (para deduplicação e integridade no sync). |
| `created_at` / `updated_at` / `deleted_at` | `INTEGER` | Não/Não/Sim | Auditoria e tombstone. |
| `revision` / `hlc_timestamp` / `origin_device_id` | `INTEGER`/`TEXT`/`TEXT` | Não | Metadados de sync. |

**Índices obrigatórios:**
- `idx_psa_exam_patient_date`: `(patient_id, collection_date DESC, deleted_at)` — acelera Dashboard (`T04`), Histórico (`T07`) e consultas do motor clínico.
- `idx_psa_exam_lab`: `(laboratory_id)`.

---

### 3.4. `pre_analytical_interference_event` (`PreAnalyticalInterferenceEventEntity`)
Registra fatores pré-analíticos que podem elevar transitoriamente o PSA, vinculados diretamente a um exame específico.

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7. |
| `exam_id` | `TEXT` (FK) | Não | Referência a `psa_exam(id)` (`ON DELETE CASCADE`). |
| `interference_type` | `TEXT` | Não | Enum: `EJACULATION_LT_48H`, `CYCLING_VIGOROUS_EXERCISE`, `DRE_RECENT`, `CYSTOSCOPY_OR_CATHETER`, `PROSTATE_BIOPSY_RECENT`, `ACTIVE_UTI_OR_PROSTATITIS`, `URINARY_RETENTION`, `OTHER`. |
| `hours_before_collection` | `INTEGER` | Sim | Intervalo aproximado em horas antes da coleta (quando informado). |
| `notes` | `TEXT` | Sim | Detalhe opcional. |
| `created_at` / `updated_at` / `deleted_at` | `INTEGER` | Não/Não/Sim | Auditoria e tombstone. |
| `revision` / `hlc_timestamp` / `origin_device_id` | `INTEGER`/`TEXT`/`TEXT` | Não | Metadados de sync. |

**Índice:** `idx_interference_exam` em `(exam_id, deleted_at)`.

---

### 3.5. `medication_record` (`MedicationRecordEntity`)
Histórico longitudinal de medicações com impacto no PSA — crucial para detectar uso de inibidores de 5-alfa-redutase (finasterida/dutasterida) ativos na data de cada coleta.

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7. |
| `patient_id` | `TEXT` (FK) | Não | Referência a `patient_profile(id)`. |
| `medication_class` | `TEXT` | Não | Enum: `FIVE_ARI_FINASTERIDE`, `FIVE_ARI_DUTASTERIDE`, `ALPHA_BLOCKER`, `TESTOSTERONE_THERAPY`, `OTHER`. |
| `medication_name` | `TEXT` | Não | Nome comercial ou genérico informado. |
| `dose_mg` | `TEXT` | Sim | `BigDecimal` canônico (ex.: `"5.0"`, `"1.0"`, `"0.5"` — importante para diferenciar finasterida 1 mg alopecia vs 5 mg HPB, ambos podendo reduzir PSA). |
| `start_date` | `TEXT` | Não | Data de início ISO-8601 (`YYYY-MM-DD`). |
| `end_date` | `TEXT` | Sim | Data de término ISO-8601 (`YYYY-MM-DD`), nula se em uso contínuo. |
| `status` | `TEXT` | Não | Enum: `ACTIVE`, `DISCONTINUED`, `PAUSED`. |
| `notes` | `TEXT` | Sim | Observações opcionais. |
| `created_at` / `updated_at` / `deleted_at` | `INTEGER` | Não/Não/Sim | Auditoria e tombstone. |
| `revision` / `hlc_timestamp` / `origin_device_id` | `INTEGER`/`TEXT`/`TEXT` | Não | Metadados de sync. |

**Índice:** `idx_med_patient_dates` em `(patient_id, start_date, end_date, deleted_at)`.

---

### 3.6. `clinical_condition` (`ClinicalConditionEntity`)
Registra condições urológicas benignas e procedimentos que influenciam a leitura longitudinal do PSA.

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7. |
| `patient_id` | `TEXT` (FK) | Não | Referência a `patient_profile(id)`. |
| `condition_type` | `TEXT` | Não | Enum: `BPH`, `ACUTE_PROSTATITIS`, `CHRONIC_PROSTATITIS`, `UTI`, `ACUTE_URINARY_RETENTION`, `TURP_OR_BPH_SURGERY`, `PROSTATE_BIOPSY`, `OTHER`. |
| `onset_date` | `TEXT` | Não | Data de início/ocorrência ISO-8601 (`YYYY-MM-DD`). |
| `resolution_date` | `TEXT` | Sim | Data de resolução ISO-8601 (`YYYY-MM-DD`), nula se crônica/ativa. |
| `is_active` | `INTEGER` | Não | Boolean (`0`/`1`). |
| `notes` | `TEXT` | Sim | Observações opcionais. |
| `created_at` / `updated_at` / `deleted_at` | `INTEGER` | Não/Não/Sim | Auditoria e tombstone. |
| `revision` / `hlc_timestamp` / `origin_device_id` | `INTEGER`/`TEXT`/`TEXT` | Não | Metadados de sync. |

**Índice:** `idx_condition_patient` em `(patient_id, onset_date DESC, deleted_at)`.

---

### 3.7. `complementary_exam` (`ComplementaryExamEntity`)
Armazena exames complementares urológicos (volume prostático para Densidade de PSA, RM multiparamétrica / PI-RADS, biópsias e avaliações urológicas).

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7. |
| `patient_id` | `TEXT` (FK) | Não | Referência a `patient_profile(id)`. |
| `exam_type` | `TEXT` | Não | Enum: `PROSTATE_ULTRASOUND`, `MULTIPARAMETRIC_MRI`, `PROSTATE_BIOPSY`, `UROLOGICAL_CONSULTATION`. |
| `exam_date` | `TEXT` | Não | Data do exame ISO-8601 (`YYYY-MM-DD`). |
| `prostate_volume_ml` | `TEXT` | Sim | `BigDecimal` canônico normalizado em `cm³` / `mL` (`1 cm³ = 1 mL`, `> 0`). Quando ausente no laudo, o motor pode calcular via elipsoide a partir de `length_cm`, `width_cm` e `height_cm`. |
| `length_cm` | `TEXT` | Sim | `BigDecimal` canônico (`> 0`). Dimensão longitudinal (craniocaudal) em `cm` para cálculo do volume elipsoide (`L × W × H × 0,52`, `FORMULA-PSAD-001` / `TC-040`). |
| `width_cm` | `TEXT` | Sim | `BigDecimal` canônico (`> 0`). Dimensão transversal (largura) em `cm` para cálculo do volume elipsoide (`FORMULA-PSAD-001`). |
| `height_cm` | `TEXT` | Sim | `BigDecimal` canônico (`> 0`). Dimensão anteroposterior (altura) em `cm` para cálculo do volume elipsoide (`FORMULA-PSAD-001`). |
| `volume_method` | `TEXT` | Sim | Enum: `TRUS`, `ABDOMINAL_US`, `MRI_ELLIPSOID`, `MRI_PLANIMETRY`, `UNKNOWN`. |
| `pirads_score` | `INTEGER` | Sim | Inteiro de `1` a `5` (`CHECK (pirads_score IS NULL OR pirads_score BETWEEN 1 AND 5)`). |
| `biopsy_result_category` | `TEXT` | Sim | Enum: `BENIGN`, `ASAP`, `HGPIN`, `MALIGNANT`, `INCONCLUSIVE`, `NOT_APPLICABLE`. *(Nota: se `MALIGNANT`, a UI alerta e solicita atualização da flag oncológica no perfil.)* |
| `summary_notes` | `TEXT` | Sim | Resumo ou laudo transcrito. |
| `attachment_ref_id` / `attachment_sha256` | `TEXT` | Sim | Anexo cifrado opcional em `vault_attachments/`. |
| `created_at` / `updated_at` / `deleted_at` | `INTEGER` | Não/Não/Sim | Auditoria e tombstone. |
| `revision` / `hlc_timestamp` / `origin_device_id` | `INTEGER`/`TEXT`/`TEXT` | Não | Metadados de sync. |

**Índice:** `idx_comp_exam_patient_date` em `(patient_id, exam_date DESC, deleted_at)`.

---

### 3.8. `rule_catalog_snapshot` (`RuleCatalogSnapshotEntity`) — *Imutável*
Registra cada versão do catálogo de diretrizes clínicas utilizado pelo motor, garantindo reprodutibilidade exata de qualquer interpretação passada.

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `catalog_version_id` | `TEXT` (PK) | Não | Identificador semântico alinhado a `motor-clinico.md` (ex.: `"1.0.0-v1-2026.12"`). |
| `engine_version` | `TEXT` | Não | Versão do módulo `:core:clinical-engine` (ex.: `"1.0.0"`). |
| `effective_date` | `TEXT` | Não | Data de vigência ISO-8601 (`YYYY-MM-DD`). |
| `guideline_sources_json` | `TEXT` | Não | JSON com os 8 perfis de diretrizes embarcados em `regras-clinicas.md` (`BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`, `USPSTF_2018`, `UK_NSC_NICE_2026`) e anos de referência. |
| `ruleset_sha256` | `TEXT` | Não | Hash SHA-256 canônico da definição de regras/limiares para integridade. |
| `created_at` | `INTEGER` | Não | Epoch ms UTC em que o catálogo foi registrado no banco. |

---

### 3.9. `clinical_interpretation_snapshot` (`ClinicalInterpretationSnapshotEntity`) — *Imutável*
Histórico imutável de todas as análises clínicas geradas. **Nunca sofre `UPDATE` nos campos clínicos**; uma edição no exame ou atualização de diretrizes gera uma nova linha com novo `id` e marca `is_latest_for_trigger = 1` na nova linha (e `0` na anterior).

| Coluna | Tipo SQLite | Nulo | Descrição / Restrições |
| :--- | :--- | :---: | :--- |
| `id` | `TEXT` (PK) | Não | UUID v7. |
| `patient_id` | `TEXT` (FK) | Não | Referência a `patient_profile(id)`. |
| `trigger_exam_id` | `TEXT` (FK) | Sim | Exame PSA que disparou a análise (`ON DELETE SET NULL`). |
| `rule_catalog_version_id` | `TEXT` (FK) | Não | Referência a `rule_catalog_snapshot(catalog_version_id)` (ex.: `"1.0.0-v1-2026.12"`). |
| `guideline_profile` | `TEXT` | Não | Enum do perfil de diretriz aplicado nesta avaliação (`BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`, `USPSTF_2018`, `UK_NSC_NICE_2026`). |
| `engine_version` | `TEXT` | Não | Versão exata do motor clínico que executou o cálculo. |
| `evaluated_at` | `INTEGER` | Não | Epoch ms UTC da avaliação. |
| `engine_status` | `TEXT` | Não | Enum alinhado ao contrato de `motor-clinico.md`: `EVALUATED`, `ONCOLOGY_BLOCKED`, `INVALID_INPUT`, `INSUFFICIENT_DATA`. |
| `observed_inputs_json` | `TEXT` | Não | Cópia serializada canônica dos dados observados (exames, medicações ativas, volume prostático/dimensões, perfil etário, sintomas/fatores de risco) exatamente como vistos no instante da avaliação. |
| `calculated_indicators_json` | `TEXT` | Não | JSON estruturado com cada indicador derivado da v1 (`DELTA_PSA`, `DELTA_PSA_PCT`, `FREE_TOTAL_RATIO`, `PSAV`, `PSA_DENSITY`, `FIVE_ARI_NADIR`), contendo status (`COMPUTED` / `INSUFFICIENT_DATA` / `NOT_APPLICABLE_CONFOUNDED`), valor `BigDecimal`, janela temporal, nº de pontos e `RuleMessageKey` da fórmula. *(Excluídos da v1: `PSADT` — restrito a eventual v2 oncológica — e ajuste multiplicativo `×2` para 5-ARI.)* |
| `findings_json` | `TEXT` | Não | Lista de achados estruturados (`ClinicalFindingCode`, severidade `INFO`/`CAUTION`/`ATTENTION`, `RuleMessageKey`, argumentos tipados, ID da regra de diretriz). |
| `recommendations_json` | `TEXT` | Não | Lista de orientações informativas/perguntas para o urologista (`RuleMessageKey` + argumentos). |
| `missing_data_codes_json` | `TEXT` | Não | Lista de códigos de dados faltantes (ex.: `MISSING_PROSTATE_VOLUME_FOR_PSAD`, `INSUFFICIENT_INTERVAL_FOR_PSAV`). |
| `detected_interferences_json` | `TEXT` | Não | Lista de interferências pré-analíticas, medicações 5-ARI ou troca de método/calibração detectadas. |
| `input_digest_sha256` | `TEXT` | Não | Hash SHA-256 de `observed_inputs_json + rule_catalog_version_id` para evitar geração de snapshots duplicados idênticos. |
| `is_latest_for_trigger` | `INTEGER` | Não | Boolean (`0`/`1`) indicando a análise mais recente para aquele exame gatilho. |

**Índices:**
- `idx_interp_patient_latest`: `(patient_id, is_latest_for_trigger, evaluated_at DESC)`.
- `idx_interp_trigger`: `(trigger_exam_id, is_latest_for_trigger)`.

---

### 3.10. Tabelas de Controle de Sincronização (`sync_metadata`, `sync_outbox`, `sync_conflict_log`)

1. **`sync_metadata` (`SyncMetadataEntity`):** Armazena estado local do sincronizador (chave `"primary"`), hash opaco da conta Google conectada, `device_id` (UUID v4 local), `last_hlc`, `last_manifest_etag`, `last_sync_at`, `last_error_code`, `sync_status` (`DISABLED`, `IDLE_SYNCED`, `SYNCING`, `OFFLINE_PENDING`, `ERROR_TRANSIENT`, `ERROR_AUTH_REQUIRED`, `CONFLICT_PENDING`). *Não sincronizada para a nuvem.*
2. **`sync_outbox` (`SyncOutboxEntity`):** Fila local de mutações pendentes de upload: `id` (UUID v7), `entity_type` (enum), `entity_id`, `operation` (`UPSERT` / `TOMBSTONE`), `hlc_timestamp`, `payload_sha256`, `created_at`, `attempts`. Limpa apenas após confirmação atômica do commit do manifesto no Drive. *Não sincronizada como tabela; consumida para gerar deltas.*
3. **`sync_conflict_log` (`SyncConflictLogEntity`):** Registro auditável de conflitos clínicos detectados durante merge multi-dispositivo: `id`, `entity_type`, `entity_id`, `local_payload_json`, `remote_payload_json`, `conflict_reason` (enum), `resolution_status` (`PENDING_USER_REVIEW`, `RESOLVED_KEEP_LOCAL`, `RESOLVED_KEEP_REMOTE`, `RESOLVED_KEEP_BOTH`), `detected_at`, `resolved_at`. *Não sincronizada.*

---

## 4. Política de Migrações Room Versionadas e Testes

Dados longitudinais de PSA abrangem décadas da vida do paciente; **perder o banco em uma atualização de schema é inaceitável**.

1. **Exportação Obrigatória de Schemas:** `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` com `exportSchema = true` na `@Database`. Todos os arquivos `1.json`, `2.json`, ..., `N.json` são versionados no Git.
2. **Proibição Absoluta de Migração Destrutiva:** `fallbackToDestructiveMigration()` e `fallbackToDestructiveMigrationOnDowngrade()` são **expressamente proibidos** no código de produção (verificado por regra estática/lint no CI).
3. **Migrações Explícitas e Idempotentes:** Toda alteração de schema incrementa `version` e implementa `Migration(from, to)` escrita em SQL explícito, preservando integridade referencial (`PRAGMA foreign_keys = ON`) e migrando valores sem perda de precisão.
4. **Suíte Automatizada de Testes de Migração (`MigrationTestHelper`):**
   - Cada nova versão `N` exige testes instrumentados/Robolectric validando:
     - Migração incremental `N-1 -> N` com dados clínicos populados (exames, interferências, medicações, snapshots).
     - Migração cumulativa `1 -> N` garantindo continuidade para usuários que pularam versões do app.
     - Execução específica sobre **SQLCipher** (verificando que a migração não quebra chaves, WAL mode ou verificação de páginas HMAC).
5. **Compatibilidade com Sync E2EE:** Toda migração de schema incrementa `schema_version` no manifesto do cofre (`vault_header.json` / `sync_manifest.json.enc`), garantindo que um dispositivo em versão mais antiga do app nunca tente aplicar um delta de schema futuro sem antes avisar o usuário para atualizar o aplicativo.
