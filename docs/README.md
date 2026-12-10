# Prostate Tracker — Índice Geral da Documentação (Etapa 1)

**Projeto:** Prostate Tracker — Sistema Android de Monitoramento Longitudinal do PSA  
**Data da Última Atualização:** 08/12/2026  
**Status Atual:** **Etapa 1, Etapa 2, Etapa 2.1 e Etapa 2.2 Concluídas e Aprovadas em Auditoria Independente** — **`204/204`** testes aprovados (`189/189` unitários JVM + `15/15` instrumentados reais no `Pixel_7 Android 16`), **`0`** achados críticos/altos, **`10/10`** evidências PNG em `docs/design/evidencias-etapa-2-2/`, `USER-INDICATOR-001` isolado (`enabled=false`, `threshold=null`), Histórico em Linha do Tempo, **Sobre e transparência (`T17`)**, paridade `271/271` EN/PT-BR e `FLAG_SECURE`/`versionCode`/`versionName` preservados.

---

## Mapa da Documentação

### 1. Pesquisa Científica (`docs/research/`)
- [pesquisa-cientifica.md](research/pesquisa-cientifica.md) — Levantamento hierarquizado das diretrizes brasileiras (MS/INCA, SBU, SBOC, Diretrizes Brasileiras Conjuntas 2026, CBR/PI-RADS v2.1) e internacionais (EAU 2026, AUA/SUO Amended 2026, ACS 2026, NCCN 2026, NICE/UK NSC 2026, USPSTF 2018), revisões Cochrane, ensaios pivotais (ERSPC 23 anos, CAP, Göteborg-2, STHLM3-MRI, PROBASE, PRECISION, PROMIS) e evidências sobre indicadores/interferências.
- [comparativo-diretrizes.md](research/comparativo-diretrizes.md) — Matrizes comparativas entre as 12 instituições e registro explícito das 6 divergências críticas (sem fabricar consenso inexistente).
- [referencias-bibliograficas.md](research/referencias-bibliograficas.md) — Catálogo auditável com 33 referências (`REF-01` a `REF-33`), níveis de evidência, versões, datas e URLs/DOIs.

### 2. Regras Clínicas e Motor Determinístico (`docs/clinical/`)
- [regras-clinicas.md](clinical/regras-clinicas.md) — Catálogo versionado (`1.0.0-v1-2026.12`) com 29 regras determinísticas rastreáveis (mais a subcondição `RULE-PRE-003B`), `RULE-GATE-001` (bloqueio oncológico), `MessageKey` desacoplado de UI e vínculos a casos de teste `TC-001`–`TC-037`.
- [motor-clinico.md](clinical/motor-clinico.md) — Pipeline determinístico de 6 estágios, separação das 4 camadas (`OBSERVED`, `CALCULATED`, `INTERPRETATION`, `FOLLOW_UP`), `ExplainabilityRecord` obrigatório e snapshots imutáveis.
- [indicadores-matematicos.md](clinical/indicadores-matematicos.md) — Fórmulas exatas (`FORMULA-*`), normalização de unidades, variação absoluta/percentual, PSAV (OLS), `%fPSA`, PSAD (elipsoide) e monitoramento de 5-ARIs pelo *nadir*.
- [fluxogramas.md](clinical/fluxogramas.md) — 5 fluxogramas Mermaid de decisão clínica e comparabilidade laboratorial.
- [limitacoes-clinicas.md](clinical/limitacoes-clinicas.md) — Limitações biológicas, laboratoriais, estatísticas, de escopo da v1 e regulatórias.

### 3. Arquitetura Android, Dados, Sincronização e Segurança (`docs/architecture/`)
- [arquitetura-android.md](architecture/arquitetura-android.md) — Arquitetura nativa Kotlin + Jetpack Compose, modularização Gradle (módulos clínicos JVM puros), Hilt, UDF, i18n, aparência, build flavors (`personal`/`storeNeutral`) e convivência com `doe.md`.
- [modelo-dados.md](architecture/modelo-dados.md) — Diagrama ER e 12 tabelas Room/SQLCipher, UUID v7, `BigDecimal` canônico, tombstones e *append-only snapshots*.
- [sincronizacao-google.md](architecture/sincronizacao-google.md) — Integração opt-in e offline-first com Credential Manager + Google Drive `appDataFolder`, E2EE Dual-Wrap, *Write-Ahead + Commit-Last* e resolução de conflitos sem LWW silencioso.
- [seguranca.md](architecture/seguranca.md) — Modelo de ameaças, SQLCipher + Keystore/StrongBox, Proto DataStore + Tink, máquina de estados do `BiometricPrompt`, `FLAG_SECURE`, E2EE e sanitização.
- [decisao-rust-kotlin.md](architecture/decisao-rust-kotlin.md) — Estudo comparativo e decisão fundamentada por Kotlin puro (JVM/KMP-ready) vs. Rust na v1.

### 4. Design System e Especificação UI/UX (`docs/design/`)
- [design-system.md](design/design-system.md) — Design System oficial em Jetpack Compose baseado no **1º design do Google Stitch refinado** (conceito *Obsidian* formalmente rejeitado), paleta Claro/Escuro/Sistema WCAG AA, tipografia tabular, componentes e gráficos Compose Canvas.
- [especificacao-ui-ux.md](design/especificacao-ui-ux.md) — Auditoria dos insumos do Stitch e `.agents/`, resolução dos 10 conflitos encontrados, navegação proprietária, estados de tela e i18n.
- [inventario-telas.md](design/inventario-telas.md) — Inventário dos 13 protótipos HTML do Stitch + mapeamento 1-para-1 para as 16 telas/estados (`T01`–`T16`) da v1.

### 5. Conformidade Regulatória, LGPD e Riscos (`docs/compliance/`)
- [enquadramento-anvisa.md](compliance/enquadramento-anvisa.md) — Análise da RDC nº 657/2022 e RDC nº 751/2022 separada em Fase Pessoal, Fase de Distribuição Pública e Fase Comercial.
- [lgpd.md](compliance/lgpd.md) — Adequação à Lei nº 13.709/2018 (dados sensíveis de saúde), Resoluções ANPD nº 15/2024 e nº 18/2024 e Google Play Health Apps Policy.
- [matriz-riscos.md](compliance/matriz-riscos.md) — Matriz completa de riscos clínicos, regulatórios, de segurança, técnicos e de UX com mitigações e risco residual.

### 6. Qualidade, Testes, Validação e Auditorias (`docs/quality/`)
- [plano-testes.md](quality/plano-testes.md) — Plano abrangente de testes e catálogo de casos sintéticos (incluindo Etapa 2.2: `USER-INDICATOR-001` e validação).
- [matriz-rastreabilidade-testes.md](quality/matriz-rastreabilidade-testes.md) — Matriz de rastreabilidade Requisitos × Regras Clínicas × Módulos Gradle × Casos `TC-001`–`TC-088` + suíte Etapa 2.2 (`204/204` PASS).
- [matriz-validacao-campos.md](quality/matriz-validacao-campos.md) — Matriz completa de auditoria e validação de 100% dos campos de entrada por tela e camada técnica.
- [criterios-aceitacao.md](quality/criterios-aceitacao.md) — Critérios objetivos de aceitação para Etapa 1, Etapa 2 e Etapa 2.2.
- [plano-validacao.md](quality/plano-validacao.md) — Estratégia completa de verificação e validação (V&V).
- [auditoria-etapa-1.md](quality/auditoria-etapa-1.md) — Relatório da auditoria independente da Etapa 1 (`APROVADO`, 15/15 PASS).
- [auditoria-etapa-2.md](quality/auditoria-etapa-2.md) — Relatório da auditoria independente da Etapa 2 e 2.1 (`APROVADO COM RESSALVAS`, 0 achados de código abertos).
- [auditoria-etapa-2-2.md](quality/auditoria-etapa-2-2.md) — Relatório da auditoria independente da Etapa 2.2 (`APROVADO COM RESSALVAS`, `204/204` testes PASS, `0` Críticos/Altos, `10/10` PNGs).

### 7. Gestão do Projeto (`docs/project/`)
- [decisoes-arquiteturais.md](project/decisoes-arquiteturais.md) — Consolidação das 10 ADRs (`ADR-001` a `ADR-010`).
- [roadmap.md](project/roadmap.md) — Planejamento por fases da Etapa 1 até a v1.0 e evoluções futuras.
- [pendencias.md](project/pendencias.md) — Pendências, bloqueios futuros e decisões aguardando o proprietário.

---

## Equipe Multiagente Utilizada na Etapa 1

| Agente | Papel | Escopo de Entrega |
|---|---|---|
| **Coordenador Principal** | Orquestração, inspeção, integração documental, ADRs e devlog | Inspeção inicial, `docs/project/*`, `docs/README.md`, resolução de divergências |
| **Agente 1** | Pesquisa Científica | `docs/research/*` |
| **Agente 2** | Especialista em Urologia e Regras Clínicas | `docs/clinical/*` |
| **Agente 3** | Arquiteto Android | `docs/architecture/arquitetura-android.md`, `modelo-dados.md`, `sincronizacao-google.md`, `decisao-rust-kotlin.md` |
| **Agente 4** | Especialista em Regulação, Segurança e Privacidade | `docs/compliance/*`, `docs/architecture/seguranca.md` |
| **Agente 5** | Especialista UI/UX e Design Systems | `docs/design/*` |
| **Agente de Qualidade** | Engenharia de Qualidade e Validação | `docs/quality/*` |
| **Agente 6** | Auditor Independente de QA & Segurança Clínica | Auditoria ponta a ponta de todos os documentos da Etapa 1 (Marco 7/8) |
