# 06 — Separação dos Flavors `personal` e `storeNeutral`

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação (Documentação — sem código)

---

## 1. Garantia de Isolamento Físico

O isolamento já validado no Bloco A.2.1 (`0` ocorrências de `clinicalengine` / `DefaultClinicalEngine` / `TemporalGuidanceResolver` no bytecode DEX do `app-storeNeutral-debug.apk`) **deve permanecer 100% intacto** na implementação futura da Agenda.

| Capacidade | Flavor `personal` | Flavor `storeNeutral` |
| :--- | :---: | :---: |
| `:core:clinical-engine` no classpath/APK | Sim (`"personalImplementation"`) | **PROIBIDO (0 bytes no DEX)** |
| Consumo de `TemporalFollowUpGuidance` clínico | Sim (`DefaultClinicalSuggestionReconciler`) | **PROIBIDO (`NoOpClinicalSuggestionReconciler`)** |
| Sugestões clínicas automáticas (`PENDING_REVIEW`) | Sim (opt-in) | **PROIBIDO** |
| Canal de notificação `pt_agenda_clinical_followups` | Sim | **NÃO registrado** |
| Agenda de lembretes manuais (`MANUAL_REMINDER`) e datas médicas registradas pelo usuário (`PHYSICIAN_DEFINED_DATE`) | Sim | **SIM (D-B2 Opção A aprovada)** — totalmente desacoplada do motor clínico |
| Canal de notificação `pt_agenda_manual_reminders` | Sim | Sim (D-B2 Opção A aprovada; texto 100% neutro) |
| Sincronização E2EE de lembretes manuais | Sim | Sim (D-B2 Opção A aprovada). **Política fechada de round-trip:** eventos `CLINICAL_SUGGESTION` recebidos de um backup `personal` ficam **estritamente ocultos na UI**, **preservados intactos** no Room e no bundle seguinte (round-trip seguro), **nunca** agendam notificações locais e **nunca** são marcados como `BLOCKED` pelo `NoOpClinicalSuggestionReconciler`. |

---

## 2. Separação de Interfaces e Implementações (Injeção Hilt via `FlavorModule`)

Para impedir qualquer dependência indireta do motor clínico no `storeNeutral`:

1. **Interface neutra em `:core:data` (ou `:app/main`):**
   - `interface AgendaCapabilities` (ou extensão de `DistributionCapabilities`):
     - `val isClinicalSuggestionsEnabled: Boolean` (`true` em `personal`, `false` em `storeNeutral`)
     - `val isManualAgendaEnabled: Boolean` (`true` em `personal` e `true` em `storeNeutral`, conforme D-B2 Opção A)
   - `interface ClinicalSuggestionReconciler`:
     - `suspend fun reconcileFromLatestEvaluation(patientId: String, snapshot: ClinicalInterpretationSnapshot, triggerExamId: String?)`
2. **Implementação em `app/src/personal/.../FlavorModule.kt`:**
   - Provê `DefaultClinicalSuggestionReconciler` (delega a `AgendaLifecycleCoordinator.reconcileWithSnapshot(...)`, consumindo exclusivamente `snapshot.temporalGuidance`).
3. **Implementação em `app/src/storeNeutral/.../FlavorModule.kt`:**
   - Provê `NoOpClinicalSuggestionReconciler` (não faz nada, zero referência a regras clínicas, zero criação de `CLINICAL_SUGGESTION`).
   - `StoreNeutralNoOpClinicalEngine` continua emitindo `TemporalBlockReason.DISTRIBUTION_FLAVOR_NEUTRAL` (`P0_BLOCKED`), garantindo dupla defesa (*defense-in-depth*).

---

## 3. Verificação Obrigatória no Futuro Bloco B.2

- `gradlew :app:dependencies --configuration storeNeutralDebugRuntimeClasspath` → **0** ocorrências de `:core:clinical-engine`.
- Inspeção binária de todos os `.dex` de `app-storeNeutral-debug.apk` → **0** ocorrências de `clinicalengine`, `DefaultClinicalEngine`, `TemporalGuidanceResolver` ou `DefaultClinicalSuggestionReconciler`.
- Teste unitário em `AppArchitectureAndFlavorTest` validando que `storeNeutral` nunca cria eventos com `origin == AgendaEventOrigin.CLINICAL_SUGGESTION`.
