# Pendências, Bloqueios e Decisões do Proprietário — Prostate Tracker

**Data:** 05/12/2026  
**Escopo:** Etapa 1

Este documento lista de forma transparente todas as pendências em aberto, itens que dependem de decisão explícita do proprietário e eventuais bloqueios para fases futuras.

---

## 1. Decisões que Dependem do Proprietário (Antes da Etapa 2)

| ID | Tema | Descrição | Impacto | Recomendação Técnica |
|---|---|---|---|---|
| **DEC-01** | **Aprovação para iniciar Etapa 2** | Autorização explícita para iniciar a implementação do código Android conforme a especificação da Etapa 1. | Bloqueia início do código Android (por diretriz do Master Prompt). | Revisar o pacote documental e aprovar explicitamente. |
| **DEC-02** | **Perfil de Diretriz Padrão Inicial** | Qual diretriz deve vir pré-selecionada na primeira abertura em `pt-BR` e em `en`? | Define os limiares e intervalos exibidos por padrão (sempre alteráveis pelo usuário). | `BR_CONJUNTAS_2026` (SBU/SBOC/CBR) para `pt-BR`; `AUA_SUO_2026` ou `EAU_2026` para `en`, com exibição transparente das divergências. |
| **DEC-03** | **Configuração OAuth Google Cloud** | Para habilitar testes reais de Google Drive `appDataFolder` na Etapa 2, será necessário projeto no Google Cloud Console (OAuth 2.0 Android Client ID com SHA-1 de debug/release e tela de consentimento). | Não bloqueia o app offline, mas é pré-requisito para testar sync real com Google Drive. | Criar projeto dedicado no Google Cloud em modo *Testing* (usuários de teste pessoais) durante a Fase 2.4. |
| **DEC-04** | **Estratégia Futura para Google Play** | Caso decida publicar na Play Store no futuro: seguir **Caminho A** (flavor `storeNeutral` apenas registro/gráfico neutro + consulta formal ANVISA) ou **Caminho B** (regularização completa SaMD RDC 657/2022)? | Não bloqueia uso pessoal na v1, mas determina exigências regulatórias futuras. | Manter ambos os flavors na arquitetura desde já e só publicar após decisão regulatória formal. |

---

## 2. Itens Externos e Limitações Conhecidas (Não Bloqueantes para a v1 Pessoal)

| ID | Item | Status | Explicação |
|---|---|---|---|
| **PEND-01** | **Vídeo e transcrição citados na solicitação preliminar** | **Descartado / Substituído pelo Master Prompt** | Na mensagem inicial houve menção a uma análise de vídeo (sem arquivo/link anexado). O **Master Execution Prompt** subsequente redefiniu integralmente o escopo e os entregáveis da Etapa 1 (`docs/research/`, `clinical/`, `architecture/`, `design/`, `compliance/`, `quality/`, `project/`) sem inclusão de vídeo. Caso o proprietário ainda deseje auditar um vídeo específico, basta enviar o link ou transcrição para inclusão em `docs/research/analise-video.md`. |
| **PEND-02** | **Nova Recomendação Final da USPSTF** | **Aguardando publicação oficial** | Até 05/12/2026, a recomendação vigente da USPSTF continua sendo a de maio/2018 (revisão em andamento). Quando publicada, deverá gerar nova `RuleCatalogVersion` imutável. |
| **PEND-03** | **Resultados do Ensaio TRANSFORM (UK NSC)** | **Em andamento** | O UK NSC (início de 2026) restringiu o rastreio direcionado a portadores de *BRCA2* e aguarda o ensaio TRANSFORM para avaliar rastreio em homens negros e histórico familiar. |
| **PEND-04** | **Caminhos legados em `.agents/diretrizes-de-ui-ux/SKILL.md`** | **Documentado (Preservado sem alteração destrutiva)** | O arquivo `.agents/diretrizes-de-ui-ux/SKILL.md` referencia caminhos absolutos de outro projeto (`card_pc_info`). Conforme a regra de preservação de arquivos existentes, não foi removido; suas recomendações úteis foram incorporadas ao `docs/design/design-system.md`. |
| **PEND-05** | **Revisão Clínica por Urologista (para eventual Fase Pública/Comercial)** | **Pré-requisito futuro** | Para uso pessoal, a rastreabilidade às 33 referências oficiais (`REF-01`–`REF-33`) fundamenta o motor. Antes de qualquer distribuição a terceiros, recomenda-se validação formal por médico urologista e assessoria jurídica sanitária. |
