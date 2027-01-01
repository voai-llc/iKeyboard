package im.voai.twinkeys

enum class Kind { CHAR, SHIFT, DELETE, LAYER, EMOJI, SPACE, RETURN, GLOBE, MIC, HIDE, KANA, MARK, LEFT, RIGHT }
enum class Layer { LETTERS, NUMBERS, SYMBOLS, PAD, PAD_SYMBOLS, EMOJI, CLIPS, PICKS }
/** How a language is typed: letters that are the text, Korean blocks, or sounds that are then converted. */
enum class Way { WORDS, HANGUL, KANA, ROMAJI, PINYIN, THAI24 }
private const val QWERTY = "qwertyuiop asdfghjkl zxcvbnm"
/** [title] is shown in the globe menu, [mark] on the space bar. [near] letters come first when a key is held. [fixes]: whole words may be corrected, and not only accents. */
enum class Lang(val code: String, val english: String, val title: String, val mark: String, val speech: String, rows: String, val near: String = "", val rtl: Boolean = false, val fixes: Boolean = false, val way: Way = Way.WORDS, shifted: String? = null) {
    EN("en", "English", "English", "EN", "en-US", QWERTY, fixes = true),
    AR("ar", "Arabic", "العربية", "ع", "ar", "ضصثقفغعهخحج شسيبلاتنمكط ذءؤرىةوزظد", rtl = true),
    ID("id", "Indonesian", "Bahasa Indonesia", "ID", "id-ID", QWERTY, "é"),
    MS("ms", "Malay", "Bahasa Melayu", "MS", "ms-MY", QWERTY, "é"),
    TL("tl", "Filipino", "Filipino", "FIL", "fil-PH", QWERTY, "ñ"),
    ES("es", "Spanish", "Español", "ES", "es-ES", "qwertyuiop asdfghjklñ zxcvbnm", "áéíóúü"),
    PT("pt", "Portuguese", "Português", "PT", "pt-BR", QWERTY, "ãáâàéêíõóôúç"),
    FR("fr", "French", "Français", "FR", "fr-FR", "azertyuiop qsdfghjklm wxcvbn'", "éèêëàâîïôœùûüçÿ"),
    DE("de", "German", "Deutsch", "DE", "de-DE", "qwertzuiopü asdfghjklöä yxcvbnm", "ß"),
    IT("it", "Italian", "Italiano", "IT", "it-IT", QWERTY, "àèéìòù"),
    NL("nl", "Dutch", "Nederlands", "NL", "nl-NL", QWERTY, "ëéèïóöü"),
    PL("pl", "Polish", "Polski", "PL", "pl-PL", QWERTY, "ąćęłńóśżź"),
    TR("tr", "Turkish", "Türkçe", "TR", "tr-TR", "qwertyuıopğü asdfghjklşi zxcvbnmöç", "âîû"),
    RU("ru", "Russian", "Русский", "RU", "ru-RU", "йцукенгшщзх фывапролджэ ячсмитьбю", "ёъ"),
    TH("th", "Thai", "ไทย", "ไทย", "th-TH", "ๅ/-ภถุึคตจขช ๆไำพะัีรนยบล ฟหกดเ้่าสวงฃ ผปแอิืทมใฝ",
        shifted = "+๑๒๓๔ู฿๕๖๗๘๙ ๐\"ฎฑธํ๊ณฯญฐ, ฤฆฏโฌ็๋ษศซ.ฅ ()ฉฮฺ์?ฒฬฦ"),
    TH24("th-x-24", "Thai, 24 Keys", "ไทย 24 ปุ่ม", "วรรค", "th-TH", "abcdef ghijkl mnopqr stuvwx", way = Way.THAI24),
    KO("ko", "Korean", "한국어", "한", "ko-KR", "ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ ㅁㄴㅇㄹㅎㅗㅓㅏㅣ ㅋㅌㅊㅍㅠㅜㅡ", way = Way.HANGUL),
    JA("ja", "Japanese, Kana", "日本語かな", "空白", "ja-JP", "あかさ たなは まやら わ、", way = Way.KANA),
    JR("ja-latn", "Japanese, Romaji", "日本語ローマ字", "ローマ字", "ja-JP", "qwertyuiop asdfghjklー zxcvbnm", way = Way.ROMAJI),
    ZH("zh", "Chinese, Simplified", "简体中文", "拼音", "zh-CN", QWERTY, way = Way.PINYIN),
    ZT("zh-hant", "Chinese, Traditional", "繁體中文", "拼音", "zh-TW", QWERTY, way = Way.PINYIN);

    val shifted = shifted?.let { rows.zip(it).toMap() }
    val rows = rows.split(' ')
    private val locale = java.util.Locale.forLanguageTag(code)
    // Turkish has its own pairs: i and İ, ı and I.
    fun up(s: String) = if (way == Way.HANGUL) String(CharArray(s.length) { i -> "ㅂㅃㅈㅉㄷㄸㄱㄲㅅㅆㅐㅒㅔㅖ".let { p -> val n = p.indexOf(s[i]); if (n >= 0 && n % 2 == 0) p[n + 1] else s[i] } }) else s.uppercase(locale)
    /** What words are looked up by. Korean ones by their key presses. */
    fun down(s: String) = if (way == Way.HANGUL) Hangul.split(s) else s.lowercase(locale)
    /** Typed by sound, with the ways to write it above the keys. */
    val thai get() = this == TH || this == TH24
    val converts get() = japanese || way == Way.PINYIN || way == Way.THAI24
    val japanese get() = way == Way.KANA || way == Way.ROMAJI
    /** On the key that goes back to the letters. */
    val back get() = when (way) { Way.HANGUL -> "가나다"; Way.KANA, Way.ROMAJI -> "あいう"; Way.PINYIN -> "拼音"; else -> if (this == AR) "أ ب ج" else if (this == RU) "АБВ" else if (thai) "กขค" else "ABC" }
    fun title(s: String) = s.replaceFirstChar { it.toString().uppercase(locale) }
    /** How far row [r] is moved in, in keys. */
    fun start(r: Int) = if (rtl) 0f else (columns - rows[r].length) / 2f
    val columns get() = maxOf(10, rows.maxOf { it.length })

    companion object {
        /** The languages the phone itself is set to. Older Android calls Indonesian "in" and Filipino "fil". */
        fun of(tags: List<String>) = tags.mapNotNull { t -> val c = when (t) { "in" -> "id"; "fil" -> "tl"; else -> t.substringBefore('-').let { l -> if (l == "zh" && listOf("Hant", "TW", "HK", "MO").any { it in t }) "zh-hant" else l } }; entries.firstOrNull { it.code == c } }.distinct()
    }
}
enum class Field { TEXT, EMAIL, URL, NUMBER, DECIMAL, PHONE }

/** A key, placed in points. [strip] keys are the bare icons under the keyboard. */
class Key(
    val kind: Kind, val text: String, val x: Float, val y: Float, val w: Float, val h: Float,
    val row: Int, val to: Layer = Layer.LETTERS, val strip: Boolean = false, val sub: String = "", val span: Int = 1,
) {
    val cx get() = x + w / 2
    val cy get() = y + h / 2
    val grouped get() = kind == Kind.CHAR && text.length > 1
}

/** All sizes in points of a 393 pt wide iPhone, measured from the pictures in Apple's iOS 27 guide. [tall] stretches the heights only. */
class Metrics(val width: Float, val compact: Boolean, topRoom: Float = 0f, val tall: Float = 1f) {
    val scale = if (compact) 1f else (width / 393f).coerceIn(.9f, 1.12f)
    val side = 6.2f * scale
    val gapX = 6.15f * scale
    val gapY = (if (compact) 7f else 11f * tall) * scale
    val keyH = (if (compact) 33f else 43.3f * tall) * scale
    val bar = if (topRoom > 0) topRoom else (if (compact) 40f else 52f * tall) * scale
    val radius = (if (compact) 7f else 8.5f) * scale
    val strip = (if (compact) 40f else 78f * tall) * scale
    val iconY = (if (compact) 20f else 38.3f * tall) * scale
    val pitchY get() = keyH + gapY
    val keysBottom get() = bar + 4 * pitchY - gapY
    val height get() = keysBottom + strip
    /** The strip with room for the system's own buttons under the icons. */
    fun stripWith(room: Float) = maxOf(strip, iconY + 18 + room)
}

/** Sizes that make the whole keyboard, with [room] for system buttons, [height] points high. */
fun fitted(width: Float, topRoom: Float, room: Float, height: Float): Metrics {
    var a = .72f; var b = 1.7f
    repeat(20) { val v = (a + b) / 2; val m = Metrics(width, false, topRoom, v); if (m.keysBottom + m.stripWith(room) > height) b = v else a = v }
    return Metrics(width, false, topRoom, a)
}

class Board(val keys: List<Key>, val m: Metrics, private val bottom: Int, private val gap: Float) {
    // Keep the same height when switching between four Thai rows and three symbol rows.
    val pitchY = (m.keysBottom - m.bar + gap) / (bottom + 1)
    val keyH = pitchY - gap
    /** The nearest key, so there are no dead spots between keys. */
    fun at(x: Float, y: Float): Key? {
        if (y < m.bar - m.gapY / 2) return null
        if (y > m.keysBottom + minOf(m.gapY, m.strip * .15f)) {
            return keys.filter { it.strip }.minByOrNull { kotlin.math.abs(x - it.cx) }?.takeIf { kotlin.math.abs(x - it.cx) < 30 * m.scale }
        }
        val row = ((y - m.bar + gap / 2) / pitchY).toInt().coerceIn(0, bottom)
        return keys.filter { row >= it.row && row < it.row + it.span && !it.strip }.minByOrNull { k -> maxOf(k.x - x, x - (k.x + k.w), 0f) }
    }
}

object Layouts {
    private val numbers = listOf("1234567890", "-/:;()$&@\"")
    private val symbols = listOf("[]{}#%^*+=", "_\\|~<>€£¥•")
    // The same places as on Google's keyboard.
    private val gNumbers = listOf("1234567890", "@#$\u005f&-+()/", "*\"':;!?")
    private val gNumbersAr = listOf("١٢٣٤٥٦٧٨٩٠", "@#$\u005f&-+()/", "*\"':؛!؟")
    private val gSymbols = listOf("~`|•√π÷×§∆", "£¢€¥^°={}\\", "%©®™✓[]")
    private val numbersAr = listOf("١٢٣٤٥٦٧٨٩٠", "-/:؛()$&@\"")

    private fun marks(l: Lang) = when { l == Lang.AR -> numbersAr; l == Lang.KO -> listOf(numbers[0], "-/:;()₩&@\""); l.japanese -> listOf(numbers[0], "-/:@（）「」¥&"); l.way == Way.PINYIN -> listOf(numbers[0], "-/：；（）¥@“”"); else -> numbers }
    private fun stops(l: Lang) = if (l == Lang.AR) ".،؟!'" else if (l.japanese) "。、？！・" else if (l.way == Way.PINYIN) "。，、？！" else ".,?!'"

    fun build(layer: Layer, lang: Lang, field: Field, globe: Boolean, m: Metrics, mic: Boolean = true, close: Boolean = true, gboard: Boolean = false): Board {
        val keys = ArrayList<Key>()
        val bottom = if (layer == Layer.LETTERS && lang.thai) 4 else 3
        val grouped = layer == Layer.LETTERS && lang == Lang.TH24
        val board = Board(keys, m, bottom, if (grouped) m.gapY / 2 else m.gapY)
        val usable = m.width - 2 * m.side + m.gapX
        fun unit(columns: Int) = usable / columns
        fun put(kind: Kind, text: String, row: Int, from: Float, units: Float, u: Float, to: Layer = Layer.LETTERS, sub: String = "") {
            keys += Key(kind, text, m.side + from * u, m.bar + row * board.pitchY, units * u - m.gapX, board.keyH, row, to, sub = sub)
        }
        fun line(chars: String, row: Int, from: Float, u: Float) = chars.forEachIndexed { i, c -> put(Kind.CHAR, c.toString(), row, from + i, 1f, u) }
        fun strip(kind: Kind, x: Float) { keys += Key(kind, "", x - 14, m.keysBottom + m.iconY - 14, 28f, 28f, bottom + 1, strip = true) }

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
            return board
        }

        fun finish(): Board {
            strip(if (globe || grouped) Kind.GLOBE else Kind.EMOJI, 41.8f * m.scale)
            if (mic) strip(Kind.MIC, m.width - 42.5f * m.scale)
            if (close) strip(Kind.HIDE, m.width - (if (mic) 96.5f else 42.5f) * m.scale)
            return board
        }
        if (grouped) {
            val u = unit(6)
            Thai24.groups.forEachIndexed { i, group -> put(Kind.CHAR, group, i / 6, (i % 6).toFloat(), 1f, u) }
            put(Kind.LAYER, "123", bottom, 0f, 1f, u, Layer.NUMBERS)
            put(Kind.EMOJI, "", bottom, 1f, 1f, u)
            put(Kind.SPACE, lang.mark, bottom, 2f, 2f, u)
            put(Kind.DELETE, "", bottom, 4f, 1f, u)
            put(Kind.RETURN, "", bottom, 5f, 1f, u)
            return finish()
        }

        if (layer == Layer.LETTERS && lang.way == Way.KANA) {
            // The iPhone's: one key for five letters, chosen by sliding left, up, right or down.
            val u = unit(5)
            "あいうえお かきくけこ さしすせそ たちつてと なにぬねの はひふへほ まみむめも や「ゆ」よ らりるれろ".split(' ').forEachIndexed { i, t -> put(Kind.KANA, t, i / 3, 1f + i % 3, 1f, u) }
            put(Kind.MARK, "", 3, 1f, 1f, u); put(Kind.KANA, "わをんー〜", 3, 2f, 1f, u); put(Kind.KANA, "、。？！…", 3, 3f, 1f, u)
            put(Kind.RIGHT, "", 0, 0f, 1f, u); put(Kind.LEFT, "", 1, 0f, 1f, u); put(Kind.EMOJI, "", 2, 0f, 1f, u); put(Kind.LAYER, if (gboard) "?123" else "123", 3, 0f, 1f, u, Layer.NUMBERS)
            put(Kind.DELETE, "", 0, 4f, 1f, u); put(Kind.SPACE, "", 1, 4f, 1f, u)
            keys += Key(Kind.RETURN, "", m.side + 4 * u, m.bar + 2 * m.pitchY, u - m.gapX, m.pitchY + m.keyH, 2, span = 2)
            return finish()
        }

        val u = unit(10)
        when (layer) {
            Layer.NUMBERS, Layer.SYMBOLS -> if (gboard) {
                val num = layer == Layer.NUMBERS
                val set = if (!num) gSymbols else if (lang == Lang.AR) gNumbersAr else gNumbers
                line(set[0], 0, 0f, u); line(set[1], 1, 0f, u)
                put(Kind.LAYER, if (num) "=\\<" else if (lang == Lang.AR) "؟١٢٣" else "?123", 2, 0f, 1.5f, u, if (num) Layer.SYMBOLS else Layer.NUMBERS)
                line(set[2], 2, 1.5f, u); put(Kind.DELETE, "", 2, 8.5f, 1.5f, u)
            } else {
                val num = layer == Layer.NUMBERS
                val set = if (!num) symbols else marks(lang)
                line(set[0], 0, 0f, u); line(set[1], 1, 0f, u)
                put(Kind.LAYER, if (num) "#+=" else if (lang == Lang.AR) "١٢٣" else "123", 2, 0f, 1.3f, u, if (num) Layer.SYMBOLS else Layer.NUMBERS)
                val p = stops(lang)
                p.forEachIndexed { i, c -> put(Kind.CHAR, c.toString(), 2, 1.5f + i * 1.4f, 1.4f, u) }
                put(Kind.DELETE, "", 2, 8.7f, 1.3f, u)
            }
            else -> if (lang != Lang.AR) {
                val last = lang.rows.lastIndex
                val v = unit(lang.columns); val side = lang.start(last); val wide = if (side >= 1.5f) side - .2f else side
                lang.rows.forEachIndexed { i, r -> line(r, i, lang.start(i), v) }
                put(Kind.SHIFT, "", last, 0f, wide, v); put(Kind.DELETE, "", last, lang.columns - wide, wide, v)
            } else {
                val v = unit(11)
                lang.rows.forEachIndexed { i, r -> line(r, i, 0f, v) }
                put(Kind.DELETE, "", 2, 10f, 1f, v)
            }
        }
        val letters = layer == Layer.LETTERS
        val modeName = if (!letters) lang.back else if (lang == Lang.AR) "١٢٣" else if (gboard) "?123" else "123"
        val mode = if (letters) Layer.NUMBERS else Layer.LETTERS
        if (gboard && !letters) {
            val num = layer == Layer.NUMBERS
            put(Kind.LAYER, modeName, 3, 0f, 1.5f, u, mode); put(Kind.CHAR, if (!num) "<" else if (lang == Lang.AR) "،" else if (lang.japanese) "、" else if (lang.way == Way.PINYIN) "，" else ",", 3, 1.5f, 1f, u)
            put(Kind.SPACE, "", 3, 2.5f, 4f, u); put(Kind.CHAR, if (!num) ">" else if (lang.converts && !lang.thai) "。" else ".", 3, 6.5f, 1f, u)
        } else if (globe) { put(Kind.LAYER, modeName, bottom, 0f, 1.25f, u, mode); put(Kind.EMOJI, "", bottom, 1.25f, 1.25f, u) }
        else put(Kind.LAYER, modeName, bottom, 0f, 2.5f, u, mode)
        if (!gboard || letters) when (field) {
            Field.EMAIL -> { put(Kind.SPACE, "", bottom, 2.5f, 3f, u); put(Kind.CHAR, "@", bottom, 5.5f, 1f, u); put(Kind.CHAR, ".", bottom, 6.5f, 1f, u) }
            Field.URL -> { put(Kind.SPACE, "", bottom, 2.5f, 3f, u); put(Kind.CHAR, "/", bottom, 5.5f, 1f, u); put(Kind.CHAR, ".", bottom, 6.5f, 1f, u) }
            else -> put(Kind.SPACE, "", bottom, 2.5f, 5f, u)
        }
        put(Kind.RETURN, "", bottom, 7.5f, 2.5f, u)
        return finish()
    }

    private val held = mapOf(
        "q" to "", "e" to "ëéeèêěẽēėę", "r" to "rř", "t" to "tțťþ", "y" to "yÿŷý", "u" to "ūųůűũûüùúu", "i" to "įīıĩîïìíi", "o" to "õōøœôöòóo",
        "a" to "aàáâäǎæãåāăą", "s" to "sßśšş", "d" to "dďð", "g" to "gğġ", "h" to "hħ", "k" to "kķ", "l" to "ļľłl", "z" to "zžźż", "c" to "cçćčċ", "n" to "ńñňņn", "w" to "wŵ",
        "0" to "°0", "-" to "-–—•", "/" to "/\\", "$" to "¢£$€¥₩₪₺₽", "е" to "её", "ь" to "ьъ", "&" to "&§", "\"" to "«»„“”\"", "." to "….", "?" to "¿?", "!" to "¡!", "'" to "`‘’'", "%" to "%‰", "=" to "≈≠=",
        "ا" to "اأإآٱ", "ى" to "ىئ", "ه" to "هة", "و" to "وؤ", "ي" to "يئى", "ل" to "ل", "،" to "،,", "؟" to "؟?", "؛" to "؛;",
        "ㅂ" to "ㅂㅃ", "ㅈ" to "ㅈㅉ", "ㄷ" to "ㄷㄸ", "ㄱ" to "ㄱㄲ", "ㅅ" to "ㅅㅆ", "ㅐ" to "ㅐㅒ", "ㅔ" to "ㅖㅔ", "。" to "。.…", "，" to "，,", "、" to "、,", "？" to "¿?？", "！" to "¡!！", "“" to "“\"‘", "”" to "’\"”", "（" to "（(", "）" to "）)", "「" to "「『【", "」" to "】』」",
    )

    /** What holding a key offers, including the key itself. */
    fun more(key: String, field: Field, lang: Lang = Lang.EN): List<String> {
        if (key == "." && (field == Field.EMAIL || field == Field.URL)) return listOf(".edu", ".org", ".net", ".com", ".")
        if (key == "." && field == Field.DECIMAL) return listOf(".", ",", "-")
        if (key == "0" && field == Field.PHONE) return listOf("0", "+")
        if (key == "0" && field == Field.NUMBER) return listOf("0", "-")
        if (field == Field.NUMBER || field == Field.DECIMAL || field == Field.PHONE) return emptyList()
        "١٢٣٤٥٦٧٨٩٠".indexOf(key).let { if (key.length == 1 && it >= 0) return listOf(key, "1234567890"[it].toString()) }
        val low = lang.down(key)
        var list = held[low]?.map { it.toString() } ?: return emptyList()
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
