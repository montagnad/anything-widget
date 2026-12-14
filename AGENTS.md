# AGENTS.md — guia para agentes que contribuem neste repositório

Este repositório é o **Anything Widget**: app Android (Kotlin + Jetpack Glance) de
widgets de tela inicial configuráveis por JSON, com um bundle de perfis por arquivo e
um guia de schema para agentes de IA em [`docs/WIDGET_JSON_SPEC.md`](docs/WIDGET_JSON_SPEC.md).

## Stack e comandos

- Kotlin 2.1.0, Jetpack Compose (Material 3) na atividade principal, **Jetpack Glance 1.2.0**
  nos widgets, WorkManager 2.10.0, AGP 8.7.3, Gradle 8.11.1, `compileSdk 35`, `minSdk 26`.
- Pacote: `com.montagnad.anythingwidget`.
- Testes + build:

  ```bash
  ./gradlew testDebugUnitTest assembleDebug --console=plain   # no Windows: gradlew.bat
  ./gradlew testDebugUnitTest --rerun-tasks                     # força rerun (útil após mudar assets)
  ```

- Não há emulador no CI; a lógica de layout/parser é testada em JVM (`WidgetConfigTest.kt`) e o
  render Glance é validado em aparelho real.

## Mapa do código

| Arquivo | Papel |
| --- | --- |
| `data/WidgetConfig.kt` | Kotlin puro: modelo (`WidgetConfig`, `Block`s, `BlockStyle`, `Spacing`, `ConfigBundle`, `WidgetProfile`), parser/validação, datas (`parseTarget`, `daysRemaining`), `dotRows` (legado), `dotGrid` + `DotState`, `chooseProfileId`. |
| `data/ConfigRepository.kt` | Resolve fontes (URL > `config.json` externo > editor > asset), cache HTTP, bindings `binding_<appWidgetId>` em SharedPreferences, `loadBundle()`, `loadForWidget(id)`, `effectiveProfileId()`, `activeWidgetIds()`, `setBinding()`. |
| `data/ConfigEvents.kt` | `StateFlow<Long>` em processo; `bump()` sinaliza que os widgets devem reler JSON + binding. |
| `widget/AnythingWidget.kt` | `GlanceAppWidget` (layouts `blocks`, `countdown` legado, `list` legado), `provideGlance`, `refreshAllWidgets(context)`, `RefreshAction`, helpers de tipografia/cores. |
| `widget/AnythingWidgetReceiver.kt` | `GlanceAppWidgetReceiver`; agenda/cancela o WorkManager periódico. |
| `widget/RefreshWorker.kt` | Atualização periódica (15 min) chamando `refreshAllWidgets`. |
| `widget/RefreshReceiver.kt` | Broadcast `com.montagnad.anythingwidget.ACTION_REFRESH` usado pelos scripts de push; aceita extras `widget_id` (int) e `profile` (string) para vincular antes de recarregar. |
| `MainActivity.kt` | UI Compose: editor do bundle, botão de adicionar widget, lista de widgets ativos com troca de perfil, URL remota. |
| `assets/sample_widget.json` | Bundle de exemplo embutido; precisa ser **idêntico** a `widget.json` da raiz. |
| `docs/WIDGET_JSON_SPEC.md` | Contrato público do `widget.json` para agentes de IA. Mantenha em sincronia com o parser. |

## Invariantes que NÃO podem quebrar

1. **`widget.json` (raiz) == `app/src/main/assets/sample_widget.json`.** O teste
   `sampleBundleParsesAndMatchesRootWidgetJson` compara os dois. Atualize ambos juntos.
2. **Limite de 10 filhos por container no Glance/RemoteViews.** `Column`/`Row` viram
   `LinearLayout`; mais de 10 filhos diretos faz o Glance truncar/errar e o launcher mostrar
   "Não foi possível adicionar widget". `MAX_CONTAINER_CHILDREN = 10`; o parser rejeita
   >10 blocos na raiz, >10 filhos em `row`, >10 itens em `items` e limita `dots.max` a
   `perRow × 10` (≤10 linhas). Use `margin`/`padding` em vez de `Spacer` extras.
3. **Cores no Glance:** use sempre o helper `color(argb)` → `ColorProvider(Color(argb))`
   (`androidx.compose.ui.graphics.Color`). **Nunca** chame `ColorProvider(int)`: esse overload
   trata o Int como `@ColorRes` e o launcher falha com
   `No package ID ff found for resource ID 0xff...` → "Não foi possível adicionar widget".
4. **Recarregar dados com sessão Glance viva:** `updateAll()` sozinho só manda
   `UpdateGlanceState`; o `provideGlance` não roda de novo enquanto a sessão existir.
   Por isso `provideGlance` observa `ConfigEvents.revision` e relê o perfil com
   `loadForWidget`; qualquer gatilho de refresh (↻, broadcast, WorkManager, editor) deve
   chamar `refreshAllWidgets(context)` (faz `ConfigEvents.bump()` + `updateAll`).
5. **Bindings por widget:** `chooseProfileId(profiles, currentBinding, otherWidgetBindings)`
   mantém o binding se o perfil existir; senão escolhe o primeiro perfil não usado por outro
   widget ativo; se todos estiverem em uso, o primeiro. `loadForWidget` persiste o binding;
   `effectiveProfileId` apenas calcula (usado pela UI).
6. **Pontos (`dots`):** `dotGrid(days, Dots(perRow, max))` sempre retorna `ceil(max/perRow)`
   linhas de `perRow` células com `DotState.FILLED / HOLLOW / NONE`: os primeiros
   `min(dias, max)` ficam cheios ("●"), o restante vazado ("○") e células além de `max`
   ficam `NONE`. A grade nunca encolhe. O bloco é renderizado como `Column` de `Row`s com
   células de peso igual (`defaultWeight`) para ocupar 100% da largura.
7. **Layout `blocks`:** o Column raiz tem `padding` do cartão (padrão 16/12) e fundo
   `background` com `cornerRadius`. Blocos aceitam `margin` (fora), `padding` (dentro),
   `background` + `cornerRadius`, `onTap` (`open`/`refresh`/`none`), `align` e `grow` (só em `row`).
   Referência de dimensões: widget 2x2 ≈ 180×207dp (conteúdo ~148dp de largura). Mudanças de
   layout devem ser conferidas em aparelho (ou simuladas com cuidado); o mockup em
   `docs/mockups/` ajuda a visualizar.
8. **Fontes de configuração:** URL remota (cache da última válida) > `config.json` externo
   (via adb) > JSON salvo no editor do app > asset de exemplo. `saveFromEditor` valida o
   bundle e apaga o `config.json` externo para a edição passar a valer.

## Como adicionar um tipo de bloco novo

1. `data/WidgetConfig.kt`: crie a data class implementando `Block` (com `style: BlockStyle`)
   e o caso no `parseBlock` (respeitando `MAX_CONTAINER_CHILDREN` e, se for para `row`,
   ajustando a lista de tipos permitidos).
2. `widget/AnythingWidget.kt`: adicione o ramo em `ColumnBlock` e (se permitido em linha)
   em `RowScope.RowChild` + um composable de conteúdo. Reuse `BlockShell` e
   `buildTextStyle`.
3. Testes em `WidgetConfigTest.kt` (parsing, defaults, validações e limites).
4. Atualize `docs/WIDGET_JSON_SPEC.md` (tabela do bloco, exemplos, limites e checklist),
   o `README.md` se for um destaque, e o `widget.json` + `sample_widget.json` se for
   usado no exemplo canônico.

## Estilo e idioma

- Documentação, mensagens de erro/UI e comentários: **pt-BR**. Identificadores de código: inglês.
- Erros de validação devem ser mensagens claras e acionáveis (o usuário/agente lê no app).
- Mantenha o `docs/WIDGET_JSON_SPEC.md` autocontido — ele é compartilhado com usuários e
  outras IAs sem o código-fonte.
