package com.montagnad.anythingwidget.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class WidgetConfigTest {

    private val saoPaulo: ZoneId = ZoneId.of("America/Sao_Paulo")

    // ----- exemplo embutido / bundle -----

    @Test
    fun sampleBundleParsesAndMatchesRootWidgetJson() {
        val asset = File("src/main/assets/sample_widget.json")
        assertTrue("asset de exemplo deve existir", asset.isFile)
        val bundle = ConfigBundle.parse(asset.readText(Charsets.UTF_8), saoPaulo)

        assertEquals(listOf("praia", "lancamento"), bundle.profiles.map { it.id })

        val praia = bundle.profiles[0]
        assertEquals("Praia 🌴", praia.name)
        assertEquals(WidgetLayout.BLOCKS, praia.config.layout)
        assertEquals(0xFFB51F55.toInt(), praia.config.colors.background)
        assertEquals(Spacing(start = 16f, top = 12f, end = 16f, bottom = 7f), praia.config.padding)
        assertEquals(6, praia.config.blocks.size)

        val label = praia.config.blocks[0] as TextBlock
        assertEquals("FALTAM", label.text)
        assertEquals(12f, label.size)
        assertEquals(0xFFF4B5C8.toInt(), label.color)
        assertEquals(Spacing(top = 2f), label.style.margin)

        val countdown = praia.config.blocks[1] as CountdownBlock
        assertEquals(Instant.parse("2026-12-29T03:00:00Z"), countdown.target)
        assertEquals("{days} dias", countdown.format)
        assertEquals("{days} dia", countdown.formatOne)
        assertEquals("Boa viagem!", countdown.whenDone)
        assertEquals(34f, countdown.size)
        assertEquals(FontWeightKind.BOLD, countdown.weight)
        assertEquals(0xFFFFFFFF.toInt(), countdown.color)

        val date = praia.config.blocks[2] as TextBlock
        assertEquals("29 DE DEZEMBRO", date.text)
        assertEquals(11f, date.size)

        assertTrue("spacer antes dos dots para centralizar a sobra", praia.config.blocks[3] is SpacerBlock)
        val dots = praia.config.blocks[4] as DotsBlock
        assertEquals(Instant.parse("2026-12-29T03:00:00Z"), dots.target)
        assertEquals(8, dots.perRow)
        assertEquals(15, dots.max)
        assertEquals(18f, dots.size)
        assertEquals(0xFFFFD0A8.toInt(), dots.color)
        assertTrue("spacer depois dos dots para centralizar a sobra", praia.config.blocks[5] is SpacerBlock)

        val lancamento = bundle.profiles[1]
        assertEquals("Lançamento 14/01", lancamento.name)
        assertEquals(WidgetLayout.BLOCKS, lancamento.config.layout)
        assertEquals(6, lancamento.config.blocks.size)
        val items = lancamento.config.blocks[3] as ItemsBlock
        assertEquals(3, items.items.size)
        assertTrue(items.items[0].done)
        assertEquals("concluído", items.items[0].value)
        val pill = lancamento.config.blocks[2] as CountdownBlock
        assertEquals("Faltam {days} dias", pill.format)
        assertEquals("Falta {days} dia", pill.formatOne)
        assertEquals(0xFF3A2A24.toInt(), pill.style.background)
        assertEquals(12f, pill.style.cornerRadius)

        val rootConfig = File("../widget.json")
        if (rootConfig.isFile) {
            val fromRoot = ConfigBundle.parse(rootConfig.readText(Charsets.UTF_8), saoPaulo)
            assertEquals("widget.json da raiz deve ficar em sincronia com o asset", bundle, fromRoot)
        }
    }

    @Test
    fun bundleSupportsMultipleProfilesAndSingleConfigFallback() {
        val bundle = ConfigBundle.parse(
            """
            {"widgets":[
              {"id":"a","name":"Perfil A","blocks":[{"type":"text","text":"oi"}]},
              {"id":"b","layout":"list","title":"Perfil B"}
            ]}
            """.trimIndent()
        )
        assertEquals(listOf("a", "b"), bundle.profiles.map { it.id })
        assertEquals("Perfil A", bundle.profiles[0].name)
        assertEquals(WidgetLayout.BLOCKS, bundle.profiles[0].config.layout)
        assertEquals(FontWeightKind.NORMAL, (bundle.profiles[0].config.blocks[0] as TextBlock).weight)
        assertEquals("Perfil B", bundle.profiles[1].name)
        assertEquals(WidgetLayout.LIST, bundle.profiles[1].config.layout)

        // sem id/name: usa fallback
        val generated = ConfigBundle.parse("""{"widgets":[{"layout":"list","title":"Sem id"}]}""")
        assertEquals(listOf("widget-1"), generated.profiles.map { it.id })
        assertEquals("Sem id", generated.profiles[0].name)

        // config única (sem "widgets") vira perfil "default"
        val solo = ConfigBundle.parse("""{"layout":"list","title":"Solo"}""")
        assertEquals(1, solo.profiles.size)
        assertEquals("default", solo.profiles[0].id)
        assertEquals("Solo", solo.profiles[0].name)

        val soloWithId = ConfigBundle.parse("""{"id":"meu-widget","name":"Meu","layout":"list","title":"Solo"}""")
        assertEquals("meu-widget", soloWithId.profiles[0].id)
        assertEquals("Meu", soloWithId.profiles[0].name)
    }

    @Test
    fun bundleRejectsInvalidOrDuplicateIdsAndBadWidgets() {
        assertTrue(
            assertThrows(ConfigException::class.java) {
                ConfigBundle.parse("""{"widgets":[{"id":"a"},{"id":"a"}]}""")
            }.message!!.contains("id duplicado")
        )
        assertTrue(
            assertThrows(ConfigException::class.java) {
                ConfigBundle.parse("""{"widgets":[{"id":"com espaço"}]}""")
            }.message!!.contains("id inválido")
        )
        assertTrue(
            assertThrows(ConfigException::class.java) {
                ConfigBundle.parse("""{"widgets":[]}""")
            }.message!!.contains("não pode ser vazio")
        )
        assertThrows(ConfigException::class.java) { ConfigBundle.parse("""{"widgets":{}}""") }
        assertThrows(ConfigException::class.java) { ConfigBundle.parse("""{"widgets":[{"id":"a","blocks":"x"}]}""") }
    }

    @Test
    fun chooseProfileIdRespectsBindingsAndAutoAssigns() {
        val profiles = listOf(
            WidgetProfile("a", "A", WidgetConfig.DEFAULT),
            WidgetProfile("b", "B", WidgetConfig.DEFAULT),
            WidgetProfile("c", "C", WidgetConfig.DEFAULT),
        )
        // binding válido é mantido
        assertEquals("b", chooseProfileId(profiles, "b", setOf("a")))
        // sem binding: primeiro perfil livre
        assertEquals("a", chooseProfileId(profiles, null, emptySet()))
        assertEquals("b", chooseProfileId(profiles, null, setOf("a")))
        // binding apontando para perfil que sumiu do bundle: realoca
        assertEquals("c", chooseProfileId(profiles, "removido", setOf("a", "b")))
        // todos ocupados: cai no primeiro
        assertEquals("a", chooseProfileId(profiles, "removido", setOf("a", "b", "c")))
        assertEquals("a", chooseProfileId(profiles, "a", setOf("b", "c")))
        assertEquals("default", chooseProfileId(emptyList(), null, emptySet()))
    }

    // ----- layout "blocks" -----

    @Test
    fun blocksLayoutParsesStylesAndTypography() {
        val config = WidgetConfig.parse(
            """
            {
              "layout": "blocks",
              "background": "#000000",
              "cornerRadius": 16,
              "padding": 10,
              "blocks": [
                {
                  "type": "text",
                  "text": "Olá",
                  "size": 22,
                  "color": "#FF0000",
                  "weight": "medium",
                  "font": "serif",
                  "italic": true,
                  "underline": true,
                  "align": "center",
                  "maxLines": 0,
                  "margin": { "top": 4, "horizontal": 2 },
                  "padding": 6,
                  "background": "#112233",
                  "cornerRadius": 10,
                  "onTap": "open"
                },
                { "type": "text", "text": "Direita", "align": "right", "strike": true }
              ]
            }
            """.trimIndent()
        )
        assertEquals(WidgetLayout.BLOCKS, config.layout)
        assertEquals(16f, config.cornerRadius)
        assertEquals(Spacing(10f, 10f, 10f, 10f), config.padding)
        assertEquals(2, config.blocks.size)

        val t = config.blocks[0] as TextBlock
        assertEquals("Olá", t.text)
        assertEquals(22f, t.size)
        assertEquals(0xFFFF0000.toInt(), t.color)
        assertEquals(FontWeightKind.MEDIUM, t.weight)
        assertEquals(FontKind.SERIF, t.font)
        assertTrue(t.italic)
        assertTrue(t.underline)
        assertFalse(t.strike)
        assertEquals(0, t.maxLines)
        assertEquals(HorizontalAlign.CENTER, t.style.align)
        assertEquals(Spacing(start = 2f, top = 4f, end = 2f, bottom = 0f), t.style.margin)
        assertEquals(Spacing(6f, 6f, 6f, 6f), t.style.padding)
        assertEquals(0xFF112233.toInt(), t.style.background)
        assertEquals(10f, t.style.cornerRadius)
        assertEquals(TapAction.OPEN_APP, t.style.onTap)

        val right = config.blocks[1] as TextBlock
        assertEquals(HorizontalAlign.END, right.style.align)
        assertTrue(right.strike)
        assertEquals(14f, right.size)
        assertNull(right.color)
    }

    @Test
    fun blocksLayoutAutoDetectsBlocksWithoutLayoutField() {
        val config = WidgetConfig.parse("""{"blocks":[{"type":"text","text":"auto"}]}""")
        assertEquals(WidgetLayout.BLOCKS, config.layout)
        assertEquals(1, config.blocks.size)
    }

    @Test
    fun blocksLayoutRejectsInvalidStructure() {
        fun fails(json: String): String =
            assertThrows(ConfigException::class.java) { WidgetConfig.parse(json) }.message ?: ""

        assertTrue(fails("""{"layout":"blocks"}""").contains("exige o array"))
        assertTrue(fails("""{"layout":"blocks","blocks":[]}""").contains("não pode ser vazio"))
        assertTrue(fails("""{"blocks":[{"type":"voar"}]}""").contains("Tipo de bloco desconhecido"))
        assertTrue(fails("""{"blocks":[{"type":"text"}]}""").contains("exige \"text\""))
        assertTrue(fails("""{"blocks":[{"type":"text","text":"x","weight":"pesado"}]}""").contains("weight inválido"))
        assertTrue(fails("""{"blocks":[{"type":"text","text":"x","font":"comic"}]}""").contains("font inválido"))
        assertTrue(fails("""{"blocks":[{"type":"text","text":"x","align":"justify"}]}""").contains("align inválido"))
        assertTrue(fails("""{"blocks":[{"type":"text","text":"x","onTap":"explodir"}]}""").contains("onTap inválido"))
        assertTrue(fails("""{"blocks":[{"type":"countdown"}]}""").contains("exige \"target\""))
        assertTrue(fails("""{"blocks":[{"type":"countdown","target":"14/01/2027"}]}""").contains("target inválido"))
        assertTrue(fails("""{"blocks":[{"type":"dots"}]}""").contains("exige \"target\""))
        assertTrue(fails("""{"blocks":[{"type":"items","items":[]}]}""").contains("pelo menos um item"))
        assertTrue(fails("""{"blocks":[{"type":"items","items":[{"label":"x"}]},{"type":"row","children":[{"type":"dots","target":"2026-12-29"}]}]}""").contains("não é permitido dentro de row"))
        assertTrue(fails("""{"blocks":[{"type":"row","children":[]}]}""").contains("pelo menos um filho"))
        assertTrue(fails("""{"blocks":[{"type":"row","children":[{"type":"spacer","height":8}]}]}""").contains("sem \"height\""))
        assertTrue(fails("""{"blocks":[{},{}]}""").contains("precisa ser um objeto com \"type\""))

        // 11 blocos na raiz: erro
        val eleven = (1..11).joinToString(",") { """{"type":"text","text":"t$it"}""" }
        assertTrue(fails("""{"blocks":[$eleven]}""").contains("no máximo 10"))

        // 11 itens no bloco items: erro
        val items11 = (1..11).joinToString(",") { """{"label":"i$it"}""" }
        assertTrue(fails("""{"blocks":[{"type":"items","items":[$items11]}]}""").contains("no máximo 10 itens"))
    }

    @Test
    fun countdownDotsItemsRefreshAndSpacerBlocksParse() {
        val config = WidgetConfig.parse(
            """
            {
              "blocks": [
                { "type": "countdown", "target": "2026-12-29", "format": "Faltam {days}", "whenDone": "Acabou", "size": 30 },
                { "type": "countdown", "target": "2026-12-29", "format": "X {days} dias", "formatOne": "X {days} dia" },
                { "type": "dots", "target": "2026-12-29", "perRow": 4, "max": 99, "size": 20, "color": "#112233" },
                { "type": "dots", "target": "2026-12-29" },
                { "type": "items", "items": [ "simples", { "label": "QA", "value": "ok", "done": true } ], "size": 15, "valueSize": 11, "doneColor": "#00FF00", "strikeDone": true, "bulletDone": "x", "bulletPending": "-" },
                { "type": "refresh", "text": "R", "size": 20, "onTap": "open" },
                { "type": "spacer", "height": 12 },
                { "type": "spacer" },
                { "type": "row", "horizontalAlign": "end", "verticalAlign": "bottom", "children": [
                    { "type": "text", "text": "A", "grow": true },
                    { "type": "spacer" },
                    { "type": "countdown", "target": "2026-12-29", "size": 12 }
                ]}
              ]
            }
            """.trimIndent(),
            saoPaulo,
        )
        val blocks = config.blocks
        assertEquals(9, blocks.size)

        val first = blocks[0] as CountdownBlock
        assertEquals("Faltam {days}", first.format)
        assertEquals("Faltam {days}", first.formatOne) // formatOne omitido com format custom => igual ao format
        assertEquals("Acabou", first.whenDone)
        assertEquals(30f, first.size)
        assertEquals(28f, (blocks[1] as CountdownBlock).size)

        val dots = blocks[2] as DotsBlock
        assertEquals(4, dots.perRow)
        assertEquals(40, dots.max) // limitado a perRow × 10 (máx. 10 linhas no Column) = 40
        assertEquals(20f, dots.size)
        assertEquals(0xFF112233.toInt(), dots.color)
        val defaultDots = blocks[3] as DotsBlock
        assertEquals(5, defaultDots.perRow)
        assertEquals(15, defaultDots.max)
        assertEquals(16f, defaultDots.size)

        val items = blocks[4] as ItemsBlock
        assertEquals(2, items.items.size)
        assertFalse(items.items[0].done)
        assertTrue(items.items[1].done)
        assertEquals(15f, items.size)
        assertEquals(11f, items.valueSize)
        assertEquals(0xFF00FF00.toInt(), items.doneColor)
        assertTrue(items.strikeDone)
        assertEquals("x", items.bulletDone)
        assertEquals("-", items.bulletPending)

        val refresh = blocks[5] as RefreshBlock
        assertEquals("R", refresh.text)
        assertEquals(20f, refresh.size)
        assertEquals(TapAction.REFRESH, refresh.style.onTap) // refresh sempre recarrega

        assertEquals(12f, (blocks[6] as SpacerBlock).height)
        assertNull((blocks[7] as SpacerBlock).height)

        val row = blocks[8] as RowBlock
        assertEquals(HorizontalAlign.END, row.horizontalAlign)
        assertEquals(VerticalKind.BOTTOM, row.verticalAlign)
        assertEquals(3, row.children.size)
        assertTrue((row.children[0] as TextBlock).style.grow)
        assertTrue(row.children[1] is SpacerBlock)
        assertEquals(12f, (row.children[2] as CountdownBlock).size)
    }

    // ----- layouts legados (list / countdown) -----

    @Test
    fun layoutAndDotsAreParsedWithDefaultsAndValidation() {
        val default = WidgetConfig.parse("{}")
        assertEquals(WidgetLayout.LIST, default.layout)
        assertNull(default.dots)

        val countdown = WidgetConfig.parse("""{"layout":"countdown","dots":{}}""")
        assertEquals(WidgetLayout.COUNTDOWN, countdown.layout)
        assertEquals(Dots(perRow = 5, max = 15), countdown.dots)

        val custom = WidgetConfig.parse("""{"layout":"COUNTDOWN","dots":{"perRow":4,"max":20}}""")
        assertEquals(WidgetLayout.COUNTDOWN, custom.layout)
        assertEquals(Dots(perRow = 4, max = 20), custom.dots)

        val clamped = WidgetConfig.parse("""{"dots":{"perRow":0,"max":999}}""")
        assertEquals(Dots(perRow = 1, max = 60), clamped.dots)

        val error = assertThrows(ConfigException::class.java) { WidgetConfig.parse("""{"layout":"grade"}""") }
        assertTrue(error.message!!.contains("layout inválido"))
    }

    @Test
    fun legacyCountdownLayoutStillParses() {
        val config = WidgetConfig.parse(
            """
            {"layout":"countdown","title":"Praia","subtitle":"29 de dez.","countdown":{"target":"2026-12-29"},"dots":{"perRow":5,"max":15}}
            """.trimIndent(),
            saoPaulo,
        )
        assertEquals(WidgetLayout.COUNTDOWN, config.layout)
        assertEquals("Praia", config.title)
        assertEquals(Instant.parse("2026-12-29T03:00:00Z"), config.countdown!!.target)
        assertEquals(Dots(5, 15), config.dots)
    }

    @Test
    fun invalidJsonThrowsFriendlyError() {
        val error = assertThrows(ConfigException::class.java) { WidgetConfig.parse("{ \"title\": ") }
        assertTrue(error.message!!.startsWith("JSON inválido"))
        assertThrows(ConfigException::class.java) { WidgetConfig.parse("   ") }
    }

    @Test
    fun missingFieldsFallBackToDefaults() {
        val config = WidgetConfig.parse("{}")
        assertEquals("Anything Widget", config.title)
        assertEquals("", config.subtitle)
        assertEquals(WidgetConfig.DEFAULT_COLORS, config.colors)
        assertTrue(config.items.isEmpty())
        assertNull(config.countdown)
        assertEquals("", config.footer)
        assertEquals(WidgetLayout.LIST, config.layout)
        assertTrue(config.blocks.isEmpty())
        assertEquals(24f, config.cornerRadius)
        assertNull(config.padding)
    }

    @Test
    fun countdownAcceptsOffsetLocalDateTimeAndDate() {
        fun targetOf(value: String): Instant {
            val config = WidgetConfig.parse("""{"countdown":{"target":"$value"}}""", saoPaulo)
            return config.countdown!!.target
        }
        assertEquals(Instant.parse("2027-01-14T12:00:00Z"), targetOf("2027-01-14T09:00:00-03:00"))
        assertEquals(Instant.parse("2027-01-14T12:00:00Z"), targetOf("2027-01-14T09:00:00"))
        assertEquals(Instant.parse("2027-01-14T03:00:00Z"), targetOf("2027-01-14"))
    }

    @Test
    fun countdownWithoutTargetOrWithBadTargetFails() {
        assertThrows(ConfigException::class.java) { WidgetConfig.parse("""{"countdown":{"label":"x"}}""") }
        assertThrows(ConfigException::class.java) { WidgetConfig.parse("""{"countdown":{"target":"14/01/2027"}}""") }
    }

    @Test
    fun countdownDefaultsLabelAndFinishedText() {
        val config = WidgetConfig.parse("""{"countdown":{"target":"2027-01-14"}}""", saoPaulo)
        assertEquals("Faltam", config.countdown!!.label)
        assertEquals("Chegou a hora!", config.countdown!!.finishedText)
    }

    @Test
    fun itemsAcceptStringsObjectsAndAreCapped() {
        val entries = buildString {
            append("\"primeiro\", ")
            append("{\"label\":\"  \"}, ")
            append("{\"label\":\"QA\",\"value\":123,\"done\":true}, ")
            repeat(20) { append("\"item $it\", ") }
            append("\"último\"")
        }
        val config = WidgetConfig.parse("""{"items":[$entries]}""")
        assertEquals(WidgetConfig.MAX_ITEMS, config.items.size)
        assertEquals(WidgetItem("primeiro"), config.items[0])
        assertEquals(WidgetItem("QA", "123", true), config.items[1])
        assertFalse(config.items.any { it.label.isBlank() })
    }

    @Test
    fun colorsAreParsedAndInvalidOnesFallBack() {
        assertEquals(0xFFFF7A45.toInt(), parseColor("#FF7A45", 0))
        assertEquals(0xFF112233.toInt(), parseColor("112233", 0))
        assertEquals(0x80112233.toInt(), parseColor("#80112233", 0))
        assertEquals(0xFFFF0000.toInt(), parseColor("#f00", 0))
        assertEquals(0x12345678, parseColor("não-é-cor", 0x12345678))
        assertEquals(0x12345678, parseColor("", 0x12345678))
        assertEquals(0x12345678, parseColor("#12345", 0x12345678))
        assertNull(parseColorOrNull("zzz"))
        assertEquals(0xFFABCDEF.toInt(), parseColorOrNull("#abcdef"))

        val config = WidgetConfig.parse("""{"background":"#000000","foreground":"zzz","accent":"#f00"}""")
        assertEquals(0xFF000000.toInt(), config.colors.background)
        assertEquals(WidgetConfig.DEFAULT_COLORS.foreground, config.colors.foreground)
        assertEquals(0xFFFF0000.toInt(), config.colors.accent)
    }

    @Test
    fun formatRemainingCoversAllRanges() {
        assertEquals("", formatRemaining(0))
        assertEquals("", formatRemaining(-10))
        assertEquals("<1min", formatRemaining(59))
        assertEquals("12min", formatRemaining(12 * 60 + 30))
        assertEquals("4h 5min", formatRemaining(4 * 3600 + 5 * 60 + 59))
        assertEquals("12d 3h", formatRemaining(12 * 86_400L + 3 * 3600 + 59 * 60))
    }

    @Test
    fun displaySwitchesToFinishedText() {
        val countdown = Countdown("Faltam", Instant.parse("2027-01-14T12:00:00Z"), "É hoje!")
        val before = countdown.display(Instant.parse("2027-01-01T12:00:00Z"))
        assertEquals(CountdownText("Faltam", "13d 0h", false), before)

        val after = countdown.display(Instant.parse("2027-01-14T12:00:00Z"))
        assertEquals(CountdownText("", "É hoje!", true), after)
    }

    @Test
    fun daysRemainingUsesCalendarDays() {
        val target = LocalDate.of(2026, 12, 29).atStartOfDay(saoPaulo).toInstant()
        fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Instant =
            java.time.ZonedDateTime.of(y, m, d, h, min, 0, 0, saoPaulo).toInstant()

        assertEquals(15, daysRemaining(target, at(2026, 12, 14, 15, 30), saoPaulo))
        assertEquals(15, daysRemaining(target, at(2026, 12, 14, 0, 0), saoPaulo))
        assertEquals(1, daysRemaining(target, at(2026, 12, 28, 23, 59), saoPaulo))
        assertEquals(0, daysRemaining(target, at(2026, 12, 29, 0, 0), saoPaulo))
        assertEquals(0, daysRemaining(target, at(2026, 12, 29, 23, 59), saoPaulo))
        assertEquals(-1, daysRemaining(target, at(2026, 12, 30, 8, 0), saoPaulo))
    }

    @Test
    fun countdownHeadlineHandlesSingularPluralAndFinished() {
        assertEquals("15 dias", countdownHeadline(15))
        assertEquals("2 dias", countdownHeadline(2))
        assertEquals("1 dia", countdownHeadline(1))
        assertEquals("", countdownHeadline(0))
        assertEquals("", countdownHeadline(-3))
    }

    @Test
    fun dotRowsBuildsThreeRowsOfFiveForFifteenDays() {
        val dots = Dots(perRow = 5, max = 15)
        assertEquals(
            "● ● ● ● ●\n● ● ● ● ●\n● ● ● ● ●",
            dotRows(15, dots),
        )
        assertEquals(3, dotRows(15, dots).lines().size)
        assertTrue(dotRows(15, dots).lines().all { it.split(" ").size == 5 })

        assertEquals("● ● ● ● ●\n● ● ● ● ●\n● ● ● ●", dotRows(14, dots))
        assertEquals("●", dotRows(1, dots))
        assertEquals("", dotRows(0, dots))
        assertEquals("", dotRows(-2, dots))

        assertEquals(dotRows(15, dots), dotRows(40, dots))
        assertEquals("● ● ● ● ● ● ●\n● ● ● ● ● ● ●\n● ● ● ● ● ●", dotRows(20, Dots(perRow = 7, max = 20)))
    }

    @Test
    fun dotGridTurnsElapsedDotsHollowWithoutShrinkingTheGrid() {
        val dots = Dots(perRow = 5, max = 15)

        // 15 dias: 3 linhas de 5, tudo cheio
        val grid15 = dotGrid(15, dots)
        assertEquals(3, grid15.size)
        assertTrue(grid15.all { row -> row.all { it == DotState.FILLED } })

        // 14 dias: a última célula vira vazada; a grade continua 3x5
        val grid14 = dotGrid(14, dots)
        assertEquals(3, grid14.size)
        assertEquals(
            listOf(DotState.FILLED, DotState.FILLED, DotState.FILLED, DotState.FILLED, DotState.HOLLOW),
            grid14[2],
        )

        // 1 dia: 1 cheio + 4 vazados na primeira linha, o resto vazado
        val grid1 = dotGrid(1, dots)
        assertEquals(
            listOf(DotState.FILLED, DotState.HOLLOW, DotState.HOLLOW, DotState.HOLLOW, DotState.HOLLOW),
            grid1[0],
        )
        assertEquals(14, grid1.flatten().count { it == DotState.HOLLOW })

        // 0 ou negativo: todos vazados, grade do mesmo tamanho
        val grid0 = dotGrid(0, dots)
        assertEquals(3, grid0.size)
        assertTrue(grid0.all { row -> row.all { it == DotState.HOLLOW } })
        assertEquals(grid0, dotGrid(-3, dots))

        // mais dias que o máximo: tudo cheio (limitado a 15)
        assertEquals(grid15, dotGrid(40, dots))

        // max não múltiplo de perRow: sobra célula NONE no fim (não desenha nada)
        val grid20 = dotGrid(20, Dots(perRow = 7, max = 20))
        assertEquals(3, grid20.size)
        assertEquals(7, grid20[0].count { it == DotState.FILLED })
        assertEquals(7, grid20[1].count { it == DotState.FILLED })
        assertEquals(6, grid20[2].count { it == DotState.FILLED })
        assertEquals(DotState.NONE, grid20[2][6])

        // perfil praia: perRow 8, max 15 -> 2 linhas (8 + 7 pontos + 1 NONE)
        val praia = Dots(perRow = 8, max = 15)
        val praia15 = dotGrid(15, praia)
        assertEquals(2, praia15.size)
        assertEquals(8, praia15[0].count { it == DotState.FILLED })
        assertEquals(7, praia15[1].count { it == DotState.FILLED })
        assertEquals(DotState.NONE, praia15[1][7])

        // amanhã (14 dias): o 15º ponto fica vazado e a célula extra continua NONE
        val praia14 = dotGrid(14, praia)
        assertEquals(DotState.FILLED, praia14[1][5])
        assertEquals(DotState.HOLLOW, praia14[1][6])
        assertEquals(DotState.NONE, praia14[1][7])
    }

    @Test
    fun dotsBlockCapsMaxAtTenRows() {
        // perRow 1 => no máximo 10 linhas/pontos
        assertEquals(10, (WidgetConfig.parse("""{"blocks":[{"type":"dots","target":"2026-12-29","perRow":1,"max":60}]}""").blocks[0] as DotsBlock).max)
        // perRow 5 => 50
        assertEquals(50, (WidgetConfig.parse("""{"blocks":[{"type":"dots","target":"2026-12-29","perRow":5,"max":60}]}""").blocks[0] as DotsBlock).max)
        // padrão continua 15
        assertEquals(15, (WidgetConfig.parse("""{"blocks":[{"type":"dots","target":"2026-12-29"}]}""").blocks[0] as DotsBlock).max)
    }

    @Test
    fun maxVisibleItemsRespectsAvailableHeight() {
        assertEquals(0, maxVisibleItems(200f, false, false, false, 0))
        val compact = maxVisibleItems(110f, hasSubtitle = false, hasCountdown = false, hasFooter = false, totalItems = 10)
        assertEquals(2, compact)
        val withExtras = maxVisibleItems(150f, hasSubtitle = true, hasCountdown = true, hasFooter = true, totalItems = 10)
        assertTrue(withExtras in 0..1)
        assertTrue(maxVisibleItems(260f, true, true, true, 3) == 3)
        val defaultZone = ZoneOffset.UTC
        assertTrue(parseTarget("2027-01-14T09:00:00Z", defaultZone) == Instant.parse("2027-01-14T09:00:00Z"))
    }

    @Test
    fun maxVisibleItemsNeverExceedsGlanceContainerLimit() {
        assertEquals(5, maxVisibleItems(600f, hasSubtitle = true, hasCountdown = true, hasFooter = true, totalItems = 12))
        assertEquals(9, maxVisibleItems(600f, hasSubtitle = false, hasCountdown = false, hasFooter = false, totalItems = 12))
        assertEquals(6, maxVisibleItems(600f, hasSubtitle = true, hasCountdown = false, hasFooter = true, totalItems = 12))
        assertEquals(8, maxVisibleItems(600f, hasSubtitle = false, hasCountdown = true, hasFooter = false, totalItems = 12))

        fun childrenFor(height: Float, subtitle: Boolean, countdown: Boolean, footer: Boolean, total: Int): Int {
            val items = maxVisibleItems(height, subtitle, countdown, footer, total)
            return 1 + (if (subtitle) 1 else 0) + (if (countdown) 1 else 0) + items + (if (footer) 2 else 0)
        }
        for (height in listOf(80f, 110f, 140f, 180f, 250f, 400f, 800f)) {
            for (s in listOf(false, true)) for (c in listOf(false, true)) for (f in listOf(false, true)) {
                val children = childrenFor(height, s, c, f, 12)
                assertTrue("filhos=$children (h=$height s=$s c=$c f=$f)", children <= MAX_CONTAINER_CHILDREN)
            }
        }
    }

    @Test
    fun blendColorMixesChannels() {
        // fração 0 = só o fundo; fração 1 = só a cor da frente
        assertEquals(0xFFFFFFFF.toInt(), blendColor(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(0xFF808080.toInt(), blendColor(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0xFFFF0000.toInt(), blendColor(0xFFFF0000.toInt(), 0xFF0000FF.toInt(), 1f))
        assertEquals(0xFF0000FF.toInt(), blendColor(0xFFFF0000.toInt(), 0xFF0000FF.toInt(), 0f))
        // 18% de #FF7A45 sobre #17171C (R 64.76 -> 65, G 40.82 -> 41, B 35.38 -> 35)
        assertEquals(0xFF412923.toInt(), blendColor(0xFFFF7A45.toInt(), 0xFF17171C.toInt(), 0.18f))
    }
}
