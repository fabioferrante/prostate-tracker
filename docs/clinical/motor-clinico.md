# Arquitetura Lógica e Contrato do Motor Clínico Determinístico — PROSTATE TRACKER (v1)

**Projeto:** PROSTATE TRACKER  
**Versão do Contrato (`EngineContractVersion`):** `1.0.0`  
**Versão do Catálogo de Regras (`RuleCatalogVersion`):** `1.0.0-v1-2026.12`  
**Data de Referência:** `05/12/2026`  
**Escopo Estrito:** Acompanhamento preventivo e pré-diagnóstico (homens sem diagnóstico prévio de câncer de próstata).  
**Documentos Relacionados:** [regras-clinicas.md](regras-clinicas.md), [indicadores-matematicos.md](indicadores-matematicos.md), [fluxogramas.md](fluxogramas.md), [limitacoes-clinicas.md](limitacoes-clinicas.md) e [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md).

---

## 1. Princípios Arquiteturais Inegociáveis

1. **Determinismo Absoluto (Função Pura):** Para um mesmo `ClinicalEngineInput`, um mesmo `RuleCatalogVersion` e uma mesma `referenceDate`, o motor produzirá **sempre exatamente o mesmo** `ClinicalInterpretationSnapshot`. Não há aleatoriedade, estado oculto, heurísticas probabilísticas ou chamadas de rede.
2. **Zero IA Generativa:** Nenhum modelo de linguagem (LLM) ou inferência estatística opaca participa de cálculos, classificação clínica ou geração de recomendações.
3. **Separação Estrita em 4 Camadas de Saída:** O contrato de saída separa fisicamente `OBSERVED`, `CALCULATED`, `INTERPRETATION` e `FOLLOW_UP`, impedindo que a interface misture valores brutos com inferências clínicas.
4. **Desacoplamento Total de UI e i18n:** O motor **nunca retorna frases prontas** em português ou inglês. Ele emite exclusivamente `MessageKey` canônicos e mapas tipados de parâmetros (`Map<String, Any>`), permitindo tradução auditável para PT-BR e EN na camada de apresentação.
5. **Isolamento Modular (Prontidão Regulatória ANVISA):** O módulo do motor clínico (`:clinical-engine`) é isolado do módulo de armazenamento/histórico/exportação (`:records-core`), permitindo compilar variantes estritamente documentais (Caminho A de [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md)) sem reescrever o aplicativo.
6. **Imutabilidade Histórica por Versionamento:** Cada análise salva registra um *snapshot* imutável vinculado ao `RuleCatalogVersion` vigente na data da avaliação. Atualizações futuras de diretrizes (ex.: 2027/2028) nunca reescrevem silenciosamente interpretações passadas.

---

## 2. Contrato de Entrada (`ClinicalEngineInput`)

Estrutura lógica agnóstica de linguagem/plataforma (especificação de domínio, sem código Android):

```text
ClinicalEngineInput
├── evaluationContext
│   ├── referenceDate: LocalDate                  // Data de referência para cálculos de idade e validade
│   ├── guidelineProfile: GuidelineProfileEnum    // BR_CONJUNTAS_2026 | EAU_2026 | AUA_SUO_2026 | NCCN_2026 | ACS_2026 | MS_INCA_BR | USPSTF_2018 | UK_NSC_NICE_2026
│   └── ruleCatalogVersion: String                // Ex.: "1.0.0-v1-2026.12"
├── patientProfile
│   ├── birthDate: LocalDate                      // Obrigatório para idade exata na referenceDate
│   ├── oncologyHistory                           // ALIMENTA O GATE ONCOLÓGICO (RULE-GATE-001)
│   │   ├── hasProstateCancerDiagnosis: Boolean
│   │   ├── onActiveSurveillance: Boolean
│   │   ├── hasPriorRadicalProstatectomy: Boolean
│   │   ├── hasPriorProstateRadiotherapy: Boolean
│   │   └── onAndrogenDeprivationTherapy: Boolean
│   ├── riskFactors
│   │   ├── blackOrAfricanAncestry: Boolean?      // null = não informado
│   │   ├── firstDegreeRelativeProstateCancer: Boolean?
│   │   ├── firstDegreeRelativeDiagnosedUnder65: Boolean?
│   │   ├── multipleFirstDegreeRelatives: Boolean?
│   │   ├── germlineMutations: Set<GermlineMutationEnum> // BRCA1, BRCA2, LYNCH_SYNDROME, HOXB13
│   │   └── highPolygenicRiskScore: Boolean?
│   ├── medication
│   │   ├── uses5ARI: Boolean?                    // null = não informado
│   │   ├── fiveAriDrug: Enum[FINASTERIDE_1MG | FINASTERIDE_5MG | DUTASTERIDE_0_5MG | OTHER_5ARI]?
│   │   ├── fiveAriStartDate: LocalDate?
│   │   └── fiveAriContinuousUse: Boolean?
│   └── symptoms
│       ├── hasLuts: Boolean?
│       ├── hasVisibleHematuria: Boolean?
│       └── hasSuspiciousDreReportedByPhysician: Boolean?
├── psaExams: List<PsaExamRecord>                 // Ordenados cronologicamente no Estágio 1
│   ├── examId: UUID
│   ├── examDate: LocalDate
│   ├── psaTotalRawValue: Decimal
│   ├── psaTotalUnit: UnitEnum                    // NG_ML | UG_L | NG_DL | PG_ML
│   ├── psaFreeRawValue: Decimal?
│   ├── psaFreeUnit: UnitEnum?
│   ├── isUndetectable: Boolean                   // Ex.: "< 0,05" (armazena limite de detecção)
│   ├── laboratoryId: String?
│   ├── assayMethod: String?
│   ├── calibrationStandard: CalibrationEnum      // WHO_96_670 | HYBRITECH | UNKNOWN
│   └── preAnalyticalFlags: Set<PreAnalyticalFlagEnum>
└── imagingRecords: List<ProstateImagingRecord>   // Opcional (RMmp ou Ultrassom)
    ├── imagingId: UUID
    ├── imagingDate: LocalDate
    ├── modality: ImagingModalityEnum             // MP_MRI | TRUS | TRANSABDOMINAL_US | UNKNOWN
    ├── reportedVolumeMl: Decimal?
    ├── dimensionsCm: EllipsoidDimensions?        // lengthCm, widthCm, heightCm
    └── piradsV21Score: Int?                      // 1..5 (somente se modality == MP_MRI)
```

---

## 3. Pipeline Determinístico de 6 Estágios

O processamento ocorre estritamente em sequência, com **curto-circuito obrigatório** nos Estágios 1 (erro físico fatal) e 2 (Gate Oncológico).

### Estágio 1 — Validação Física & Normalização de Unidades
- Ordena `psaExams` e `imagingRecords` por data crescente (desempate determinístico por `examId`).
- Aplica `RULE-PRE-005`: converte todos os valores de PSA para `ng/mL` (`µg/L` × 1,0; `ng/dL` × 0,01; `pg/mL` × 0,001).
- Valida invariantes físicos: `psaTotal >= 0`, `0 <= psaFree <= psaTotal`, `volume > 0`, `examDate <= referenceDate`.
- **Saída em caso de falha crítica:** interrompe a avaliação do exame inválido com status `INVALID_INPUT` e `MessageKey = clinical.pre.invalid_physical_input`, sem tentar adivinhar ou corrigir silenciosamente o valor.

### Estágio 2 — Gate Oncológico Obrigatório (`RULE-GATE-001`)
- Avalia `patientProfile.oncologyHistory`.
- Se **qualquer** indicador oncológico for `true`:
  - Interrompe **imediatamente** os Estágios 3, 4 e 5 para regras preventivas.
  - Retorna `ClinicalInterpretationSnapshot` com `engineStatus = ONCOLOGY_BLOCKED`, mantendo apenas a Camada 1 (`OBSERVED`) preenchida e a explicação (`clinical.gate.oncology_blocked`) de que registro, histórico, gráficos neutros e exportação continuam disponíveis para acompanhamento com o oncologista/urologista.
  - **Zero** interpretações preventivas, **zero** limiares de 3,0/4,0 ng/mL, **zero** intervalos de rastreamento.

### Estágio 3 — Detecção de Interferências & Comparabilidade Laboratorial
- Avalia `RULE-PRE-001` (interferências clínicas/mecânicas agudas ou subagudas em cada exame, marcando `CONFOUNDED_PREANALYTICAL`).
- Avalia `RULE-PRE-002` e `RULE-PRE-003` (uso de 5-ARIs, duração contínua < 6 meses vs. ≥ 6 meses, detecção de *nadir* pós-estabilização).
- Avalia `RULE-PRE-004` (comparabilidade entre exames consecutivos e na série inteira: mesmo laboratório, método e calibração WHO 96/670 vs. Hybritech).
- Gera `ComparabilityReport` e `InterferenceReport` que condicionam os cálculos do Estágio 4 e a explicabilidade do Estágio 6.

### Estágio 4 — Cálculo Matemático (Camada 2 — `CALCULATED`)
- Executa exclusivamente as fórmulas padronizadas de [indicadores-matematicos.md](indicadores-matematicos.md):
  - Variação absoluta ($\Delta\text{PSA}$) e percentual ($\Delta\%\text{PSA}$) entre os dois exames mais recentes válidos (tratando divisão por zero).
  - Relação `%fPSA` (quando `psaFree` presente e válido).
  - Densidade do PSA (`PSAD`), calculando o volume pelo elipsoide ($L \times W \times H \times 0{,}52$) se dimensões forem informadas e não houver volume direto; anexando flags de modalidade (`MP_MRI` vs. `US`) e idade do exame (`> 12 meses`).
  - Velocidade do PSA (`PSAV` via OLS) **somente** quando cumpridos todos os critérios mínimos (≥ 3 medições válidas, ≥ 18 meses de janela, ausência de interferência aguda, sem início recente de 5-ARI); caso contrário retorna explicitamente `status = INSUFFICIENT_DATA` ou `NOT_APPLICABLE_CONFOUNDED`.
  - *Nadir* sob 5-ARI e $\Delta_{\text{nadir}}$ (quando uso contínuo ≥ 6 meses).

### Estágio 5 — Avaliação de Regras Versionadas por Diretriz (Camadas 3 e 4)
- Carrega a tabela de parâmetros imutável do `GuidelineProfile` selecionado dentro do `RuleCatalogVersion` ativo.
- Avalia deterministicamente as famílias de regras em ordem fixa:
  1. `RISK` (`RULE-RISK-001` a `003`) — estrato de risco e presença de sintomas/DRE suspeito.
  2. `ABS` (`RULE-ABS-001` a `005`) — limiar absoluto, primeira elevação vs. elevação persistente, elevação > 10 ng/mL, abaixo do limiar, divergências.
  3. `EVO` (`RULE-EVO-001` a `004`) — elevação abrupta (> RCV), PSAV contextual, veto de biópsia por PSAV isolada, redução não exclui câncer.
  4. `FREE` (`RULE-FREE-001` a `002`) — `%fPSA` na zona cinzenta ou fora dela.
  5. `DENS` (`RULE-DENS-001` a `003`) — `PSAD`, matriz PI-RADS v2.1 × PSAD, divergência de força da RMmp.
  6. `FREQ` (`RULE-FREQ-001` a `004`) — periodicidade configurável pela diretriz (sem impor anualidade universal), idade abaixo/acima da faixa, expectativa de vida, divergência DRE.
  7. `DATA` (`RULE-DATA-001` a `002`) — declaração explícita de dados insuficientes e metadados faltantes.
- **Resolução determinística de conflitos:**
  - `RULE-RISK-003` (sintomas/DRE suspeito) tem precedência sobre intervalos de rastreamento assintomático (`RULE-FREQ-001`).
  - `RULE-PRE-003B` (elevação confirmada sobre o *nadir* sob 5-ARI) sobrepõe tranquilização de `RULE-ABS-004` mesmo que o PSA bruto seja `< 3,0 ng/mL`.
  - `RULE-PRE-001` (interferência aguda) impede que o exame confundido conte como confirmação de `RULE-ABS-002`.

### Estágio 6 — Montagem do `ClinicalInterpretationSnapshot` com Explicabilidade Completa
- Consolida as 4 camadas em um objeto imutável (`ClinicalInterpretationSnapshot`), anexando para **cada achado** um `ExplainabilityRecord` obrigatório.
- Calcula um hash criptográfico determinístico (`snapshotIntegrityHash`, SHA-256 sobre os dados canônicos de entrada + `ruleCatalogVersion` + saída) para auditoria e garantia de integridade.

---

## 4. Contrato de Saída (`ClinicalInterpretationSnapshot`) e Explicabilidade Obrigatória

```text
ClinicalInterpretationSnapshot
├── metadata
│   ├── snapshotId: UUID
│   ├── generatedAtUtc: Instant
│   ├── referenceDate: LocalDate
│   ├── engineContractVersion: String             // "1.0.0"
│   ├── ruleCatalogVersion: String                // "1.0.0-v1-2026.12"
│   ├── guidelineProfile: GuidelineProfileEnum
│   ├── engineStatus: Enum[EVALUATED | ONCOLOGY_BLOCKED | INVALID_INPUT | INSUFFICIENT_DATA]
│   └── snapshotIntegrityHash: String             // SHA-256
├── layer1Observed                                // CAMADA 1: DADOS OBSERVADOS
│   ├── normalizedExams: List<NormalizedPsaExam>
│   ├── latestImaging: NormalizedImaging?
│   ├── patientAgeYears: Int
│   ├── active5AriSummary: FiveAriObservedSummary?
│   └── reportedInterferences: List<PreAnalyticalFlagEnum>
├── layer2Calculated                              // CAMADA 2: INDICADORES MATEMÁTICOS
│   ├── deltaPsaAbs: CalculatedMetric<Decimal>    // { status, value, unit, formulaId, precision }
│   ├── deltaPsaPct: CalculatedMetric<Decimal>
│   ├── freeToTotalRatioPct: CalculatedMetric<Decimal>
│   ├── psav: CalculatedMetric<Decimal>           // status: APPLICABLE | INSUFFICIENT_DATA | NOT_APPLICABLE_CONFOUNDED
│   ├── psad: CalculatedMetric<Decimal>           // + volumeModality, isStaleVolume
│   └── fiveAriNadir: CalculatedMetric<Decimal>   // + deltaFromNadir
├── layer3Interpretations: List<ClinicalFinding>  // CAMADA 3: INTERPRETAÇÕES CLÍNICAS
│   └── ClinicalFinding
│       ├── findingId: UUID
│       ├── ruleId: String                        // Ex.: "RULE-ABS-001"
│       ├── severity: Enum[INFO | CAUTION | ATTENTION | BLOCKED]
│       ├── messageKey: String                    // Ex.: "clinical.abs.first_elevation_confirm_repeat"
│       ├── messageParams: Map<String, Any>
│       └── explainability: ExplainabilityRecord  // CONTRATO OBRIGATÓRIO
├── layer4FollowUp: List<FollowUpGuidance>        // CAMADA 4: RECOMENDAÇÕES DE ACOMPANHAMENTO
│   └── FollowUpGuidance
│       ├── guidanceId: UUID
│       ├── ruleId: String
│       ├── messageKey: String
│       ├── messageParams: Map<String, Any>
│       ├── isNonDiagnosticDisclaimerRequired: Boolean // sempre true
│       └── explainability: ExplainabilityRecord
├── guidelineDivergences: List<GuidelineDivergenceNote>
└── missingDataNotices: List<MissingDataNotice>
```

### Contrato de Explicabilidade Obrigatória (`ExplainabilityRecord`)

**Nenhuma** interpretação ou recomendação pode ser emitida sem preencher todos os campos obrigatórios abaixo:

| Campo | Obrigatório? | Descrição |
| :--- | :---: | :--- |
| `analyzedDataRefs` | Sim | Lista exata dos IDs de exames, valores normalizados e campos do perfil que dispararam a regra. |
| `ruleId` | Sim | Identificador único da regra no catálogo (ex.: `RULE-ABS-001`). |
| `ruleCatalogVersion` | Sim | Versão imutável do catálogo de regras (ex.: `1.0.0-v1-2026.12`). |
| `guidelineNameAndVersion` | Sim | Nome oficial e versão da diretriz aplicada (ex.: `Diretrizes Brasileiras Conjuntas 2026`). |
| `referenceIds` | Sim | Lista de códigos auditáveis (`REF-01` a `REF-33`) que fundamentam a regra. |
| `interferenceFactors` | Sim | Fatores pré-analíticos, medicações (5-ARIs) ou trocas de laboratório ativos que afetam a leitura (lista vazia explícita se nenhum). |
| `missingData` | Sim | Dados ausentes que limitaram a completude daquela avaliação específica. |
| `guidelineDivergenceSummaryKey` | Condicional | `MessageKey` apontando divergências reais entre diretrizes quando o tópico não possui consenso (ex.: MS/INCA vs. SBU; DRE; força da RMmp). |
| `followUpGuidanceKey` | Sim | `MessageKey` da orientação não-prescritiva para discussão com o médico. |

---

## 5. Estratégia de Versionamento Imutável e Evolução de Diretrizes

Para garantir segurança clínica e rastreabilidade compatível com **IEC 62304** e **RDC nº 657/2022**:

1. **Versionamento Semântico do Catálogo (`MAJOR.MINOR.PATCH-vN-YYYY.MM`):**
   - `MAJOR`: alteração de escopo clínico ou mudança estrutural de regras/limiares (ex.: publicação de nova diretriz USPSTF ou mudança de limiar SBU/EAU).
   - `MINOR`: adição de novo perfil de diretriz ou regra informativa sem alterar decisões existentes.
   - `PATCH`: correção de erro de implementação ou refinamento de metadados sem alteração de critério clínico.
2. **Preservação Histórica Imutável:**
   - Quando um exame é avaliado em `05/12/2026`, o `ClinicalInterpretationSnapshot` salvo no banco local registra `ruleCatalogVersion = "1.0.0-v1-2026.12"`.
   - Se em 2027 o catálogo for atualizado para `2.0.0-v1-2027.06`, os *snapshots* antigos **permanecem intactos e legíveis com sua versão original**.
   - Caso o usuário deseje reavaliar sua série histórica sob as novas diretrizes, o sistema cria um **novo *snapshot*** com a nova data e nova versão, preservando o registro histórico anterior para auditoria longitudinal.
3. **Validação Obrigatória de Regressão Clínica:**
   - Qualquer alteração em `RuleCatalogVersion` exige execução integral da suíte de casos de teste sintéticos (`TC-001` a `TC-037` de [regras-clinicas.md](regras-clinicas.md)), com 100% de aprovação nos *hard invariants* (especialmente `RULE-GATE-001`, proibição de biópsia por PSAV isolada e proibição de multiplicação cega 2× em 5-ARIs).
