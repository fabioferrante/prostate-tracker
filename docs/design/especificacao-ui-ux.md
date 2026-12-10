# Prostate Tracker — Especificação Completa de UI/UX, Auditoria e Resolução de Conflitos

> **Status:** Oficial — Base para Engenharia Android (Kotlin + Jetpack Compose)  
> **Versão:** 1.0  
> **Idioma:** Português do Brasil (PT-BR)  
> **Referência Visual:** Primeiro Design do Google Stitch (refinado) — *Obsidian Clinical Intelligence formalmente rejeitado*.

---

## 1. Auditoria Completa dos Materiais de Entrada

Foram inspecionados integralmente **todos** os 18 arquivos de referência localizados em `assets/UI/stitch_prostate_tracker_design_system/` e `.agents/diretrizes-de-ui-ux/`:

1. **13 Protótipos HTML do Google Stitch (`*/code.html`):**
   - `dashboard_modo_claro`, `dashboard_modo_escuro`
   - `hist_rico_modo_claro`, `hist_rico_modo_escuro`
   - `detalhes_do_exame_modo_claro`, `detalhes_do_exame_modo_escuro`
   - `novo_exame_modo_claro`, `novo_exame_modo_escuro`
   - `configura_es_modo_claro`, `configura_es_modo_escuro`
   - `estado_vazio_primeiro_acesso` *(apenas Dark)*
   - `estado_carregamento_erro_de_sync` *(apenas Dark)*
   - `estado_bloqueio_biom_trico` *(apenas Dark)*
2. **`prostate_tracker_design_system.md`:** Especifica o conceito rejeitado **"Obsidian Clinical Intelligence"** (proibição de cards, cantos `2px–4px`, separação apenas por hairlines de `1px`).
3. **`proposta_visual_navega_o_acessibilidade.md`:** Especifica o conceito *"Precision Clinical Minimalism"*, o Dock Arquitetônico de 3 destinos, regras de gráfico Compose Canvas, acessibilidade TalkBack e paleta própria (`#111318`, `#20232B`, `#F8F9FC`, `#7548D8`, `#A68AFF`, `#42D6C3`).
4. **`moodboard_visual_prostate_tracker/screen.jpeg`:** Síntese visual editorial de alto contraste com superfícies grafite/papel claro, curvas limpas em lavanda e ciano, e tipografia tabular de precisão.
5. **`.agents/diretrizes-de-ui-ux/SKILL.md` e `examples/premium-components.tsx`:** Diretriz herdada de outro repositório (`card_pc_info`), orientada a React/Tailwind, mas com princípios estruturais úteis (`rounded-xl`/`12px`, bordas sutis de `1px`, escala rígida de `4px`, proibição de cantos "bolha").

### Achado Central da Auditoria
Os 13 protótipos HTML do primeiro design do Stitch **já implementam uma arquitetura rica de cards, métricas tabulares em grade e gráficos estruturados** — contradizendo diretamente as proibições minimalistas extremas escritas em `prostate_tracker_design_system.md`. No entanto, esses HTMLs carregam no bloco `tailwind-config` resquícios do documento rejeitado (nomes de cores `obsidian-*` e raios secos de `2px`/`4px`), além de bugs de fonte (`Manrope` vs `Plus Jakarta Sans`), alvos de toque abaixo de `48dp` e lacunas importantes de telas exigidas pela especificação do produto.

---

## 2. Registro Formal de Conflitos Identificados e Resoluções Técnicas

| # | Conflito Identificado | Onde Ocorre | Resolução Oficial Adotada |
| :---: | :--- | :--- | :--- |
| **C1** | **Identidade Visual: "Obsidian Clinical Intelligence" (sem cards, ultra-compacto) vs. Primeiro Design do Stitch (cards estruturados, gráficos e indicadores)** | `prostate_tracker_design_system.md` (proíbe cards e exige apenas hairlines) vs. os 13 `code.html` (usam `card-elevated`, `card-action`, `card-interactive`) e a Correção Oficial do proprietário. | **Obsidian formalmente rejeitado.** Preservar integralmente a estrutura de cards, indicadores tabulares, gráficos e hierarquia dos 13 HTMLs do primeiro design, refinando acabamento visual sem comprimir informações. Remover todos os tokens `obsidian-*`. |
| **C2** | **Divergência de Paletas Cromáticas entre 3 fontes** | `code.html` (`#101115`, `#191B21`, `#22242C`, `#A995F5`, `#5B3FA8`, `#54CBBE`) vs. `proposta_visual...md` (`#111318`, `#20232B`, `#F8F9FC`, `#7548D8`, `#A68AFF`, `#42D6C3`) vs. `premium-components.tsx` (paleta genérica Tailwind `slate`/`blue`/`emerald`). | Consolidar paleta única oficial derivada dos HTMLs do Stitch (`#101115`/`#191B21`/`#22242C`/`#2B2E38` no Escuro; `#FAFAFB`/`#F2F2F5`/`#EAEAEF`/`#E1E1E8` no Claro; `#5B3FA8`/`#A995F5` Primário; `#006A60`/`#54CBBE` Secundário), ajustando `onSurfaceVariant` Escuro para `#A09FAB` (pois `#92919C` sobre `#2B2E38` ficava em `4.4:1`, abaixo de WCAG AA `4.5:1`) e adicionando `caution` (âmbar metodológico não-oncológico). |
| **C3** | **Fonte declarada vs. Fonte carregada (`Manrope` vs. `Plus Jakarta Sans`)** | Todos os 13 `code.html` configuram `fontFamily: "Manrope"` nas linhas 74–77, mas o `<link>` da linha 122 carrega `Plus Jakarta Sans` (e `Inter` + `Fira Code`), nunca carregando `Manrope`. | Padronizar **`Plus Jakarta Sans`** (títulos/display/métricas) + **`Inter`** (corpo/labels) + **`Fira Code`** (unidades/metadados), empacotadas offline em `res/font/`, todas com `tnum` nos números. |
| **C4** | **Border Radius: `2px/4px/6px` (seco/Obsidian) vs. `12px` (`rounded-xl`)** | `code.html` e `prostate_tracker_design_system.md` usam `2px/4px/6px` (estética árida de terminal). `premium-components.tsx` recomenda `12px` (`rounded-xl`) em cards e `8px` (`rounded-lg`) em elementos internos. | Adotar escala refinada **`4dp` (badges) / `8dp` (botões, inputs, tabs) / `12dp` (cards, banners) / `16dp` (modais/sheets)**. Elimina a secura de `2px` sem cair em "bolhas" Material 3 (`24dp+`). |
| **C5** | **Diretriz `.agents/diretrizes-de-ui-ux/SKILL.md` com caminhos quebrados e stack Web** | `SKILL.md` referencia caminhos absolutos do projeto `card_pc_info` (`directives/ui_ux_guidelines.md`, `execution/validate_ui_rules.py`) inexistentes aqui e foca em React/Tailwind. | Descartar referências quebradas ao `card_pc_info`; absorver apenas os princípios agnósticos válidos (grade rígida de `4dp`, proibição de `rounded-3xl`/bolhas em cards, bordas sutis de `1dp`) traduzidos para Jetpack Compose. |
| **C6** | **Margem lateral: `20dp` vs. `24px`** | `proposta_visual...md` especifica `20dp` para telas compactas (`< 600dp`), enquanto os HTMLs usam `page-margin: 24px`. | Padronizar **`16dp`** (`< 360dp`), **`20dp`** (`360dp–599dp`, maioria dos celulares Android) e **`24dp`** (`>= 600dp`), maximizando área útil de leitura e gráficos sem apertar cards. |
| **C7** | **Alvos de toque menores que `48dp` nos protótipos HTML** | `proposta_visual...md` exige `>= 48dp × 48dp`, mas os HTMLs usam `40px` em abas e botões segmentados de Tema/Idioma, `44px` em "Ver laudo", checkboxes e "Tentar novamente", e nenhuma altura mínima em "Editar" e filtros `2A`/`Tudo`. | Impor **`>= 48dp × 48dp`** de área clicável em **100%** dos controles interativos no Compose. |
| **C8** | **Duração de animação do gráfico (`280ms` vs. `320ms`)** | `code.html` / `prostate_tracker_design_system.md` usam `280ms` + `20ms` delay; `proposta_visual...md` usa `320ms`. | Unificar em **`300ms`** sem delay (`0ms`), com curva `CubicBezier(0.16, 1, 0.3, 1)` e desligamento automático quando movimento reduzido estiver ativo. |
| **C9** | **Estados especiais prototipados apenas em Modo Escuro + links relativos divergentes** | `estado_vazio_primeiro_acesso`, `estado_carregamento_erro_de_sync` e `estado_bloqueio_biom_trico` só existem com `class="dark"`. Links HTML apontam para nomes de pasta inexistentes (`../dashboard-claro/`). | Exigir paridade completa **Claro / Escuro / Sistema** em todas as **16 telas e estados (`T01`–`T16`)** da v1 Android; navegação governada por rotas tipadas do Compose Navigation. |
| **C10** | **Acoplamento indevido de informações clínicas e ausência de ações essenciais nos protótipos** | No Dashboard, o card "Perfil e fatores clínicos" mistura perfil com "Velocidade (24m)" e aponta "Editar" para `Configurações` (que não edita perfil). Em Detalhes, observações de preparo aparecem dentro de "Indicadores calculados", e faltam ações de Editar/Excluir/Comparar/Exportar. | Separar estritamente **Perfil Clínico** (tela dedicada) de **Indicadores Derivados**; criar telas dedicadas para **Onboarding/Perfil**, **Modo Bloqueado Oncológico**, **Comparação**, **Interpretação/Alertas**, **Fatores de Risco/Interferência**, **Referências Médicas** e **Exportação de Relatório**. |

---

## 3. Arquitetura de Navegação Proprietária

O aplicativo mantém a navegação proprietária de baixa profundidade (máximo 2 níveis a partir da raiz), **sem** `NavigationBar` padrão com pílulas do Material 3 e **sem** Navigation Drawer lateral:

### 3.1. Destinos Raiz (Com `PtArchitecturalDock` — 3 Destinos)
1. **Resumo — Dashboard (`T04`, rota `main/dashboard`)** — Ponto de entrada principal: último PSA Total/Livre + Relação L/T, alertas/interpretação resumida (suprimidos no modo documental neutro se `ONCOLOGY_BLOCKED`), ação rápida `Registrar exame`, curva de evolução recente, próximo acompanhamento, resumo do perfil clínico e atalho para exportar relatório. Contempla ainda o Estado Vazio (`T05`, `main/dashboard` *(state)*) e os estados de Carregamento/Sync/Erro (`T06`, `main/*` *(state)*).
2. **Histórico (`T07`, rota `main/history`)** — Série longitudinal interativa com abas (`PSA Total`, `Relação L/T`, `Velocidade`), filtros de período (`1A`, `2A`, `5A`, `Tudo`), ação `Comparar exames`, resumo de variação do período e linha do tempo cronológica completa.
3. **Ajustes — Configurações (`T15`, rota `main/settings`)** — Perfil Clínico do Paciente, Aparência (`Claro` / `Escuro` / `Sistema`), Idioma (`Português (BR)` / `English`), Privacidade e Bloqueio Biométrico, Conta Google e Sincronização, Exportar Relatório para Consulta, Fatores de Risco/Interferência e Referências Médicas.

### 3.2. Fluxos Contextuais (Sem Dock Inferior — Cabeçalho com Retorno Direto)
- **Registrar / Editar Exame (`T08`, rota `exam/form?examId={id}`)** — Aberto via botão `Registrar exame` (Dashboard/Histórico) ou `Editar` (Detalhes). Cabeçalho com `Fechar (X)` e unidade ativa.
- **Detalhes do Exame (`T09`, rota `exam/detail/{examId}`)** — Aberto ao tocar em `Ver laudo` ou em qualquer item da Linha do Tempo. Permite `Editar`, `Excluir` (com confirmação), `Comparar` e abrir `Explicabilidade`.
- **Comparação Entre Exames (`T10`, rota `exam/compare?a={id}&b={id}`)** — Aberto pelo Histórico ou Detalhes.
- **Painel de Interpretação, Explicabilidade e Alertas (`T11`, rota `clinical/interpretation`)** — Aberto por card/link contextual no Dashboard ou em Detalhes do Exame (desabilitado/bloqueado quando `ONCOLOGY_BLOCKED`).
- **Cadastro / Edição de Perfil Clínico (`T12`, rota `profile/edit`)** — Aberto pelo card de Perfil no Dashboard ou por Ajustes.
- **Fatores de Risco e Interferência — Guia (`T13`, rota `clinical/factors`)** — Aberto a partir do formulário de Novo Exame, Detalhes ou Ajustes.
- **Exportação de Relatório para Consulta (`T14`, rota `export/report`)** — Aberto pelo Dashboard, Histórico ou Ajustes.
- **Referências Médicas e Limitações (`T16`, rota `clinical/references`)** — Aberto por Detalhes do Exame, Tela de Ciência Oncológica ou Ajustes.

### 3.3. Fluxos Bloqueantes / Gates (Sem Dock e Sem Bypass)
- **Onboarding & Triagem de Elegibilidade (`T01`, rota `gate/onboarding`)** — Executado no primeiro acesso (antes do Dashboard vazio) para configurar idioma/tema opcional, coletar dados mínimos do perfil e aplicar a **pergunta obrigatória de diagnóstico prévio de câncer de próstata**.
- **Modo Bloqueado — Câncer Previamente Diagnosticado (`T02`, rota `gate/oncology_blocked`)** — Acionado imediatamente se o usuário declarar diagnóstico prévio de câncer de próstata ou modalidade oncológica (no Onboarding ou ao atualizar o Perfil Clínico). Apresenta tela de ciência inicial bloqueando 100% do motor preventivo e, após ciência, libera exclusivamente o **modo documental neutro** com banner permanente não-dispensável.
- **Bloqueio Biométrico (`T03`, rota `gate/biometric_lock`)** — Intercepta qualquer entrada/retorno de background quando o bloqueio biométrico estiver ativado. Nenhum dado clínico é renderizado em memória visível ou captura de recents (`FLAG_SECURE`).

---

## 4. Fluxos de Usuário Principais

### Fluxo A — Primeiro Acesso e Triagem Clínica
1. Usuário abre o app pela primeira vez -> tela de **Onboarding** (passo 1: propósito não-diagnóstico e privacidade local; passo 2: Perfil Clínico básico + **gate obrigatório**: *"Você já recebeu diagnóstico médico de câncer de próstata?"*).
2. **Se SIM:** Redireciona imediatamente para a tela de ciência do **Modo Bloqueado Oncológico (`T02`, `gate/oncology_blocked`)**, que bloqueia 100% do motor preventivo e orienta acompanhamento especializado, liberando após ciência apenas o **modo documental neutro** com banner permanente não-dispensável.
3. **Se NÃO:** Entra no **Dashboard — Estado Vazio**, com convite sereno para `Registrar primeiro exame` ou `Restaurar da conta Google`.

### Fluxo B — Registro de Novo Exame com Segurança de Entrada
1. Usuário toca em `Registrar exame` -> abre formulário focado sem dock.
2. Preenche `PSA Total` (obrigatório — com opção de marcar resultado **indetectável** `< limite de detecção`), `PSA Livre` (opcional), `Data de coleta`, `Unidade` (`ng/mL`, `µg/L`, `ng/dL` ou `pg/mL`), `Laboratório`, `Método analítico` (opcional), `Padrão de calibração` (`WHO 96/670`, `Hybritech` ou `Desconhecida`), marca eventuais `Fatores de interferência` e `Evento clínico` (ex.: início/suspensão de finasterida), e adiciona `Observações`.
3. Validação em tempo real inline: impede valores negativos, datas futuras inválidas ou `PSA Livre > PSA Total` (erro claro explicando a inconsistência).
4. Ao tocar `Salvar exame`: persiste localmente (SQLite/Room criptografado), dispara cálculo determinístico (L/T, delta, velocidade se elegível), enfileira sync silencioso (se conta Google ativa) e retorna ao Dashboard/Histórico com feedback acessível (`LiveRegionMode.Polite`).

### Fluxo C — Investigação Longitudinal e Preparação para Consulta
1. No **Histórico**, usuário alterna entre `PSA Total`, `Relação L/T` e `Velocidade`, inspeciona eventos clínicos no gráfico e toca em `Comparar exames` para contrastar quaisquer duas coletas (ex.: antes e depois da suspensão de finasterida).
2. Toca em `Interpretação e alertas` para ler a explicação transparente de como cada métrica foi calculada, quais diretrizes fundamentam a leitura e quais fatores interferentes foram detectados.
3. Antes da consulta urológica, toca em `Exportar relatório`, escolhe período e opções de privacidade (incluir/ocultar notas pessoais) e compartilha o PDF estruturado via Share Sheet do Android.

---

## 5. Estados de Interface Obrigatórios

Todos os estados abaixo suportam **Modo Claro, Modo Escuro e Sistema** integralmente:

1. **Estado Vazio (`Empty State`):**
   - Preserva cabeçalho arquitetônico e Dock.
   - Card principal com ícone `lab_profile`, título *"Nenhum exame registrado"*, explicação serena do valor do histórico longitudinal, CTA primário `Registrar primeiro exame` e secundário `Restaurar da conta Google`.
   - Card secundário com borda tracejada explicando que a curva longitudinal e a velocidade surgem automaticamente a partir de 2 ou mais exames.
2. **Estado de Carregamento (`Loading`):**
   - Skeletons estruturais (`PtSkeletonBlock`) com exatamente a mesma geometria do Hero Card e do Gráfico (nunca `CircularProgressIndicator` genérico no centro da tela).
3. **Estados de Sincronização (`Sync`):**
   - `Sincronizado`: chip no cabeçalho com `cloud_done` (`secondary`) + horário tabular (`16:48`).
   - `Sincronizando`: chip com indicador circular discreto (`14dp`) + texto `Sincronizando…`.
   - `Offline`: chip neutro (`cloud_off` em `onSurfaceVariant`) indicando operação 100% local.
   - `Erro de Sync`: chip com borda `error` + banner inline (`PtClinicalBanner` variante `Error`) explicando que os registros locais permanecem intactos no aparelho, com botão `Tentar novamente` (`>= 48dp`).
4. **Estado de Bloqueio Biométrico (`Biometric Lock`):**
   - Tela limpa de tela cheia (sem Dock, `FLAG_SECURE` ativo), marca no topo + badge `Protegido`, ícone central (`fingerprint`), título *"Acesso protegido"*, CTA primário `Autenticar com biometria` (dispara `BiometricPrompt` nativo), CTA secundário `Usar PIN do dispositivo` e rodapé garantindo que nenhum dado clínico é exibido enquanto bloqueado.
   - Trata fallback de erro/muitas tentativas com mensagem clara sem expor dados.
5. **Estado Especial — Modo Bloqueado para Câncer Previamente Diagnosticado (`Oncology-Blocked Mode` — `T02` / `RULE-GATE-001`):**
   - **Objetivo:** Segurança clínica máxima em total conformidade com `RULE-GATE-001`, `ADR-003` e `TC-002`. O motor interpretativo preventivo do Prostate Tracker é desenhado exclusivamente para acompanhamento longitudinal preventivo/rastreamento em homens **sem** diagnóstico prévio de câncer de próstata.
   - **Comportamento do Bloqueio vs. Modo Documental Neutro:**
     - **100% Bloqueado (Motor Preventivo Suprimido):** Nenhuma regra preventiva é executada (`engineStatus = ONCOLOGY_BLOCKED`). Ficam totalmente ocultos e desabilitados: alertas de rastreamento, interpretações preventivas (`T11`), recomendações de intervalo/próximo acompanhamento, faixas/limiares de rastreamento (ex.: `3,0` / `4,0 ng/mL`) nos gráficos e qualquer classificação preventiva.
     - **Tela de Ciência Inicial (`T02`, rota `gate/oncology_blocked`):** Tela dedicada de tela cheia (sem Dock), seguindo o mesmo Design System (fundo `surface`, card central `surfaceContainer` com borda `1dp` `outlineVariant`, ícone `medical_information` em `primaryContainer` — **sem vermelho alarmista**), com título *"Interpretação preventiva bloqueada — modo documental"*, explicação objetiva e empática de que após diagnóstico ou tratamento de câncer de próstata (incluindo vigilância ativa, prostatectomia radical, radioterapia ou terapia de privação androgênica) a interpretação do PSA segue critérios oncológicos específicos (como nadir pós-tratamento e recidiva bioquímica) que diferem completamente do rastreamento, e orientação explícita para manter acompanhamento com o oncologista/urologista assistente.
     - **Banner Permanente Não-Dispensável:** Após registrar ciência na `T02`, o usuário acessa o aplicativo em **modo documental neutro**, exibindo no topo de todas as telas principais um banner fixo não-dispensável (`PtClinicalBanner` neutro/informativo) lembrando que o motor preventivo está bloqueado.
     - **Modo Documental Neutro Liberado (Ações Permitidas):**
       1. `Continuar em modo documental neutro`: permite **registrar novos exames de PSA (`T08`)**, **consultar o histórico cronológico (`T07`) e detalhes observados (`T09`)**, **visualizar gráficos neutros** (apenas valores observados, sem faixas, limiares ou alertas de rastreamento) e **exportar relatórios (`T14`)** para compartilhar com o oncologista/urologista.
       2. `Exportar relatório para consulta` (`T14`): acesso direto à portabilidade dos exames registrados.
       3. `Revisar resposta do perfil` (`T12`, com diálogo de confirmação explícita, caso tenha marcado por engano).
       4. `Ver diretrizes e limitações` (`T16`, acesso somente leitura às referências médicas).

---

## 6. Regras de Internacionalização (PT-BR / EN)

1. **Idiomas Suportados na v1:** Português do Brasil (`pt-BR`, padrão) e Inglês (`en`). Troca em tempo real via `AppCompatDelegate.setApplicationLocales(...)` em **Ajustes**, sem reiniciar o aparelho.
2. **Desacoplamento Total da Lógica Clínica:**
   - **Proibido** comparar strings traduzidas em regras de negócio, validadores ou motores clínicos (ex.: nunca fazer `if (metodo == "Quimioluminescência")`).
   - Todo conceito clínico (fatores interferentes, eventos clínicos, alertas, recomendações, unidades, estados de sync) é representado por **Enums / códigos canônicos estáveis** no domínio, mapeados para `strings.xml` (`values/` e `values-pt-rBR/`) apenas na camada de apresentação.
3. **Formatação Numérica e Temporal Localizada:**
   - PT-BR: vírgula decimal (`3,42 ng/mL`, `21,1%`, `+0,26 ng/mL/ano`), datas `14 nov 2026` / `14/11/2026`, hora `16:48`.
   - EN: ponto decimal (`3.42 ng/mL`, `21.1%`, `+0.26 ng/mL/yr`), datas `Nov 14, 2026` / `11/14/2026`, hora localizada conforme preferência do dispositivo.
   - O campo de entrada numérica aceita tanto `,` quanto `.` no teclado e normaliza internamente para `BigDecimal`/`Double` de forma segura.
4. **Expansão de Texto:** Todos os rótulos, botões e abas devem acomodar variações de comprimento entre PT-BR e EN (até +30%) sem elipse destrutiva em termos clínicos.

---

## 7. Especificação Detalhada de Cada Tela e Estado da v1 (`T01`–`T16`)

| ID | Tela / Estado | Rota Compose | Origem | Estrutura e Requisitos Principais |
| :---: | :--- | :--- | :--- | :--- |
| **T01** | **Onboarding & Triagem de Elegibilidade** | `gate/onboarding` | *Nova (Lacuna)* | Fluxo guiado em 2 etapas: (1) Aviso de uso informativo/não-diagnóstico + privacidade local; (2) Nome opcional, data de nascimento/idade, histórico familiar de 1º grau, biópsia prévia, uso de 5-ARI (finasterida/dutasterida) e **pergunta-gate obrigatória de diagnóstico prévio de câncer de próstata**. |
| **T02** | **Modo Bloqueado — Câncer Previamente Diagnosticado** | `gate/oncology_blocked` | *Nova (Lacuna)* | Conforme Seção 5.5 (sem Dock na tela de ciência inicial; paridade Claro/Escuro/Sistema). Bloqueia 100% do motor preventivo e libera o modo documental neutro (registro, histórico, gráficos neutros sem faixas/alertas de rastreamento e exportação) com banner permanente não-dispensável. |
| **T03** | **Bloqueio Biométrico** | `gate/biometric_lock` | *Stitch (Refinada + Paridade Claro/Escuro)* | Conforme Seção 5.4 (tela cheia sem Dock, `FLAG_SECURE` ativo, `BiometricPrompt` + fallback de PIN do dispositivo). |
| **T04** | **Dashboard (Resumo Clínico)** | `main/dashboard` | *Stitch (Refinada)* | Cabeçalho com saudação + `PtSyncBadge`. Hero Card (`Último PSA total · Observado`, data, delta, `PSA livre (Obs.)`, `Relação L/T (Calc.)`, lab/método, `Ver laudo`). Banner compacto de atenção metodológica/alerta (clicável para `T11`; substituído por banner permanente não-dispensável se `ONCOLOGY_BLOCKED`). CTA primário `Registrar exame`. Card `Evolução histórica` (gráfico Canvas Observado vs. Derivado; estritamente neutro se `ONCOLOGY_BLOCKED`). Card `Próximo acompanhamento` (oculto se `ONCOLOGY_BLOCKED`). Card `Perfil clínico` (apenas dados do perfil, botão `Editar` -> `T12`) + atalho discreto `Exportar relatório`. Dock inferior. |
| **T05** | **Estado Vazio (Primeiro Acesso)** | `main/dashboard` *(state)* | *Stitch (Refinada + Paridade Claro/Escuro)* | Conforme Seção 5.1. |
| **T06** | **Estado Carregamento / Sync / Erro Inline** | `main/*` *(state)* | *Stitch (Refinada + Paridade Claro/Escuro)* | Conforme Seção 5.2 e 5.3. |
| **T07** | **Histórico Cronológico e Gráfico Longitudinal** | `main/history` | *Stitch (Refinada)* | Cabeçalho com contagem de exames + `PtSyncBadge`. Card `Série longitudinal` com filtros de período (`1A`, `2A`, `5A`, `Tudo` — `>= 48dp`), `PtSegmentedControl` (`PSA Total`, `Relação L/T`, `Velocidade`), gráfico Canvas interativo com marcadores de eventos clínicos e nota explicativa (sem faixas/alertas preventivos se `ONCOLOGY_BLOCKED`). Resumo de variação do período + botão secundário `Comparar exames`. Seção `Linha do tempo` com cards interativos ordenados do mais recente ao mais antigo (data, lab, PSA Total, badge L/T, ícone de interferência se houver). Dock inferior. |
| **T08** | **Registrar / Editar Exame** | `exam/form?examId={id}` | *Stitch (Refinada)* | Sem Dock. Cabeçalho com `Fechar` + título (`Novo exame` ou `Editar exame`) + unidade. Campos: `PSA Total *` com opção explícita de **resultado indetectável (`< limite de detecção`)**, `PSA Livre`, `Data de coleta *` (com DatePicker nativo), `Unidade` (`ng/mL`, `µg/L`, `ng/dL`, `pg/mL`), `Laboratório` (com autocomplete de labs já usados), `Método analítico` (opcional), `Padrão de calibração` (`WHO 96/670`, `Hybritech` ou `Desconhecida`), `Protocolo/Laudo` (opcional). Bloco `Fatores que podem interferir` (5-ARI, ciclismo/ejaculação/toque retal < 48h, sintomas urinários/prostatite, procedimento urológico recente) + link para `T13`. Seletor opcional de `Evento clínico` para marcação no gráfico. Campo `Observações`. CTA `Salvar exame` (+ `Excluir exame` no modo edição). |
| **T09** | **Detalhes do Exame** | `exam/detail/{examId}` | *Stitch (Refinada)* | Sem Dock. Cabeçalho com `Voltar`, título e data + ações `Editar` e `Exportar`. Card `Resultados observados` (PSA Total ou `< limite de detecção`, PSA Livre, protocolo, laboratório, método, calibração). Banner metodológico caso o laboratório/método/calibração difira do exame anterior. Card `Comparação anterior` (delta absoluto, delta percentual com guarda de zero/indetectável, intervalo em dias/meses + botão `Comparar com outro exame`). Card `Indicadores calculados` (`DERIVADO`: Relação L/T, Velocidade se elegível + link `Como foi calculado?`). Card separado `Contexto e fatores de interferência` (fatores marcados + observações do paciente). Card `Referências e limitações` com link para `T16`. |
| **T10** | **Comparação Entre Exames (Lado a Lado)** | `exam/compare?a={id}&b={id}` | *Nova (Lacuna)* | Sem Dock. Dois seletores no topo (`Exame A — Base` vs. `Exame B — Comparado`). Grade lado a lado (empilha em `fontScale >= 1.5f`) mostrando PSA Total, PSA Livre, Relação L/T, Laboratório, Método e Calibração. Card de deltas calculados: **variação absoluta ($\Delta\text{PSA}$ em `ng/mL`)**, **variação percentual ($\Delta\%\text{PSA}$, com guarda de zero/indetectável retornando `Indisponível` quando base = 0 ou indetectável)** e **intervalo exato em dias/meses** *(proibido exibir taxa anualizada entre 2 pontos, conforme `indicadores-matematicos.md` §3.2 e `RULE-DATA-001`)*. Alerta metodológico automático se laboratórios/métodos/calibrações forem distintos ou se houver fator interferente em um dos exames. |
| **T11** | **Painel de Interpretação, Explicabilidade e Alertas** | `clinical/interpretation` | *Nova (Lacuna)* | Sem Dock. Apresenta de forma transparente: (1) **Alertas e pontos de atenção ativos** (ex.: variação acima de limiar de atenção, troca de método/calibração, monitoramento a partir do *nadir* sob finasterida/dutasterida) em linguagem serena e não-alarmista; (2) **Explicabilidade dos cálculos** (fórmula usada, janela temporal mínima exigida, quantidade de pontos considerados e por que um indicador pode estar "Indisponível" quando há < 2 ou < 3 exames ou intervalo insuficiente); (3) **Sugestões de perguntas para levar ao urologista**. *(Bloqueado/indisponível quando `ONCOLOGY_BLOCKED`.)* |
| **T12** | **Cadastro / Edição de Perfil Clínico** | `profile/edit` | *Nova (Lacuna)* | Sem Dock. Edição de dados fixos/semifixos do paciente: nome de saudação, data de nascimento/idade, histórico familiar de câncer de próstata (parentesco e idade), ancestralidade/fatores de risco conhecidos (incluindo variantes genéticas germinativas e PRS), histórico de biópsia prostática, uso contínuo de inibidores de 5-alfa-redutase, sintomas/DRE e status de diagnóstico/tratamento prévio de câncer de próstata (alterar para "Sim" aciona confirmação e transição imediata para `T02`). |
| **T13** | **Fatores de Risco e Interferência (Guia)** | `clinical/factors` | *Nova (Lacuna)* | Sem Dock. Organizado em duas abas (`Fatores de Interferência` vs. `Fatores de Risco`). Lista objetiva explicando o impacto fisiológico de 5-ARI, ciclismo, ejaculação, exame retal, ITU/prostatite e troca de ensaio/calibração laboratorial, além do checklist de preparo recomendado antes da próxima coleta. |
| **T14** | **Exportação de Relatório para Consulta (PDF)** | `export/report` | *Nova (Lacuna)* | Sem Dock. Seleção de período (`Último ano`, `Últimos 2 anos`, `Todo o histórico`), switches de conteúdo (`Incluir gráfico longitudinal`, `Incluir fatores de interferência`, `Incluir observações pessoais`), card de pré-visualização estruturada do documento e CTA primário `Gerar e compartilhar PDF` (geração 100% local via Android `PdfDocument` + Share Sheet). Inclui aviso clínico não-diagnóstico no rodapé do PDF (e aviso de modo documental neutro se `ONCOLOGY_BLOCKED`). |
| **T15** | **Configurações (Ajustes)** | `main/settings` | *Stitch (Refinada)* | Cabeçalho + `PtSyncBadge`. Seções em cards: (1) `Perfil clínico` (atalho para `T12`); (2) `Aparência e idioma` (`Claro`/`Escuro`/`Sistema` e `Português (BR)`/`English`, segmentos `>= 48dp`); (3) `Privacidade e segurança` (switch `Bloqueio biométrico`, resumo de criptografia Android Keystore); (4) `Conta Google e sincronização` (status, e-mail, última sync, botão `Sincronizar agora`, desconectar); (5) `Dados e consulta` (`Exportar relatório PDF` -> `T14`, `Fatores de interferência` -> `T13`, `Referências médicas` -> `T16`). Dock inferior. |
| **T16** | **Referências Médicas e Limitações** | `clinical/references` | *Nova (Lacuna)* | Sem Dock. Lista estruturada das 8 diretrizes suportadas (`BR_CONJUNTAS_2026`, `EAU_2026`, `AUA_SUO_2026`, `NCCN_2026`, `ACS_2026`, `MS_INCA_BR`, `USPSTF_2018`, `UK_NSC_NICE_2026`) com foco em acompanhamento longitudinal de PSA, escopo de uso do aplicativo, limitações conhecidas do biomarcador PSA e declaração explícita de ferramenta informativa (não substitui avaliação urológica). |
