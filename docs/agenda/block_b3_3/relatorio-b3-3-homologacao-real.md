# Relatório Objetivo — Encerramento B.3.2 e Estado do Bloco B.3.3 (Homologação em Dispositivos Reais)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Data:** 09/12/2026  
**Veredito B.3.2:** **ENCERRADO E APROVADO (100%)**  
**Veredito B.3.3 (Homologação Física):** **PENDENTE DE DISPOSITIVOS FÍSICOS** *(não declarada como homologação física concluída — 0 aparelhos físicos conectados via ADB)*

---

## 1. Pendências do B.3.2 Efetivamente Encerradas (Etapa 1)
1. **`Stage22VisualEvidenceInstrumentedTest` (`storeNeutralDebug`):** reexecutado isoladamente com tela do emulador mantida ativa (`stayon true`) → **`1/1 PASS`** (`BUILD SUCCESSFUL in 1m 5s`), confirmando causa raiz de tela apagada/infraestrutura e fechando **`23/23`** no `storeNeutralDebug`.
2. **Verificação independente dos 3 achados da auditoria B.3.2:**
   - `MÉDIO-01` (`wipeAllLocalData()` resetando `localInstallationDeviceId = null` e `localInstallationIdentityInitialized = false`): **FECHADO**.
   - `BAIXO-02` (persistência pós-merge atômica em `DriveSyncWorker` via `DatabaseTransactionRunner`): **FECHADO**.
   - `BAIXO-01` (`ensureSyncKeyAndMetadataReady()`): o verificador identificou que os 4 chamadores sobrescreviam `IDENTITY_CORRUPTED` com `PtSyncState.Syncing`; corrigido alterando para `ensureSyncKeyAndMetadataReady(): Boolean` com early-return nos 4 chamadores (`onGoogleAccountAuthorized`, `setSyncEnabled`, `triggerManualSync`, `resetRemoteVaultAndResync`), revalidado em `:app:testPersonalDebugUnitTest` (`33/33`), `:app:testStoreNeutralDebugUnitTest` (`33/33`), `assemblePersonalDebug`, `assembleStoreNeutralDebug` (`BUILD SUCCESSFUL in 48s`) e **`STORE_NEUTRAL_DEX_HITS=0`** nos `24` `.dex`.

---

## 2. Inventário Real de Dispositivos (Etapa 2 — B.3.3)
Inspeção via `adb devices -l` (após reinicialização do ADB daemon):
- **Dispositivos físicos conectados:** **0** (nenhum smartphone/tablet físico conectado por USB ou Wi-Fi ADB).
- **Emulador disponível:** `emulator-5554` (`Google sdk_gphone64_x86_64` / AVD `Pixel_7`, Android 16 / API 36, `/data` em 96% / `277M` livres). *Não tratado como equivalente a dispositivo físico.*
- **APKs locais prontos para instalação imediata assim que os aparelhos físicos forem conectados:**
  - `app/build/outputs/apk/personal/debug/app-personal-debug.apk`
  - `app/build/outputs/apk/storeNeutral/debug/app-storeNeutral-debug.apk` (`STORE_NEUTRAL_DEX_HITS=0`)

---

## 3. Testes Físicos Executados vs. Não Executados e Impedimentos
- **Testes físicos executados:** **0** (impedimento objetivo: nenhum dispositivo Android físico conectado via ADB).
- **Testes não executados (bloqueados por dependência externa):**
  1. **Sincronização física multi-dispositivo (3.2 — itens 1 a 12):** exige **2 dispositivos Android físicos** conectados com conta Google de teste dedicada.
  2. **Ciclo de vida em hardware físico OEM (3.3):** encerramento forçado, reinicialização real, economia agressiva de bateria (Samsung/Xiaomi/Motorola), StrongBox/TEE físico e `BiometricPrompt` com digital cadastrada em hardware físico.
  3. **OAuth e Google Drive reais em nuvem (3.4):** exige (a) conta Google de teste dedicada cadastrada como testadora no Google Cloud Console (ou autorização para modo produção) e (b) configuração de OAuth Android Client ID para o package/SHA-1 desejado (`com.prostatetracker.app.personal` está em modo de teste para `debug.keystore`; `com.prostatetracker.app.neutral` não possui OAuth configurado).

---

## 4. Estado Real da Sincronização Multi-Dispositivo e Isolamento `storeNeutral`
- **Camada técnica e lógica (100% validada em ambiente controlado):** `VersionVector` (`G1`–`G5`), `Room v3 → v4` (`MigrationTestHelper` `3.json → 4.json`), `VaultBackupBundle v3` (`v1`/`v2`/`v3`), todos os `20` cenários `TC-CONC-001`..`020` (incluindo $N+2$ vs $N+1$, ordem inversa, 3 dispositivos, tombstones, terminais, `D-B31-03`, clock skew, limite 64 e fail-closed de identidade) estão **100% aprovados** (`323/323` unitários debug + `2/2` `:core:database` + `23/23` `personalDebug` + `23/23` `storeNeutralDebug`).
- **Isolamento `storeNeutral`:** `STORE_NEUTRAL_DEX_HITS=0`, canal clínico ausente no Android 16, apenas `MANUAL_REMINDER` e `PHYSICIAN_DEFINED_DATE`.
- **Versões e segurança (Seção 5):** `versionCode = 1`, `versionName = "1.0.0-v1"` inalterados; zero publicação, deploy, keystore ou OAuth de produção tocados.

---

## 5. Pendências Externas para Homologação Física e Distribuição
1. Conectar **1 ou 2 dispositivos Android físicos** via ADB (depuração USB/Wi-Fi) para executar o roteiro 3.2/3.3 com os APKs já prontos.
2. Fornecer **conta Google de teste dedicada** (autorizada no OAuth de teste do Google Cloud Console) para validar 3.4 em nuvem real sem risco a dados pessoais.
3. (Somente quando autorizado para release futuro) Configurar assinatura de release, SHA-1 de release e publicação do consentimento OAuth.
