# 04 — Notificações Locais, WorkManager e Privacidade Operacional

**Projeto:** Prostate Tracker  
**Etapa:** Bloco B.1 — Especificação (Documentação — sem código)

---

## 1. Arquitetura de Agendamento Local (WorkManager como Executor Descartável)

**Princípio fundamental:** `WorkManager` **NÃO é fonte de verdade**. O banco criptografado Room + SQLCipher é a única fonte de verdade. O `AgendaNotificationScheduler` (em `:app`) apenas projeta os eventos `SCHEDULED` e `SNOOZED` do banco para `OneTimeWorkRequest`s determinísticos.

```mermaid
flowchart TD
    DB["Room + SQLCipher\n(Fonte de Verdade)"] --> REC["AgendaNotificationScheduler\n.reconcileAllFromDatabase()"]
    REC -->|"Para cada evento SCHEDULED/SNOOZED\ncom notificação habilitada"| CALC["Calcula triggerAtEpochMs\n(data - antecedência + hora preferida no ZoneId atual)"]
    CALC --> WM["WorkManager.enqueueUniqueWork(\n  'agenda_notif_' + eventId + '_' + triggerType,\n  ExistingWorkPolicy.REPLACE\n)"]
    REC -->|"Para eventos COMPLETED/CANCELLED/\nDECLINED/SUPERSEDED/BLOCKED"| CANCEL["WorkManager.cancelUniqueWork\n(_lead, _day, _snooze)"]
    WM --> WORKER["AgendaNotificationWorker\n(HiltWorker)"]
    WORKER --> CHECK["Revalida no Room:\n1. Evento ainda SCHEDULED/SNOOZED?\n2. Perfil não bloqueado (se clínico)?\n3. Preferência global ativa?\n4. Já notificado neste ciclo?"]
    CHECK -->|"Válido"| NOTIF["NotificationManagerCompat.notify()\n(Texto 100% neutro, VISIBILITY_PRIVATE)"]
    CHECK -->|"Inválido/Obsoleto"| ABORT["Encerra silenciosamente\nResult.success()"]
```

### Por que `WorkManager` (e não `AlarmManager` exato)?
- Lembretes de exames/consultas médicas não são alarmes despertadores de segundo exato; `WorkManager` respeita Doze Mode, bateria, `HiltWorkerFactory` (já configurado em `ProstateTrackerApp` e `AndroidManifest.xml`), sobrevive a reinicializações e dispensa a permissão restrita `SCHEDULE_EXACT_ALARM` do Google Play.
- **Limitação assumida explicitamente:** `WorkManager` pode sofrer atrasos de minutos em modo Doze. A documentação de UX informa que lembretes são enviados no período escolhido do dia, sem garantia de precisão ao segundo.

---

## 2. Permissões, Canais e Privacidade na Tela Bloqueada

### 2.1. Permissões de Manifesto e Direct Boot (somente no Bloco B.2)
- Declarar no `AndroidManifest.xml`:
  - `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />` (Android 13+ / API 33+).
  - `<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />` (para reconstrução de agendamentos após reinicialização).
- **Direct Boot estritamente desativado (`android:directBootAware="false"`):** como Room + SQLCipher + DataStore residem em *Credential Encrypted Storage* (e `DB_DEK` depende do Android Keystore), nenhum receiver ou worker da agenda executa antes do primeiro desbloqueio do dispositivo.
- **Validação de `Intent`:** todo `BroadcastReceiver` valida estritamente `intent.action` contra allow-list (`ACTION_BOOT_COMPLETED`, `ACTION_MY_PACKAGE_REPLACED`, `ACTION_TIMEZONE_CHANGED`, `ACTION_TIME_CHANGED`) antes de enfileirar `AgendaReconcileWorker`.
- **Solicitação contextual de `POST_NOTIFICATIONS` (nunca no primeiro boot):** pedir a permissão somente quando o usuário ativar notificações em Ajustes ou confirmar o primeiro lembrete com notificação ativa.
- **Se permissão negada:** a Agenda continua funcionando 100% normalmente (eventos ficam salvos e visíveis no app); o app exibe aviso discreto em Configurações de Notificações com atalho para as configurações do sistema Android.

### 2.2. Canais de Notificação (`NotificationChannel`)
Dois canais distintos para que o usuário possa controlar som/importância separadamente no Android:
1. **`pt_agenda_clinical_followups`** — *Acompanhamentos clínicos aceitos* (`IMPORTANCE_DEFAULT`, `lockscreenVisibility = VISIBILITY_PRIVATE`). *(Registrado apenas no flavor `personal`.)*
2. **`pt_agenda_manual_reminders`** — *Lembretes pessoais* (`IMPORTANCE_DEFAULT`, `lockscreenVisibility = VISIBILITY_PRIVATE`). *(Disponível em `personal` e `storeNeutral`, conforme D-B2 Opção A.)*

### 2.3. Privacidade Estrita na Tela Bloqueada e Payload
- **Proibido em qualquer notificação, `WorkData` ou Log:** valores de PSA, deltas, datas de exames anteriores, nomes de medicamentos (finasterida/dutasterida), PI-RADS, sintomas, "câncer", "biópsia", "nadir" ou nome real do paciente.
- **Payload do `WorkData`:** contém exclusivamente `eventId: String` (UUID opaco). O `AgendaNotificationWorker` valida o estado direto no Room criptografado no momento do disparo.
- **Textos neutros fixos (PT-BR / EN):**
  - *Acompanhamento clínico aceito:* `"Você tem um acompanhamento programado no Prostate Tracker."` / `"You have a scheduled follow-up in Prostate Tracker."`
  - *Lembrete pessoal / data médica:* `"Você tem um lembrete pessoal no Prostate Tracker."` / `"You have a personal reminder in Prostate Tracker."`
  - *Opção máxima de privacidade (em Ajustes):* `"Novo aviso no Prostate Tracker."` (oculta até se é acompanhamento ou lembrete pessoal) + `NotificationCompat.VISIBILITY_SECRET` opcional.
- **Interação com Biometria (`T03`):** tocar na notificação abre `MainActivity` com deep link interno para a Agenda, mas respeita integralmente `SessionLockManager` / `BiometricPromptCoordinator` antes de revelar qualquer tela.

---

## 3. Política Anti-Spam, Vencimento e Reconstrução

### 3.1. Antecedência, Horário e Adiamento (`Snooze`)
- **Antecedência configurável:** `0` dias (no dia), `1` dia, `3` dias, `7` dias (padrão) ou `14` dias antes de `scheduledDate`.
- **Horário preferido:** janela configurável (padrão `09:00` no fuso local).
- **Proteção biométrica em ações da notificação (`D-B4` — Opção B aprovada):** como a `DB_DEK` no Room é aberta sem `requireUserAuthentication` (sendo a proteção aplicada pelo `SessionLockManager` / `T03`), **qualquer mutação de estado persistido sem autenticação na tela bloqueada representaria bypass de biometria**. Portanto:
  - A notificação oferece **exclusivamente** a ação **"Abrir aplicativo"** (sem ação de `Snooze` direto na notificação nesta versão), passando obrigatoriamente pelo fluxo normal de abertura e pelo gate biométrico `T03` (quando habilitado) antes de permitir concluir ou adiar qualquer evento.
  - O adiamento (`Snooze`) existe exclusivamente **dentro do aplicativo** após desbloqueio.
- **Retorno automático de `SNOOZED → SCHEDULED`:** quando o `AgendaNotificationWorker` dispara o gatilho `_snooze`, além de notificar, retorna `status = SCHEDULED` (`snoozedUntilEpochMs = null`) com registro `SYSTEM_CLOCK` no log de auditoria, evitando que o evento fique preso indefinidamente em `SNOOZED`.

### 3.2. Política para Eventos Vencidos (Anti-Spam) e Chaves de Disparo
- **Máximo de notificações por evento:** `1` notificação de antecedência (se `leadDays > 0` **e** `leadTriggerAtEpochMs > now` — se o usuário criar evento com antecedência já no passado, `skipLead()` evita disparo imediato indesejado) + `1` notificação no dia agendado.
- **Chaves determinísticas no `WorkManager`:**
  - `agenda_notif_${eventId}_lead` (disparo `scheduledDate - leadDays` no horário preferido)
  - `agenda_notif_${eventId}_day` (disparo em `scheduledDate` no horário preferido)
  - `agenda_notif_${eventId}_snooze` (disparo em `snoozedUntilEpochMs`, quando `status == SNOOZED`)
  - Ao concluir, cancelar, recusar, substituir ou bloquear um evento, `AgendaNotificationScheduler` cancela todas as 3 chaves (`_lead`, `_day`, `_snooze`).
- **Após o vencimento (`scheduledDate < today`):** **ZERO** notificações repetitivas diárias. O evento aparece na seção *"Pendentes / Vencidos"* dentro da Agenda ao abrir o app, permitindo ao usuário marcar como *Concluído*, *Reagendar* ou *Cancelar*.
- **Controle de idempotência (`agenda_local_dispatch`):** persistir `last_notified_trigger_key` no formato `"${eventId}:${triggerType}:${triggerDateIso}"` (tabela auxiliar local não sincronizada `agenda_local_dispatch`) para impedir reenvio após reboot, sync ou atualização do app caso a notificação daquele ciclo já tenha sido entregue.

### 3.3. Reconstrução de Agendamentos (Eventos de Sistema)
`AgendaNotificationScheduler.reconcileAllFromDatabase()` é disparado automaticamente em:
1. `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` / `TIMEZONE_CHANGED` / `TIME_SET` (via `BroadcastReceiver` leve com `directBootAware="false"` que valida `intent.action` e enfileira `AgendaReconcileWorker` com `ExistingWorkPolicy.KEEP`).
2. Fim de sincronização ou restauração do Google Drive via interface `PostSyncAgendaReconciler` injetada em `DriveSyncWorker` (após `DriveSyncOrchestrator.synchronize(...)`) e em `MainViewModel.resetRemoteVaultAndResync()`.
3. Alteração de preferências de notificação (ativar/desativar, antecedência, horário, privacidade).
4. Criação, edição, adiamento, conclusão, cancelamento ou bloqueio de qualquer evento.
5. `wipeAllLocalData()` ou desativação global de notificações → `WorkManager.cancelAllWorkByTag("agenda_notification")`.
6. **Logout / desconexão do Google Drive:** **NÃO** cancela lembretes locais válidos (o app é offline-first); apenas `wipeAllLocalData()` apaga e cancela tudo.
