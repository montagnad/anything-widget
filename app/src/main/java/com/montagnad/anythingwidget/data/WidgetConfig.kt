package com.montagnad.anythingwidget.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.roundToInt

/** Erro de validação do JSON de configuração do widget. */
class ConfigException(message: String) : Exception(message)

enum class WidgetLayout { LIST, COUNTDOWN, BLOCKS }

data class WidgetItem(
    val label: String,
    val value: String = "",
    val done: Boolean = false,
)

data class Countdown(
    val label: String,
    val target: Instant,
    val finishedText: String,
)

data class CountdownText(
    val label: String,
    val value: String,
    val finished: Boolean,
)

data class WidgetColors(
    val background: Int,
    val foreground: Int,
    val muted: Int,
    val accent: Int,
)

/** Grade de pontinhos do layout legado "countdown": um ponto por dia restante. */
data class Dots(
    val perRow: Int = 5,
    val max: Int = 15,
)

// ---------------------------------------------------------------------------
// Layout "blocks" (v2): blocos declarativos com estilo por elemento
// ---------------------------------------------------------------------------

enum class HorizontalAlign { START, CENTER, END }
enum class VerticalKind { TOP, CENTER, BOTTOM }
enum class FontKind { SANS, SERIF, MONO, CURSIVE }
enum class FontWeightKind { NORMAL, MEDIUM, BOLD }
enum class TapAction { NONE, OPEN_APP, REFRESH }

/** Espaçamentos em dp. */
data class Spacing(
    val start: Float = 0f,
    val top: Float = 0f,
    val end: Float = 0f,
    val bottom: Float = 0f,
) {
    val isZero: Boolean get() = start == 0f && top == 0f && end == 0f && bottom == 0f
}

/** Propriedades visuais comuns a qualquer bloco. */
data class BlockStyle(
    val margin: Spacing = Spacing(),
    val padding: Spacing = Spacing(),
    val background: Int? = null,
    val cornerRadius: Float = 0f,
    val onTap: TapAction = TapAction.NONE,
    /** Só dentro de row: true faz o bloco ocupar o espaço restante (como flex-grow). */
    val grow: Boolean = false,
    val align: HorizontalAlign = HorizontalAlign.START,
)

sealed interface Block {
    val style: BlockStyle
}

data class TextBlock(
    val text: String,
    val size: Float = 14f,
    val color: Int? = null,
    val weight: FontWeightKind = FontWeightKind.NORMAL,
    val font: FontKind = FontKind.SANS,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val maxLines: Int = 1,
    override val style: BlockStyle = BlockStyle(),
) : Block

data class CountdownBlock(
    val target: Instant,
    val format: String = "{days} dias",
    val formatOne: String = "{days} dia",
    val whenDone: String = "É hoje!",
    val size: Float = 28f,
    val color: Int? = null,
    val weight: FontWeightKind = FontWeightKind.BOLD,
    val font: FontKind = FontKind.SANS,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val maxLines: Int = 1,
    override val style: BlockStyle = BlockStyle(),
) : Block

data class DotsBlock(
    val target: Instant,
    val perRow: Int = 5,
    val max: Int = 15,
    val size: Float = 16f,
    val color: Int? = null,
    val weight: FontWeightKind = FontWeightKind.BOLD,
    override val style: BlockStyle = BlockStyle(),
) : Block

data class ItemsBlock(
    val items: List<WidgetItem>,
    val size: Float = 13f,
    val valueSize: Float = 12f,
    val color: Int? = null,
    val valueColor: Int? = null,
    val doneColor: Int? = null,
    val bulletColor: Int? = null,
    val bulletDone: String = "✓",
    val bulletPending: String = "•",
    val strikeDone: Boolean = false,
    override val style: BlockStyle = BlockStyle(),
) : Block

data class RowBlock(
    val children: List<Block>,
    val horizontalAlign: HorizontalAlign = HorizontalAlign.START,
    val verticalAlign: VerticalKind = VerticalKind.CENTER,
    override val style: BlockStyle = BlockStyle(),
) : Block

data class RefreshBlock(
    val text: String = "↻",
    val size: Float = 17f,
    val color: Int? = null,
    val weight: FontWeightKind = FontWeightKind.BOLD,
    override val style: BlockStyle = BlockStyle(),
) : Block

data class SpacerBlock(
    /** null = flexível (empurra o que vem depois para a base). */
    val height: Float? = null,
    override val style: BlockStyle = BlockStyle(),
) : Block

// ---------------------------------------------------------------------------
// Modelo principal
// ---------------------------------------------------------------------------

data class WidgetConfig(
    val title: String,
    val subtitle: String,
    val colors: WidgetColors,
    val items: List<WidgetItem>,
    val countdown: Countdown?,
    val footer: String,
    val layout: WidgetLayout = WidgetLayout.LIST,
    val dots: Dots? = null,
    val blocks: List<Block> = emptyList(),
    val cornerRadius: Float = 24f,
    val padding: Spacing? = null,
) {
    companion object {
        const val MAX_ITEMS = 12
        const val MAX_BLOCK_ITEMS = 10

        val DEFAULT_COLORS = WidgetColors(
            background = 0xFF17171C.toInt(),
            foreground = 0xFFF5F5F7.toInt(),
            muted = 0xFF9A9AA5.toInt(),
            accent = 0xFFFF7A45.toInt(),
        )

        val DEFAULT = WidgetConfig(
            title = "Anything Widget",
            subtitle = "",
            colors = DEFAULT_COLORS,
            items = emptyList(),
            countdown = null,
            footer = "",
        )

        /**
         * Lê e valida um JSON de widget (ou uma entrada de "widgets" de um bundle).
         * Lança [ConfigException] com mensagem amigável quando algo está inválido.
         */
        @Throws(ConfigException::class)
        fun parse(json: String, zone: ZoneId = ZoneId.systemDefault()): WidgetConfig =
            parseObject(parseRoot(json), zone)

        @Throws(ConfigException::class)
        fun parseObject(root: JSONObject, zone: ZoneId = ZoneId.systemDefault()): WidgetConfig {
            val title = root.optText("title").ifEmpty { DEFAULT.title }.take(60)
            val subtitle = root.optText("subtitle").take(90)
            val colors = WidgetColors(
                background = parseColor(root.optText("background"), DEFAULT_COLORS.background),
                foreground = parseColor(root.optText("foreground"), DEFAULT_COLORS.foreground),
                muted = parseColor(root.optText("muted"), DEFAULT_COLORS.muted),
                accent = parseColor(root.optText("accent"), DEFAULT_COLORS.accent),
            )

            val hasBlocks = root.has("blocks") && !root.isNull("blocks")
            val layout = parseLayout(root, hasBlocks)
            val blocks = if (layout == WidgetLayout.BLOCKS) parseBlocks(root, zone) else emptyList()

            return WidgetConfig(
                title = title,
                subtitle = subtitle,
                colors = colors,
                items = parseItems(root),
                countdown = parseCountdown(root, zone),
                footer = root.optText("footer").take(80),
                layout = layout,
                dots = parseDots(root),
                blocks = blocks,
                cornerRadius = root.optFloat("cornerRadius", 24f, 0f, 100f),
                padding = if (root.has("padding") && !root.isNull("padding")) parseSpacing(root.opt("padding")) else null,
            )
        }

        private fun parseLayout(root: JSONObject, hasBlocks: Boolean): WidgetLayout {
            val raw = root.optText("layout").lowercase()
            return when (raw) {
                "" -> if (hasBlocks) WidgetLayout.BLOCKS else WidgetLayout.LIST
                "list" -> WidgetLayout.LIST
                "countdown" -> WidgetLayout.COUNTDOWN
                "blocks" -> WidgetLayout.BLOCKS
                else -> throw ConfigException("layout inválido (\"$raw\"). Use \"blocks\", \"countdown\" ou \"list\".")
            }
        }

        private fun parseDots(root: JSONObject): Dots? {
            val obj = root.optJSONObject("dots") ?: return null
            val perRow = obj.optInt("perRow", 5).coerceIn(1, 10)
            val max = obj.optInt("max", 15).coerceIn(1, 60)
            return Dots(perRow = perRow, max = max)
        }

        private fun parseItems(root: JSONObject): List<WidgetItem> {
            val array = root.optJSONArray("items") ?: return emptyList()
            val out = ArrayList<WidgetItem>()
            for (i in 0 until array.length()) {
                if (out.size >= MAX_ITEMS) break
                when (val entry = array.opt(i)) {
                    is JSONObject -> {
                        val label = entry.optText("label").take(60)
                        if (label.isEmpty()) continue
                        val value = when {
                            entry.isNull("value") -> ""
                            else -> entry.opt("value")?.toString()?.trim().orEmpty()
                        }.take(24)
                        out += WidgetItem(label = label, value = value, done = entry.optBoolean("done", false))
                    }

                    is String -> {
                        val label = entry.trim().take(60)
                        if (label.isNotEmpty()) out += WidgetItem(label = label)
                    }
                }
            }
            return out
        }

        private fun parseCountdown(root: JSONObject, zone: ZoneId): Countdown? {
            val obj = root.optJSONObject("countdown") ?: return null
            val rawTarget = obj.optText("target")
            if (rawTarget.isEmpty()) {
                throw ConfigException("countdown.target é obrigatório quando \"countdown\" existe.")
            }
            val target = parseTarget(rawTarget, zone) ?: throw ConfigException(
                "countdown.target inválido (\"$rawTarget\"). Use ISO-8601, ex.: 2027-01-14T09:00:00-03:00 ou 2027-01-14."
            )
            return Countdown(
                label = obj.optText("label").ifEmpty { "Faltam" }.take(24),
                target = target,
                finishedText = obj.optText("finished").ifEmpty { "Chegou a hora!" }.take(40),
            )
        }

        // ----- layout "blocks" -----

        private fun parseBlocks(root: JSONObject, zone: ZoneId): List<Block> {
            val array = root.optJSONArray("blocks")
                ?: throw ConfigException("layout \"blocks\" exige o array \"blocks\".")
            if (array.length() == 0) throw ConfigException("\"blocks\" não pode ser vazio.")
            if (array.length() > MAX_CONTAINER_CHILDREN) {
                throw ConfigException(
                    "\"blocks\" aceita no máximo ${MAX_CONTAINER_CHILDREN} blocos no nível raiz (limite do Android/Glance)."
                )
            }
            return parseBlockArray(array, insideRow = false, zone = zone)
        }

        private fun parseBlockArray(array: JSONArray, insideRow: Boolean, zone: ZoneId): List<Block> {
            val out = ArrayList<Block>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i)
                    ?: throw ConfigException("Cada item de \"blocks\"/\"children\" precisa ser um objeto (índice $i).")
                out += parseBlock(obj, insideRow, zone)
            }
            return out
        }

        private fun parseBlock(obj: JSONObject, insideRow: Boolean, zone: ZoneId): Block {
            val type = obj.optText("type").lowercase()
            if (type.isEmpty()) throw ConfigException("Bloco inválido: precisa ser um objeto com \"type\".")
            if (insideRow && type != "text" && type != "countdown" && type != "refresh" && type != "spacer") {
                throw ConfigException(
                    "O bloco \"$type\" não é permitido dentro de row; use apenas text, countdown, refresh ou spacer."
                )
            }
            val style = parseBlockStyle(obj, type)
            return when (type) {
                "text" -> {
                    val text = if (obj.isNull("text")) "" else obj.optString("text", "")
                    if (text.isEmpty()) throw ConfigException("Bloco \"text\" exige \"text\".")
                    TextBlock(
                        text = text.take(300),
                        size = obj.optFloat("size", 14f, 4f, 160f),
                        color = parseOptionalColor(obj, "color"),
                        weight = parseWeight(obj.optText("weight"), FontWeightKind.NORMAL),
                        font = parseFont(obj.optText("font")),
                        italic = obj.optBoolean("italic", false),
                        underline = obj.optBoolean("underline", false),
                        strike = obj.optBoolean("strike", false),
                        maxLines = obj.optInt("maxLines", 1).coerceIn(0, 20),
                        style = style,
                    )
                }

                "countdown" -> {
                    val rawTarget = obj.optText("target")
                    if (rawTarget.isEmpty()) throw ConfigException("Bloco \"countdown\" exige \"target\".")
                    val target = parseTarget(rawTarget, zone) ?: throw ConfigException(
                        "target inválido no bloco countdown (\"$rawTarget\"). Use ISO-8601, ex.: 2026-12-29 ou 2027-01-14T09:00:00-03:00."
                    )
                    val format = obj.optText("format").ifEmpty { "{days} dias" }
                    val formatOne = obj.optText("formatOne").ifEmpty {
                        if (format == "{days} dias") "{days} dia" else format
                    }
                    CountdownBlock(
                        target = target,
                        format = format.take(80),
                        formatOne = formatOne.take(80),
                        whenDone = obj.optText("whenDone").ifEmpty { "É hoje!" }.take(80),
                        size = obj.optFloat("size", 28f, 4f, 160f),
                        color = parseOptionalColor(obj, "color"),
                        weight = parseWeight(obj.optText("weight"), FontWeightKind.BOLD),
                        font = parseFont(obj.optText("font")),
                        italic = obj.optBoolean("italic", false),
                        underline = obj.optBoolean("underline", false),
                        strike = obj.optBoolean("strike", false),
                        maxLines = obj.optInt("maxLines", 1).coerceIn(0, 20),
                        style = style,
                    )
                }

                "dots" -> {
                    val rawTarget = obj.optText("target")
                    if (rawTarget.isEmpty()) throw ConfigException("Bloco \"dots\" exige \"target\".")
                    val target = parseTarget(rawTarget, zone) ?: throw ConfigException(
                        "target inválido no bloco dots (\"$rawTarget\"). Use ISO-8601, ex.: 2026-12-29."
                    )
                    val perRow = obj.optInt("perRow", 5).coerceIn(1, 10)
                    DotsBlock(
                        target = target,
                        perRow = perRow,
                        // no máximo 10 linhas (limite de filhos do Column no Glance/RemoteViews)
                        max = obj.optInt("max", 15).coerceIn(1, perRow * MAX_CONTAINER_CHILDREN),
                        size = obj.optFloat("size", 16f, 4f, 80f),
                        color = parseOptionalColor(obj, "color"),
                        weight = parseWeight(obj.optText("weight"), FontWeightKind.BOLD),
                        style = style,
                    )
                }

                "items" -> {
                    val array = obj.optJSONArray("items")
                        ?: throw ConfigException("Bloco \"items\" exige o array \"items\".")
                    val items = parseBlockItems(array)
                    if (items.isEmpty()) throw ConfigException("Bloco \"items\" precisa de pelo menos um item com \"label\".")
                    ItemsBlock(
                        items = items,
                        size = obj.optFloat("size", 13f, 4f, 80f),
                        valueSize = obj.optFloat("valueSize", 12f, 4f, 80f),
                        color = parseOptionalColor(obj, "color"),
                        valueColor = parseOptionalColor(obj, "valueColor"),
                        doneColor = parseOptionalColor(obj, "doneColor"),
                        bulletColor = parseOptionalColor(obj, "bulletColor"),
                        bulletDone = obj.optText("bulletDone").ifEmpty { "✓" }.take(4),
                        bulletPending = obj.optText("bulletPending").ifEmpty { "•" }.take(4),
                        strikeDone = obj.optBoolean("strikeDone", false),
                        style = style,
                    )
                }

                "row" -> {
                    val array = obj.optJSONArray("children")
                        ?: throw ConfigException("Bloco \"row\" exige o array \"children\".")
                    if (array.length() == 0) throw ConfigException("Bloco \"row\" exige pelo menos um filho em \"children\".")
                    if (array.length() > MAX_CONTAINER_CHILDREN) {
                        throw ConfigException("Bloco \"row\" aceita no máximo ${MAX_CONTAINER_CHILDREN} filhos.")
                    }
                    val vAlign = when (obj.optText("verticalAlign").lowercase()) {
                        "", "center", "middle" -> VerticalKind.CENTER
                        "top", "start" -> VerticalKind.TOP
                        "bottom", "end" -> VerticalKind.BOTTOM
                        else -> throw ConfigException(
                            "verticalAlign inválido (\"${obj.optText("verticalAlign")}\"). Use \"top\", \"center\" ou \"bottom\"."
                        )
                    }
                    RowBlock(
                        children = parseBlockArray(array, insideRow = true, zone = zone),
                        horizontalAlign = parseAlign(obj.optText("horizontalAlign"), "horizontalAlign"),
                        verticalAlign = vAlign,
                        style = style,
                    )
                }

                "refresh" -> RefreshBlock(
                    text = obj.optText("text").ifEmpty { "↻" }.take(4),
                    size = obj.optFloat("size", 17f, 6f, 80f),
                    color = parseOptionalColor(obj, "color"),
                    weight = parseWeight(obj.optText("weight"), FontWeightKind.BOLD),
                    style = style.copy(onTap = TapAction.REFRESH),
                )

                "spacer" -> {
                    val hasHeight = obj.has("height") && !obj.isNull("height")
                    if (insideRow) {
                        if (hasHeight) throw ConfigException("Dentro de row, use spacer sem \"height\" (espaço flexível).")
                        SpacerBlock(height = null, style = style)
                    } else {
                        SpacerBlock(
                            height = if (hasHeight) obj.optFloat("height", 8f, 0f, 100f) else null,
                            style = style,
                        )
                    }
                }

                else -> throw ConfigException(
                    "Tipo de bloco desconhecido (\"$type\"). Tipos: text, countdown, dots, items, row, refresh, spacer."
                )
            }
        }

        private fun parseBlockItems(array: JSONArray): List<WidgetItem> {
            val out = ArrayList<WidgetItem>()
            for (i in 0 until array.length()) {
                if (out.size >= MAX_BLOCK_ITEMS) {
                    throw ConfigException("items aceita no máximo ${MAX_BLOCK_ITEMS} itens (limite de filhos do Glance/RemoteViews).")
                }
                when (val entry = array.opt(i)) {
                    is JSONObject -> {
                        val label = entry.optText("label").take(60)
                        if (label.isEmpty()) continue
                        val value = when {
                            entry.isNull("value") -> ""
                            else -> entry.opt("value")?.toString()?.trim().orEmpty()
                        }.take(24)
                        out += WidgetItem(label = label, value = value, done = entry.optBoolean("done", false))
                    }

                    is String -> {
                        val label = entry.trim().take(60)
                        if (label.isNotEmpty()) out += WidgetItem(label = label)
                    }
                }
            }
            return out
        }

        private fun parseBlockStyle(obj: JSONObject, type: String): BlockStyle {
            val tap = if (type == "refresh") TapAction.REFRESH else parseTap(obj.optText("onTap"))
            return BlockStyle(
                margin = parseSpacingField(obj, "margin"),
                padding = parseSpacingField(obj, "padding"),
                background = parseOptionalColor(obj, "background"),
                cornerRadius = obj.optFloat("cornerRadius", 0f, 0f, 100f),
                onTap = tap,
                grow = obj.optBoolean("grow", false),
                align = parseAlign(obj.optText("align")),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Bundle: vários widgets/perfis no mesmo JSON
// ---------------------------------------------------------------------------

data class WidgetProfile(
    val id: String,
    val name: String,
    val config: WidgetConfig,
)

data class ConfigBundle(val profiles: List<WidgetProfile>) {
    companion object {
        private val ID_REGEX = Regex("[A-Za-z0-9_.-]{1,32}")

        /**
         * Aceita um bundle { "widgets": [ { "id": "...", ... }, ... ] } ou um único
         * widget no nível raiz (vira um perfil com id "default" ou o "id" informado).
         */
        @Throws(ConfigException::class)
        fun parse(json: String, zone: ZoneId = ZoneId.systemDefault()): ConfigBundle {
            val root = parseRoot(json)
            if (root.has("widgets") && !root.isNull("widgets")) {
                val array = root.optJSONArray("widgets")
                    ?: throw ConfigException("\"widgets\" precisa ser um array de objetos de widget.")
                if (array.length() == 0) throw ConfigException("\"widgets\" não pode ser vazio.")
                val profiles = ArrayList<WidgetProfile>()
                val seen = HashSet<String>()
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i)
                        ?: throw ConfigException("widgets[$i] precisa ser um objeto.")
                    val id = obj.optText("id").ifEmpty { "widget-${i + 1}" }
                    if (!ID_REGEX.matches(id)) {
                        throw ConfigException("id inválido em widgets[$i] (\"$id\"). Use letras, números, hífen, underscore ou ponto (até 32 chars).")
                    }
                    if (!seen.add(id)) throw ConfigException("id duplicado em widgets: \"$id\".")
                    val name = obj.optText("name").ifEmpty { obj.optText("title").ifEmpty { id } }.take(40)
                    profiles += WidgetProfile(id = id, name = name, config = WidgetConfig.parseObject(obj, zone))
                }
                return ConfigBundle(profiles)
            }

            val id = root.optText("id").ifEmpty { "default" }
            if (!ID_REGEX.matches(id)) {
                throw ConfigException("id inválido (\"$id\"). Use letras, números, hífen, underscore ou ponto (até 32 chars).")
            }
            val name = root.optText("name").ifEmpty { root.optText("title").ifEmpty { id } }.take(40)
            return ConfigBundle(listOf(WidgetProfile(id = id, name = name, config = WidgetConfig.parseObject(root, zone))))
        }
    }
}

/**
 * Escolhe qual perfil um widget deve usar:
 * 1. mantém o binding atual se o perfil ainda existir no bundle;
 * 2. senão, pega o primeiro perfil que não está sendo usado por outro widget;
 * 3. se todos estiverem em uso, usa o primeiro perfil.
 */
fun chooseProfileId(
    profiles: List<WidgetProfile>,
    currentBinding: String?,
    otherWidgetBindings: Set<String>,
): String {
    if (profiles.isEmpty()) return "default"
    if (currentBinding != null && profiles.any { it.id == currentBinding }) return currentBinding
    return profiles.firstOrNull { it.id !in otherWidgetBindings }?.id ?: profiles.first().id
}

// ---------------------------------------------------------------------------
// Helpers de parsing
// ---------------------------------------------------------------------------

private fun parseRoot(json: String): JSONObject {
    val text = json.trim().removePrefix("\uFEFF").trim()
    if (text.isEmpty()) throw ConfigException("JSON vazio.")
    return try {
        JSONObject(text)
    } catch (e: JSONException) {
        throw ConfigException("JSON inválido: ${e.message ?: "verifique vírgulas e chaves"}")
    }
}

private fun JSONObject.optText(key: String): String = when {
    isNull(key) -> ""
    else -> optString(key, "").trim()
}

private fun JSONObject.optFloat(key: String, default: Float, min: Float, max: Float): Float =
    optDouble(key, default.toDouble()).toFloat().coerceIn(min, max)

private fun parseWeight(raw: String, default: FontWeightKind): FontWeightKind =
    when (raw.trim().lowercase()) {
        "", "normal", "regular" -> FontWeightKind.NORMAL
        "medium" -> FontWeightKind.MEDIUM
        "bold" -> FontWeightKind.BOLD
        else -> throw ConfigException("weight inválido (\"$raw\"). Use \"normal\", \"medium\" ou \"bold\".")
    }

private fun parseFont(raw: String): FontKind = when (raw.trim().lowercase()) {
    "", "sans", "sans-serif", "default" -> FontKind.SANS
    "serif" -> FontKind.SERIF
    "mono", "monospace" -> FontKind.MONO
    "cursive" -> FontKind.CURSIVE
    else -> throw ConfigException("font inválido (\"$raw\"). Use \"sans\", \"serif\", \"mono\" ou \"cursive\".")
}

private fun parseAlign(raw: String, field: String = "align"): HorizontalAlign =
    when (raw.trim().lowercase()) {
        "", "start", "left" -> HorizontalAlign.START
        "center" -> HorizontalAlign.CENTER
        "end", "right" -> HorizontalAlign.END
        else -> throw ConfigException("$field inválido (\"$raw\"). Use \"start\", \"center\" ou \"end\".")
    }

private fun parseTap(raw: String): TapAction = when (raw.trim().lowercase()) {
    "", "none" -> TapAction.NONE
    "open", "open_app", "openapp" -> TapAction.OPEN_APP
    "refresh" -> TapAction.REFRESH
    else -> throw ConfigException("onTap inválido (\"$raw\"). Use \"open\", \"refresh\" ou \"none\".")
}

private fun parseOptionalColor(obj: JSONObject, key: String): Int? = parseColorOrNull(obj.optText(key))

private fun parseSpacingField(obj: JSONObject, key: String): Spacing {
    if (!obj.has(key) || obj.isNull(key)) return Spacing()
    return parseSpacing(obj.opt(key))
}

private fun parseSpacing(value: Any?): Spacing = when (value) {
    null, JSONObject.NULL -> Spacing()
    is Number -> {
        val v = value.toFloat().coerceIn(0f, 200f)
        Spacing(v, v, v, v)
    }

    is JSONObject -> {
        val h = value.optDouble("horizontal", 0.0).toFloat().coerceIn(0f, 200f)
        val v = value.optDouble("vertical", 0.0).toFloat().coerceIn(0f, 200f)
        Spacing(
            start = value.optDouble("start", h.toDouble()).toFloat().coerceIn(0f, 200f),
            top = value.optDouble("top", v.toDouble()).toFloat().coerceIn(0f, 200f),
            end = value.optDouble("end", h.toDouble()).toFloat().coerceIn(0f, 200f),
            bottom = value.optDouble("bottom", v.toDouble()).toFloat().coerceIn(0f, 200f),
        )
    }

    else -> throw ConfigException("Espaçamento inválido: use um número (dp) ou um objeto {horizontal, vertical, top, start, end, bottom}.")
}

/** Converte datas ISO-8601 (com offset, local ou só data) para [Instant]. */
fun parseTarget(value: String, zone: ZoneId): Instant? {
    val v = value.trim()
    if (v.isEmpty()) return null
    return try {
        OffsetDateTime.parse(v).toInstant()
    } catch (_: DateTimeParseException) {
        null
    } ?: try {
        Instant.parse(v)
    } catch (_: DateTimeParseException) {
        null
    } ?: try {
        LocalDateTime.parse(v).atZone(zone).toInstant()
    } catch (_: DateTimeParseException) {
        null
    } ?: try {
        LocalDate.parse(v).atStartOfDay(zone).toInstant()
    } catch (_: DateTimeParseException) {
        null
    }
}

/** Aceita #RRGGBB, #AARRGGBB e #RGB. Retorna null se vazio ou inválido. */
fun parseColorOrNull(value: String?): Int? {
    val raw = value?.trim().orEmpty().removePrefix("#")
    val hex = when (raw.length) {
        3 -> "FF" + raw.map { "$it$it" }.joinToString("")
        6 -> "FF$raw"
        8 -> raw
        else -> return null
    }
    return try {
        hex.toLong(16).toInt()
    } catch (_: NumberFormatException) {
        null
    }
}

/** Aceita #RRGGBB, #AARRGGBB e #RGB. Retorna [fallback] se o valor for vazio ou inválido. */
fun parseColor(value: String?, fallback: Int): Int = parseColorOrNull(value) ?: fallback

/** Formata uma diferença em segundos como "12d 3h", "4h 05min", "12min" ou "<1min". */
fun formatRemaining(diffSeconds: Long): String {
    if (diffSeconds <= 0) return ""
    val days = diffSeconds / 86_400
    val hours = (diffSeconds % 86_400) / 3_600
    val minutes = (diffSeconds % 3_600) / 60
    return when {
        days > 0 -> "${days}d ${hours}h"
        hours > 0 -> "${hours}h ${minutes}min"
        minutes > 0 -> "${minutes}min"
        else -> "<1min"
    }
}

/** Texto do countdown do layout legado "list" para o instante [now]. */
fun Countdown.display(now: Instant): CountdownText {
    val diff = target.epochSecond - now.epochSecond
    return if (diff > 0) {
        CountdownText(label = label, value = formatRemaining(diff), finished = false)
    } else {
        CountdownText(label = "", value = finishedText, finished = true)
    }
}

/**
 * Dias de calendário entre "hoje" e a data alvo, no fuso [zone].
 * Ex.: vendo em 14/12/2026, alvo 29/12/2026 => 15 (o dia da viagem vale 0).
 */
fun daysRemaining(target: Instant, now: Instant, zone: ZoneId): Long =
    ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), target.atZone(zone).toLocalDate())

/** Texto grande do layout legado "countdown": "15 dias", "1 dia" ou vazio. */
fun countdownHeadline(days: Long): String = when {
    days <= 0 -> ""
    days == 1L -> "1 dia"
    else -> "$days dias"
}

/**
 * Monta os pontinhos: um ponto por dia restante, [Dots.perRow] pontos por linha,
 * limitado a [Dots.max]. Ex.: 15 dias com 5 por linha => 3 linhas de "● ● ● ● ●".
 */
fun dotRows(days: Long, dots: Dots): String {
    if (days <= 0 || dots.perRow <= 0 || dots.max <= 0) return ""
    val count = days.coerceAtMost(dots.max.toLong()).toInt()
    return (0 until count step dots.perRow).joinToString("\n") { start ->
        val inRow = minOf(dots.perRow, count - start)
        List(inRow) { "●" }.joinToString(" ")
    }
}

/** Estado de cada célula da grade de pontos do bloco "dots". */
enum class DotState {
    /** Dia restante: ponto cheio ("●"). */
    FILLED,

    /** Dia que já passou (ou além dos dias restantes): ponto vazado ("○"). */
    HOLLOW,

    /** Célula sem ponto (sobra quando max não é múltiplo de perRow). */
    NONE,
}

/**
 * Grade de pontos do bloco "dots": sempre [Dots.max] pontos (mais células NONE se
 * max não for múltiplo de perRow), distribuídos em linhas de [Dots.perRow].
 * Os primeiros min(dias restantes, max) ficam FILLED e o restante vira HOLLOW —
 * os pontos não somem com o tempo, viram contorno. Com 0 dias ou menos, todos
 * ficam HOLLOW (a grade continua ocupando o mesmo espaço).
 */
fun dotGrid(days: Long, dots: Dots): List<List<DotState>> {
    if (dots.perRow <= 0 || dots.max <= 0) return emptyList()
    val total = dots.max
    val rows = (total + dots.perRow - 1) / dots.perRow
    val filled = days.coerceIn(0L, total.toLong()).toInt()
    return (0 until rows).map { row ->
        List(dots.perRow) { col ->
            val index = row * dots.perRow + col
            when {
                index >= total -> DotState.NONE
                index < filled -> DotState.FILLED
                else -> DotState.HOLLOW
            }
        }
    }
}

/**
 * Limite de filhos diretos de um Column/Row no Glance (o RemoteViews usa
 * LinearLayout, que aceita no máximo 10 filhos por container).
 */
const val MAX_CONTAINER_CHILDREN = 10

/**
 * Quantos itens cabem na altura disponível do widget (em dp) sem estourar o
 * limite de filhos do Column raiz do layout legado "list".
 */
fun maxVisibleItems(
    heightDp: Float,
    hasSubtitle: Boolean,
    hasCountdown: Boolean,
    hasFooter: Boolean,
    totalItems: Int,
): Int {
    if (totalItems <= 0) return 0
    var used = 24f + 24f // padding vertical + título
    if (hasSubtitle) used += 18f
    if (hasCountdown) used += 38f
    if (hasFooter) used += 20f
    val available = heightDp - used
    val fit = floor((available + 2f) / 22f).toInt().coerceAtLeast(0)
    val slots = MAX_CONTAINER_CHILDREN - 1 -
        (if (hasSubtitle) 1 else 0) -
        (if (hasCountdown) 1 else 0) -
        (if (hasFooter) 2 else 0)
    return fit.coerceAtMost(totalItems).coerceAtMost(slots.coerceAtLeast(0))
}

/** Mistura [fraction] da cor [foreground] sobre [background] (ambas ARGB). */
fun blendColor(foreground: Int, background: Int, fraction: Float): Int {
    val f = fraction.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val fg = (foreground shr shift) and 0xFF
        val bg = (background shr shift) and 0xFF
        return (bg + (fg - bg) * f).roundToInt().coerceIn(0, 255)
    }
    return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
