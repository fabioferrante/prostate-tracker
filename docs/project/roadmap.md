# Roadmap de Desenvolvimento — Prostate Tracker

**Data:** 08/12/2026  
**Status Atual:** **Etapa 1 (`APROVADO`)**, **Etapa 2**, **Etapa 2.1** e **Etapa 2.2 (`APROVADO COM RESSALVAS`: `204/204` testes passando — `189` JVM + `15` instrumentados reais no `Pixel_7 Android 16`, `0` Críticos/Altos, `10/10` evidências PNG em `docs/design/evidencias-etapa-2-2/`, `USER-INDICATOR-001` isolado, Linha do Tempo, **Sobre e transparência `T17`** e Google Drive Sync E2EE validado no emulador)**. Pendente apenas validação em smartphone físico (biometria hardware/StrongBox/Recents) e tratamento dos 2 achados médios residuais (`A22-02`, `A22-03`).

---

## Visão Geral das Etapas

```mermaid
flowchart LR
    E1["Etapa 1: Especificação e Auditoria"] --> GATE["Aprovação Explícita do Proprietário"]
    GATE --> E2A["Fase 2.1: Fundação Gradle + Core JVM + Motor Clínico"]
    E2A --> E2B["Fase 2.2: Persistência Room/SQLCipher + Segurança + Biometria"]
    E2B --> E2C["Fase 2.3: Design System Compose + Telas T01-T16"]
    E2C --> E2D["Fase 2.4: Sync Google Drive E2EE + Exportação PDF"]
    E2D --> E2E["Fase 2.5: Validação Completa, Testes e Auditoria de Código"]
    E2E --> V1["Release v1.0 (Uso Pessoal / Familiar)"]
    V1 --> V2["Evolução Futura: Distribuição Pública / Módulo Oncológico v2"]
```

---

## Etapa 1 — Especificação Científica, Arquitetural, Regulatória e de Design (Atual)
- **Objetivo:** Entregar pacote documental completo, rastreável e auditado por agente independente.
- **Gate de Saída:** Aprovação da Auditoria Independente (Marco 7/8) + aprovação explícita do proprietário.

---

## Etapa 2 — Implementação Android v1 (Somente após aprovação)

### Fase 2.1 — Fundação Gradle, Modelo e Motor Clínico Puro (JVM)
- Configuração do projeto Android (Kotlin 2.1+, KSP, Compose, Hilt, `minSdk = 30`, `compileSdk = 36`, flavors `personal` e `storeNeutral`).
- Implementação dos módulos JVM puros `:core:model`, `:core:guidelines` (`RuleCatalogVersion 1.0.0-v1-2026.12`) e `:core:clinical-engine` (pipeline de 6 estágios, `BigDecimal`, 29 regras determinísticas + subcondição `RULE-PRE-003B`, `ExplainabilityRecord`).
- **Critério de Saída:** 100% dos casos `TC-001` a `TC-050` (`AC-ENG-02`) aprovados em testes unitários JVM + meta de 100% branch coverage nas regras clínicas e fórmulas.

### Fase 2.2 — Persistência Criptografada, Segurança e Biometria
- Implementação de `:core:security` (Keystore/StrongBox, `LOCAL_KEK`, `DB_DEK`, Tink + Proto DataStore, máquina de estados `SessionLockManager` / `BiometricPrompt`, `FLAG_SECURE`).
- Implementação de `:core:database` (12 tabelas Room + SQLCipher, UUID v7, `BigDecimal` canônico, *append-only snapshots*, `MigrationTestHelper`).
- **Critério de Saída:** Testes instrumentados de banco criptografado, migração, `allowBackup=false` e ciclo de vida biométrico sem loops.

### Fase 2.3 — Design System Compose e Telas `T01`–`T16`
- Implementação de `:core:designsystem` (`PtTheme` Claro/Escuro/Sistema, fontes offline `Plus Jakarta Sans` + `Inter` + `Fira Code`, `PtArchitecturalDock`, componentes e gráficos Compose Canvas Observado vs. Derivado).
- Implementação das 16 telas/estados (`T01`–`T16`), incluindo Onboarding/Gate Oncológico, Modo Bloqueado, Comparação Lado a Lado, Painel de Explicabilidade, Referências Médicas e internacionalização PT-BR / EN.
- **Critério de Saída:** Paridade visual Claro/Escuro, contraste WCAG AA `>= 4.5:1`, alvos `>= 48dp`, `fontScale 200%` e TalkBack validados.

### Fase 2.4 — Sincronização Google Drive E2EE e Exportação de Relatório
- Implementação de `:core:sync` (Credential Manager + `AuthorizationClient`, `drive.appdata`, cofre Dual-Wrap Argon2id + Recovery Key 256-bit, *Write-Ahead + Commit-Last*, `SyncConflictLog` sem LWW silencioso, WorkManager).
- Implementação de `:feature:export` (geração de PDF vetorial offline via `PdfDocument`, alerta de exportação consciente, compartilhamento seguro via `FileProvider` com limpeza de cache).
- **Critério de Saída:** Testes de sync offline/online, simulação de conflito clínico, restauração via Recovery Key e validação visual do PDF exportado.

### Fase 2.5 — QA Integral, Auditoria Independente de Código e Build Instalável
- Execução completa da suíte de testes (unitários, integração, UI Compose, acessibilidade, segurança).
- Auditoria independente de código, manifesto (`merged manifest`), R8/ProGuard e APK debug/release local (sem publicação em loja).
- **Critério de Saída:** APK `personal` funcional, testado, auditado e instalável localmente.

---

## Etapa 3 — Evoluções Futuras (Pós-v1, Fora do Escopo Atual)
1. **Distribuição Pública (Google Play):** Decisão estratégica entre Caminho A (publicar flavor `storeNeutral` + consulta formal ANVISA) ou Caminho B (regularização SaMD RDC 657/2022 + CNPJ/AFE + SGQ RDC 665/2022 + IEC 62304).
2. **Módulo Oncológico Dedicado (v2):** Recidiva bioquímica pós-prostatectomia (`>= 0,2 ng/mL`), critério Phoenix pós-radioterapia (`nadir + 2,0 ng/mL`), vigilância ativa e bloqueio hormonal — em módulo completamente separado e validado clinicamente.
3. **Atualização Periódica de Diretrizes:** Incorporação de novas revisões (ex.: futura recomendação final da USPSTF e resultados finais do ensaio TRANSFORM no Reino Unido) via nova versão imutável de `RuleCatalogVersion`.
