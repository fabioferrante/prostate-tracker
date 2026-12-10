# 08 — Matriz de Testes e Critérios de Aceitação (Para o Futuro Bloco B.2)

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação (Apenas especificação — nenhum teste executado para código ainda inexistente).

---

## 1. Matriz de Casos de Teste Especificados (`TB-001` a `TB-047`)

### 1.1. Testes Funcionais (`:core:model` + `:core:data` + UI Compose)
| ID | Cenário | Resultado Esperado | Camada |
| :--- | :--- | :--- | :--- |
| `TB-001` | Aceitar sugestão clínica escolhendo data dentro da janela | Transição `PENDING_REVIEW → SCHEDULED`, `scheduledDate` salva, `clinicalWindowMinDate`/`MaxDate` preservadas intactas, `AuditEntry` criada | Unitário + Integração |
| `TB-002` | Aceitar sugestão escolhendo data fora da janela clínica | Permitido com confirmação explícita; janela original permanece registrada separadamente | Unitário + UI |
| `TB-003` | Recusar sugestão clínica | Transição `PENDING_REVIEW → DECLINED`, grava `suggestionFingerprintSha256`; reavaliação idêntica **não** recria `PENDING_REVIEW` | Unitário + Integração |
| `TB-004` | Registrar data definida pelo médico | Cria `PHYSICIAN_DEFINED_DATE` em `SCHEDULED` com rótulo *"orientação médica registrada pelo usuário"* e zero `sourceRuleId` | Unitário + UI |
| `TB-005` | Criar lembrete manual pessoal | Cria `MANUAL_REMINDER` em `SCHEDULED` sem metadados clínicos | Unitário + UI |
| `TB-006` | Concluir evento (manual ou vinculado a exame) | Transição `SCHEDULED → COMPLETED`, grava `completedAtEpochMs`, `linkedExamId` e cancela job WorkManager | Unitário + Integração |
| `TB-007` | Cancelar evento agendado | Transição `SCHEDULED → CANCELLED`, preservado no histórico, cancela job WorkManager | Unitário + Integração |
| `TB-008` | Adiar (`Snooze`) evento agendado | Transição `SCHEDULED → SNOOZED`, atualiza `snoozedUntilEpochMs`, reagenda WorkManager e registra `AuditEntry` | Unitário + Integração |
| `TB-009` | Consultar histórico de eventos | Exibe todos os eventos terminais em ordem cronológica com motivo e diretriz original | UI Compose |
| `TB-010` | Preferência de sugestões clínicas OFF vs. notificações ON | Não gera novas `PENDING_REVIEW`, mas mantém notificações para lembretes manuais/datas médicas | Unitário + Integração |

### 1.2. Testes Clínicos e de Lifecycle (`:core:model` + `:core:data`)
| ID | Cenário | Resultado Esperado | Camada |
| :--- | :--- | :--- | :--- |
| `TB-011` | `TemporalFollowUpGuidance` `INFORMATIONAL_ONLY` (`BR_CONJUNTAS_2026`, `USPSTF_2018`, `EAU` intermediário) | **Zero** evento `PENDING_REVIEW` com data criado; apenas exibição informativa | Unitário |
| `TB-012` | Janela condicional aberta (`EAU_2026` até 8a: `min=null, max=8`; biópsia `min=6w, max=null`) | `PENDING_REVIEW` preserva `null` no extremo aberto sem inventar piso/teto | Unitário |
| `TB-013` | `TemporalFollowUpGuidance` `INSUFFICIENT_DATA` ou `MISSING_INTERFERENCE_RESOLUTION_DATE` | Nenhum evento clínico criado; lembretes manuais preservados | Unitário |
| `TB-014` | `EngineStatus.INVALID_INPUT` (`RULE-PRE-005`) | Nenhum evento clínico criado; eventos manuais preservados | Unitário |
| `TB-015` | `clinicalEvaluationError != null` (`M-01`) | `AgendaLifecycleCoordinator` não reconcilia nem gera sugestões com snapshot obsoleto | Unitário |
| `TB-016` | Ativação de `RULE-GATE-001 / ONCOLOGY_BLOCKED` | Todos os `CLINICAL_SUGGESTION` ativos passam a `BLOCKED` e têm WorkManager cancelado; `MANUAL_REMINDER`/`PHYSICIAN_DEFINED_DATE` permanecem intactos | Unitário + Integração |
| `TB-017` | Disparo de `USER-INDICATOR-001` (Indicador Pessoal) | **Zero** criação ou modificação de eventos na Agenda | Unitário |
| `TB-018` | Novo exame de PSA registrado durante `SCHEDULED` clínico (`D-B3` Opção B) | **Não** conclui automaticamente; apresenta confirmação explícita *"Este exame corresponde ao acompanhamento agendado anteriormente?"*; resposta positiva conclui (`COMPLETED_EXAM_LINKED`) vinculando `linkedExamId`, resposta negativa mantém `SCHEDULED`; impede vinculação duplicada ou retroativa | Integração |
| `TB-019` | Mudança de diretriz (`BR_CONJUNTAS_2026 → EAU_2026`) | `PENDING_REVIEW` antiga passa a `SUPERSEDED`; evento `SCHEDULED` antigo **não** é alterado silenciosamente (preserva diretriz original + flag de revisão) | Integração |
| `TB-020` | Nova avaliação muda cenário após recusa anterior | Novo `suggestionFingerprintSha256` diferente da `DECLINED` permite apresentar nova `PENDING_REVIEW` | Unitário |

### 1.3. Testes de Notificações e WorkManager (`:app` unitário + `androidTest`)
| ID | Cenário | Resultado Esperado | Camada |
| :--- | :--- | :--- | :--- |
| `TB-021` | Permissão `POST_NOTIFICATIONS` concedida | `AgendaNotificationWorker` publica notificação no canal correto com texto 100% neutro | Instrumentado |
| `TB-022` | Permissão `POST_NOTIFICATIONS` negada (Android 13+) | Nenhuma exceção; eventos permanecem salvos; banner orientativo em Ajustes | Unitário + UI |
| `TB-023` | Notificações desativadas nas preferências | `cancelAllWorkByTag("agenda_notification")`; worker aborta silenciosamente se acionado | Unitário |
| `TB-024` | Evento cancelado, concluído ou bloqueado antes do disparo | Job cancelado; mesmo que o worker execute tardiamente, revalidação no Room aborta envio | Unitário + Instrumentado |
| `TB-025` | Evento vencido (`scheduledDate < today`) | Exibido na seção Vencidos na UI; **zero** spam repetitivo diário | Unitário |
| `TB-026` | Reinicialização (`BOOT_COMPLETED`) e atualização (`MY_PACKAGE_REPLACED`) | `AgendaReconcileWorker` reconstrói agendamentos a partir do Room sem duplicar notificações já entregues (`agenda_local_dispatch`) | Unitário + Instrumentado |
| `TB-027` | Mudança de fuso horário (`TIMEZONE_CHANGED`) | `scheduledDate` inalterada; `triggerAtEpochMs` recalculado no novo fuso | Unitário |
| `TB-028` | Conteúdo na tela bloqueada e `WorkData` | Verificação assertiva de que payload e texto da notificação contêm **zero** PSA, nome, sintoma, PI-RADS ou termo oncológico | Unitário + Instrumentado |
| `TB-029` | `wipeAllLocalData()` | Todos os jobs `WorkManager` da agenda cancelados e tabelas limpas | Integração |

### 1.4. Testes de Dados, Migração e Sincronização (`:core:database` + `:core:sync`)
| ID | Cenário | Resultado Esperado | Camada |
| :--- | :--- | :--- | :--- |
| `TB-030` | Migração Room `v2 → v3` com `MigrationTestHelper` (`2.json → 3.json`) | Todas as 12 tabelas antigas intactas + 3 novas tabelas criadas e validadas estruturalmente | Instrumentado |
| `TB-031` | Operação 100% offline | Criação, edição, conclusão e notificações funcionam sem rede | Integração |
| `TB-032` | Sincronização posterior após uso offline | Eventos e logs de auditoria sobem cifrados no `VaultBackupBundle` | Unitário (`:core:sync`) |
| `TB-033` | Dois dispositivos com edições não conflitantes | Merge limpo + união de `agenda_event_audit` + reconstrução de WorkManager sem duplicatas | Unitário (`:core:sync`) |
| `TB-034` | Conflito concorrente (Dispositivo A agenda `10/01`, Dispositivo B cancela ou agenda `25/01`) | **Zero LWW silencioso**; grava `SyncConflictLogEntity` e entra em `CONFLICT_PENDING` | Unitário (`:core:sync`) |
| `TB-035` | Fail-safe oncológico no sync (Dispositivo A `BLOCKED`, Dispositivo B `SCHEDULED`) | `BLOCKED` prevalece automaticamente | Unitário (`:core:sync`) |
| `TB-036` | Restauração de backup legado (sem campos `agendaEvents`) | Decifragem bem-sucedida com listas vazias (retrocompatibilidade) | Unitário (`:core:sync`) |
| `TB-037` | Registro remoto corrompido (ex.: `SCHEDULED` sem `scheduledDate`) | Rejeitado na validação de importação sem corromper o banco local | Unitário (`:core:sync`) |

### 1.5. Testes de Flavors (`personal` vs. `storeNeutral`)
| ID | Cenário | Resultado Esperado | Camada |
| :--- | :--- | :--- | :--- |
| `TB-038` | Flavor `personal` gera sugestões clínicas opt-in | `DefaultClinicalSuggestionReconciler` ativo | Unitário (`app`) |
| `TB-039` | Flavor `storeNeutral` nunca gera sugestões clínicas | `NoOpClinicalSuggestionReconciler` ativo; zero `CLINICAL_SUGGESTION` | Unitário (`app`) |
| `TB-040` | Inspeção de dependências `storeNeutralDebugRuntimeClasspath` | Zero referência direta ou indireta a `:core:clinical-engine` | Build / CI |
| `TB-041` | Inspeção binária DEX de `app-storeNeutral-debug.apk` | `0` ocorrências de `clinicalengine`, `DefaultClinicalEngine`, `TemporalGuidanceResolver`, `DefaultClinicalSuggestionReconciler` | Build / CI |
| `TB-042` | Acessibilidade (`fontScale 200%`, TalkBack, contraste PT-BR/EN) em `T18–T21` | Zero truncamento crítico, alvos `>= 48dp`, contraste `>= 4.5:1` | Instrumentado |
| `TB-043` | Biometria ativa (`T03`) + toque na notificação (`D-B4` Opção B) | Notificação oferece exclusivamente *"Abrir aplicativo"* (sem botão Snooze); deep link sempre exige `SessionLockManager` / `T03`; nenhuma mutação de Room ocorre na tela bloqueada (`ALTO-02`) | Unitário + Instrumentado |
| `TB-044` | Dois dispositivos offline geram `CLINICAL_SUGGESTION` com UUIDs distintos e mesmo `suggestionFingerprintSha256` | Deduplicação pós-merge mantém 1 vencedor (`BLOCKED > COMPLETED > SCHEDULED/SNOOZED > DECLINED > SUPERSEDED > PENDING_REVIEW`) e marca duplicata como `SUPERSEDED` (`ALTO-03`) | Unitário (`:core:sync`) |
| `TB-045` | `P0_BLOCKED (INVALID_PHYSICAL_INPUT)` com evento clínico `SCHEDULED` válido já existente | Evento `SCHEDULED` permanece **intacto** (não vira `BLOCKED`), nenhuma nova sugestão criada (`ALTO-04`) | Unitário (`:core:model`) |
| `TB-046` | Disparo duplo (`leadDays` + dia D) e guarda `scheduledDate - leadDays <= now` | Enfileira chaves distintas `_lead` e `_day`; quando `leadTrigger <= now`, `skipLead()` evita disparo imediato indesejado; `SNOOZED` retorna a `SCHEDULED` no disparo (`MÉDIO-02`) | Unitário (`:app`) |
| `TB-047` | Round-trip seguro de `CLINICAL_SUGGESTION` no `storeNeutral` | Eventos clínicos vindos de backup `personal` ficam ocultos na UI do `storeNeutral`, intactos no Room/bundle, sem notificações e sem bloqueio destrutivo (`MÉDIO-05`) | Integração (`storeNeutral`) |

---

## 2. Critérios de Aceitação para o Futuro Bloco B.2

O futuro Bloco B.2 somente poderá ser considerado concluído quando:
1. `100%` dos casos `TB-001` a `TB-047` aplicáveis estiverem implementados e verdes (sem testes ignorados).
2. `MigrationTestHelper` validar `2.json → 3.json` no SQLite real Android.
3. Inspeção DEX do `storeNeutral` confirmar `0` ocorrências do motor clínico.
4. Auditoria independente pós-implementação aprovar sem achados Críticos ou Altos.
