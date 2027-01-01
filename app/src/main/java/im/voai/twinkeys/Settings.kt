package im.voai.twinkeys

import android.content.Context
import android.content.res.Resources

/** [trial] is an answer to act on without choosing it, for the pictures on the cards. */
class Settings(private val context: Context, private val trial: Pair<Choice, Int>? = null) {
    val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun on(key: String) = store.getBoolean(key, key !in OFF)
    fun set(key: String, on: Boolean) = store.edit().putBoolean(key, on).apply()
    fun at(c: Choice): Int = if (trial?.first === c) trial.second else if (c === APPEARANCE) THEMES.indexOf(store.getString("theme", "auto")).coerceAtLeast(0) else store.getInt(c.key, if (c === HEIGHT && !on("short")) 4 else c.start).coerceIn(c.names.indices)
    fun choose(c: Choice, i: Int) = if (c === APPEARANCE) store.edit().putString("theme", THEMES[i]).apply() else store.edit().putInt(c.key, i).apply()
    /** Back to the iPhone's look. */
    fun plain() = store.edit().apply { for (k in LOOKS) remove(k); remove("short") }.apply()
    /** What is above the keys. Its own card page shows it as if Predictive Text were off. */
    val head get() = if (on(PREDICT) && trial?.first !== BAR) Head.WORDS else if (at(BAR) == 0) Head.NONE else Head.TOOLS
    val theme get() = THEMES[at(APPEARANCE)]
    /** The keyboards to switch between, never empty. At first English and what the phone is set to. */
    var langs: List<Lang>
        get() {
            store.getString("langs", null)?.split(' ')?.mapNotNull { n -> Lang.entries.firstOrNull { it.name == n } }?.takeIf { it.isNotEmpty() }?.let { return it }
            // Before 1.6 there were only English and Arabic, with Arabic on unless it was turned off.
            val old = context.packageManager.getPackageInfo(context.packageName, 0).let { it.firstInstallTime != it.lastUpdateTime }
            val phone = Resources.getSystem().configuration.locales.let { l -> Lang.of(List(l.size()) { l[it].let { x -> if (x.language == "zh") x.toLanguageTag() else x.language } }) }
            return (listOf(Lang.EN) + (if (old && on("arabic")) listOf(Lang.AR) else emptyList()) + phone).distinct().also { langs = it }
        }
        set(v) = store.edit().putString("langs", v.joinToString(" ") { it.name }).apply()
    var lang get() = langs.let { l -> l.firstOrNull { it.name == store.getString("lang", "") } ?: l[0] }; set(v) = store.edit().putString("lang", v.name).apply()
    var hand get() = store.getInt("hand", 0); set(v) = store.edit().putInt("hand", v).apply()
    var recent: List<String>
        get() = store.getString("recent", null)?.split(' ') ?: listOf("😂", "❤️", "😍", "🥰", "😊", "👍", "🙏", "😭", "😘", "🔥", "🎉", "😅", "🤔", "👏", "💪", "✨", "😎", "🥹", "💀", "👀")
        set(v) = store.edit().putString("recent", v.joinToString(" ")).apply()

    companion object {
        const val SOUND = "sound"; const val HAPTIC = "haptic"; const val PREVIEW = "preview"; const val CAPS = "caps"; const val CORRECT = "correct"
        const val PREDICT = "predict"; const val PERIOD = "period"; const val SMART = "smart"; const val GLASS = "glass"; const val SLIDE = "slide"; const val INLINE = "inline"; const val CLIPS = "clips"; const val PASTE = "paste"
        const val MIC = "mic"; const val CLOSE = "close"; const val BOLD = "bold"
        val COLOR = Choice("color", "Color", 0, "Classic", "Match Wallpaper", "Black", "Blue", "Purple", "Pink", "Red", "Orange", "Green")
        val ACCENT = Choice("accent", "Accent Color", 0, "Automatic", "Blue", "Purple", "Pink", "Red", "Orange", "Green", "Gray")
        /** Shares of the screen. The last one is as high as on an iPhone. */
        val HEIGHT = Choice("height", "Height", 1, "Short", "Standard", "Tall", "Extra Tall", "iPhone Size")
        val SHARES = floatArrayOf(.34f, BoardView.SHARE, .42f, .46f)
        val CORNERS = Choice("corners", "Key Corners", 1, "Square", "Standard", "Round"); val ROUND = floatArrayOf(.35f, 1f, 1.9f)
        val LETTERS = Choice("letters", "Letter Size", 1, "Small", "Standard", "Large"); val GROW = floatArrayOf(.86f, 1f, 1.15f)
        val VOLUME = Choice("volume", "Volume", 1, "Quiet", "Standard", "Loud"); val LOUD = floatArrayOf(.3f, .8f, 1f)
        val BUZZ = Choice("buzz", "Haptic Strength", 0, "Light", "Medium", "Strong")
        private val THEMES = listOf("auto", "light", "dark")
        val APPEARANCE = Choice("theme", "Appearance", 0, "Automatic", "Light", "Dark")
        val SYMBOLS = Choice("symbols", "Symbols Layout", 0, "iPhone", "Gboard")
        /** What is above the keys while Predictive Text is off. */
        val BAR = Choice("bar", "Bar Without Predictions", 0, "Hidden", "Tools")
        val CHOICES = listOf(COLOR, ACCENT, APPEARANCE, HEIGHT, CORNERS, LETTERS, SYMBOLS, BAR, VOLUME, BUZZ)
        val LOOKS = setOf("theme", BOLD, COLOR.key, ACCENT.key, HEIGHT.key, CORNERS.key, LETTERS.key)
        /** These change the keyboard at once, even while it is open. */
        val LIVE = LOOKS + setOf(MIC, CLOSE, PREDICT, SYMBOLS.key, BAR.key)
        private val OFF = setOf(HAPTIC, BOLD)
    }
}

/** Above the keys: suggestions, nothing, or buttons. */
enum class Head { WORDS, NONE, TOOLS }
enum class Tool { CLIPBOARD, ALL, LEFT, RIGHT, HAND, SETTINGS }

/** A setting with a few answers. [start] is the one at first. */
class Choice(val key: String, val title: String, val start: Int, vararg val names: String)
