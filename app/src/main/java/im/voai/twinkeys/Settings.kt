package im.voai.twinkeys

import android.content.Context

class Settings(context: Context) {
    val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun on(key: String) = store.getBoolean(key, key !in OFF)
    fun set(key: String, on: Boolean) = store.edit().putBoolean(key, on).apply()
    var theme get() = store.getString("theme", "auto")!!; set(v) = store.edit().putString("theme", v).apply()
    var lang get() = if (store.getString("lang", "EN") == "AR" && on(ARABIC)) Lang.AR else Lang.EN; set(v) = store.edit().putString("lang", v.name).apply()
    var hand get() = store.getInt("hand", 0); set(v) = store.edit().putInt("hand", v).apply()
    var recent: List<String>
        get() = store.getString("recent", null)?.split(' ') ?: listOf("😂", "❤️", "😍", "🥰", "😊", "👍", "🙏", "😭", "😘", "🔥", "🎉", "😅", "🤔", "👏", "💪", "✨", "😎", "🥹", "💀", "👀")
        set(v) = store.edit().putString("recent", v.joinToString(" ")).apply()

    companion object {
        const val SOUND = "sound"; const val HAPTIC = "haptic"; const val PREVIEW = "preview"; const val CAPS = "caps"; const val CORRECT = "correct"
        const val PREDICT = "predict"; const val PERIOD = "period"; const val SMART = "smart"; const val ARABIC = "arabic"; const val GLASS = "glass"; const val SLIDE = "slide"; const val INLINE = "inline"; const val CLIPS = "clips"; const val SHORT = "short"; const val PASTE = "paste"
        private val OFF = setOf(HAPTIC)
    }
}
