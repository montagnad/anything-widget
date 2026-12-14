# Anything Widget

**Widgets de tela inicial Android configuráveis por JSON — feitos para serem criados e editados por agentes de IA.**

[![Android CI](https://github.com/montagnad/anything-widget/actions/workflows/android.yml/badge.svg)](https://github.com/montagnad/anything-widget/actions/workflows/android.yml)
[![Licença: MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-FFB25C.svg)](LICENSE)

<img src="docs/mockups/praia-sunset-2x2.png" alt="Mockup do widget Praia — Pôr do Sol" width="420">

Você descreve o widget que quer para o seu agente de IA (OpenCode, Claude, ChatGPT,
Cursor, Gemini…). Ele segue o guia [`docs/WIDGET_JSON_SPEC.md`](docs/WIDGET_JSON_SPEC.md)
e devolve um JSON. Você cola no app (ou envia por ADB) e o widget aparece na tela
inicial. Se quiser mudar algo, pede de novo para a IA e cola o JSON atualizado.

O JSON pode ter **vários widgets (perfis)**; cada widget na home usa um perfil
diferente, e cada perfil é montado com **blocos declarativos** com estilo por
elemento: tamanho de fonte, peso, família, itálico/sublinhado/riscado, cores,
alinhamento, margens, paddings, fundo, cantos arredondados e ações de toque.

> Projeto pessoal de [@montagnad](https://github.com/montagnad), inspirado na ideia de
> widgets pessoais criados por IA (como os widgets do Claude), mas aberto e rodando
> 100% no seu aparelho — sem servidor, sem telemetria. Não afiliado ao OpenCode,
> Anthropic ou Claude.

## Destaques

- **Layout `blocks`**: blocos `text`, `countdown`, `dots`, `items`, `row`, `refresh`
  e `spacer`, com propriedades comuns de estilo (`margin`, `padding`, `background`,
  `cornerRadius`, `onTap`, `align`, `grow`) e tipografia por bloco.
- **Vários widgets no mesmo bundle**: `{ "widgets": [ { "id": "praia", ... }, ... ] }`.
  Cada widget da home é vinculado a um perfil (widget novo pega o primeiro perfil
  livre; você pode trocar o perfil de cada um no app).
- **Countdown de dias de calendário** (`{days}`), com singular/plural e texto para o
  dia do evento; e **pontinhos** em grade que ocupa toda a largura — os dias que passam
  **não somem, viram contornos vazados (○)**.
- **Fontes de configuração (por prioridade):** URL remota (com cache) → `config.json`
  externo (via ADB) → editor do app → exemplo embutido.
- **Atualização:** a cada ~15 min (WorkManager) enquanto houver widget na home, ao tocar
  em **↻**, ao salvar no app e ao rodar o script de push.
- **Sem dependências de rede obrigatórias** e só a permissão `INTERNET` (para a URL
  remota opcional). O resto é 100% local.
- Presets legados `countdown` e `list` continuam aceitos para compatibilidade.

<img src="docs/mockups/praia-sunset-hollow-preview.png" alt="Preview dos pontinhos vazados (exemplo: daqui a 3 dias)" width="420">

## Como usar

### 1. Instalar o app

- Baixe o APK em **Actions → Android CI → artifact `anything-widget-debug-apk`**
  (ou gere o seu, veja [Compilar](#compilar)).
- Requisitos: Android 8.0+ (API 26) e Android System WebView atualizado não é necessário
  — é tudo nativo (Jetpack Glance).
- Ao abrir, o app já vem com o exemplo `widget.json` (perfis `praia` e `lancamento`).

### 2. Pedir o widget para a sua IA

Envie/anexe o guia [`docs/WIDGET_JSON_SPEC.md`](docs/WIDGET_JSON_SPEC.md) para o seu
agente e descreva o que quer. Exemplos de pedido:

> "Crie um widget de contagem regressiva para a minha viagem em 29/12, tema pôr do sol,
> com pontinhos que viram vazados."

> "Agora deixe os pontinhos maiores e troque a cor de destaque para verde-água,
> mantendo o resto igual."

A IA devolve **um bundle JSON completo** (não um diff). Se você já tem perfis, ela
mantém os existentes e altera só o pedido.

### 3. Colocar na tela inicial

1. Abra **Anything Widget** e cole o JSON no campo `widget.json` → **Salvar e atualizar**
   (o editor valida e mostra o erro se algo estiver inválido).
2. Toque em **Adicionar à tela inicial** (ou segure a home → Widgets → Anything Widget).
   O widget nasce pensado para **2x2** e é redimensionável.
3. Na seção **Widgets na tela inicial** do app, escolha qual perfil cada widget usa.
   Widget recém-adicionado pega automaticamente o primeiro perfil que não está em uso.

### 4. Opcional: fluxo com ADB (bom para o OpenCode editar por você)

Com o celular conectado via USB ou depuração sem fio (`adb connect ip:porta`):

```powershell
# Windows (PowerShell)
.\scripts\push-widget.ps1
.\scripts\push-widget.ps1 -Serial 192.168.0.10:5555
.\scripts\push-widget.ps1 -WidgetId 129 -Profile lancamento
```

```bash
# Linux / macOS
./scripts/push-widget.sh
./scripts/push-widget.sh --serial 192.168.0.10:5555
./scripts/push-widget.sh --widget-id 129 --profile lancamento
```

O script valida o JSON, envia para
`/sdcard/Android/data/com.montagnad.anythingwidget/files/config.json` e recarrega os
widgets na hora.

**Alternativa sem cabo:** sirva a pasta do projeto na rede
(`npx --yes http-server . -p 8787 -c-1`) e salve `http://<ip-do-pc>:8787/widget.json`
no campo de URL remota do app (no emulador Android: `http://10.0.2.2:8787/widget.json`).

## O `widget.json`

O arquivo da raiz (`widget.json`) é o exemplo canônico e precisa ficar igual a
`app/src/main/assets/sample_widget.json` (um teste unitário garante). Ele traz dois
perfis:

- `praia` — cartão 2x2 tema pôr do sol: "PRAIA", data, "Faltam" em serifa itálica,
  contagem grande em âmbar e 15 pontinhos numa grade de 8 colunas que ocupa toda a
  largura; ao passar dos dias os pontos viram vazados.
- `lancamento` — cartão estilo lista: pílula de countdown, tarefas com ✓ e rodapé.

**Referência completa do schema, limites, dicas de altura e checklist para agentes:**
[`docs/WIDGET_JSON_SPEC.md`](docs/WIDGET_JSON_SPEC.md).

## Compilar

Requisitos: JDK 17+ e Android SDK (platform 35, build-tools 34.0.0). O caminho do SDK
pode ir em `local.properties` (`sdk.dir=...`) ou na variável `ANDROID_HOME`.

```bash
# testes unitários + APK debug
./gradlew testDebugUnitTest assembleDebug

# instalar no aparelho conectado
./gradlew installDebug
# ou
adb install -r app/build/outputs/apk/debug/app-debug.apk

# APK release assinado (requer keystore.properties na raiz, não versionado;
# sem ele o Gradle gera um app-release-unsigned.apk)
./gradlew assembleRelease
```

As releases oficiais (APK assinado + guia) ficam na aba
[**Releases**](https://github.com/montagnad/anything-widget/releases).

No Windows use `gradlew.bat`. O CI do GitHub Actions roda os testes e o
`assembleDebug` a cada push/PR e publica o APK como artifact.

## Estrutura

```
app/src/main/java/com/montagnad/anythingwidget/
  MainActivity.kt                 editor do bundle, lista de widgets + escolha de perfil, URL remota
  data/WidgetConfig.kt            modelo/parser/validação (bundle, blocos, estilos, countdown, dots) — Kotlin puro
  data/ConfigRepository.kt        fontes, cache, HTTP, bindings widget→perfil
  data/ConfigEvents.kt            sinal em processo para recarregar JSON + binding na composição
  widget/AnythingWidget.kt        renderização Glance (blocks + presets legados) e ação de refresh
  widget/AnythingWidgetReceiver.kt
  widget/RefreshWorker.kt         atualização periódica (WorkManager, 15 min)
  widget/RefreshReceiver.kt       broadcast de refresh/bind (usado pelos scripts de push)
  widget/WidgetRefreshScheduler.kt
app/src/test/.../WidgetConfigTest.kt   testes de parser, bundle, bindings, blocos, datas e dots
docs/WIDGET_JSON_SPEC.md          guia do widget.json para agentes de IA
docs/mockups/                     mockups em HTML/CSS e PNG
scripts/push-widget.ps1|.sh       enviam widget.json via adb, recarregam e opcionalmente vinculam perfil
widget.json                       bundle de exemplo (praia + lancamento)
AGENTS.md                         guia rápido para agentes que contribuem com o código
```

## Limitações e ideias

- Somente Android (iOS exigiria WidgetKit + macOS/Xcode).
- Layout `blocks`: sem imagens, gráficos, HTML/CSS ou fontes customizadas (só as
  fontes do sistema: sans, serif, mono, cursive).
- Limites do Glance/RemoteViews: ≤ 10 filhos diretos por Column/Row (os parsers
  validam: 10 blocos na raiz, 10 filhos em `row`, 10 itens em `items`, até 10 linhas
  de `dots`).
- Sem rolagem/inputs dentro do widget; o countdown só é recalculado quando o widget
  redesenha (WorkManager ≥ 15 min, ↻, push ou abrir o app).
- HTTP em texto claro liberado (`usesCleartextTraffic=true`) para facilitar o servidor
  local; para uso público prefira HTTPS.
- Ideias: modo "HTML/CSS → imagem" (rasterizado), mais tipos de bloco, release assinada.

## Licença

[MIT](LICENSE) © 2026 Danrlei Montagna ([@montagnad](https://github.com/montagnad)).

Projeto pessoal, sem afiliação com OpenCode (anomalyco), Anthropic ou Claude; nomes de
terceiros citados pertencem aos seus respectivos donos.
