package im.voai.twinkeys

import android.content.Context
import android.content.res.Resources

/** [trial] is an answer to act on without choosing it, for the pictures on the cards. */
class Settings(private val context: Context, private val trial: Pair<Choice, Int>? = null) {
    val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val tried: Map<String, Any> = trial?.let { (c, i) -> if (c === STYLE) STYLES[i] + (c.key to i) else mapOf(c.key to i) } ?: emptyMap()
    fun on(key: String) = tried[key] as? Boolean ?: if (key == BLUR) blur else store.getBoolean(key, key !in OFF)
    /** The blur behind the keyboard, unless the phone is too slow for it. The user's own answer always counts. */
    val blur get() = store.getBoolean(BLUR, !store.getBoolean(SLOW, false) && !weak(context))
    fun slow() = store.edit().putBoolean(SLOW, true).apply()
    /** Nobody answered yet, so it may be turned off when it is too slow. */
    val blurOpen get() = !store.contains(BLUR)
    fun set(key: String, on: Boolean) = store.edit().putBoolean(key, on).apply()
    fun at(c: Choice): Int = tried[c.key] as? Int ?: if (c === APPEARANCE) THEMES.indexOf(store.getString("theme", "auto")).coerceAtLeast(0) else store.getInt(c.key, if (c === HEIGHT && !on("short")) 4 else if (c === POPUP && !on("preview")) 2 else c.start).coerceIn(c.names.indices)
    /** Choosing a style also sets everything in [STYLES]. Each of those can be changed afterwards. */
    fun choose(c: Choice, i: Int) = if (c === STYLE) store.edit().apply { putInt(c.key, i); for ((k, v) in STYLES[i]) if (v is Boolean) putBoolean(k, v) else putInt(k, v as Int) }.apply() else if (c === APPEARANCE) store.edit().putString("theme", THEMES[i]).apply() else store.edit().putInt(c.key, i).apply()
    /** Back to the iPhone's look. */
    fun plain() { if (at(STYLE) != 0) choose(STYLE, 0); store.edit().apply { for (k in LOOKS) remove(k); remove("short") }.apply() }
    /** Everything as at first. Only what is not a setting stays: languages, recent emoji, learned words, sound files, and the clipboard with how it is kept. */
    fun fresh() = store.edit().apply {
        for (k in LIVE + (CHOICES - KEEP).map { it.key } + listOf(SOUND, HAPTIC, CAPS, CORRECT, PERIOD, SMART, GLASS, BLUR, SLOW, SLIDE, INLINE, PASTE, "short", "preview", "hand")) remove(k)
    }.apply()
    /** What was dragged: the share of the screen, and how far the sides are moved in, as parts of the width. */
    fun size() = floatArrayOf(store.getFloat(SIZE, BoardView.SHARE), store.getFloat(LEFT, 0f), store.getFloat(RIGHT, 0f))
    fun resize(share: Float, left: Float, right: Float) = store.edit().putFloat(SIZE, share).putFloat(LEFT, left).putFloat(RIGHT, right).putInt(HEIGHT.key, MINE).apply()
    fun unsize() = store.edit().remove(SIZE).remove(LEFT).remove(RIGHT).remove("short").putInt(HEIGHT.key, HEIGHT.start).apply()
    /** Our own settings ask the keyboard to show its edges. It may have to open first. */
    fun askSize() = store.edit().putLong(ASK, System.currentTimeMillis()).apply()
    fun takeAsk(): Boolean { val t = store.getLong(ASK, 0); if (t == 0L) return false; store.edit().remove(ASK).apply(); return System.currentTimeMillis() - t in 0..8000 }
    /** What is above the keys. Its own card page shows it as if Predictive Text were off. */
    val head get() = if (on(PREDICT) && trial?.first !== BAR) Head.WORDS else if (at(BAR) == 0) Head.NONE else Head.TOOLS
    val theme get() = THEMES[at(APPEARANCE)]
    /** The keyboards to switch between, never empty. At first English and what the phone is set to. */
    var langs: List<Lang>
        get() {
            store.getString("langs", null)?.split(' ')?.mapNotNull { n -> Lang.entries.firstOrNull { it.name == n } }?.takeIf { it.isNotEmpty() }?.let { return it }
            // Before 1.6 there were only English and Arabic, with Arabic on unless it was turned off.
            val old = context.packageManager.getPackageInfo(context.packageName, 0).let { it.firstInstallTime != it.lastUpdateTime }
            val phone = Resources.getSystem().configuration.locales.let { l -> Lang.of(List(l.size()) { l[it].let { x -> if (x.language == "zh" || x.language == "pt") x.toLanguageTag() else x.language } }) }
            return (listOf(Lang.EN) + (if (old && on("arabic")) listOf(Lang.AR) else emptyList()) + phone).distinct().also { langs = it }
        }
        set(v) = store.edit().putString("langs", v.joinToString(" ") { it.name }).apply()
    var lang get() = langs.let { l -> l.firstOrNull { it.name == store.getString("lang", "") } ?: l[0] }; set(v) = store.edit().putString("lang", v.name).apply()
    /** What the key that opens the menu is called. */
    val menuKey get() = if (langs.size > 1 && on(GLOBE)) "globe" else if (langs.size > 1 && !on(COMMA) || on(FACE)) "emoji key" else if (on(MORE)) "three dots" else "123 key"
    /** The icons under the space bar, from left to right. */
    var under: List<Tool>
        get() = store.getString(UNDER, null)?.split(' ')?.mapNotNull { n -> Tool.entries.firstOrNull { it.name == n } }?.distinct()?.take(Tool.MOST) ?: emptyList()
        set(v) = store.edit().putString(UNDER, v.joinToString(" ") { it.name }).apply()
    var hand get() = store.getInt("hand", 0); set(v) = store.edit().putInt("hand", v).apply()
    var recent: List<String>
        get() = store.getString("recent", null)?.split(' ') ?: listOf("😂", "❤️", "😍", "🥰", "😊", "👍", "🙏", "😭", "😘", "🔥", "🎉", "😅", "🤔", "👏", "💪", "✨", "😎", "🥹", "💀", "👀")
        set(v) = store.edit().putString("recent", v.joinToString(" ")).apply()

    companion object {
        const val SOUND = "sound"; const val HAPTIC = "haptic"; const val CAPS = "caps"; const val CORRECT = "correct"
        const val PREDICT = "predict"; const val PERIOD = "period"; const val SMART = "smart"; const val GLASS = "glass"; const val BLUR = "blur"; private const val SLOW = "blurSlow"; const val SLIDE = "slide"; const val INLINE = "inline"; const val CLIPS = "clips"; const val PASTE = "paste"
        const val MIC = "mic"; const val CLOSE = "close"; const val BOLD = "bold"; const val DIGITS = "digits"; const val DOTS = "dots"
        const val HINTS = "hints"; const val COMMA = "comma"; const val SWITCH = "switch"; const val UNDER = "under"
        const val GLOBE = "globe"; const val LABEL = "label"; const val TRACK = "track"; const val MORE = "more"; const val FACE = "face"
        const val SIZE = "size"; const val LEFT = "edgeLeft"; const val RIGHT = "edgeRight"; const val ASK = "askSize"
        val COLOR = Choice("color", "Color", 0, "Classic", "Match Wallpaper", "Black", "Blue", "Purple", "Pink", "Red", "Orange", "Green")
        val ACCENT = Choice("accent", "Accent Color", 0, "Automatic", "Blue", "Purple", "Pink", "Red", "Orange", "Green", "Gray")
        /** Shares of the screen. The last one is as high as on an iPhone. */
        val HEIGHT = Choice("height", "Height", 1, "Short", "Standard", "Tall", "Extra Tall", "iPhone Size", "Your Size"); const val MINE = 5
        val SHARES = floatArrayOf(.34f, BoardView.SHARE, .42f, .46f)
        val CORNERS = Choice("corners", "Key Corners", 1, "Square", "Standard", "Round"); val ROUND = floatArrayOf(.35f, 1f, 1.9f)
        val LETTERS = Choice("letters", "Letter Size", 1, "Small", "Standard", "Large"); val GROW = floatArrayOf(.86f, 1f, 1.15f)
        val VOLUME = Choice("volume", "Volume", 1, "Quiet", "Standard", "Loud"); val LOUD = floatArrayOf(.3f, .8f, 1f)
        val BUZZ = Choice("buzz", "Haptic Strength", 0, "Light", "Medium", "Strong")
        /** How long a finger rests before something more happens, as a part of the usual time. */
        val HOLD = Choice("hold", "Hold Time", 1, "Short", "Standard", "Long"); val WAIT = floatArrayOf(.67f, 1f, 1.45f)
        val ERASE = Choice("erase", "Delete Speed", 1, "Slow", "Standard", "Fast"); val PACE = floatArrayOf(1.7f, 1f, .62f)
        /** Points a finger slides for each letter the cursor moves. */
        val GLIDE = Choice("glide", "Cursor Speed", 1, "Slow", "Standard", "Fast"); val STEP = floatArrayOf(13f, 8.5f, 5.5f)
        val KEEP = Choice("keep", "Keep Copied Text", 1, "1 Hour", "1 Day", "1 Week"); val HOURS = intArrayOf(1, 24, 168)
        private val THEMES = listOf("auto", "light", "dark")
        val APPEARANCE = Choice("theme", "Appearance", 0, "Automatic", "Light", "Dark")
        val SYMBOLS = Choice("symbols", "Symbols Layout", 0, "iPhone", "Gboard", "Samsung", "SwiftKey")
        /** Where the letters are in English. Other languages have their own. */
        val ORDER = Choice("order", "English Letters", 0, "QWERTY", "AZERTY", "QWERTZ", "Dvorak", "Colemak")
        /** How shift, delete, 123 and return look beside the letters. */
        val FUNCTION = Choice("function", "Function Keys", 0, "Like Letters", "Darker", "No Background")
        /** Which keyboard the keys are arranged like. The answer itself decides the order of the bottom row, the rest is in [STYLES]. */
        val STYLE = Choice("style", "Keyboard Style", 0, "iPhone", "Gboard", "Samsung", "SwiftKey")
        /** The room under the keys, where the globe and the microphone are. */
        val CHIN = Choice("chin", "Space Below Keys", 2, "Smallest", "Small", "Standard", "Large")
        /** What shows the letter under a finger. */
        val POPUP = Choice("popup", "Key Popups", 0, "iOS 27", "Classic", "Off")
        /** What is above the keys while Predictive Text is off. */
        val BAR = Choice("bar", "Bar Without Predictions", 0, "Hidden", "Tools")
        /** What a style sets. All of them set the same things, so nothing of the one before is left. Never the size, the colors or the languages. */
        val STYLES: List<Map<String, Any>> by lazy { listOf(style(0, false, 1, 0), style(1, true, 1, 1), style(2, true, 1, 1), style(3, true, 0, 2)) }
        private fun style(symbols: Int, android: Boolean, corners: Int, function: Int) = mapOf<String, Any>(SYMBOLS.key to symbols, DOTS to android, HINTS to android, COMMA to false, CORNERS.key to corners, POPUP.key to 0, FUNCTION.key to function)
        val CHOICES = listOf(STYLE, ORDER, FUNCTION, COLOR, ACCENT, APPEARANCE, HEIGHT, CHIN, CORNERS, LETTERS, POPUP, SYMBOLS, BAR, VOLUME, BUZZ, HOLD, ERASE, GLIDE, KEEP)
        val LOOKS = setOf("theme", BOLD, COLOR.key, ACCENT.key, HEIGHT.key, CORNERS.key, LETTERS.key, CHIN.key, FUNCTION.key, SIZE, LEFT, RIGHT)
        /** These change the keyboard at once, even while it is open. */
        val LIVE = LOOKS + setOf(MIC, CLOSE, PREDICT, DIGITS, DOTS, SYMBOLS.key, ORDER.key, BAR.key, POPUP.key, STYLE.key, HINTS, COMMA, SWITCH, UNDER, GLOBE, LABEL, TRACK, HOLD.key, ERASE.key, GLIDE.key, MORE, FACE)
        /** Phones with little memory or a slow processor, where the blur would hold up every picture on the screen. */
        private var weak: Boolean? = null
        private fun weak(c: Context) = weak ?: run {
            val a = c.getSystemService(android.app.ActivityManager::class.java); val memory = android.app.ActivityManager.MemoryInfo().also { a.getMemoryInfo(it) }.totalMem
            // In kHz. Some phones do not tell.
            val speed = (0 until Runtime.getRuntime().availableProcessors()).mapNotNull { i -> runCatching { java.io.File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }.getOrNull() }.maxOrNull() ?: 0L
            weak(a.isLowRamDevice, memory, speed, if (android.os.Build.VERSION.SDK_INT >= 31) android.os.Build.VERSION.MEDIA_PERFORMANCE_CLASS else 0)
        }.also { weak = it }
        internal fun weak(low: Boolean, memory: Long, speed: Long, rank: Int) = rank == 0 && (low || memory in 1..4_200_000_000 || speed in 1..2_300_000)
        private val OFF = setOf(HAPTIC, BOLD, DIGITS, DOTS, HINTS, COMMA, SWITCH)
    }
}

/** Above the keys: suggestions, nothing, or buttons. */
enum class Head { WORDS, NONE, TOOLS }
/** What an icon does. [BAR] are those above the keys, and any can be put under them. */
enum class Tool(val title: String, val about: String) {
    CLIPBOARD("Clipboard", "Everything you copied"), ALL("Select All", "All text in the field"), LEFT("Cursor Left", "Hold to keep moving"), RIGHT("Cursor Right", "Hold to keep moving"),
    HAND("One-Handed", "Moves the keys to one side"), SETTINGS("Settings", "Opens iKeyboard"), PASTE("Paste", "What you copied last"), COPY("Copy", "The selected text"), CUT("Cut", "Copies the selected text and removes it"),
    UNDO("Undo", "Takes back the last change, if the app allows it"), REDO("Redo", "Brings it back"), EMOJI("Emoji", "Opens the emoji page"), SIZE("Resize", "Drag the keyboard bigger or smaller");
    companion object { val BAR = entries.take(6); /** As many as fit beside the other icons. */ const val MOST = 5 }
}

/** A setting with a few answers. [start] is the one at first. */
class Choice(val key: String, val title: String, val start: Int, vararg val names: String)
