# Auditoria e Implementação — Sistema Global de Microanimações e Transições

- **Projeto:** Prostate Tracker (`D:\dev\projetos\antigravity\prostate_tracker`)
- **Data:** 2026-12-15
- **Versão preservada:** `versionCode = 1`, `versionName = "1.0.0-v1"`
- **Escopo:** Auditoria visual/técnica de todas as telas Compose + centralização de tokens de movimento (`PtMotionTokens`) + eliminação de saltos abruptos (com prioridade no gráfico longitudinal e cards expansíveis) + transições discretas de navegação.
- **Restrições preservadas:** zero alteração em motor clínico, regras médicas, banco Room, migrações, sincronização, OAuth, Firebase, flavors, cores, tipografia ou espaçamentos; sem commit/push/release.

---

## 1. Inventário da Auditoria Global

| # | Componente / Tela | Problema identificado | Solução aplicada | Duração |
|---|---|---|---|---:|
| **1 (Prioritário)** | `PtLongitudinalChart` (`T04`, `T07`) | Card/tooltip superior alterava altura abruptamente ao selecionar/desmarcar pontos com subtítulo, evento clínico ou marcador pessoal lavanda (`USER-INDICATOR-001`), fazendo o gráfico saltar verticalmente. | `animateContentSize` no container raiz e no tooltip + `AnimatedVisibility` (`expandFadeEnter`/`shrinkFadeExit`) para subtítulo, evento clínico e marcador pessoal (preservando último conteúdo durante o recolhimento para evitar corte abrupto) + toggle suave ao tocar novamente no marcador pessoal + `animateFloatAsState` no halo do marcador sem alterar dados/coordenadas/escala. | `170–200 ms` |
| **2** | `PtCard` (`core:designsystem`) | Cards com conteúdo expansível ou condicional mudavam de altura instantaneamente. | Parâmetro opt-in `animateSize: Boolean = false` com `PtMotionTokens.cardSizeSpec(isReducedMotion)`, habilitado nos cards dinâmicos (gráficos T04/T07, auditoria T21, 5-ARI T12, Sync T15). | `200 ms` |
| **3** | `PtArchitecturalDock` (`core:designsystem`) | Troca de aba mudava cor de ícone/texto, cápsula tonal e barra superior (`2dp`) de forma instantânea. | `animateColorAsState` no ícone/texto/cápsula e `animateFloatAsState` na largura da barra indicadora superior (`0f ↔ 0.46f`). | `170 ms` |
| **4** | `ConnectedSplitSelector` (`T07`, `T08`, `T12`, `T18`, `T20`) | Segmentos conectados alternavam fundo e texto abruptamente. | `animateColorAsState` para `bgColor` e `contentColor` usando `PtMotionTokens.controlColorSpec`. | `140 ms` |
| **5** | `PtSyncBadge` (`T15`) | Mudança de estado (Offline / Sincronizando / Sincronizado / Erro) alterava borda, texto e largura abruptamente. | `animateColorAsState` em borda e texto + `animateContentSize`. | `170–200 ms` |
| **6** | `ProstateTrackerRoot` (`NavHost` + `bottomBar`) | Transições entre rotas usavam animação padrão inconsistente e o dock aparecia/sumia abruptamente. | `NavHost` com cross-fade limpo (`200 ms`) entre abas do dock e fade + slide horizontal discreto de 4% (`220 ms`) para telas de detalhe/pop; `AnimatedVisibility` (`fadeEnter`/`fadeExit`) no `bottomBar`. Rotas, parâmetros e back stack 100% intactos. | `200–220 ms` |
| **7** | `T21AgendaHistoryScreen` (`AgendaScreens.kt`) | Expansão/recolhimento do log imutável de auditoria saltava abruptamente. | `PtCard(animateSize = true)` + `AnimatedVisibility` (`expandFadeEnter`/`shrinkFadeExit`) + `Modifier.animateItem()`. | `180–200 ms` |
| **8** | `T12ProfileEditScreen` (`ClinicalInfoScreens.kt`) | Bloco de detalhes 5-ARI (`uses5Ari == true`) aparecia/desaparecia sem transição. | `PtCard(animateSize = true)` + `AnimatedVisibility` (`expandFadeEnter`/`shrinkFadeExit`). | `180–200 ms` |
| **9** | `T08ExamFormScreen` (`ExamEntryAndDetailScreens.kt`) | Troca entre campo PSA Total e Limite de Detecção (`isUndetectable`) acontecia de forma abrupta. | `AnimatedContent` com `fadeEnter togetherWith fadeExit`. | `180–200 ms` |
| **10** | `T15SettingsScreen` (`ExportAndSettingsScreens.kt`) | `ThemeSplitSelector` mudava cor instantaneamente; `splitProgress` usava número mágico `280ms`; banner de erro de sync aparecia abruptamente. | `animateColorAsState` no `ThemeSplitSelector`; `splitProgress` migrado para `PtMotionTokens.cardFloatSpec` (`200ms`); `PtCard(animateSize = true)` + `AnimatedVisibility` no banner `hasSyncError`. | `140–200 ms` |
| **11** | `T07HistoryScreen` (`DashboardAndHistoryScreens.kt`) | Reordenação/filtragem por período (`1A / 2A / 5A / Tudo`) na linha do tempo acontecia sem continuidade visual. | `Modifier.animateItem()` nos itens com chave estável da `LazyColumn`. | Padrão Compose |

---

## 2. Centralização de Tokens de Movimento

Criado [PtMotionTokens.kt](file:///d:/dev/projetos/antigravity/prostate_tracker/core/designsystem/src/main/kotlin/com/prostatetracker/core/designsystem/theme/PtMotionTokens.kt) em `:core:designsystem` (sem criação de novo módulo Gradle):

| Token | Valor | Faixa alvo |
|---|---:|---|
| `CONTROL_FEEDBACK_MS` | `140 ms` | 100–150 ms |
| `SELECTION_MS` | `170 ms` | 150–200 ms |
| `CARD_CONTENT_MS` | `200 ms` | 180–220 ms |
| `VISIBILITY_ENTER_MS` | `200 ms` | 180–220 ms |
| `VISIBILITY_EXIT_MS` | `180 ms` | 180–220 ms |
| `NAVIGATION_TAB_MS` | `200 ms` | 200–250 ms |
| `NAVIGATION_MS` | `220 ms` | 200–250 ms |

### Acessibilidade e Movimento Reduzido
- Helper `@Composable fun rememberReducedMotion(reducedMotionOverride: Boolean? = null): Boolean` consulta `Settings.Global.ANIMATOR_DURATION_SCALE`.
- Quando `reducedMotion == true` (`scale == 0f`), todas as specs colapsam para `snap()` e todas as transições colapsam para `EnterTransition.None` / `ExitTransition.None`, mantendo 100% da interface funcional sem atraso ou movimento.

---

## 3. Arquivos Criados e Modificados

### Criados
- `core/designsystem/src/main/kotlin/com/prostatetracker/core/designsystem/theme/PtMotionTokens.kt`
- `core/designsystem/src/test/kotlin/com/prostatetracker/core/designsystem/theme/PtMotionTokensTest.kt`
- `docs/continuity/auditoria-microanimacoes.md`

### Modificados
- `core/designsystem/src/main/kotlin/com/prostatetracker/core/designsystem/theme/PtSpacing.kt`
- `core/designsystem/src/main/kotlin/com/prostatetracker/core/designsystem/components/PtLongitudinalChart.kt`
- `core/designsystem/src/main/kotlin/com/prostatetracker/core/designsystem/components/PtComponents.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/components/ConnectedSelectors.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/ProstateTrackerRoot.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/screens/DashboardAndHistoryScreens.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/screens/AgendaScreens.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/screens/ClinicalInfoScreens.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/screens/ExamEntryAndDetailScreens.kt`
- `app/src/main/kotlin/com/prostatetracker/app/ui/screens/ExportAndSettingsScreens.kt`

---

## 4. Testes e Validações Executados

| Verificação | Resultado | Evidência |
|---|---|---|
| `:app:assemblePersonalDebug` | **PASS** | `BUILD SUCCESSFUL` |
| `:app:assembleStoreNeutralDebug` | **PASS** | `BUILD SUCCESSFUL` |
| `:core:designsystem:testDebugUnitTest` (`PtMotionTokensTest`) | **PASS** | Limites de duração + colapso `reducedMotion = true` para `SnapSpec`/`None` |
| `:app:testPersonalDebugUnitTest` | **PASS** | `BUILD SUCCESSFUL` |
| `:app:testStoreNeutralDebugUnitTest` | **PASS** | `BUILD SUCCESSFUL` |
| `:app:compilePersonalDebugAndroidTestKotlin` & `:app:compileStoreNeutralDebugAndroidTestKotlin` | **PASS** | Suítes instrumentadas compilam sem quebra de API nos 2 flavors |
| Isolamento DEX `storeNeutralDebug` | **PASS** | `DEX_COUNT=26 STORE_NEUTRAL_DEX_HITS=0` |
| Execução runtime em emulador (`emulator-5554` em 1x e 0x) | **PENDENTE (INFRA)** | `emulator-5554` apareceu em `adb devices`, mas o shell ADB estava travado sem resposta (`getprop sys.boot_completed` não respondeu). Requer reinício do AVD ou validação visual direta no smartphone físico. |

---

## 5. Resultado Final

**PASS COM RESSALVA OPERACIONAL (EMULADOR):**
- Todas as compilações debug nos 2 flavors, testes unitários (incluindo `PtMotionTokensTest` validando modo normal e movimento reduzido), compilação das suítes `androidTest` e auditoria `STORE_NEUTRAL_DEX_HITS = 0` foram aprovados.
- A validação visual em runtime nas escalas `1x` e `0x` fica pendente de reinício do emulador ou inspeção no dispositivo físico.
