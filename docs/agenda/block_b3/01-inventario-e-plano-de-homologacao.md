# 01 — Inventário READ-ONLY e Plano de Homologação (Bloco B.3)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Etapa:** Bloco B.3 — Fase 1 (Inventário e Preparação — READ-ONLY)  
**Data:** 09/12/2026  
**Base Aprovada:** Bloco B.1 (`auditoria-final-b1.md` APROVADO), Bloco B.2 (`relatorio-final-b2.md` e `auditoria-independente-final-b2.md` APROVADO com `0` Críticos, `0` Altos, `0` Médios).

---

## 1. Inventário de Dispositivos Android Disponíveis (ADB)

Inspeção executada em modo READ-ONLY via `adb devices -l`, `getprop`, `dumpsys biometric`, `dumpsys package com.google.android.gms`, `dumpsys account` e `emulator -list-avds`:

| Atributo | Dispositivo 1 (Único Disponível) |
| :--- | :--- |
| **Identificador ADB** | `emulator-5554` |
| **Tipo** | Emulador AVD (`Pixel_7`, `ro.kernel.qemu = 1`) — **0 dispositivos físicos conectados** |
| **Fabricante / Marca** | `Google` / `google` |
| **Modelo** | `sdk_gphone64_x86_64` |
| **Versão Android / API Level** | **Android 16** / **API 36** |
| **Estado de conexão** | `device` (online) |
| **Google Play Services** | Disponível — `com.google.android.gms` `versionName=26.19.34 (260800-919740205)` |
| **Biometria (Hardware)** | Sensor virtual presente (`SensorId 0`, `oemStrength = 15` / `BIOMETRIC_STRONG`, `modality 2` / fingerprint); nenhuma digital pré-cadastrada verificada em `dumpsys fingerprint` |
| **Contas no dispositivo** | `Accounts: 1` (não inspecionada nem alterada por regra de segurança — proibição de uso destrutivo de conta pessoal) |
| **Outros AVDs / 2º Dispositivo** | Apenas 1 AVD (`Pixel_7`) listado; **não há segundo dispositivo físico disponível** |

---

## 2. Inventário Técnico do Aplicativo (READ-ONLY)

| Componente | Estado Atual Verificado |
| :--- | :--- |
| **Módulos Gradle** | 10 módulos preservados (`:core:model`, `:core:guidelines`, `:core:clinical-engine`, `:core:security`, `:core:database`, `:core:data`, `:core:sync`, `:core:designsystem`, `:core:ui`, `:app`). |
| **Versões** | `versionCode = 1`, `versionName = "1.0.0-v1"` (`-personal` / `-neutral`). |
| **Flavors** | `personal` (`com.prostatetracker.app.personal`, com `:core:clinical-engine` e `DefaultClinicalSuggestionReconciler`) vs. `storeNeutral` (`com.prostatetracker.app.neutral`, sem `:core:clinical-engine`, `NoOpClinicalSuggestionReconciler`, `0` refs clínicas nos 24 `.dex`). |
| **Persistência Room** | `ProstateTrackerDatabase` (`version = 3`), SQLCipher `AES-256` + Keystore `DB_DEK`, 15 tabelas (12 legadas + `agenda_event`, `agenda_event_audit`, `agenda_local_dispatch`), `MIGRATION_1_2` e `MIGRATION_2_3` não destrutivas. |
| **Segurança e Biometria** | `FLAG_SECURE` em `MainActivity`, `BiometricPrompt` + `CryptoObject` (`LOCAL_BIOMETRIC_KEK_ALIAS` com `requireUserAuthentication = true`), `SessionLockManager` (`T03`), zero bypass em deep link `EXTRA_OPEN_AGENDA`. |
| **WorkManager e Receivers** | `AgendaNotificationScheduler` (chaves `_lead`/`_day`/`_snooze`, tag `"agenda_notification"`, `skipLead()`, zero PHI em `WorkData`), `AgendaNotificationWorker` (ação única *"Abrir aplicativo"*, `ic_stat_agenda.xml`, retorno `SNOOZED → SCHEDULED`), `AgendaSystemEventsReceiver` (`RECEIVE_BOOT_COMPLETED`, `exported="false"`, `directBootAware="false"`, allow-list). |
| **Google OAuth e Drive** | `Identity.getAuthorizationClient(this)` solicitando exclusivamente o escopo mínimo `https://www.googleapis.com/auth/drive.appdata` (`DriveAuthorizationProvider.DRIVE_APPDATA_SCOPE`). Nenhum token/segredo armazenado no repositório. **Restrição externa conhecida:** OAuth Android Client ID no Google Cloud Console permanece em **modo de teste** (restrito a contas de testadores para `com.prostatetracker.app.personal` com SHA-1 do `debug.keystore` local; não publicado para produção nem configurado para `storeNeutral`). |
| **Backup E2EE e Sync** | `VaultCryptoEngine` (`AES-256-GCM` + AAD 5 campos + Dual-Wrap + Commit-Last), `VaultBackupBundle` `schemaVersion = 2` com regra anti-apagamento para `v1`, `SyncConflictResolver` sem LWW silencioso, `PostSyncAgendaReconciler`. |
| **Suíte Automatizada Baseline** | `278` execuções unitárias (`245` únicos + `33` duplicados por flavor, `0` falhas) + `19/19` instrumentados no `Pixel_7(AVD) - 16`. |
| **Achados Baixos Residuais do B.2 (Itens Conhecidos)** | `B2-FIN-BAIXO-01` (feedback `statusMessage` em `T18` vs `T15`) e `B2-FIN-BAIXO-02` (cobertura direta com fakes em `MainViewModel` e ramo `else` em `observeSyncMetadata`). |

---

## 3. Plano de Homologação (Fase 2) — Escopo Executável vs. Limitações Ambientais

### 3.1. Cenários Executáveis com Dados 100% Sintéticos no `emulator-5554` (Android 16 / API 36)
1. **Agenda (4.1) & D-B3 (Sim/Não):** execução em UI real + persistência SQLCipher real (`personalDebug`) cobrindo 4ª aba `Agenda`, card da `T04`, criação de `MANUAL_REMINDER` e `PHYSICIAN_DEFINED_DATE`, sugestões passivas (`PENDING_REVIEW`), aceitar, recusar, reagendar, adiar dentro do app (`SNOOZED`), concluir, cancelar, histórico/auditoria (`T21`), eventos vencidos, e confirmação explícita D-B3 (*"Este exame corresponde ao acompanhamento agendado anteriormente?"*) testando **Sim** (vincula e conclui) e **Não** (preserva intacto).
2. **Notificações (4.2):** defaults desativados (`D-B5`), concessão/revogação real de `POST_NOTIFICATIONS` via ADB (`pm revoke` / `pm grant` no Android 16), agendamento e execução real do `AgendaNotificationWorker` / `AgendaNotificationScheduler`, verificação em `dumpsys notification` / objeto `Notification` real de ação única *"Abrir aplicativo"* (zero Snooze, zero PHI, `VISIBILITY_PRIVATE`/`SECRET`), `force-stop` + reconciliação, `Doze Mode` (`dumpsys deviceidle force-idle` / `unforce`) e `AgendaSystemEventsReceiver` (allow-list + `directBootAware="false"`).
3. **Biometria (4.3):** habilitação de bloqueio, sucesso/cancelamento/falha/invalidação de chave (`SessionLockManager` + `T03`), background/recents (`FLAG_SECURE`), deep link de notificação bloqueado até autenticação, desconexão de conta Google preservando estado de bloqueio.
4. **Sync Multi-Dispositivo (4.5), Backup/Recuperação (4.6) e Offline (4.7):** execução real de dois dispositivos lógicos (Dispositivo A e Dispositivo B) com bancos SQLCipher separados sincronizando contra `DriveAppDataClient` + `MockWebServer` HTTP local (E2EE real `AES-256-GCM`), cobrindo criação, alteração, edição offline concorrente, conflito controlado `CONFLICT_PENDING` sem LWW silencioso, resolução explícita (`CONFLICT_PENDING → IDLE_SYNCED`), cancelamento/recusa/conclusão/substituição, deduplicação por fingerprint, compatibilidade `schemaVersion 1 → 2`, backup corrompido/incompleto/`AEAD_BAD_TAG` sem destruir dados locais e recuperação offline→online.
5. **Flavors (5):** instalação e validação real de `personalDebug` e `storeNeutralDebug` no `emulator-5554`, confirmando `storeNeutral` apenas com `MANUAL_REMINDER`/`PHYSICIAN_DEFINED_DATE`, zero sugestões clínicas, zero notificações clínicas e zero referências no classpath/DEX.

### 3.2. Limitações Ambientais e Pendências Externas (Declaradas Antecipadamente)
- **Ausência de dispositivos físicos reais (OEMs como Samsung/Xiaomi/Motorola):** testes de economia agressiva de bateria de fabricantes e hardware TEE/StrongBox físico ficam registrados como **NÃO EXECUTADOS (pendência física)**.
- **Ausência de segundo dispositivo físico:** a sincronização multi-dispositivo (4.5) será validada com dois participantes reais isolados em ambiente controlado (Dispositivo A e Dispositivo B com bancos cifrados independentes + `DriveSyncOrchestrator` + `MockWebServer` HTTP), registrando explicitamente a limitação de não haver 2 aparelhos físicos.
- **Google OAuth / Drive real em nuvem (4.4):** sem conta Google de teste dedicada fornecida e com OAuth ainda em **modo de teste** no Google Cloud Console (e proibido usar conta pessoal com dados reais para testes destrutivos), o fluxo de rede do `DriveAppDataClient` / `DriveSyncOrchestrator` (401/403 revogação, 503/offline, criação/leitura/atualização `appDataFolder`, desconexão/reconexão) será validado em ambiente controlado, e a homologação de **OAuth real em nuvem / modo produção** ficará registrada explicitamente como **PENDÊNCIA EXTERNA**.
