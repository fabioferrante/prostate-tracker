# 02 — Resultados da Homologação Funcional (Bloco B.3)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Data:** 09/12/2026  
**Dispositivo de Execução:** `emulator-5554` (`Pixel_7(AVD) - 16`, Android 16 / API 36, GMS `26.19.34`)  
**Dados Utilizados:** 100% sintéticos.

---

## 1. Agenda e D-B3 (Seção 4.1)

Executado via `AgendaHomologationB3InstrumentedTest` no banco Room + SQLCipher real e Compose UI real em `personalDebug` (`23/23` aprovados na Fase 2 e Fase 4) e `storeNeutralDebug` (`23/23` aprovados na Fase 2):

| Cenário | Resultado | Evidência |
| :--- | :---: | :--- |
| 1. Abrir Agenda pela 4ª aba (`PtArchitecturalDock`) | **APROVADO** | `homolog41_uiCompose_rendersDb3PtBrPrompt_t04AgendaCard_andFourthAgendaDockTab` (badge discreto sem vermelho, acessível) |
| 2. Abrir Agenda pelo card da `T04` | **APROVADO** | Card-resumo renderizado e navegável em `T04DashboardScreen` |
| 3. Criar lembrete manual (`MANUAL_REMINDER`) | **APROVADO** | `homolog41_sqlcipherRoomReal_agendaFullLifecycle...` (persistido em SQLCipher, zero `sourceRuleId`) |
| 4. Criar data definida pelo médico (`PHYSICIAN_DEFINED_DATE`) | **APROVADO** | Persistido com rótulo explícito de orientação registrada pelo usuário |
| 5–7. Sugestões clínicas passivas (`PENDING_REVIEW`), aceitar e recusar | **APROVADO** | Aceite preserva `clinicalWindowMinDate`/`MaxDate`; recusa grava `DECLINED` + fingerprint e bloqueia recriação |
| 8–11. Reagendar, adiar (`SNOOZED`) dentro do app, concluir e cancelar | **APROVADO** | Transições validadas em `AgendaStateMachine` e `DefaultAgendaRepository` |
| 12–13. Histórico/auditoria (`T21`) e eventos vencidos (`isExpired`) | **APROVADO** | Log append-only `agenda_event_audit` íntegro; `isExpired` derivado sem mutar banco |
| 14. **D-B3 Opção B** — Novo PSA: pergunta *"Este exame corresponde ao acompanhamento agendado anteriormente?"* (Sim e Não) | **APROVADO** | `homolog41_db3OptionB_newPsaExamDoesNotAutoComplete_supportsNoAndYesExplicitConfirmation`: **nunca** conclui automaticamente; **Não** mantém `SCHEDULED`; **Sim** vincula `linkedExamId` e conclui `COMPLETED_EXAM_LINKED` com auditoria |

---

## 2. Notificações Locais (Seção 4.2)

| Cenário | Resultado | Evidência |
| :--- | :---: | :--- |
| Preferência desativada inicialmente (`D-B5`) | **APROVADO** | `agendaNotificationsEnabled == false`, `agendaClinicalSuggestionsEnabled == true` |
| Permissão Android 13+/16 (`POST_NOTIFICATIONS` negada e concedida) | **APROVADO** | ADB `pm revoke` (`granted=false`) e `pm grant` (`granted=true`) em Android 16 sem crash |
| Canais por flavor (`NotificationManager` real) | **APROVADO** | `personalDebug`: `pt_agenda_clinical_followups` + `pt_agenda_manual_reminders`; `storeNeutralDebug`: **somente** `pt_agenda_manual_reminders` |
| Conteúdo neutro, ícone, ação única *"Abrir aplicativo"* (zero Snooze) | **APROVADO** | `homolog42_notificationsAndroid16...`: zero PHI em título/corpo/extras, `ic_stat_agenda.xml`, `actions.size == 1`, zero Snooze |
| `force-stop`, relançamento e Doze Mode (`force-idle` / `unforce`) | **APROVADO** | ADB `am force-stop` + `dumpsys deviceidle force-idle` (`IDLE`) + `unforce` + `am start` (`0` crashes) |
| Reinicialização física real e OEMs agressivos (Samsung/Xiaomi/Motorola) | **NÃO EXECUTADO** | Limitação ambiental: apenas 1 emulador AOSP disponível (sem aparelhos físicos OEM) |

> **Nota Android 16:** No AOSP API 36, `NotificationChannel.getLockscreenVisibility()` retorna `VISIBILITY_NO_OVERRIDE (-1000)` para apps de terceiros; a privacidade `VISIBILITY_PRIVATE` / `VISIBILITY_SECRET` é aplicada diretamente na `Notification` via `NotificationCompat.Builder.setVisibility(...)` (confirmado em teste real).

---

## 3. Autenticação Biométrica (Seção 4.3)

| Cenário | Resultado | Evidência |
| :--- | :---: | :--- |
| Habilitar bloqueio, autenticar, cancelar, falhar, background → `LOCKED` | **APROVADO** | `homolog43_biometricsFullLifecycle_andAntiBypassDeepLinkEvenAfterGoogleDisconnect` (`SessionLockManager` real) |
| Abrir Agenda por notificação com bloqueio ativo (anti-bypass) | **APROVADO** | `MainUiState.canConsumeAgendaDeepLink == false` enquanto `LOCKED`/`AUTHENTICATING`/`RECOVERY_REQUIRED` |
| Desconectar conta Google mantendo bloqueio | **APROVADO** | Estado biométrico preservado sem bypass |
| `FLAG_SECURE` em janela / aplicativos recentes | **APROVADO** | `MainActivity.kt` (`WindowManager.LayoutParams.FLAG_SECURE`) e inspeção ADB |
| `BiometricPrompt` em hardware físico com digital cadastrada | **NÃO EXECUTADO** | Limitação ambiental: AVD `Pixel_7` sem digital pré-cadastrada e sem aparelho físico com StrongBox/TEE real |
