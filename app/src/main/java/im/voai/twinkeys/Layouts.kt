package im.voai.twinkeys

enum class Kind { CHAR, SHIFT, DELETE, LAYER, EMOJI, SPACE, RETURN, GLOBE, MIC, HIDE, SWITCH, TOOL, MORE, KANA, MARK, LEFT, RIGHT }
enum class Layer { LETTERS, NUMBERS, SYMBOLS, PAD, PAD_SYMBOLS, EMOJI, CLIPS, PICKS, MORE }
enum class Field { TEXT, EMAIL, URL, NUMBER, DECIMAL, PHONE }

/** A key, placed in points. [strip] keys are the bare icons under the keyboard. [hint] is the symbol that holding it types. */
class Key(
    val kind: Kind, val text: String, val x: Float, val y: Float, val w: Float, val h: Float,
    val row: Int, val to: Layer = Layer.LETTERS, val strip: Boolean = false, val sub: String = "", val span: Int = 1, val hint: String = "", val tool: Tool? = null,
) {
    val cx get() = x + w / 2
    val cy get() = y + h / 2
    /** Several letters on one key, as in Thai with 24 keys. */
    val grouped get() = kind == Kind.CHAR && text.length > 1
}

/** All sizes in points of a 393 pt wide iPhone, measured from the pictures in Apple's iOS 27 guide. [tall] stretches the heights only.
 * [chin] is an answer of [Settings.CHIN]: the room under the keys. [digits]: a row of numbers above the letters. */
class Metrics(val width: Float, val compact: Boolean, private val topRoom: Float = 0f, val tall: Float = 1f, private val chin: Int = 2, val digits: Boolean = false) {
    val scale = if (compact) 1f else (width / 393f).coerceIn(.9f, 1.12f)
    val side = 6.2f * scale
    val gapX = 6.15f * scale
    val gapY = (if (compact) 7f else 11f) * tall * scale
    val keyH = (if (compact) 33f else 43.3f) * tall * scale
    val bar = if (topRoom > 0) topRoom else (if (compact) 40f * tall.coerceAtLeast(.9f) else 52f * tall) * scale
    val radius = (if (compact) 7f else 8.5f) * scale
    private fun low(k: Float) = if (compact) k.coerceIn(.8f, 1f) else k
    val strip = (if (compact) 40f else 78f * tall) * scale * low(ROOM[chin])
    val iconY = (if (compact) 20f else 38.3f * tall) * scale * low(ICON[chin])
    val pitchY get() = keyH + gapY
    val digitH = keyH * .84f
    /** Where the first row of letters starts. */
    val rowsTop = bar + if (digits) digitH + gapY else 0f
    val keysBottom get() = rowsTop + 4 * pitchY - gapY
    val height get() = keysBottom + strip
    /** The strip with room for the system's own buttons under the icons. */
    fun stripWith(room: Float) = maxOf(strip, iconY + 18 + room)
    /** The same keys with other things around them. */
    fun with(topRoom: Float, chin: Int, digits: Boolean) = Metrics(width, compact, topRoom, tall, chin, digits)
    fun stretched(tall: Float) = Metrics(width, compact, topRoom, tall, chin, digits)
    private companion object { val ROOM = floatArrayOf(.55f, .76f, 1f, 1.3f); val ICON = floatArrayOf(.54f, .74f, 1f, 1f) }
}

/** Sizes that make the whole keyboard, with [room] for system buttons, [height] points high. */
fun fitted(width: Float, topRoom: Float, room: Float, height: Float): Metrics {
    var a = .72f; var b = 1.7f
    repeat(20) { val v = (a + b) / 2; val m = Metrics(width, false, topRoom, v); if (m.keysBottom + m.stripWith(room) > height) b = v else a = v }
    return Metrics(width, false, topRoom, a)
}

/** A phone on its side is low: all of the keyboard has to fit in [height], so the keys get lower where they must. */
fun lowered(m: Metrics, room: Float, height: Float): Metrics {
    fun all(m: Metrics) = m.keysBottom + m.stripWith(room)
    if (all(m) <= height) return m
    var a = .6f; var b = 1f
    repeat(16) { val v = (a + b) / 2; if (all(m.stretched(v)) > height) b = v else a = v }
    return m.stretched(a)
}

class Board(val keys: List<Key>, val m: Metrics) {
    /** The nearest key, so there are no dead spots between keys. */
    fun at(x: Float, y: Float): Key? {
        if (y < m.bar - m.gapY / 2) return null
        if (y > m.keysBottom + minOf(m.gapY, m.strip * .15f)) {
            return keys.filter { it.strip }.minByOrNull { kotlin.math.abs(x - it.cx) }?.takeIf { kotlin.math.abs(x - it.cx) < 30 * m.scale }
        }
        val row = if (m.digits && y < m.rowsTop - m.gapY / 2) -1 else ((y - m.rowsTop + m.gapY / 2) / m.pitchY).toInt().coerceIn(0, 3)
        return keys.filter { row >= it.row && row < it.row + it.span && !it.strip }.minByOrNull { k -> maxOf(k.x - x, x - (k.x + k.w), 0f) }
    }
}

object Layouts {
    /** What the key to the symbols says, for the answers of [Settings.SYMBOLS]. */
    private val MODES = listOf("123", "?123", "!#1", "123")
    private val numbers = listOf("1234567890", "-/:;()$&@\"")
    private val symbols = listOf("[]{}#%^*+=", "_\\|~<>€£¥•")
    // The same places as on Google's keyboard.
    private val gNumbers = listOf("1234567890", "@#$\u005f&-+()/", "*\"':;!?")
    private val gSymbols = listOf("~`|•√π÷×§∆", "£¢€¥^°={}\\", "%©®™✓[]")

    /** Arabic and its relatives have their own marks. */
    private fun local(s: String, l: Lang) = if (l.rtl && l != Lang.HE) s.replace(';', '؛').replace('?', '؟').replace(',', '،') else s
    /** The two pages for an answer of [Settings.SYMBOLS]. Row by row, without the keys at the ends of the third. */
    private fun page(signs: Int, num: Boolean, l: Lang): List<String> {
        val set = when (signs) {
            1 -> if (num) gNumbers else gSymbols
            2 -> if (num) listOf("", "!@#$%^&*()", "-'\":;,?") else listOf("+×÷=/_<>[]", "`~\\|{}€£¥₩", "°•○●□■¤")
            else -> if (num) listOf("", "@#$&_-()=%", "\"*':/!?+") else listOf("~`|\\<>{}[]", "•√π÷×§©®^°", "€£¥¢¡¿;™")
        }
        return if (num) listOf(l.digits, set[1], local(set[2], l)) else set
    }
    /** What holding a letter types, by its place. The top row has the numbers, or with a row of numbers above it more symbols. */
    private fun hints(signs: Int, l: Lang, digits: Boolean) = when (signs) {
        2 -> listOf(if (digits) "+×÷=/_<>[]" else l.digits, "!@#$%^&*()", "-'\":;,?")
        3 -> listOf(if (digits) "~`|\\<>{}[]" else l.digits, "@#&*-+=()", "_$\"':;/")
        else -> listOf(if (digits) "%\\|=[]<>{}" else l.digits, "@#$\u005f&-+()/", "*\"':;!?")
    }.map { local(it, l) }

    private fun marks(l: Lang) = when {
        l.script.own -> listOf(l.digits, "-/:؛()$&@\""); l.rtl && l != Lang.HE -> listOf(numbers[0], "-/:؛()$&@\""); l == Lang.HE -> listOf(numbers[0], "-/:;()₪&@\"")
        l == Lang.KO -> listOf(numbers[0], "-/:;()₩&@\""); l.japanese -> listOf(numbers[0], "-/:@（）「」¥&"); l == Lang.ZB -> listOf(numbers[0], "-/：；（）$@「」"); l.way == Way.PINYIN -> listOf(numbers[0], "-/：；（）¥@“”"); else -> numbers
    }
    private fun stops(l: Lang) = if (l.rtl && l != Lang.HE) ".،؟!'" else if (l.script.danda) "।.,?!" else if (l == Lang.EL) ".,;!'" else if (l.japanese) "。、？！・" else if (l.chinese) "。，、？！" else ".,?!'"
    private fun stop(l: Lang) = stops(l)[0].toString()
    private fun comma(l: Lang) = if (l.rtl && l != Lang.HE) "،" else if (l.japanese) "、" else if (l.chinese) "，" else ","

    fun build(layer: Layer, lang: Lang, field: Field, globe: Boolean, m: Metrics, mic: Boolean = true, close: Boolean = true, signs: Int = 0, dots: Boolean = false,
              style: Int = 0, comma: Boolean = false, hints: Boolean = false, switcher: Boolean = false, under: List<Tool> = emptyList(), more: Boolean = false, hidden: Set<Kind> = emptySet(), order: Int = 0): Board {
        val gboard = signs == 1
        val keys = ArrayList<Key>()
        val usable = m.width - 2 * m.side + m.gapX
        fun unit(columns: Int) = usable / columns
        fun put(kind: Kind, text: String, row: Int, from: Float, units: Float, u: Float, to: Layer = Layer.LETTERS, sub: String = "", hint: String = "") {
            keys += Key(kind, text, m.side + from * u, if (row < 0) m.bar else m.rowsTop + row * m.pitchY, units * u - m.gapX, if (row < 0) m.digitH else m.keyH, row, to, sub = sub, hint = hint)
        }
        val small = if (hints && layer == Layer.LETTERS) hints(signs, lang, m.digits && lang.top.isEmpty()) else null
        fun line(chars: String, row: Int, from: Float, u: Float) = chars.forEachIndexed { i, c -> put(Kind.CHAR, c.toString(), row, from + i, 1f, u, hint = if (row < 0) "" else small?.get(row)?.getOrNull(i)?.toString() ?: "") }
        fun strip(kind: Kind, x: Float) { keys += Key(kind, "", x - 14, m.keysBottom + m.iconY - 14, 28f, 28f, 4, strip = true) }

        var placed = false // The globe is a key in the last row.
        /** The icons under the keys. What is already a key above them is not shown again. Each has its own place: where one is [hidden], nothing moves in. */
        fun icons() {
            val faces = keys.any { it.kind == Kind.EMOJI }
            // With a comma instead of emoji, they would be nowhere without the globe.
            val first = if (globe && !placed && (Kind.GLOBE !in hidden || faces || layer != Layer.LETTERS)) Kind.GLOBE else if (!faces || lang.way == Way.KANA && layer == Layer.LETTERS) Kind.EMOJI else null
            if (first != null && first !in hidden) strip(first, 41.8f * m.scale)
            if (switcher) strip(Kind.SWITCH, (if (first != null) 95.8f else 41.8f) * m.scale)
            if (more) strip(Kind.MORE, (41.8f + (if (first != null) 54 else 0) + (if (switcher) 54 else 0)) * m.scale)
            if (mic) strip(Kind.MIC, m.width - 42.5f * m.scale)
            if (close) strip(Kind.HIDE, m.width - 96.5f * m.scale)
            // The user's own icons share the room between those evenly. What does not fit is left out.
            val (west, east) = keys.filter { it.strip }.map { it.cx }.partition { it < m.width / 2 }
            val from = west.maxOrNull() ?: 0f; val to = east.minOrNull() ?: m.width
            val some = under.filter { it != Tool.EMOJI || first != Kind.EMOJI || first in hidden }.take(((to - from) / (32f * m.scale)).toInt() - 1)
            some.forEachIndexed { i, t -> keys += Key(Kind.TOOL, t.name, from + (to - from) * (i + 1) / (some.size + 1) - 14, m.keysBottom + m.iconY - 14, 28f, 28f, 4, strip = true, tool = t) }
        }

        if (layer == Layer.PAD || layer == Layer.PAD_SYMBOLS) {
            val u = unit(3)
            val subs = listOf("", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")
            for (i in 0 until 9) {
                val t = if (layer == Layer.PAD) "${i + 1}" else listOf("1", "2", "3", "(", "/", ")", "N", ",", ".")[i]
                put(Kind.CHAR, t, i / 3, (i % 3).toFloat(), 1f, u, sub = if (layer == Layer.PAD && field == Field.PHONE) subs[i] else "")
            }
            if (layer == Layer.PAD_SYMBOLS) {
                put(Kind.LAYER, "123", 3, 0f, 1f, u, Layer.PAD)
                put(Kind.CHAR, "*", 3, 1f, .5f, u); put(Kind.CHAR, "#", 3, 1.5f, .5f, u)
            } else {
                if (field == Field.PHONE) put(Kind.LAYER, "+*#", 3, 0f, 1f, u, Layer.PAD_SYMBOLS)
                if (field == Field.DECIMAL) put(Kind.CHAR, ".", 3, 0f, 1f, u)
                put(Kind.CHAR, "0", 3, 1f, 1f, u)
            }
            put(Kind.DELETE, "", 3, 2f, 1f, u)
            // iPhones have nothing here. Android forms often need a way to go on to the next field.
            strip(Kind.RETURN, m.width - 42.5f * m.scale)
            if (close) strip(Kind.HIDE, m.width - 96.5f * m.scale)
            return Board(keys, m)
        }

        if (layer == Layer.LETTERS && lang.way == Way.KANA) {
            // The iPhone's: one key for five letters, chosen by sliding left, up, right or down.
            val u = unit(5)
            "あいうえお かきくけこ さしすせそ たちつてと なにぬねの はひふへほ まみむめも や「ゆ」よ らりるれろ".split(' ').forEachIndexed { i, t -> put(Kind.KANA, t, i / 3, 1f + i % 3, 1f, u) }
            put(Kind.MARK, "", 3, 1f, 1f, u); put(Kind.KANA, "わをんー〜", 3, 2f, 1f, u); put(Kind.KANA, "、。？！…", 3, 3f, 1f, u)
            put(Kind.RIGHT, "", 0, 0f, 1f, u); put(Kind.LEFT, "", 1, 0f, 1f, u); put(Kind.EMOJI, "", 2, 0f, 1f, u); put(Kind.LAYER, MODES[signs], 3, 0f, 1f, u, Layer.NUMBERS)
            put(Kind.DELETE, "", 0, 4f, 1f, u); put(Kind.SPACE, "", 1, 4f, 1f, u)
            keys += Key(Kind.RETURN, "", m.side + 4 * u, m.rowsTop + 2 * m.pitchY, u - m.gapX, m.pitchY + m.keyH, 2, span = 2)
            icons()
            return Board(keys, m)
        }

        if (layer == Layer.LETTERS && lang == Lang.TH24) {
            val u = unit(6)
            Thai24.groups.forEachIndexed { i, g -> put(Kind.CHAR, g, i / 6 - 1, (i % 6).toFloat(), 1f, u) }
            // Two lines of letters need more room, and keys this wide need smaller gaps.
            for (i in keys.indices) keys[i] = keys[i].let { Key(it.kind, it.text, it.x, it.y - m.gapY / 4, it.w, it.h + m.gapY / 2, it.row) }
            put(Kind.LAYER, MODES[signs], 3, 0f, 1f, u, Layer.NUMBERS); put(Kind.EMOJI, "", 3, 1f, 1f, u); put(Kind.SPACE, "", 3, 2f, 2f, u)
            put(Kind.DELETE, "", 3, 4f, 1f, u); put(Kind.RETURN, "", 3, 5f, 1f, u); icons()
            return Board(keys, m)
        }

        val u = unit(10)
        // The numbers have a row of their own here, so their place on the 123 page goes to more symbols.
        if (layer == Layer.LETTERS && lang.top.isNotEmpty()) unit(lang.columns).let { line(lang.top, -1, (lang.columns - lang.top.length) / 2f, it) }
        else if (m.digits) line(marks(lang)[0], -1, 0f, u)
        when (layer) {
            Layer.NUMBERS, Layer.SYMBOLS -> if (signs > 0) {
                val num = layer == Layer.NUMBERS
                val set = page(signs, num, lang); val end = (10 - set[2].length) / 2f
                line(if (m.digits) page(signs, false, lang)[0] else set[0], 0, 0f, u); line(set[1], 1, 0f, u)
                put(Kind.LAYER, if (num) listOf("=\\<", "1/2", "{&=")[signs - 1] else if (signs == 2) "2/2" else if (lang.script.own) (if (gboard) "؟" else "") + lang.digits.take(3) else MODES[signs], 2, 0f, end, u, if (num) Layer.SYMBOLS else Layer.NUMBERS)
                line(set[2], 2, end, u); put(Kind.DELETE, "", 2, 10 - end, end, u)
            } else {
                val num = layer == Layer.NUMBERS
                val set = if (!num) symbols else marks(lang)
                line(if (m.digits) symbols[0] else set[0], 0, 0f, u); line(set[1], 1, 0f, u)
                put(Kind.LAYER, if (num) "#+=" else lang.digits.take(3), 2, 0f, 1.3f, u, if (num) Layer.SYMBOLS else Layer.NUMBERS)
                val p = stops(lang)
                p.forEachIndexed { i, c -> put(Kind.CHAR, c.toString(), 2, 1.5f + i * 1.4f, 1.4f, u) }
                put(Kind.DELETE, "", 2, 8.7f, 1.3f, u)
            }
            else -> if (lang.shifts) {
                val o = lang.order(order); val v = unit(o.columns); val side = o.start(2); val wide = if (side >= 1.5f) side - .2f else side
                line(o.rows[0], 0, o.start(0), v); line(o.rows[1], 1, o.start(1), v)
                put(Kind.SHIFT, "", 2, 0f, wide, v); line(o.rows[2], 2, side, v); put(Kind.DELETE, "", 2, o.columns - wide, wide, v)
            } else {
                val v = unit(lang.columns); val n = lang.rows[2].length.toFloat()
                lang.rows.forEachIndexed { i, r -> line(r, i, lang.start(i), v) }
                put(Kind.DELETE, "", 2, n, lang.columns - n, v)
            }
        }
        val letters = layer == Layer.LETTERS
        val modeName = if (!letters) lang.back else if (lang.script.own) lang.digits.take(3) else MODES[signs]
        val mode = if (letters) Layer.NUMBERS else Layer.LETTERS
        val num = layer != Layer.SYMBOLS || !gboard
        if (style > 0) {
            // The keyboards of Android: a narrower return key, and the comma beside the emoji or the globe.
            val marks = dots || !letters && signs > 0
            val sign = if (!num) "<" else if (letters && field == Field.EMAIL) "@" else if (letters && field == Field.URL) "/" else if (marks || comma) comma(lang) else ""
            val end = if (!num) ">" else if (letters && (field == Field.EMAIL || field == Field.URL)) "." else if (marks) stop(lang) else ""
            val face = !comma || field == Field.EMAIL || field == Field.URL
            var x = 1.5f
            fun next(kind: Kind, text: String = "") { put(kind, text, 3, x, 1f, u); x++ }
            put(Kind.LAYER, modeName, 3, 0f, 1.5f, u, mode)
            if (style == 2 && globe) { placed = true; if (Kind.GLOBE !in hidden) next(Kind.GLOBE) }
            if (style == 3 && face) next(Kind.EMOJI)
            if (sign.isNotEmpty()) next(Kind.CHAR, sign)
            if (style == 1 && face) next(Kind.EMOJI)
            put(Kind.SPACE, "", 3, x, (if (end.isEmpty()) 8.5f else 7.5f) - x, u)
            if (end.isNotEmpty()) put(Kind.CHAR, end, 3, 7.5f, 1f, u)
            put(Kind.RETURN, "", 3, 8.5f, 1.5f, u); icons()
            return Board(keys, m)
        }
        val swap = comma && letters && field != Field.EMAIL && field != Field.URL
        if (signs > 0 && !letters) {
            put(Kind.LAYER, modeName, 3, 0f, 1.5f, u, mode); put(Kind.CHAR, if (!num) "<" else comma(lang), 3, 1.5f, 1f, u)
            put(Kind.SPACE, "", 3, 2.5f, 4f, u); put(Kind.CHAR, if (!num) ">" else stop(lang), 3, 6.5f, 1f, u)
        } else if (swap) { put(Kind.LAYER, modeName, 3, 0f, 1.25f, u, mode); put(Kind.CHAR, comma(lang), 3, 1.25f, 1.25f, u) }
        else if (globe) { put(Kind.LAYER, modeName, 3, 0f, 1.25f, u, mode); put(Kind.EMOJI, "", 3, 1.25f, 1.25f, u) }
        else put(Kind.LAYER, modeName, 3, 0f, 2.5f, u, mode)
        if (signs == 0 || letters) when (field) {
            Field.EMAIL -> { put(Kind.SPACE, "", 3, 2.5f, 3f, u); put(Kind.CHAR, "@", 3, 5.5f, 1f, u); put(Kind.CHAR, ".", 3, 6.5f, 1f, u) }
            Field.URL -> { put(Kind.SPACE, "", 3, 2.5f, 3f, u); put(Kind.CHAR, "/", 3, 5.5f, 1f, u); put(Kind.CHAR, ".", 3, 6.5f, 1f, u) }
            else -> if (dots && swap) { put(Kind.SPACE, "", 3, 2.5f, 4f, u); put(Kind.CHAR, stop(lang), 3, 6.5f, 1f, u) }
            else if (dots && letters) {
                put(Kind.CHAR, comma(lang), 3, 2.5f, 1f, u); put(Kind.SPACE, "", 3, 3.5f, 3f, u); put(Kind.CHAR, stop(lang), 3, 6.5f, 1f, u)
            } else put(Kind.SPACE, "", 3, 2.5f, 5f, u)
        }
        put(Kind.RETURN, "", 3, 7.5f, 2.5f, u); icons()
        return Board(keys, m)
    }

    private val held = mapOf(
        "q" to "", "e" to "ëéeèêěẽēėę", "r" to "rř", "t" to "tțťþ", "y" to "yÿŷý", "u" to "ūųůűũûüùúu", "i" to "įīıĩîïìíi", "o" to "õōøœôöòóo",
        "a" to "aàáâäǎæãåāăą", "s" to "sßśšş", "d" to "dďð", "g" to "gğġ", "h" to "hħ", "k" to "kķ", "l" to "ļľłl", "z" to "zžźż", "c" to "cçćčċ", "n" to "ńñňņn", "w" to "wŵ",
        "0" to "°0", "-" to "-–—•", "/" to "/\\", "$" to "¢£$€¥₩₪₺₽",  "&" to "&§", "\"" to "«»„“”\"", "." to "….", "।" to "।॥.", "?" to "¿?", "!" to "¡!", "'" to "`‘’'", "%" to "%‰", "=" to "≈≠=",
        "ا" to "اأإآٱ", "ى" to "ىئ", "ه" to "هة", "و" to "وؤ", "ي" to "يئى", "ل" to "ل", "،" to "،,", "؟" to "؟?", "؛" to "؛;",
        "ㅂ" to "ㅂㅃ", "ㅈ" to "ㅈㅉ", "ㄷ" to "ㄷㄸ", "ㄱ" to "ㄱㄲ", "ㅅ" to "ㅅㅆ", "ㅐ" to "ㅐㅒ", "ㅔ" to "ㅖㅔ", "。" to "。.…", "，" to "，,", "、" to "、,", "？" to "¿?？", "！" to "¡!！", "“" to "“\"‘", "”" to "’\"”", "（" to "（(", "）" to "）)", "「" to "「『【", "」" to "】』」",
        "α" to "άα", "ε" to "έε", "η" to "ήη", "ι" to "ίϊΐι", "ο" to "όο", "υ" to "ύϋΰυ", "ω" to "ώω", ";" to ";·:",
        "ی" to "یئي", "ک" to "کك", "ۆ" to "ۆ", "ग" to "गग़", "ए" to "एऍऎ", "े" to "ेॅॆ", "ो" to "ोॊ", "अ" to "अॲॐ", "न" to "नऩ", "ल" to "लऌ", "ः" to "ःऽ", "ঃ" to "ঃঽ", "ઃ" to "ઃઽ", "ಃ" to "ಃಽ", "ঋ" to "ঋৠঌৡ", "ৃ" to "ৃৄৢৣ", "ৌ" to "ৌৗ", "ઋ" to "ઋૠ", "ಋ" to "ಋೠಌೡ", "ೃ" to "ೃೄ", "ఋ" to "ఋౠఌౡ", "ృ" to "ృౄ", "ੳ" to "ੳੴ",
        "ऋ" to "ऋॠ", "ृ" to "ृॄ", "ड़" to "ड़",
        "ঢ" to "ঢঢ়", "ত" to "তৎ", "ਅ" to "ਅੲ", "ਜ" to "ਜਜ਼", "ਸ" to "ਸਸ਼", "ଢ" to "ଢଢ଼", "ર" to "ર", "ர" to "ரற", "ந" to "நனண", "ல" to "லளழ", "ஜ" to "ஜஶ",
        "ന" to "നൻ", "ര" to "രർറ", "ല" to "ലൽ", "ള" to "ളൾ", "ണ" to "ണൺ", "ൗ" to "ൗൌ", "ಲ" to "ಲಳ", "ಜ" to "ಜ", "హ" to "హః",
        "්" to "්\u200d", "අ" to "අආඇඈ", "එ" to "එඒඓ", "ඔ" to "ඔඕඖ", "උ" to "උඌ", "ෙ" to "ෙේෛොෝෞ", "ද" to "දඳ", "ඩ" to "ඩඬ", "ග" to "ගඟ", "ජ" to "ජඦ", "ක" to "කඞ", "ල" to "ලළ", "ඍ" to "ඍඎ", "ෘ" to "ෘෲ",
        "ឪ" to "ឪឧឱឳឩឨ", "ឥ" to "ឥឦ", "ឬ" to "ឬឫ", "ឮ" to "ឮឭ", "ះ" to "ះៈ", "ໍ" to "ໍ", "৳" to "৳",
    )
    /** Letters that are offered only in the languages that have them. Cyrillic has too many to always show them all. */
    private val rare = mapOf(
        "c" to "ĉ", "g" to "ĝģ", "h" to "ĥ", "j" to "ĵ", "s" to "ŝșṣ", "u" to "ŭụ", "t" to "ț", "r" to "ŕ", "l" to "ĺ·", "b" to "ɓ", "d" to "đɗ", "k" to "ƙ", "y" to "ƴỳ", "i" to "ị", "o" to "ọœ", "n" to "ṅǹ", "e" to "ẹ", "v" to "w", "a" to "æ", "w" to "ẁẃẅ", "m" to "ḿ", "ا" to "ء", "ګ" to "گ",
        "е" to "ёѐ", "ь" to "ъ", "и" to "ӣѝ", "г" to "ғ", "к" to "қ", "у" to "үӯ", "х" to "ҳ", "ч" to "ҷ", "н" to "ң", "о" to "ө", "ш" to "щ")

    /** What holding a key offers, including the key itself. */
    fun more(key: String, field: Field, lang: Lang = Lang.EN): List<String> {
        if (key == "." && (field == Field.EMAIL || field == Field.URL)) return listOf(".edu", ".org", ".net", ".com", ".")
        if (key == "." && field == Field.DECIMAL) return listOf(".", ",", "-")
        if (key == "0" && field == Field.PHONE) return listOf("0", "+")
        if (key == "0" && field == Field.NUMBER) return listOf("0", "-")
        if (field == Field.NUMBER || field == Field.DECIMAL || field == Field.PHONE) return emptyList()
        if (key.length == 1) {
            if (key[0].isDigit() && key[0] > '9') return listOf(key, Character.getNumericValue(key[0]).toString())
            if (key[0] in '0'..'9' && lang.native.isNotEmpty()) return listOf(key, lang.native[(key[0] - '1' + 10) % 10].toString())
        }
        val low = lang.down(key)
        // The vowel signs of Arabic and its relatives.
        if (key == "." && lang.rtl && lang != Lang.HE) return "….ًٌٍَُِّْٰٔ".map { it.toString() }
        var list = (rare[low]?.filter { it in lang.near } ?: "").map { it.toString() }.let { extra -> val h = held[low]?.map { it.toString() } ?: listOf(low); h.takeWhile { it != low } + low + (extra - h.toSet()) + h.dropWhile { it != low }.drop(1) }
        if (list.size < 2) return emptyList()
        // The language's own letters go right beside the key's letter, on the side where the others are.
        val own = list.filter { it != low && it in lang.near }
        if (own.isNotEmpty()) {
            val i = list.indexOf(low); val before = list.take(i) - own.toSet(); val after = list.drop(i + 1) - own.toSet()
            list = if (i == list.size - 1) before + own.reversed() + low else before + low + own + after
        }
        return if (low != key) list.map { if (it == "ß") "ẞ" else lang.up(it) } else list
    }
}
