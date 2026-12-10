# 04 — Decisões Consolidadas e Riscos Residuais (Bloco B.3.1 / B.3.1.1)

**Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)  
**Etapa:** Bloco B.3.1.1 — Consolidação Final (READ-ONLY — aguardando autorização para B.3.2)  
**Data:** 09/12/2026

---

## 1. Decisões Formalmente Aprovadas pelo Proprietário

| ID | Decisão Aprovada | Status |
| :--- | :--- | :---: |
| **`D-B31-01`** | Adotar **Alternativa D (*Version Vector* + `revision` preservada + Room `v3 → v4` + `VaultBackupBundle` `schemaVersion 2 → 3`)**. | **APROVADA** |
| **`D-B31-02`** | Escopo do *Version Vector* restrito **exclusivamente a `agenda_event`** (`psa_exam`, motor clínico e indicador pessoal intactos). | **APROVADA** |
| **`D-B31-03`** | **`SCHEDULED × SNOOZED` concorrente permanece conflito explícito (`PENDING_USER_REVIEW`)**, mesmo quando `scheduledDate` é igual. | **APROVADA** |

---

## 2. Riscos Residuais e Mitigações Consolidadas

| Risco Residual | Severidade | Mitigação Formalizada (`G1`–`G5`) |
| :--- | :---: | :--- |
| **1. Identidade de dispositivo ausente/corrompida/clonada** | Médio (mitigado por `G1`) | `localInstallationDeviceId` (UUID v4/v7) em `SecurePreferencesStore` (Tink AEAD + Keystore não-exportável, `allowBackup="false"`), excluído do `VaultBackupBundle`; falha de validação ativa *fail-closed* bloqueando mutações causais e sync. |
| **2. Dispositivo reinstalado restaurando backup na mesma conta** | Baixo | Nova instalação gera novo `localInstallationDeviceId` e herda o `versionVector` dos eventos restaurados sem sobrescrever a identidade local. |
| **3. Limite de 64 entradas no *Version Vector*** | Baixo | Limite atua apenas como validação *fail-closed* com erro explícito — **nunca** descarta entradas válidas (`G2`). |
| **4. Falso conflito único na transição de registro legado `v2` (`versionVector = {}`)** | Baixo | Migração `v3 → v4` não inventa vetores (`G4`); divergência em registro legado abre conflito explícito uma única vez e passa a ter vetor causal válido após resolução (`join + 1`). |
| **5. `B3-AUD-MED-02` (espaço `/data` do AVD em `storeNeutralDebug`)** | Baixo (operacional) | Liberar espaço no emulador AVD antes de rodar a suíte instrumentada completa no Bloco B.3.2. |

---

## 3. Veredito e Próximo Passo (Bloqueado Aguardando Autorização)

- **Veredito B.3.1.1:** **APROVADO PARA IMPLEMENTAÇÃO** (todos os 8 critérios da Seção 5 formalmente confirmados na documentação).
- **Restrição:** nenhuma alteração de código, banco, testes ou versões foi feita; o **Bloco B.3.2** somente será iniciado mediante autorização explícita do proprietário.
