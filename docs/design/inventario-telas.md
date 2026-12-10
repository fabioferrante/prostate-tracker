# Prostate Tracker — Inventário de Protótipos e Mapeamento de Telas (v1 Android)

> **Status:** Oficial — Rastreabilidade entre Protótipos Stitch e Telas da v1 Android (Jetpack Compose)  
> **Versão:** 1.0  
> **Idioma:** Português do Brasil (PT-BR)

---

## 1. Inventário Completo dos 13 Protótipos HTML do Google Stitch

Todos os 13 arquivos abaixo residem em `assets/UI/stitch_prostate_tracker_design_system/` e foram inspecionados integralmente.

> **Observação Transversal a Todos os 13 HTMLs:**
> Todos compartilham os mesmos 3 desvios técnicos no bloco `<head>`: (a) tokens nomeados `obsidian-*` e raios `2px/4px/6px` herdados do conceito rejeitado; (b) `fontFamily: "Manrope"` no Tailwind config vs. `<link>` carregando `Plus Jakarta Sans`; (c) links `href` relativos apontando para nomes de pasta divergentes dos diretórios reais. Todos esses desvios estão corrigidos no [design-system.md](design-system.md).

| # | Pasta / Arquivo (`code.html`) | Modo | Componentes Presentes | Desvios de Acessibilidade / UX | Lacunas Funcionais Identificadas |
| :---: | :--- | :---: | :--- | :--- | :--- |
| **01** | `dashboard_modo_claro/code.html` | Claro | Header + Sync badge (`16:48`), Hero Card (`card-elevated`: PSA Total, data, delta, PSA Livre, L/T, lab, `Ver laudo`), CTA `Registrar exame`, Gráfico SVG (Observado vs. Derivado), Card `Próximo acompanhamento`, Card `Perfil e fatores clínicos`, Dock (3 destinos). | `Ver laudo` com `min-h-[44px]`; link `Editar` sem altura mínima (`< 48dp`). | Mistura `Velocidade (24m)` dentro do card de Perfil; `Editar` aponta para `Configurações` em vez de Perfil Clínico; sem resumo/atalho para Alertas/Interpretação nem Exportação. |
| **02** | `dashboard_modo_escuro/code.html` | Escuro | Idêntico ao #01 em modo escuro. | Mesmos desvios do #01 + contraste `on-surface-variant` (`#92919C`) sobre `surface-container-high` (`#2B2E38`) em `4.4:1` (`< 4.5:1`). | Mesmas lacunas do #01. |
| **03** | `hist_rico_modo_claro/code.html` | Claro | Header (`4 exames registrados`) + Sync badge, Card `Série longitudinal` com filtros `2A`/`Tudo`, `tabs-horizontal` (`PSA Total`, `Relação L/T`, `Velocidade`), Gráfico SVG com marcador vertical de evento clínico, Card `Variação (últimos 6m)`, Lista `Linha do tempo` (4 `card-interactive`), Dock. | Abas com `min-h-[40px]`; botões `2A`/`Tudo` sem altura mínima (`< 48dp`). | Faltam filtros `1A`/`5A`; painéis de `Relação L/T` e `Velocidade` exibem apenas resumo textual sem série gráfica; falta ação `Comparar exames` (seleção de 2 exames quaisquer); itens da lista não indicam visualmente quando há fator de interferência. |
| **04** | `hist_rico_modo_escuro/code.html` | Escuro | Idêntico ao #03 em modo escuro. | Mesmos desvios do #03 + contraste de `on-surface-variant` no container alto. | Mesmas lacunas do #03. |
| **05** | `detalhes_do_exame_modo_claro/code.html` | Claro | Header contextual (`Voltar`, título, data; sem Dock), Card `Resultados observados` (PSA Total, PSA Livre, `LAUDO #4029`, lab, método), Card `Comparação anterior`, Card `Indicadores calculados` (`DERIVADO`: L/T, Velocidade), Card `Referências e limitações`. | Conformidade geral boa (`Voltar` com `48x48px`). | Faltam botões `Editar`, `Excluir`, `Comparar com outro exame` e `Exportar`; observação de preparo está misturada dentro de `Indicadores calculados` em vez de seção própria de Fatores de Interferência; falta aviso de troca de laboratório/método; falta link para explicabilidade dos cálculos. |
| **06** | `detalhes_do_exame_modo_escuro/code.html` | Escuro | Idêntico ao #05 em modo escuro. | Mesmo ajuste de contraste dark em `on-surface-variant`. | Mesmas lacunas do #05. |
| **07** | `novo_exame_modo_claro/code.html` | Claro | Header contextual (`Fechar`, `Novo exame`, `ng/mL`; sem Dock), Formulário: `PSA Total *`, `PSA Livre`, `Data de coleta *`, `Unidade` (`ng/mL`/`µg/L`), `Laboratório`, `Método analítico`, Fieldset `Fatores que podem interferir` (3 checkboxes), `Observações`, feedback `role="status"`, CTA `Salvar exame`. | Checkboxes com `min-h-[44px]` (`< 48dp`). | Falta seleção de `Evento clínico` (ex.: início/suspensão 5-ARI, biópsia); falta campo opcional de `Protocolo/Laudo`; falta estado de erro inline (ex.: `PSA Livre > PSA Total`); falta suporte ao modo de edição com confirmação de exclusão; falta link para o Guia de Interferência. |
| **08** | `novo_exame_modo_escuro/code.html` | Escuro | Idêntico ao #07 em modo escuro. | Mesmos desvios do #07. | Mesmas lacunas do #07. |
| **09** | `configura_es_modo_claro/code.html` | Claro | Header + Sync badge, Card `Aparência e idioma` (Tema: `Claro`/`Escuro`/`Sistema`; Idioma: `Português (BR)`/`English`), Card `Privacidade e segurança` (checkbox `Bloqueio biométrico` + nota Keystore), Card `Conta Google e sincronização` (status `Ativa`, e-mail, última sync, `Sincronizar agora`), Card `Diretrizes médicas`, Dock. | Segmentos de Tema e Idioma com `min-h-[40px]`; botão `Sincronizar agora` com `min-h-[44px]` (`< 48dp`). | Falta entrada para `Perfil clínico do paciente`; falta entrada para `Exportar relatório PDF`; falta acesso à tela completa de `Referências médicas` e `Fatores de interferência`; falta ação de desconectar conta Google; controle biométrico usa checkbox simples em vez de Switch acessível. |
| **10** | `configura_es_modo_escuro/code.html` | Escuro | Idêntico ao #09 em modo escuro. | Mesmos desvios do #09 + contraste dark em container alto. | Mesmas lacunas do #09. |
| **11** | `estado_vazio_primeiro_acesso/code.html` | **Apenas Escuro** | Header (`Bem-vindo, Carlos`, badge `Pronto`), Card vazio (`lab_profile`, título, explicação, CTA `Registrar primeiro exame`, secundário `Restaurar da conta Google`), Card tracejado `Evolução histórica`, Dock. | Falta variante **Modo Claro** prototipada. | Não cobre a etapa prévia de **Onboarding e Triagem de Elegibilidade** (pergunta obrigatória sobre câncer previamente diagnosticado). |
| **12** | `estado_carregamento_erro_de_sync/code.html` | **Apenas Escuro** | Header com badge `Offline` (borda erro), Banner inline `role="alert"` (`Falha na sincronização` + `Tentar novamente`), Skeleton estrutural do Hero Card e do Gráfico (`animate-pulse`), Dock. | Botão `Tentar novamente` com `min-h-[44px]` (`< 48dp`); falta variante **Modo Claro**. | Falta representação do estado transitório `Sincronizando…` (sem erro) e do estado `Offline` normal (quando usuário opta por não conectar conta Google). |
| **13** | `estado_bloqueio_biom_trico/code.html` | **Apenas Escuro** | Tela cheia sem Dock: Header (`Prostate Tracker` + badge `Protegido`), ícone `fingerprint` (`80x80`), título `Acesso protegido`, CTA `Autenticar com biometria`, secundário `Usar PIN do dispositivo`, rodapé de privacidade. | Falta variante **Modo Claro** prototipada. | Falta especificar estado de erro/bloqueio temporário após falhas repetidas de biometria e proteção `FLAG_SECURE` na janela Android. |

---

## 2. Inventário dos Demais Artefatos Inspecionados

| Artefato | Caminho | Status na v1 |
| :--- | :--- | :--- |
| **Design System Obsidian (MD)** | `assets/UI/stitch_prostate_tracker_design_system/prostate_tracker_design_system.md` | **Rejeitado** (conceito Obsidian rejeitado pelo proprietário; substituído por `docs/design/design-system.md`). |
| **Proposta Visual e Navegação (MD)** | `assets/UI/stitch_prostate_tracker_design_system/proposta_visual_navega_o_acessibilidade.md` | **Parcialmente absorvido** (arquitetura do Dock de 3 destinos, regras de gráfico Canvas e requisitos TalkBack consolidados; paleta unificada com os HTMLs). |
| **Moodboard Visual** | `assets/UI/stitch_prostate_tracker_design_system/moodboard_visual_prostate_tracker/screen.jpeg` | **Referência estética** (alto contraste editorial, curvas limpas lavanda/ciano, rigor tabular). |
| **Skill UI/UX DOE** | `.agents/diretrizes-de-ui-ux/SKILL.md` | **Obsoleta / Caminhos quebrados** (aponta para `card_pc_info` e stack React/Tailwind; princípios de grade `4dp` e anti-bolha absorvidos em Compose). |
| **Exemplos Premium TSX** | `.agents/diretrizes-de-ui-ux/examples/premium-components.tsx` | **Referência estrutural** (inspirou o refinamento de bordas `1dp` e raios `12dp` / `8dp` no lugar de `2px/4px`). |

---

## 3. Mapeamento 1-para-1 das Telas e Estados da v1 Android

| ID | Tela / Estado na v1 Android | Origem | Protótipo(s) Stitch de Referência | Rota Compose Sugerida | Dock Inferior | Paridade Claro/Escuro/Sistema | Prioridade v1 |
| :---: | :--- | :--- | :--- | :--- | :---: | :---: | :---: |
| **T01** | **Onboarding & Triagem de Elegibilidade** | **Extensão Nova** *(Lacuna)* | *Segue Design System* | `gate/onboarding` | Não | Obrigatória | P0 (Crítica) |
| **T02** | **Modo Bloqueado — Câncer Previamente Diagnosticado** | **Extensão Nova** *(Lacuna)* | *Segue Design System* | `gate/oncology_blocked` | Não | Obrigatória | P0 (Segurança Clínica) |
| **T03** | **Bloqueio Biométrico** | **Direto do Stitch (Refinado)** | `estado_bloqueio_biom_trico` | `gate/biometric_lock` | Não | Obrigatória *(add Claro)* | P0 (Segurança) |
| **T04** | **Dashboard (Resumo Clínico)** | **Direto do Stitch (Refinado)** | `dashboard_modo_claro`, `dashboard_modo_escuro` | `main/dashboard` | **Sim** | Obrigatória | P0 (Core) |
| **T05** | **Estado Vazio (Primeiro Acesso)** | **Direto do Stitch (Refinado)** | `estado_vazio_primeiro_acesso` | `main/dashboard` *(state)* | **Sim** | Obrigatória *(add Claro)* | P0 (Core) |
| **T06** | **Estado Carregamento / Sync / Erro Inline** | **Direto do Stitch (Refinado)** | `estado_carregamento_erro_de_sync` | `main/*` *(state)* | **Sim** | Obrigatória *(add Claro)* | P0 (Core) |
| **T07** | **Histórico Cronológico e Gráfico Longitudinal** | **Direto do Stitch (Refinado)** | `hist_rico_modo_claro`, `hist_rico_modo_escuro` | `main/history` | **Sim** | Obrigatória | P0 (Core) |
| **T08** | **Registrar / Editar Exame** | **Direto do Stitch (Refinado)** | `novo_exame_modo_claro`, `novo_exame_modo_escuro` | `exam/form?examId={id}` | Não | Obrigatória | P0 (Core) |
| **T09** | **Detalhes do Exame** | **Direto do Stitch (Refinado)** | `detalhes_do_exame_modo_claro`, `detalhes_do_exame_modo_escuro` | `exam/detail/{examId}` | Não | Obrigatória | P0 (Core) |
| **T10** | **Comparação Entre Exames (Lado a Lado)** | **Extensão Nova** *(Lacuna)* | *Baseado nos cards de `detalhes_do_exame`* | `exam/compare?a={id}&b={id}` | Não | Obrigatória | P1 (Alta) |
| **T11** | **Painel de Interpretação, Explicabilidade e Alertas** | **Extensão Nova** *(Lacuna)* | *Segue Design System* | `clinical/interpretation` | Não | Obrigatória | P0 (Segurança Clínica) |
| **T12** | **Cadastro / Edição de Perfil Clínico** | **Extensão Nova** *(Lacuna)* | *Segue formulários de `novo_exame`* | `profile/edit` | Não | Obrigatória | P0 (Core) |
| **T13** | **Fatores de Risco e Interferência (Guia)** | **Extensão Nova** *(Lacuna)* | *Expande bloco de `novo_exame`* | `clinical/factors` | Não | Obrigatória | P1 (Alta) |
| **T14** | **Exportação de Relatório para Consulta (PDF)** | **Extensão Nova** *(Lacuna)* | *Segue Design System* | `export/report` | Não | Obrigatória | P1 (Alta) |
| **T15** | **Configurações (Ajustes)** | **Direto do Stitch (Refinado)** | `configura_es_modo_claro`, `configura_es_modo_escuro` | `main/settings` | **Sim** | Obrigatória | P0 (Core) |
| **T16** | **Referências Médicas e Limitações** | **Extensão Nova** *(Lacuna)* | *Expande seção de `configura_es` e `detalhes`* | `clinical/references` | Não | Obrigatória | P1 (Alta) |

---

## 4. Resumo Executivo de Cobertura

- **Total de protótipos HTML do Stitch inspecionados:** **13** (5 telas principais em Claro + Escuro = 10; 3 estados especiais apenas em Escuro = 3).
- **Total de telas/estados mapeados para a v1 Android:** **16** (`T01` a `T16`).
- **Cobertura direta do Stitch (com refinamentos técnicos):** **8 telas/estados** (`T03`, `T04`, `T05`, `T06`, `T07`, `T08`, `T09`, `T15`).
- **Extensões novas especificadas para fechar lacunas do produto:** **8 telas** (`T01`, `T02`, `T10`, `T11`, `T12`, `T13`, `T14`, `T16`), todas projetadas com 100% de aderência ao Design System unificado do primeiro design do Stitch.
