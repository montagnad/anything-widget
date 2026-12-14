# Anything Widget — Guia do `widget.json` para agentes de IA

Este documento é para **você, agente de IA**, que vai gerar ou editar o JSON de um
widget de tela inicial Android do app **Anything Widget**. O usuário descreve o
widget que quer; você devolve **um JSON completo** que ele cola no app (campo
`widget.json` → **Salvar e atualizar**) ou envia ao celular com
`scripts/push-widget.ps1`. Se ele pedir uma mudança, devolva o **JSON completo
atualizado** (não um diff, não um fragmento).

O JSON é validado no app: se estiver inválido, o app mostra o erro e mantém a
última configuração válida. Só use as propriedades documentadas aqui — chaves
desconhecidas são ignoradas silenciosamente.

---

## 1. Regras de ouro

1. **Sempre devolva o bundle inteiro.** Se o usuário já tem perfis (ex.: `praia`,
   `lancamento`), preserve todos e seus `id`s; altere só o que foi pedido.
2. **Um objeto em `widgets` = um widget/perfil.** Para criar um widget novo,
   acrescente um objeto novo com um `id` novo. Para mudar um existente, edite-o
   mantendo o mesmo `id`.
3. **Sem comentários, sem vírgula sobrando, sem chave duplicada** (ex.: nunca use
   `"weight"` duas vezes; para ocupar espaço em `row` use `"grow": true`).
4. **Números sem unidade** (dp/sp são implícitos): `"size": 20`, não `"20sp"`.
5. **Cores em hex** com `#`: `#RGB`, `#RRGGBB` ou `#AARRGGBB` (alpha primeiro).
6. **Respeite os limites do Android/Glance:** no máximo **10 blocos** no nível raiz,
   **10 filhos** em um `row` e **10 itens** em um bloco `items`.
7. **Conte a altura** para o tamanho-alvo do widget (veja §5). Prefira textos
   curtos, `maxLines: 1`, e teste mentalmente: o conteúdo não pode estourar.
8. Na resposta ao usuário, devolva **um único bloco de código JSON** e, fora dele,
   no máximo 2–3 linhas explicando o que mudou e como aplicar.

---

## 2. Estrutura do arquivo (bundle)

```json
{
  "widgets": [
    { "id": "praia", "name": "Praia", "layout": "blocks", "...": "campos do widget" },
    { "id": "outro", "name": "Outro", "layout": "blocks", "...": "campos do widget" }
  ]
}
```

- `widgets` é um **array ordenado** de perfis. A ordem importa para a atribuição
  automática: um widget recém-adicionado na home pega o **primeiro perfil que não
  está sendo usado por outro widget**. (O usuário também pode trocar o perfil de
  cada widget na lista "Widgets na tela inicial" do app.)
- `id`: identificador do perfil. Regex `[A-Za-z0-9_.-]{1,32}`, único no bundle.
  Obrigatório na prática (se omitir, vira `widget-1`, `widget-2`…).
- `name`: nome exibido no app para escolher o perfil (até 40 chars). Se omitir,
  usa `title` ou o `id`.
- Também é aceito um **único widget sem `widgets`** (vira o perfil `default`), mas
  para vários widgets prefira sempre o bundle.

---

## 3. Campos de cada widget (perfil)

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `id` | string | — | Identificador do perfil (ver §2). |
| `name` | string | `title`/`id` | Nome do perfil no app. |
| `layout` | string | `"blocks"` se houver `blocks` | Use `"blocks"` (recomendado). `"countdown"` e `"list"` são presets legados. |
| `background` | cor | `#17171C` | Fundo do cartão. |
| `foreground` | cor | `#F5F5F7` | Cor padrão de texto. |
| `muted` | cor | `#9A9AA5` | Cor secundária (textos apagados, ícone ↻). |
| `accent` | cor | `#FF7A45` | Cor de destaque (countdown, dots, itens concluídos). |
| `cornerRadius` | número (dp) | `24` | Cantos arredondados do cartão (0–100). |
| `padding` | número ou objeto | `{horizontal:16, vertical:12}` | Espaçamento interno do cartão (veja §4.1). |
| `blocks` | array | — | Blocos empilhados de cima para baixo (1 a 10). Obrigatório no layout `blocks`. |

Cores padrão por bloco quando a cor do bloco é omitida: `text` → `foreground`;
`countdown` e `dots` → `accent`; `refresh` → `muted`; `items` → label
`foreground`, valor `muted`, concluído `accent`, bullet pendente `muted`.

---

## 4. Blocos

Cada bloco é um objeto com `"type"`. Todos aceitam as propriedades comuns abaixo.

### 4.1 Propriedades comuns (estilo do bloco)

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `margin` | número ou objeto | `0` | Espaço **fora** do bloco (antes do fundo). |
| `padding` | número ou objeto | `0` | Espaço **dentro** do bloco (depois do fundo; cresce pílulas). |
| `background` | cor | — | Fundo do bloco (pílula/chip). |
| `cornerRadius` | número (dp) | `0` | Cantos do fundo do bloco (0–100). Use com `background`. |
| `onTap` | `"open"` \| `"refresh"` \| `"none"` | `"none"` | `open` abre o app; `refresh` recarrega o widget. Blocos `refresh` ignoram e sempre recarregam. |
| `align` | `"start"` \| `"center"` \| `"end"` | `"start"` | Alinhamento horizontal do bloco na coluna. Em `row`, quem manda é `horizontalAlign`. |
| `grow` | booleano | `false` | **Só dentro de `row`**: ocupa o espaço restante da linha (como `flex-grow`). Ignorado fora de `row`. |

**Formato de espaçamento** (`margin`/`padding`, em dp, 0–200):

- número: todos os lados — `"margin": 8`
- objeto: `{ "horizontal": 12, "vertical": 5 }` ou
  `{ "top": 4, "start": 8, "end": 0, "bottom": 2 }`.
  `horizontal`/`vertical` são a base; `start`/`end`/`top`/`bottom` explícitos
  sobrescrevem. Chaves ausentes valem 0.

### 4.2 `text` — texto estático

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `text` | string | — | **Obrigatório** (até 300 chars). |
| `size` | número (sp) | `14` | Tamanho da fonte (4–160). |
| `color` | cor | `foreground` | Cor do texto. |
| `weight` | `"normal"` \| `"medium"` \| `"bold"` | `"normal"` | Peso da fonte. |
| `font` | `"sans"` \| `"serif"` \| `"mono"` \| `"cursive"` | `"sans"` | Família (somente fontes do sistema). |
| `italic` | booleano | `false` | Itálico. |
| `underline` | booleano | `false` | Sublinhado. |
| `strike` | booleano | `false` | Riscado. |
| `maxLines` | inteiro | `1` | Linhas máximas (0–20; `0` = ilimitado). |

```json
{ "type": "text", "text": "Faltam", "size": 12, "color": "#7C6B45", "margin": { "top": 2 } }
```

### 4.3 `countdown` — contagem de dias

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `target` | string ISO-8601 | — | **Obrigatório**: `2026-12-29`, `2026-12-29T09:00:00`, `2026-12-29T09:00:00-03:00` ou `...Z`. Só data = meia-noite no fuso do aparelho. |
| `format` | string | `"{days} dias"` | Texto com o marcador `{days}`, substituído pelos dias de calendário restantes. |
| `formatOne` | string | `"{days} dia"` ou `format` | Usado quando falta exatamente 1 dia. Se omitido: vira `"{days} dia"` somente se `format` for o padrão; caso contrário é igual a `format` (cuide do singular manualmente, ex.: `"Falta {days} dia"`). |
| `whenDone` | string | `"É hoje!"` | Texto exibido no dia do evento (0 dias) e depois. Use algo atemporal ("Boa viagem!", "Aproveite!"). |
| `size` | número (sp) | `28` | Tamanho da fonte (4–160). |
| `color` | cor | `accent` | Cor do texto. |
| `weight` | idem `text` | `"bold"` | Peso. |
| `font`, `italic`, `underline`, `strike`, `maxLines` | idem `text` | — | Tipografia. |

A contagem é por **dias de calendário** no fuso do aparelho: vendo em 14/12,
alvo 29/12 → `15`. No dia 29/12 → 0 → mostra `whenDone`.

```json
{ "type": "countdown", "target": "2026-12-29", "format": "{days} dias", "formatOne": "{days} dia", "whenDone": "Boa viagem!", "size": 38 }
```

### 4.4 `dots` — pontinhos (um por dia restante)

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `target` | string ISO-8601 | — | **Obrigatório** (mesma regra do countdown). |
| `perRow` | inteiro | `5` | Pontos por linha (1–10). |
| `max` | inteiro | `15` | Máximo de pontos (1–60, mas limitado a `perRow × 10` para caber em até 10 linhas). |
| `size` | número (sp) | `16` | Tamanho dos pontos (4–80): quanto maior, maiores os círculos e o espaçamento. |
| `color` | cor | `accent` | Cor dos pontos. |
| `weight` | idem `text` | `"bold"` | Peso (afeta a espessura do glifo). |

A grade ocupa **100% da largura do bloco**: `perRow` colunas de largura igual,
com cada ponto centralizado na sua coluna. O bloco **sempre desenha `max` pontos**
(em `linhas = ceil(max / perRow)` linhas; se `max` não for múltiplo de `perRow`,
as células que sobram ficam sem ponto). Os primeiros `min(dias restantes, max)`
pontos ficam **cheios** ("●") e o restante fica **vazado** ("○") — os pontos
**não somem** com o tempo, viram contorno, então a grade nunca muda de tamanho
nem de altura. Ex.: `perRow: 8, max: 15` → 2 linhas (8 + 7 pontos + 1 célula sem
ponto); com 15 dias, 15 cheios; com 14 dias, 14 cheios + o último vazado; com 0
dias ou menos, todos vazados (a grade continua no lugar). Altura ≈
`linhas × size × 1.05` dp (2 linhas com size 18 ≈ 40dp; conte isso no layout).
O tamanho visual do círculo cresce junto com `size`; o vazado usa o mesmo `color`
com traço mais fino.

```json
{ "type": "dots", "target": "2026-12-29", "perRow": 5, "max": 15, "size": 26 }
```

### 4.5 `items` — lista de tarefas com status

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `items` | array | — | **Obrigatório**, 1–10 itens. Cada item é uma string (`"QA"`) ou objeto `{ "label": "...", "value": "...", "done": false }`. `label` vazio é ignorado. |
| `size` | número (sp) | `13` | Fonte do bullet e do label (4–80). |
| `valueSize` | número (sp) | `12` | Fonte do valor à direita (4–80). |
| `color` | cor | `foreground` | Cor do label de item pendente. |
| `valueColor` | cor | `muted` | Cor do valor de item pendente. |
| `doneColor` | cor | `accent` | Cor de bullet + label + valor quando `done: true`. |
| `bulletColor` | cor | `muted` | Cor do bullet de item pendente. |
| `bulletDone` | string | `"✓"` | Glifo do item concluído (até 4 chars). |
| `bulletPending` | string | `"•"` | Glifo do item pendente (até 4 chars). |
| `strikeDone` | booleano | `false` | Risca o label do item concluído. |

Layout de cada linha: bullet · label (ocupa o espaço restante, 1 linha) · valor
à direita (1 linha, negrito se concluído). Altura ≈ `itens × (size × 1.4 + 4)` dp
(3 itens com size 13 ≈ 66dp).

```json
{
  "type": "items",
  "margin": { "top": 8 },
  "size": 13,
  "items": [
    { "label": "QA", "value": "concluído", "done": true },
    { "label": "Pricing page", "value": "em andamento" },
    { "label": "Press kit", "value": "a fazer" }
  ]
}
```

### 4.6 `row` — linha horizontal

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `children` | array | — | **Obrigatório**, 1–10 blocos. Permitidos: `text`, `countdown`, `refresh`, `spacer`. |
| `horizontalAlign` | `"start"` \| `"center"` \| `"end"` | `"start"` | Alinhamento dos filhos na linha. |
| `verticalAlign` | `"top"` \| `"center"` \| `"bottom"` | `"center"` | Alinhamento vertical dos filhos. |

Use `"grow": true` em **um** filho (normalmente um `text`) para ele ocupar a
largura restante e empurrar os demais para a direita — é assim que se faz
"título + ↻". Vários filhos com `grow` dividem o espaço igualmente.

```json
{
  "type": "row",
  "children": [
    { "type": "text", "text": "Praia", "size": 20, "weight": "bold", "onTap": "open", "grow": true },
    { "type": "refresh", "size": 17, "color": "#7C6B45" }
  ]
}
```

### 4.7 `refresh` — botão/ícone de atualizar

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `text` | string | `"↻"` | Glifo exibido (até 4 chars). |
| `size` | número (sp) | `17` | Tamanho (6–80). |
| `color` | cor | `muted` | Cor. |
| `weight` | idem `text` | `"bold"` | Peso. |

Sempre dispara a atualização ao toque (ignora `onTap`). Aceita `padding`,
`margin`, `background`, `cornerRadius` para virar um botão maior.

### 4.8 `spacer` — espaço

| Campo | Tipo | Padrão | Descrição |
| --- | --- | --- | --- |
| `height` | número (dp) | — | Se omitido: **flexível** — ocupa toda a sobra vertical e empurra o que vem depois para a base. Se informado (0–100): espaço fixo dessa altura. |

Dentro de `row`, use `spacer` **sem** `height` (espaço flexível que empurra os
próximos filhos). Vários spacers flexíveis na coluna dividem a sobra em partes
iguais. Dica: para centralizar verticalmente um bloco na sobra (ex.: os `dots`
entre a data e a base), coloque um `spacer` antes e outro depois. O vão visual
não é exatamente o spacer: a linha de texto dos dots tem um espaço fantasma
acima/abaixo do círculo e o `padding.bottom` do cartão soma no vão de baixo.
Por isso o perfil `praia` usa `padding: { "horizontal": 16, "top": 12, "bottom": 7 }`
— ajuste o `bottom` em passos de 1–2dp até os dois vãos ficarem iguais.

---

## 5. Tamanhos, altura e dicas de layout

- **2x2** (quadradinho, na maioria dos celulares): ~190–210dp de largura × ~200–210dp de altura.
- **4x2** (faixa larga): ~400–420dp de largura × ~200–210dp de altura.
- Altura aproximada de texto no Glance: ~`size × 1.1–1.2` dp por linha (use 1.2
  nas contas e deixe folga). Ex.: 20sp ≈ 24dp; 38sp ≈ 44dp; 12sp ≈ 14dp; uma linha
  de `dots` ocupa ~`size × 1.05` dp. Some todos os blocos + alturas de
  `items`/`dots` + `padding` do cartão + `margin` dos blocos e deixe ~8–10dp de folga.
- Não há escala automática de fonte entre tamanhos de widget: dimensione para o
  tamanho-alvo. Para widgets que podem ser redimensionados, prefira folga e use
  `{ "type": "spacer" }` antes do último bloco para ancorá-lo na base.
- Exemplo de conta (perfil `praia` em 2x2): `FALTAM` 12sp ≈ 14 + countdown 34sp ≈ 40
  + data 11sp ≈ 14 + dots 18sp × 2 linhas ≈ 40 + padding vertical 19 ≈ 127dp fixos;
  o restante (~80dp) é dividido igualmente entre os dois `spacer` (≈40dp acima e
  ≈40dp abaixo dos dots). Sempre valide no aparelho: o tamanho real depende da
  fonte do sistema e do widget escolhido.
- `maxLines: 1` corta o excesso; mantenha textos curtos em 2x2.
- Contraste: escolha `background`, `foreground`, `muted` e `accent` legíveis
  juntos (ex.: fundo claro com texto escuro; fundo escuro com texto claro).
- Fontes: apenas as do sistema (`sans`, `serif`, `mono`, `cursive`). Não há
  fontes customizadas, imagens, gráficos ou HTML.
- Limites rígidos (erro de validação se violar): 10 blocos na raiz, 10 filhos em
  `row`, 10 itens em `items`. Um bloco `row` conta como 1 bloco na raiz.

---

## 6. Exemplos completos

### 6.1 Bundle com dois widgets (exemplo canônico do app)

```json
{
  "widgets": [
    {
      "id": "praia",
      "name": "Praia 🌴",
      "layout": "blocks",
      "background": "#B51F55",
      "foreground": "#FFFFFF",
      "muted": "#F4B5C8",
      "accent": "#FFD0A8",
      "cornerRadius": 24,
      "padding": {
        "horizontal": 16,
        "top": 12,
        "bottom": 7
      },
      "blocks": [
        {
          "type": "text",
          "text": "FALTAM",
          "size": 12,
          "color": "#F4B5C8",
          "margin": {
            "top": 2
          }
        },
        {
          "type": "countdown",
          "target": "2026-12-29",
          "format": "{days} dias",
          "formatOne": "{days} dia",
          "whenDone": "Boa viagem!",
          "size": 34,
          "weight": "bold",
          "color": "#FFFFFF"
        },
        {
          "type": "text",
          "text": "29 DE DEZEMBRO",
          "size": 11,
          "color": "#F4B5C8"
        },
        {
          "type": "spacer"
        },
        {
          "type": "dots",
          "target": "2026-12-29",
          "perRow": 8,
          "max": 15,
          "size": 18,
          "color": "#FFD0A8"
        },
        {
          "type": "spacer"
        }
      ]
    },
    {
      "id": "lancamento",
      "name": "Lançamento 14/01",
      "layout": "blocks",
      "background": "#17171C",
      "foreground": "#F5F5F7",
      "muted": "#9A9AA5",
      "accent": "#FF7A45",
      "cornerRadius": 24,
      "padding": {
        "horizontal": 16,
        "vertical": 12
      },
      "blocks": [
        {
          "type": "row",
          "children": [
            {
              "type": "text",
              "text": "Lançamento 14/01",
              "size": 18,
              "weight": "bold",
              "onTap": "open",
              "grow": true
            },
            {
              "type": "refresh",
              "size": 17
            }
          ]
        },
        {
          "type": "text",
          "text": "Time Produto",
          "size": 12,
          "color": "#9A9AA5",
          "margin": {
            "top": 1
          }
        },
        {
          "type": "countdown",
          "target": "2027-01-14T09:00:00-03:00",
          "format": "Faltam {days} dias",
          "formatOne": "Falta {days} dia",
          "whenDone": "É hoje!",
          "size": 15,
          "weight": "bold",
          "background": "#3A2A24",
          "cornerRadius": 12,
          "padding": {
            "horizontal": 12,
            "vertical": 5
          },
          "margin": {
            "top": 8
          }
        },
        {
          "type": "items",
          "margin": {
            "top": 8
          },
          "size": 13,
          "valueSize": 12,
          "items": [
            {
              "label": "QA",
              "value": "concluído",
              "done": true
            },
            {
              "label": "Pricing page",
              "value": "em andamento"
            },
            {
              "label": "Press kit",
              "value": "a fazer"
            }
          ]
        },
        {
          "type": "spacer"
        },
        {
          "type": "text",
          "text": "Anything Widget • widget.json",
          "size": 10,
          "color": "#9A9AA5",
          "margin": {
            "top": 6
          }
        }
      ]
    }
  ]
}
```

### 6.2 Trechos prontos para compor

Cabeçalho centralizado com fonte serifada:

```json
{ "type": "text", "text": "Prova de Cálculo", "size": 22, "weight": "bold", "font": "serif", "align": "center" }
```

Pílula de destaque com contagem:

```json
{
  "type": "countdown",
  "target": "2027-03-10T08:00:00-03:00",
  "format": "Faltam {days} dias",
  "formatOne": "Falta {days} dia",
  "whenDone": "Boa prova!",
  "size": 18,
  "weight": "bold",
  "align": "center",
  "background": "#23324A",
  "cornerRadius": 14,
  "padding": { "horizontal": 14, "vertical": 8 },
  "margin": { "top": 6 }
}
```

Rodapé fixo na base (empurrado por um spacer flexível):

```json
{ "type": "spacer" },
{ "type": "text", "text": "Atualizado pelo Anything Widget", "size": 10, "color": "#8892A6", "align": "center" }
```

Lista de compras com itens riscados quando prontos:

```json
{ "type": "items", "size": 14, "valueSize": 11, "bulletPending": "○", "bulletDone": "●", "strikeDone": true,
  "items": [ { "label": "Protetor solar", "done": true }, { "label": "Dólar", "value": "câmbio" }, "Carregador" ] }
```

---

## 7. Como o usuário aplica

1. **No app (sem PC):** abrir Anything Widget → colar o JSON no campo `widget.json` →
   **Salvar e atualizar**. Adicionar o widget na home (botão "Adicionar à tela inicial"
   ou segurar a home → Widgets → Anything Widget). Para trocar qual perfil cada
   widget usa: seção **Widgets na tela inicial** → tocar no perfil desejado.
   Widget recém-adicionado pega o primeiro perfil livre automaticamente.
2. **Com ADB (com o repo):** salvar o JSON em `widget.json` e rodar
   `scripts/push-widget.ps1` (Windows) ou `scripts/push-widget.sh` (Linux/macOS)
   — ou `-WidgetId <id> -Profile <perfil>` / `--widget-id <id> --profile <perfil>`
   para também vincular um widget a um perfil. O script valida a sintaxe, envia e
   recarrega.
3. O widget também atualiza sozinho a cada ~15 min, ao tocar em ↻ e ao abrir o app.

---

## 8. Erros comuns (evite)

- Vírgula sobrando antes de `}` ou `]` → JSON inválido.
- `"size": "20sp"` → use `"size": 20`.
- `"weight": true` em filho de `row` → use `"grow": true` (`weight` é só tipografia:
  `"normal"`, `"medium"`, `"bold"`).
- `"cornerRadius": "12dp"` → use número.
- Passar de 10 blocos na raiz / 10 filhos em `row` / 10 itens em `items`.
- Colocar `row`, `items` ou `dots` dentro de `row` (só `text`, `countdown`,
  `refresh`, `spacer`).
- `spacer` com `height` dentro de `row`.
- `countdown` ou `dots` sem `target`; data fora do formato ISO-8601.
- `id` duplicado ou com espaço/acento.
- Layout que não cabe no tamanho-alvo (texto cortado ou última linha de pontos
  sumindo). Refaça a conta da §5 e diminua `size`/`margin`/`padding`.

## 9. Checklist antes de responder

- [ ] Devolvi **um único JSON completo** em um bloco de código?
- [ ] Mantive todos os perfis e `id`s existentes (mudei só o pedido)?
- [ ] JSON sem comentários, sem vírgula sobrando, sem chave duplicada?
- [ ] ≤ 10 blocos na raiz, ≤ 10 filhos em `row`, ≤ 10 itens em `items`?
- [ ] A altura estimada cabe no tamanho-alvo (2x2 ≈ 200×205dp; 4x2 ≈ 410×205dp)?
- [ ] Contraste de cores ok e textos curtos com `maxLines: 1`?
- [ ] Expliquei em 1–2 linhas como aplicar e o que mudou?
