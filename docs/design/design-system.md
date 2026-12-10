# Prostate Tracker — Design System Técnico (Jetpack Compose)

> **Status:** Oficial — Referência Normativa para v1 Android (Kotlin + Jetpack Compose)  
> **Versão:** 1.0  
> **Idioma:** Português do Brasil (PT-BR)

---

## 1. Direção Visual Oficial e Correção de Identidade

Este Design System consolida a **Correção Oficial de Identidade Visual** emitida pelo proprietário do projeto:

- **Referência Visual Aprovada:** O **primeiro design produzido pelo Google Stitch** (materializado na estrutura de cards, indicadores tabulares, gráficos comparativos e hierarquia de informações dos 13 protótipos HTML em `assets/UI/stitch_prostate_tracker_design_system/`).
- **Conceito Formalmente Rejeitado:** A alternativa denominada **"Obsidian Clinical Intelligence"** (descrita no arquivo `prostate_tracker_design_system.md`) foi **avaliada e rejeitada** por apresentar excesso de minimalismo, compactação agressiva de informações, proibição de cards estruturados e prejuízo direto à legibilidade clínica.

### Princípios Inegociáveis
1. **Prioridade Absoluta:** **Legibilidade + Visualização de Dados + Identidade Premium**.
2. **Estrutura Preservada:** Manter a organização em cards estruturados, blocos de métricas tabulares, gráficos longitudinais com distinção visual clara e hierarquia de leitura aprovada no primeiro design do Stitch.
3. **Acabamento Premium sem Compressão:** Refinar tipografia, espaçamento, contraste, profundidade sutil e microinterações sem sacrificar respiro visual e sem comprimir dados em nome do minimalismo extremo.
4. **Identidade Proprietária:** Não substituir a proposta por templates convencionais de Material Design 3 (ex.: Bottom Navigation bar padrão com pílulas largas, cards excessivamente arredondados de `24dp+` ou cores dinâmicas de papel de parede / Dynamic Color).
5. **Segurança Clínica Visual:** Proibição absoluta de codificação semafórica/alarmista para risco oncológico (ex.: vermelho/amarelo/verde indicando "câncer / alerta / normal") e proibição de curvas extrapoladas de projeção tumoral.

---

## 2. Sistema Cromático (Claro, Escuro e Sistema)

O aplicativo suporta três modos de aparência configuráveis pelo usuário: **Claro**, **Escuro** e **Sistema** (padrão inicial: segue o sistema operacional Android).

Para eliminar qualquer resquício do conceito rejeitado, **todos os tokens com prefixo `obsidian-*` foram descartados**. A paleta unifica o alto contraste e a serenidade clínica dos protótipos HTML do Stitch com ajustes pontuais de luminância para garantir conformidade **WCAG 2.1 AA** (`>= 4.5:1` para texto normal e `>= 3.0:1` para texto grande/elementos gráficos) em **todas** as combinações de superfície.

### 2.1. Tokens Semânticos — Modo Claro (`LightColorScheme`)

| Token Compose | Hex | Função Visual |
| :--- | :--- | :--- |
| `surface` | `#FAFAFB` | Fundo principal da tela (branco mineral suave, reduz ofuscamento) |
| `surfaceContainerLow` | `#F2F2F5` | Cards secundários, blocos de gráfico e seções de suporte |
| `surfaceContainer` | `#EAEAEF` | Cards primários (Hero PSA, itens da linha do tempo, inputs) |
| `surfaceContainerHigh` | `#E1E1E8` | Dock inferior, botões secundários, aba selecionada |
| `onSurface` | `#101115` | Texto principal, títulos e valores laboratoriais observados |
| `onSurfaceVariant` | `#52515E` | Texto secundário, rótulos de campo e metadados *(escurecido de `#5A5965` para folga AA em todas as superfícies)* |
| `outline` | `#6E6D7A` | Bordas de controles interativos (checkboxes, foco secundário) |
| `outlineVariant` | `#D5D4DC` | Bordas sutis de `1dp` em cards e divisórias estruturais |
| `primary` | `#5B3FA8` | Acento principal (violeta clínico), série **Observada**, CTA principal |
| `onPrimary` | `#FFFFFF` | Texto/ícone sobre `primary` |
| `primaryContainer` | `#EDE8FA` | Fundo suave para destaques de identidade e ícones primários |
| `onPrimaryContainer` | `#211052` | Texto/ícone sobre `primaryContainer` |
| `secondary` | `#006A60` | Acento secundário (ciano mineral escuro), séries e métricas **Derivadas/Calculadas** |
| `onSecondary` | `#FFFFFF` | Texto/ícone sobre `secondary` |
| `secondaryContainer` | `#D6F5F0` | Fundo de confirmação/feedback neutro e badges de cálculo |
| `onSecondaryContainer` | `#00201C` | Texto/ícone sobre `secondaryContainer` |
| `caution` *(estendido)* | `#855300` | Atenção técnica/metodológica (troca de laboratório, interferência de preparo) — **NUNCA** gravidade oncológica |
| `cautionContainer` *(estendido)* | `#FFF3DF` | Fundo de aviso metodológico/preparo |
| `onCautionContainer` *(estendido)* | `#3D2400` | Texto sobre `cautionContainer` |
| `error` | `#BA1A1A` | Exclusivo para erros técnicos (falha de sync, validação de formulário) |
| `onError` | `#FFFFFF` | Texto sobre `error` |
| `errorContainer` | `#FFDAD6` | Fundo de banner de erro técnico |
| `onErrorContainer` | `#410002` | Texto sobre `errorContainer` |

### 2.2. Tokens Semânticos — Modo Escuro (`DarkColorScheme`)

| Token Compose | Hex | Função Visual |
| :--- | :--- | :--- |
| `surface` | `#101115` | Fundo principal da tela (grafite profundo, evita preto puro `#000000` para menor halation) |
| `surfaceContainerLow` | `#191B21` | Cards secundários, blocos de gráfico e seções de suporte |
| `surfaceContainer` | `#22242C` | Cards primários (Hero PSA, itens da linha do tempo, inputs) |
| `surfaceContainerHigh` | `#2B2E38` | Dock inferior, botões secundários, aba selecionada |
| `onSurface` | `#F4F1F8` | Texto principal, títulos e valores laboratoriais observados |
| `onSurfaceVariant` | `#A09FAB` | Texto secundário, rótulos e metadados *(ajustado de `#92919C` para garantir >= 4.5:1 inclusive sobre `surfaceContainerHigh`)* |
| `outline` | `#6E6D7A` | Bordas de controles interativos |
| `outlineVariant` | `#2E313D` | Bordas sutis de `1dp` em cards e divisórias *(clareado de `#262832` para melhor definição de cards no modo escuro)* |
| `primary` | `#A995F5` | Acento principal (lavanda clínica), série **Observada**, CTA principal |
| `onPrimary` | `#140D2E` | Texto/ícone sobre `primary` |
| `primaryContainer` | `#2B224B` | Fundo suave para destaques e ícones primários |
| `onPrimaryContainer` | `#F4F1F8` | Texto/ícone sobre `primaryContainer` |
| `secondary` | `#54CBBE` | Acento secundário (ciano mineral), séries e métricas **Derivadas/Calculadas** |
| `onSecondary` | `#00201C` | Texto/ícone sobre `secondary` |
| `secondaryContainer` | `#132E2B` | Fundo de confirmação/feedback neutro e badges de cálculo |
| `onSecondaryContainer` | `#D6F5F0` | Texto/ícone sobre `secondaryContainer` |
| `caution` *(estendido)* | `#E8B858` | Atenção técnica/metodológica (troca de laboratório, interferência) — **NUNCA** gravidade oncológica |
| `cautionContainer` *(estendido)* | `#33260F` | Fundo de aviso metodológico/preparo |
| `onCautionContainer` *(estendido)* | `#FCE3B2` | Texto sobre `cautionContainer` |
| `error` | `#FF897D` | Exclusivo para erros técnicos (falha de sync, validação de formulário) |
| `onError` | `#410002` | Texto sobre `error` |
| `errorContainer` | `#4D1614` | Fundo de banner de erro técnico |
| `onErrorContainer` | `#FFDAD6` | Texto sobre `errorContainer` |

### 2.3. Matriz de Validação de Contraste (WCAG 2.1 AA)

| Par Foreground / Background | Modo | Razão Estimada | Requisito WCAG AA | Status |
| :--- | :--- | :---: | :---: | :---: |
| `onSurface` (`#101115`) / `surface` (`#FAFAFB`) | Claro | `18.3:1` | `>= 4.5:1` | Aprovado (AAA) |
| `onSurface` (`#101115`) / `surfaceContainer` (`#EAEAEF`) | Claro | `15.7:1` | `>= 4.5:1` | Aprovado (AAA) |
| `onSurfaceVariant` (`#52515E`) / `surfaceContainerHigh` (`#E1E1E8`) | Claro | `6.1:1` | `>= 4.5:1` | Aprovado |
| `primary` (`#5B3FA8`) / `surfaceContainer` (`#EAEAEF`) | Claro | `6.4:1` | `>= 4.5:1` | Aprovado |
| `onPrimary` (`#FFFFFF`) / `primary` (`#5B3FA8`) | Claro | `7.6:1` | `>= 4.5:1` | Aprovado (AAA) |
| `secondary` (`#006A60`) / `surfaceContainer` (`#EAEAEF`) | Claro | `5.3:1` | `>= 4.5:1` | Aprovado |
| `error` (`#BA1A1A`) / `surfaceContainerLow` (`#F2F2F5`) | Claro | `5.8:1` | `>= 4.5:1` | Aprovado |
| `onSurface` (`#F4F1F8`) / `surface` (`#101115`) | Escuro | `16.9:1` | `>= 4.5:1` | Aprovado (AAA) |
| `onSurface` (`#F4F1F8`) / `surfaceContainer` (`#22242C`) | Escuro | `13.6:1` | `>= 4.5:1` | Aprovado (AAA) |
| `onSurfaceVariant` (`#A09FAB`) / `surfaceContainerHigh` (`#2B2E38`) | Escuro | `5.2:1` | `>= 4.5:1` | Aprovado *(corrigido)* |
| `primary` (`#A995F5`) / `surfaceContainerHigh` (`#2B2E38`) | Escuro | `5.4:1` | `>= 4.5:1` | Aprovado |
| `onPrimary` (`#140D2E`) / `primary` (`#A995F5`) | Escuro | `7.4:1` | `>= 4.5:1` | Aprovado (AAA) |
| `secondary` (`#54CBBE`) / `surfaceContainer` (`#22242C`) | Escuro | `8.1:1` | `>= 4.5:1` | Aprovado (AAA) |
| `error` (`#FF897D`) / `surfaceContainerLow` (`#191B21`) | Escuro | `7.2:1` | `>= 4.5:1` | Aprovado (AAA) |

### 2.4. Política Anti-Semáforo Oncológico (Regra de Segurança Clínica)
- **Proibido:** Usar vermelho, laranja ou verde para classificar valores de PSA como "perigoso", "alto risco de câncer" ou "seguro/normal". O PSA não é um teste binário diagnóstico e valores baixos não excluem doença, assim como valores elevados frequentemente têm causas benignas (HPB, prostatite, interferência mecânica).
- **Permitido:**
  - `primary` (violeta/lavanda): dados **Observados** (PSA Total, PSA Livre) e ações principais.
  - `secondary` (ciano mineral): dados **Derivados / Calculados** (Relação L/T, Velocidade, variação percentual) e status de sincronização ativa.
  - `caution` (âmbar mineral): exclusivamente **avisos metodológicos ou de contexto** (ex.: troca de laboratório/método, interferência de finasterida/dutasterida, coleta recente após ciclismo) acompanhados de ícone e texto explícito.
  - `error` (vermelho técnico): exclusivamente **erros de sistema ou validação** (falha de sincronização, campo obrigatório inválido, PSA Livre maior que PSA Total).

---

## 3. Tipografia e Algarismos Tabulares

### 3.1. Famílias Tipográficas (Empacotamento Local Offline)
Para resolver a inconsistência dos protótipos HTML (que declaravam `Manrope` no Tailwind mas carregavam `Plus Jakarta Sans` no `<link>`) e garantir funcionamento 100% offline sem latência de fonte na inicialização, os arquivos `.ttf` devem ser empacotados em `res/font/`:

1. **Plus Jakarta Sans** (`Medium 500`, `SemiBold 600`, `Bold 700`) — Títulos, cabeçalhos e algarismos de métricas em destaque (`Display`, `Headline`, `Title`, `Metric`). Oferece maior abertura geométrica e legibilidade numérica em telas móveis que `Manrope`.
2. **Inter** (`Regular 400`, `Medium 500`, `SemiBold 600`) — Corpo de texto clínico, explicações, rótulos de formulários e navegação (`Body`, `Label`).
3. **Fira Code** (`Regular 400`, `Medium 500`) — Unidades laboratoriais (`ng/mL`, `µg/L`), deltas numéricos compactos, códigos de protocolo/laudo e tags técnicas (`Mono`).

### 3.2. Escala Tipográfica (`ProstateTrackerTypography`)

Todos os tokens numéricos e tabulares aplicam obrigatoriamente `fontFeatureSettings = "tnum"` (algarismos tabulares de largura fixa) para alinhamento vertical perfeito em tabelas, listas cronológicas e eixos de gráficos.

| Token | Família | Tamanho | Peso | Line Height | Letter Spacing | `tnum` | Uso Principal |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| `displayLarge` | Plus Jakarta Sans | `36sp` | SemiBold (600) | `42sp` | `-0.8sp` | Sim | Valor principal do último PSA (Hero Card) |
| `headlineLarge` | Plus Jakarta Sans | `26sp` | SemiBold (600) | `32sp` | `-0.5sp` | Não | Telas de destaque (Onboarding, Modo Bloqueado) |
| `headlineMedium` | Plus Jakarta Sans | `20sp` | SemiBold (600) | `26sp` | `-0.3sp` | Não | Título principal no cabeçalho das telas |
| `titleLarge` | Plus Jakarta Sans | `16sp` | SemiBold (600) | `22sp` | `-0.1sp` | Não | Títulos de cards e seções |
| `metricLarge` | Plus Jakarta Sans | `30sp` | Medium (500) | `36sp` | `-0.6sp` | Sim | Valores observados em Detalhes e Comparação |
| `metricMedium` | Plus Jakarta Sans | `18sp` | SemiBold (600) | `24sp` | `-0.2sp` | Sim | PSA Livre, Relação L/T, Velocidade, itens da timeline |
| `bodyLarge` | Inter | `16sp` | Regular (400) | `24sp` | `0sp` | Opcional | Campos de entrada numérica e textos de destaque |
| `bodyMedium` | Inter | `14sp` | Regular (400) | `21sp` | `0sp` | Opcional | Texto clínico explicativo, recomendações e formulários |
| `bodySmall` | Inter | `12sp` | Regular (400) | `18sp` | `0.1sp` | Opcional | Notas auxiliares, rodapés, explicações de gráficos |
| `labelLarge` | Inter | `14sp` | Medium (500) | `20sp` | `0.1sp` | Opcional | Botões primários/secundários e switches |
| `labelMedium` | Inter | `12sp` | Medium (500) | `16sp` | `0.2sp` | Sim | Rótulos de campos, datas em listas, abas |
| `labelSmall` | Inter | `12sp` | Medium (500) | `16sp` | `0.3sp` | Sim | Itens do Dock, chips de status, legendas de gráfico |
| `monoSmall` | Fira Code | `12sp` | Regular (400) | `16sp` | `0sp` | Sim | `ng/mL`, `+0,18 (+5,6%)`, `DERIVADO`, `LAUDO #` |

### 3.3. Regra de Escalabilidade Tipográfica (`fontScale` até 200%)
- **Todas** as fontes usam `sp` (nunca `dp`).
- Nenhum card ou linha de métrica pode usar altura fixa (`Modifier.height(...)`); utilizar sempre `Modifier.defaultMinSize(minHeight = ...)` e `FlowRow` / quebra adaptativa quando `LocalDensity.current.fontScale >= 1.3f`.
- Em telas de 2 colunas de métricas (ex.: PSA Total e PSA Livre lado a lado), quando `fontScale >= 1.5f`, a grade empilha automaticamente em **1 coluna** para evitar truncamento ou quebra de números.

---

## 4. Espaçamento, Grid Responsivo e Formas

### 4.1. Escala de Espaçamento (Base Rígida `4dp`)

| Token | Valor | Aplicação |
| :--- | :---: | :--- |
| `spaceXs` | `4dp` | Espaço entre rótulo e valor dentro de um par chave-valor |
| `spaceSm` | `8dp` | Gap entre ícone e texto, itens compactos em lista, padding de chip |
| `spaceMd` | `16dp` | Padding interno padrão de cards médios, gap entre campos de formulário |
| `spaceLg` | `20dp` | Padding interno de cards Hero/gráfico, gap vertical entre seções principais |
| `spaceXl` | `24dp` | Margem de seção ampla, espaçamento de cabeçalho em telas focadas |
| `space2Xl` | `32dp` | Separação de blocos em estados vazios e bloqueio biométrico |

### 4.2. Grid Responsivo e WindowInsets (Android)
- **Compacto Estreito (`< 360dp`):** 4 colunas, margem horizontal `16dp`, gap `12dp`.
- **Compacto Padrão (`360dp – 599dp`):** 4 colunas, margem horizontal `20dp`, gap `16dp`.
- **Médio / Expandido (`>= 600dp`, tablets/foldables):** 8 colunas, margem horizontal `24dp`, largura máxima de conteúdo legível `840dp` centralizada; no Dashboard e Histórico, composição assimétrica em 2 colunas (Hero + Gráfico à esquerda; Próximo Acompanhamento + Perfil/Timeline à direita).
- **WindowInsets Obrigatórios:**
  - `statusBarsPadding()` no cabeçalho superior (edge-to-edge habilitado).
  - `navigationBarsPadding()` no Dock Arquitetônico inferior e no rodapé de fluxos contextuais.
  - `imePadding()` em todos os formulários (Novo Exame, Perfil Clínico) com rolagem automática para o campo focado.

### 4.3. Formas (`ProstateTrackerShapes`) — Refinamento sobre os Protótipos
Os protótipos HTML herdaram raios de `2px`/`4px` do conceito Obsidian rejeitado. Este Design System adota cantos refinados de **`8dp–12dp`** (alinhados ao padrão de acabamento premium e legibilidade, sem recorrer às "bolhas" de `24dp–28dp` do Material 3 padrão):

| Token | Raio | Uso |
| :--- | :---: | :--- |
| `extraSmall` | `4dp` | Badges compactos, indicadores de legenda, skeleton lines |
| `small` | `8dp` | Botões, inputs de texto, chips de filtro, controle segmentado interno |
| `medium` | `12dp` | Cards principais (Hero, Gráfico, Timeline, Detalhes, Banners de alerta) |
| `large` | `16dp` | Bottom sheets, diálogos modais, ícone central de bloqueio biométrico |
| `full` | `50%` | Exceção controlada: pontos de dados no gráfico, switches, pílulas de status de sync |

### 4.4. Elevação, Profundidade e Superfícies
- **Separação Tonal + Borda Sutil (`1dp`):** A hierarquia de cards é construída pela alternância controlada entre `surface`, `surfaceContainerLow`, `surfaceContainer` e `surfaceContainerHigh`, sempre arrematada por borda de `1dp` em `outlineVariant`.
- **Profundidade Refinada (Modo Claro):** Cards primários (`Hero` e `Timeline` interativos) utilizam sombra ambiental mínima (`elevation = 1.dp` com opacidade suave) apenas no Modo Claro para diferenciar planos sem ruído visual. No Modo Escuro, `elevation = 0.dp` (profundidade puramente tonal + borda `outlineVariant`).
- **Proibido:** Sombras difusas pesadas (`>= 8dp`), glassmorphism excessivo sobre texto clínico, gradientes decorativos ou cards aninhados em mais de 2 níveis.

---

## 5. Catálogo de Componentes (Jetpack Compose)

| Componente | Especificação Visual e Comportamental |
| :--- | :--- |
| **`PtTopHeader`** | Cabeçalho arquitetônico plano com subtítulo contextual (`bodySmall`), título (`headlineMedium`), borda inferior `1dp` (`outlineVariant`) e slot direito para `PtSyncBadge`. Em fluxos contextuais (sem dock), exibe botão `PtIconButton` (`48dp × 48dp`, `arrow_back` ou `close`) à esquerda. |
| **`PtArchitecturalDock`** | Barra inferior proprietária de **3 destinos** (`Resumo`, `Histórico`, `Ajustes`), fundo `surfaceContainerHigh`, borda superior `1dp` (`outlineVariant`), altura mínima `64dp` + `navigationBarsPadding()`. Item ativo indicado por barra superior fina de `2dp` em `primary`, ícone preenchido (`22dp`) e rótulo `labelSmall` em `primary` (nunca pílula larga M3). |
| **`PtClinicalCard`** | Contêiner estruturado (`RoundedCornerShape(12.dp)`), borda `1dp` (`outlineVariant`), padding `16dp` (padrão) ou `20dp` (Hero/Gráfico). Variantes: `Primary` (`surfaceContainer`), `Secondary` (`surfaceContainerLow`), `Interactive` (com estado `pressed`/ripple sutil e chevron `20dp`). |
| **`PtMetricPair`** | Bloco atômico de exibição de dado: rótulo superior (`labelSmall`, `onSurfaceVariant`) + tag de origem (`Observado` ou `Calculado`) + valor tabular (`displayLarge` / `metricLarge` / `metricMedium`) + unidade (`monoSmall`). |
| **`PtPrimaryButton` / `PtSecondaryButton`** | Altura mínima `48dp`, raio `8dp`, padding horizontal `20dp`. Primário: fundo `primary`, texto `onPrimary`. Secundário: fundo `surfaceContainerHigh`, borda `1dp` (`outlineVariant`), texto `onSurface`. Estado desabilitado com `alpha = 0.38f`. |
| **`PtTextField` / `PtDecimalField`** | Altura mínima `52dp`, raio `8dp`, fundo `surfaceContainer`, borda `1dp` (`outlineVariant`, muda para `1.5dp` em `primary` no foco e `error` em validação). Suporte a teclado decimal localizado (`,` em PT-BR e `.` em EN), sufixo fixo de unidade (`ng/mL`) e mensagem de erro inline abaixo do campo. |
| **`PtSegmentedControl`** | Contêiner `surfaceContainerLow`, borda `1dp`, raio `8dp`, padding interno `4dp`. Cada segmento tem altura mínima **`48dp`** (corrigindo os `40px` dos protótipos HTML). Segmento ativo em `surfaceContainerHigh` + texto `primary`. Usado para Tema, Idioma e Abas do Gráfico. |
| **`PtClinicalBanner`** | Banner contextual (`RoundedCornerShape(12.dp)`), borda `1dp`. Variantes: `Info` (`secondaryContainer`), `Caution` (`cautionContainer` — interferência/troca de laboratório), `Error` (`errorContainer` — falha técnica/sync). Sempre combina ícone + título + descrição concisa + ação opcional. |
| **`PtSyncBadge`** | Chip compacto no cabeçalho (`height >= 32dp`, área de toque expandida para `48dp` quando clicável). Estados: `Sincronizado` (ícone `cloud_done` em `secondary` + hora tabular), `Sincronizando…` (indicador circular fino `14dp`), `Offline` (`cloud_off` em `onSurfaceVariant`) e `Erro` (`cloud_off` em `error`). |
| **`PtSkeletonBlock`** | Placeholders estruturais que replicam a geometria exata do Hero Card e do Gráfico (sem spinners genéricos centralizados). Usa pulso suave de opacidade (`0.4f -> 0.8f`, `900ms`), desativado automaticamente se animações estiverem reduzidas. |

---

## 6. Iconografia

- **Biblioteca:** Material Symbols Outlined (vetorizados em `drawable` XML no Android, sem dependência de fonte web).
- **Estilo:** Traço limpo (`weight = 400`, `opticalSize = 24`), versão preenchida (`FILL = 1`) reservada exclusivamente para o ícone do destino ativo no `PtArchitecturalDock`.
- **Tamanhos Padronizados:** `16dp` (badges/inline), `20dp` (botões, chevrons, linhas de lista), `24dp` (cabeçalhos de seção e ícones de destaque), `36dp` (bloqueio biométrico / estado bloqueado).
- **Restrição:** Ícones devem sempre reforçar função ou semântica; proibido uso meramente decorativo em títulos de cards comuns.

---

## 7. Visualização de Dados (Compose Canvas)

Todos os gráficos são implementados nativamente em **Jetpack Compose `Canvas`** para máxima nitidez em telas HiDPI, zero dependências pesadas e controle total de acessibilidade.

### 7.1. Regras Visuais das Séries
1. **Série Observada (PSA Total / PSA Livre):**
   - Linha contínua de `2.5dp`, `StrokeCap.Round`, `StrokeJoin.Round`.
   - Cor: `primary` (`#5B3FA8` no Claro / `#A995F5` no Escuro).
   - Pontos de coleta: círculos de raio `4.5dp` com preenchimento `surface` e borda `2dp` em `primary`; ponto mais recente (ou selecionado) em círculo sólido de raio `5.5dp` em `primary`.
2. **Série Derivada / Calculada (Relação L/T ou Velocidade):**
   - Linha tracejada (`PathEffect.dashPathEffect(floatArrayOf(10f, 8f))`) de `2dp`.
   - Cor: `secondary` (`#006A60` no Claro / `#54CBBE` no Escuro).
   - Sempre acompanhada do rótulo explícito `Calculado` / `Derivado` na legenda e no tooltip.
3. **Eventos Clínicos na Linha do Tempo:**
   - Linha vertical tracejada de `1dp` em `caution` (ou `secondary` para eventos informativos) com marcador em losango/quadrado (`8dp × 8dp`, raio `2dp`) no topo do gráfico.
   - Exemplos: início/suspensão de finasterida ou dutasterida, troca de laboratório/método analítico, biópsia prostática, episódio de prostatite.
   - Toque no marcador abre legenda/tooltip detalhando o evento.
4. **Grade e Eixos:**
   - Linhas horizontais de referência de `1dp` em `outlineVariant` (tracejadas para níveis intermediários, sólida para a linha de base).
   - Eixo Y em `monoSmall` (`tnum`, `11sp` mínimo legível); Eixo X em `labelSmall` (`tnum`, mês abreviado + ano).
   - **Escala Honesta:** Eixo Y ajustado com margem de respiro (`±15%`) sem distorcer visualmente pequenas variações para parecerem picos alarmantes.

### 7.2. Interatividade e Restrições Éticas
- **Seleção de Ponto (Scrubbing / Tap):** Tocar ou arrastar sobre um ponto exibe cartão/tooltip flutuante fixo no topo do gráfico (evitando que o dedo cubra o valor) contendo: data, PSA Total (Observado), PSA Livre (se houver), Relação L/T (Calculado), laboratório e eventual marcador de evento clínico.
- **Restrição Ética Absoluta:** **NUNCA** renderizar linhas pontilhadas projetadas para o futuro após a última data observada, nem zonas coloridas de "perigo/câncer" no fundo do gráfico.

---

## 8. Motion e Microinterações

Transições precisas, curtas e discretas — transmitem serenidade e rigor técnico sem teatralidade.

| Token de Motion | Duração | Curva (Easing) | Uso |
| :--- | :---: | :--- | :--- |
| `stateChange` | `120ms` | `EaseOut` | Troca de aba, foco de input, ripple/pressão de card |
| `surfaceEnter` | `220ms` | `CubicBezier(0.2f, 0f, 0f, 1f)` | Entrada de telas contextuais, abertura de bottom sheet |
| `surfaceExit` | `150ms` | `CubicBezier(0.3f, 0f, 1f, 1f)` | Fechamento de modal ou retorno contextual |
| `chartReveal` | `300ms` | `CubicBezier(0.16f, 1f, 0.3f, 1f)` | Traçado progressivo da curva longitudinal *(unifica `280ms` vs `320ms`)* |

- **Movimento Reduzido Obrigatório:** Ler `Settings.Global.ANIMATOR_DURATION_SCALE == 0f` (ou configuração de redução de movimento do Android). Quando ativo, `chartReveal` e transições de entrada tornam-se instantâneas (`0ms`) e o pulso de skeletons é substituído por preenchimento estático.

---

## 9. Acessibilidade (TalkBack e Inclusão)

1. **Alvos de Toque (`>= 48dp × 48dp`):** Obrigatório em **100%** dos elementos interativos (botões, links como "Ver laudo" e "Editar", segmentos de filtro `1A`/`2A`/`Tudo`, abas do gráfico, checkboxes e ícones de cabeçalho).
2. **Semântica Compose para Gráficos:** Todo gráfico `Canvas` expõe `Modifier.semantics` com `contentDescription` estruturado (ex.: *"Gráfico de evolução do PSA total: 4 exames entre maio de 2025 e novembro de 2026, indo de 2,91 para 3,42 nanogramas por mililitro. Última relação livre sobre total calculada em 21,1 por cento."*), além de permitir navegação acessível pelos pontos via lista cronológica abaixo ou modo tabela acessível.
3. **Independência de Cor:** Nenhuma informação clínica, status de sincronização ou distinção Observado vs. Calculado depende apenas de cor — sempre há combinação com **estilo de traço** (contínuo vs. tracejado), **ícone** e **rótulo textual**.
4. **Anúncios Dinâmicos (`LiveRegionMode.Polite`):** Feedbacks de salvamento de exame, erros de validação inline e mudanças de status de sincronização utilizam `liveRegion = LiveRegionMode.Polite` para leitura automática pelo TalkBack.
5. **Ordem de Foco:** Agrupamento lógico com `Modifier.semantics(mergeDescendants = true)` em cards de métrica e itens da linha do tempo para leitura fluida sem fragmentação excessiva.
