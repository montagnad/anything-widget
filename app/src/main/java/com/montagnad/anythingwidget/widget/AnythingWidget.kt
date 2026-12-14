package com.montagnad.anythingwidget.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontFamily
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.montagnad.anythingwidget.MainActivity
import com.montagnad.anythingwidget.data.Block
import com.montagnad.anythingwidget.data.BlockStyle
import com.montagnad.anythingwidget.data.ConfigBundle
import com.montagnad.anythingwidget.data.ConfigEvents
import com.montagnad.anythingwidget.data.ConfigRepository
import com.montagnad.anythingwidget.data.CountdownBlock
import com.montagnad.anythingwidget.data.DotState
import com.montagnad.anythingwidget.data.Dots
import com.montagnad.anythingwidget.data.DotsBlock
import com.montagnad.anythingwidget.data.FontKind
import com.montagnad.anythingwidget.data.FontWeightKind
import com.montagnad.anythingwidget.data.HorizontalAlign
import com.montagnad.anythingwidget.data.ItemsBlock
import com.montagnad.anythingwidget.data.LoadedProfile
import com.montagnad.anythingwidget.data.RefreshBlock
import com.montagnad.anythingwidget.data.RowBlock
import com.montagnad.anythingwidget.data.SpacerBlock
import com.montagnad.anythingwidget.data.Spacing
import com.montagnad.anythingwidget.data.TapAction
import com.montagnad.anythingwidget.data.TextBlock
import com.montagnad.anythingwidget.data.VerticalKind
import com.montagnad.anythingwidget.data.WidgetColors
import com.montagnad.anythingwidget.data.WidgetConfig
import com.montagnad.anythingwidget.data.WidgetItem
import com.montagnad.anythingwidget.data.WidgetLayout
import com.montagnad.anythingwidget.data.WidgetProfile
import com.montagnad.anythingwidget.data.blendColor
import com.montagnad.anythingwidget.data.countdownHeadline
import com.montagnad.anythingwidget.data.daysRemaining
import com.montagnad.anythingwidget.data.display
import com.montagnad.anythingwidget.data.dotGrid
import com.montagnad.anythingwidget.data.dotRows
import com.montagnad.anythingwidget.data.maxVisibleItems
import java.time.Instant
import java.time.ZoneId

class AnythingWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = (id as? AppWidgetId)?.appWidgetId ?: -1
        val appContext = context.applicationContext
        val initialRevision = ConfigEvents.revision.value
        val initial = loadProfile(appContext, appWidgetId)

        provideContent {
            val revision by ConfigEvents.revision.collectAsState()
            var loaded by remember { mutableStateOf(initial) }
            // Recarrega bundle + perfil sempre que ConfigEvents.bump() for chamado
            // (a sessão do Glance continua viva, então não basta reexecutar provideGlance).
            LaunchedEffect(revision) {
                if (revision != initialRevision) {
                    loaded = loadProfile(appContext, appWidgetId)
                }
            }
            WidgetContent(loaded.profile.config)
        }
    }
}

private suspend fun loadProfile(context: Context, appWidgetId: Int): LoadedProfile = try {
    ConfigRepository(context).loadForWidget(appWidgetId)
} catch (e: Exception) {
    val fallback = WidgetProfile("default", "Anything Widget", WidgetConfig.DEFAULT)
    LoadedProfile(fallback, ConfigBundle(listOf(fallback)), "padrão", 0L, e.message)
}

/**
 * Recarrega a configuração e atualiza todos os widgets. Use SEMPRE esta função
 * (em vez de chamar updateAll direto) para que o JSON e o binding sejam relidos
 * mesmo com uma sessão do Glance ainda aberta.
 */
suspend fun refreshAllWidgets(context: Context) {
    ConfigEvents.bump()
    AnythingWidget().updateAll(context.applicationContext)
}

/** Ação do botão ↻: recarrega a fonte ativa e redesenha todos os widgets. */
class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        refreshAllWidgets(context)
    }
}

/**
 * Atenção: o overload ColorProvider(Int) do Glance trata o Int como @ColorRes
 * (ID de recurso), não como ARGB! Por isso encapsulamos sempre em Color(argb)
 * (androidx.compose.ui.graphics.Color). Passar ARGB direto faz o launcher tentar
 * resolver um recurso do pacote 0xff e falhar ("No package ID ff found for resource ID 0xff...").
 */
private fun color(argb: Int): ColorProvider = ColorProvider(Color(argb))

/**
 * O Glance traduz Column/Row para LinearLayout no RemoteViews, que aceita no
 * máximo 10 filhos diretos por container (os parsers validam isso nos layouts).
 */
@Composable
private fun WidgetContent(config: WidgetConfig) {
    when (config.layout) {
        WidgetLayout.LIST -> ListLayout(config)
        WidgetLayout.COUNTDOWN -> CountdownLayout(config)
        WidgetLayout.BLOCKS -> BlocksLayout(config)
    }
}

// ===========================================================================
// Layout "blocks" (v2)
// ===========================================================================

@Composable
private fun BlocksLayout(config: WidgetConfig) {
    val colors = config.colors
    val rootPadding = config.padding ?: Spacing(start = 16f, top = 12f, end = 16f, bottom = 12f)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(config.cornerRadius.dp)
            .background(color(colors.background))
            .padding(rootPadding.start.dp, rootPadding.top.dp, rootPadding.end.dp, rootPadding.bottom.dp),
        verticalAlignment = Alignment.Top,
    ) {
        config.blocks.forEach { block ->
            if (block is SpacerBlock && block.height == null) {
                // Spacer flexível: ocupa o espaço restante e empurra o resto para a base.
                Spacer(GlanceModifier.defaultWeight())
            } else {
                ColumnBlock(block, colors)
            }
        }
    }
}

@Composable
private fun ColumnBlock(block: Block, colors: WidgetColors) {
    when (block) {
        is SpacerBlock -> Spacer(GlanceModifier.height((block.height ?: 0f).dp))
        is TextBlock -> BlockShell(block.style, fillWidth = true) { m -> TextBlockContent(block, colors, m) }
        is CountdownBlock -> BlockShell(block.style, fillWidth = true) { m -> CountdownBlockContent(block, colors, m) }
        is DotsBlock -> BlockShell(block.style, fillWidth = true) { m -> DotsBlockContent(block, colors, m) }
        is ItemsBlock -> BlockShell(block.style, fillWidth = true) { m -> ItemsBlockContent(block, colors, m) }
        is RefreshBlock -> BlockShell(block.style, fillWidth = true) { m -> RefreshBlockContent(block, colors, m) }
        is RowBlock -> BlockShell(block.style, fillWidth = true) { m -> RowBlockContent(block, colors, m) }
    }
}

@Composable
private fun RowBlockContent(block: RowBlock, colors: WidgetColors, modifier: GlanceModifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = when (block.horizontalAlign) {
            HorizontalAlign.START -> Alignment.Start
            HorizontalAlign.CENTER -> Alignment.CenterHorizontally
            HorizontalAlign.END -> Alignment.End
        },
        verticalAlignment = when (block.verticalAlign) {
            VerticalKind.TOP -> Alignment.Top
            VerticalKind.CENTER -> Alignment.CenterVertically
            VerticalKind.BOTTOM -> Alignment.Bottom
        },
    ) {
        block.children.forEach { child -> RowChild(child, colors) }
    }
}

@Composable
private fun RowScope.RowChild(block: Block, colors: WidgetColors) {
    val weighted = if (block.style.grow) GlanceModifier.defaultWeight() else GlanceModifier
    when (block) {
        is SpacerBlock -> Spacer(GlanceModifier.defaultWeight())
        is TextBlock -> BlockShell(block.style, fillWidth = false, outerModifier = weighted) { m -> TextBlockContent(block, colors, m) }
        is CountdownBlock -> BlockShell(block.style, fillWidth = false, outerModifier = weighted) { m -> CountdownBlockContent(block, colors, m) }
        is RefreshBlock -> BlockShell(block.style, fillWidth = false, outerModifier = weighted) { m -> RefreshBlockContent(block, colors, m) }
        else -> Unit
    }
}

/**
 * Casca comum de um bloco: margem (fora) → clique → alinhamento → fundo/canto →
 * padding (dentro). O conteúdo recebe o modificador interno pronto.
 */
@Composable
private fun BlockShell(
    style: BlockStyle,
    fillWidth: Boolean,
    outerModifier: GlanceModifier = GlanceModifier,
    content: @Composable (GlanceModifier) -> Unit,
) {
    var outer = outerModifier
    if (fillWidth) outer = outer.fillMaxWidth()
    if (!style.margin.isZero) {
        outer = outer.padding(style.margin.start.dp, style.margin.top.dp, style.margin.end.dp, style.margin.bottom.dp)
    }
    if (style.onTap != TapAction.NONE) {
        outer = outer.clickable(tapAction(style.onTap))
    }
    Box(modifier = outer, contentAlignment = style.align.toBoxAlignment()) {
        var inner: GlanceModifier = GlanceModifier
        if (style.background != null) {
            if (style.cornerRadius > 0f) inner = inner.cornerRadius(style.cornerRadius.dp)
            inner = inner.background(color(style.background))
        }
        if (!style.padding.isZero) {
            inner = inner.padding(style.padding.start.dp, style.padding.top.dp, style.padding.end.dp, style.padding.bottom.dp)
        }
        content(inner)
    }
}

private fun tapAction(tap: TapAction): Action = when (tap) {
    TapAction.OPEN_APP -> actionStartActivity<MainActivity>()
    TapAction.REFRESH -> actionRunCallback<RefreshAction>()
    TapAction.NONE -> actionRunCallback<RefreshAction>()
}

@Composable
private fun TextBlockContent(block: TextBlock, colors: WidgetColors, modifier: GlanceModifier) {
    val textModifier = if (block.style.align != HorizontalAlign.START && block.style.background == null) {
        modifier.fillMaxWidth()
    } else {
        modifier
    }
    Text(
        text = block.text,
        modifier = textModifier,
        style = buildTextStyle(
            size = block.size,
            colorInt = block.color ?: colors.foreground,
            weight = block.weight,
            font = block.font,
            italic = block.italic,
            underline = block.underline,
            strike = block.strike,
            align = block.style.align,
        ),
        maxLines = block.maxLines.toGlanceMaxLines(),
    )
}

@Composable
private fun CountdownBlockContent(block: CountdownBlock, colors: WidgetColors, modifier: GlanceModifier) {
    val days = daysRemaining(block.target, Instant.now(), ZoneId.systemDefault())
    val text = if (days > 0) {
        val template = if (days == 1L) block.formatOne else block.format
        template.replace("{days}", days.toString())
    } else {
        block.whenDone
    }
    Text(
        text = text,
        modifier = modifier,
        style = buildTextStyle(
            size = block.size,
            colorInt = block.color ?: colors.accent,
            weight = block.weight,
            font = block.font,
            italic = block.italic,
            underline = block.underline,
            strike = block.strike,
            align = block.style.align,
        ),
        maxLines = block.maxLines.toGlanceMaxLines(),
    )
}

@Composable
private fun DotsBlockContent(block: DotsBlock, colors: WidgetColors, modifier: GlanceModifier) {
    val days = daysRemaining(block.target, Instant.now(), ZoneId.systemDefault())
    val grid = dotGrid(days, Dots(block.perRow, block.max))
    if (grid.isEmpty()) return
    val dotColor = block.color ?: colors.accent
    val filledStyle = buildTextStyle(
        size = block.size,
        colorInt = dotColor,
        weight = block.weight,
        font = FontKind.SANS,
        italic = false,
        underline = false,
        strike = false,
        align = HorizontalAlign.CENTER,
    )
    val hollowStyle = buildTextStyle(
        size = block.size,
        colorInt = dotColor,
        weight = FontWeightKind.NORMAL,
        font = FontKind.SANS,
        italic = false,
        underline = false,
        strike = false,
        align = HorizontalAlign.CENTER,
    )
    // Grade com colunas de largura igual ocupando 100% da largura do bloco;
    // cada linha é um filho do Column (máx. 10 linhas garantido no parser).
    // Pontos que "já passaram" continuam no lugar como contorno (○), então o
    // grid nunca muda de tamanho ao longo dos dias.
    Column(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        grid.forEach { row ->
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                row.forEach { state ->
                    Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        when (state) {
                            DotState.FILLED -> Text(text = "●", style = filledStyle, maxLines = 1)
                            DotState.HOLLOW -> Text(text = "○", style = hollowStyle, maxLines = 1)
                            DotState.NONE -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemsBlockContent(block: ItemsBlock, colors: WidgetColors, modifier: GlanceModifier) {
    val normalColor = block.color ?: colors.foreground
    val valueColor = block.valueColor ?: colors.muted
    val doneColor = block.doneColor ?: colors.accent
    val bulletColor = block.bulletColor ?: colors.muted

    Column(modifier = modifier, verticalAlignment = Alignment.Top) {
        block.items.forEach { item ->
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (item.done) block.bulletDone else block.bulletPending,
                    style = buildTextStyle(
                        size = block.size,
                        colorInt = if (item.done) doneColor else bulletColor,
                        weight = FontWeightKind.BOLD,
                        font = FontKind.SANS,
                        italic = false,
                        underline = false,
                        strike = false,
                        align = HorizontalAlign.START,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = item.label,
                    modifier = GlanceModifier
                        .defaultWeight()
                        .padding(start = 8.dp),
                    style = buildTextStyle(
                        size = block.size,
                        colorInt = if (item.done) doneColor else normalColor,
                        weight = FontWeightKind.NORMAL,
                        font = FontKind.SANS,
                        italic = false,
                        underline = false,
                        strike = item.done && block.strikeDone,
                        align = HorizontalAlign.START,
                    ),
                    maxLines = 1,
                )
                if (item.value.isNotEmpty()) {
                    Text(
                        text = item.value,
                        modifier = GlanceModifier.padding(start = 8.dp),
                        style = buildTextStyle(
                            size = block.valueSize,
                            colorInt = if (item.done) doneColor else valueColor,
                            weight = if (item.done) FontWeightKind.BOLD else FontWeightKind.NORMAL,
                            font = FontKind.SANS,
                            italic = false,
                            underline = false,
                            strike = false,
                            align = HorizontalAlign.START,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun RefreshBlockContent(block: RefreshBlock, colors: WidgetColors, modifier: GlanceModifier) {
    Text(
        text = block.text,
        modifier = modifier,
        style = buildTextStyle(
            size = block.size,
            colorInt = block.color ?: colors.muted,
            weight = block.weight,
            font = FontKind.SANS,
            italic = false,
            underline = false,
            strike = false,
            align = HorizontalAlign.START,
        ),
        maxLines = 1,
    )
}

private fun buildTextStyle(
    size: Float,
    colorInt: Int,
    weight: FontWeightKind,
    font: FontKind,
    italic: Boolean,
    underline: Boolean,
    strike: Boolean,
    align: HorizontalAlign,
): TextStyle {
    val decoration = when {
        underline && strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
        underline -> TextDecoration.Underline
        strike -> TextDecoration.LineThrough
        else -> TextDecoration.None
    }
    val glanceWeight: FontWeight = when (weight) {
        FontWeightKind.NORMAL -> FontWeight.Normal
        FontWeightKind.MEDIUM -> FontWeight.Medium
        FontWeightKind.BOLD -> FontWeight.Bold
    }
    val glanceFont: FontFamily = when (font) {
        FontKind.SANS -> FontFamily.SansSerif
        FontKind.SERIF -> FontFamily.Serif
        FontKind.MONO -> FontFamily.Monospace
        FontKind.CURSIVE -> FontFamily.Cursive
    }
    return TextStyle(
        color = color(colorInt),
        fontSize = size.sp,
        fontWeight = glanceWeight,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        textAlign = when (align) {
            HorizontalAlign.START -> TextAlign.Start
            HorizontalAlign.CENTER -> TextAlign.Center
            HorizontalAlign.END -> TextAlign.End
        },
        textDecoration = decoration,
        fontFamily = glanceFont,
    )
}

private fun HorizontalAlign.toBoxAlignment(): Alignment = when (this) {
    HorizontalAlign.START -> Alignment.TopStart
    HorizontalAlign.CENTER -> Alignment.TopCenter
    HorizontalAlign.END -> Alignment.TopEnd
}

private fun Int.toGlanceMaxLines(): Int = if (this <= 0) Int.MAX_VALUE else this.coerceAtLeast(1)

// ===========================================================================
// Layout legado "list"
// ===========================================================================

@Composable
private fun ListLayout(config: WidgetConfig) {
    val size = LocalSize.current
    val colors = config.colors
    val countdown = config.countdown?.display(Instant.now())
    val visibleItems = maxVisibleItems(
        heightDp = size.height.value,
        hasSubtitle = config.subtitle.isNotEmpty(),
        hasCountdown = countdown != null,
        hasFooter = config.footer.isNotEmpty(),
        totalItems = config.items.size,
    )
    val pillColor = blendColor(colors.accent, colors.background, 0.18f)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(color(colors.background))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TitleRow(config, colors, 18.sp)

        if (config.subtitle.isNotEmpty()) {
            Text(
                text = config.subtitle,
                modifier = GlanceModifier.padding(top = 2.dp),
                style = TextStyle(color = color(colors.muted), fontSize = 12.sp),
                maxLines = 1,
            )
        }

        if (countdown != null) {
            Box(
                modifier = GlanceModifier
                    .padding(top = 8.dp)
                    .cornerRadius(12.dp)
                    .background(color(pillColor))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                val pillText = if (countdown.finished) countdown.value else "${countdown.label} ${countdown.value}"
                Text(
                    text = pillText,
                    style = TextStyle(
                        color = color(colors.accent),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }

        config.items.take(visibleItems).forEach { item ->
            ItemRow(item, colors)
        }

        if (config.footer.isNotEmpty()) {
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = config.footer,
                modifier = GlanceModifier.padding(top = 6.dp),
                style = TextStyle(color = color(colors.muted), fontSize = 10.sp),
                maxLines = 1,
            )
        }
    }
}

// ===========================================================================
// Layout legado "countdown" (preset do cartão quadrado)
// ===========================================================================

@Composable
private fun CountdownLayout(config: WidgetConfig) {
    val size = LocalSize.current
    val colors = config.colors
    val large = size.width.value >= 240f && size.height.value >= 280f
    val countdown = config.countdown
    val remaining = countdown?.let { daysRemaining(it.target, Instant.now(), ZoneId.systemDefault()) }
    val dotsText = if (remaining != null && remaining > 0 && config.dots != null) {
        dotRows(remaining, config.dots)
    } else {
        ""
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(color(colors.background))
            .padding(horizontal = 16.dp, vertical = if (large) 16.dp else 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        TitleRow(config, colors, if (large) 24.sp else 20.sp)

        if (countdown != null && remaining != null) {
            if (remaining > 0) {
                if (countdown.label.isNotEmpty()) {
                    Text(
                        text = countdown.label,
                        modifier = GlanceModifier.padding(top = if (large) 8.dp else 2.dp),
                        style = TextStyle(
                            color = color(colors.muted),
                            fontSize = if (large) 14.sp else 12.sp,
                        ),
                        maxLines = 1,
                    )
                }
                Text(
                    text = countdownHeadline(remaining),
                    modifier = GlanceModifier.padding(top = if (large) 2.dp else 0.dp),
                    style = TextStyle(
                        color = color(colors.accent),
                        fontSize = if (large) 52.sp else 40.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            } else {
                Text(
                    text = countdown.finishedText,
                    modifier = GlanceModifier.padding(top = if (large) 12.dp else 6.dp),
                    style = TextStyle(
                        color = color(colors.accent),
                        fontSize = if (large) 40.sp else 26.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
        }

        if (config.subtitle.isNotEmpty()) {
            Text(
                text = config.subtitle,
                modifier = GlanceModifier.padding(top = if (large) 4.dp else 0.dp),
                style = TextStyle(
                    color = color(colors.muted),
                    fontSize = if (large) 14.sp else 12.sp,
                ),
                maxLines = 1,
            )
        }

        if (dotsText.isNotEmpty()) {
            Text(
                text = dotsText,
                modifier = GlanceModifier.padding(top = if (large) 10.dp else 5.dp),
                style = TextStyle(
                    color = color(colors.accent),
                    fontSize = if (large) 14.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = dotsText.lines().size,
            )
        }

        if (config.footer.isNotEmpty()) {
            Spacer(GlanceModifier.defaultWeight())
            Text(
                text = config.footer,
                modifier = GlanceModifier.padding(top = 6.dp),
                style = TextStyle(color = color(colors.muted), fontSize = 10.sp),
                maxLines = 1,
            )
        }
    }
}

// ===========================================================================
// Componentes compartilhados dos layouts legados
// ===========================================================================

@Composable
private fun TitleRow(config: WidgetConfig, colors: WidgetColors, fontSize: TextUnit) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = config.title,
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity<MainActivity>()),
            style = TextStyle(
                color = color(colors.foreground),
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        RefreshButton(colors)
    }
}

@Composable
private fun ItemRow(item: WidgetItem, colors: WidgetColors) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (item.done) "✓" else "•",
            style = TextStyle(
                color = color(if (item.done) colors.accent else colors.muted),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Text(
            text = item.label,
            modifier = GlanceModifier
                .defaultWeight()
                .padding(start = 8.dp),
            style = TextStyle(
                color = color(if (item.done) colors.muted else colors.foreground),
                fontSize = 13.sp,
            ),
            maxLines = 1,
        )
        if (item.value.isNotEmpty()) {
            Text(
                text = item.value,
                modifier = GlanceModifier.padding(start = 8.dp),
                style = TextStyle(
                    color = color(if (item.done) colors.accent else colors.muted),
                    fontSize = 12.sp,
                    fontWeight = if (item.done) FontWeight.Bold else FontWeight.Normal,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun RefreshButton(colors: WidgetColors) {
    Box(
        modifier = GlanceModifier
            .cornerRadius(14.dp)
            .padding(6.dp)
            .clickable(actionRunCallback<RefreshAction>()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "↻",
            style = TextStyle(
                color = color(colors.muted),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}
