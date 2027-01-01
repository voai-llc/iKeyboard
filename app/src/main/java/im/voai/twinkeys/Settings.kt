package im.voai.twinkeys

import android.content.Context
import android.content.res.Resources

class Settings(private val context: Context) {
    val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun on(key: String) = store.getBoolean(key, key !in OFF)
    fun set(key: String, on: Boolean) = store.edit().putBoolean(key, on).apply()
    var theme get() = store.getString("theme", "auto")!!; set(v) = store.edit().putString("theme", v).apply()
    /** The keyboards to switch between, never empty. At first English and what the phone is set to. */
    var langs: List<Lang>
        get() {
            store.getString("langs", null)?.split(' ')?.mapNotNull { n -> Lang.entries.firstOrNull { it.name == n } }?.takeIf { it.isNotEmpty() }?.let { return it }
            // Before 1.6 there were only English and Arabic, with Arabic on unless it was turned off.
            val old = context.packageManager.getPackageInfo(context.packageName, 0).let { it.firstInstallTime != it.lastUpdateTime }
            val phone = Resources.getSystem().configuration.locales.let { l -> Lang.of(List(l.size()) { l[it].language }) }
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
        const val PREDICT = "predict"; const val PERIOD = "period"; const val SMART = "smart"; const val GLASS = "glass"; const val SLIDE = "slide"; const val INLINE = "inline"; const val CLIPS = "clips"; const val SHORT = "short"; const val PASTE = "paste"
        private val OFF = setOf(HAPTIC)
    }
}
