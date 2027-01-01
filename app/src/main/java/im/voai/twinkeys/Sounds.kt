package im.voai.twinkeys

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class Sounds(private val context: Context, private val settings: Settings) {
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val ids = IntArray(Click.entries.size)
    private var version = -1
    // Asking the system about silent mode, or for a vibration, takes time on every key. So remember the one, and do the other on the side.
    private var silent = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
    private val side = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val ringer = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { silent = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL } }
    init { context.registerReceiver(ringer, IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION)) }

    /** Phones let their speaker sleep, which delays the first sound. An inaudible one wakes it when the keyboard opens. */
    fun wake() {
        silent = audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
        if (settings.on(Settings.SOUND) && !silent) pool.play(ids[0], 0f, 0f, 0, 0, 1f)
    }

    fun refresh() {
        val v = settings.store.getInt("sounds", 0)
        if (v == version) return
        version = v; upgrade(context, settings)
        Click.entries.forEach { k ->
            if (ids[k.ordinal] != 0) pool.unload(ids[k.ordinal])
            val own = own(context, k)
            ids[k.ordinal] = if (own != null) pool.load(own.path, 1) else pool.load(context, builtIn(k), 1)
        }
    }

    private val ticks = listOf(VibrationEffect.EFFECT_TICK, VibrationEffect.EFFECT_CLICK, VibrationEffect.EFFECT_HEAVY_CLICK).map { VibrationEffect.createPredefined(it) }
    fun play(kind: Click) {
        if (settings.on(Settings.SOUND) && !silent) { val v = Settings.LOUD[settings.at(Settings.VOLUME)]; pool.play(ids[kind.ordinal], v, v, 1, 0, 1f) }
        if (settings.on(Settings.HAPTIC)) side.execute { runCatching { vibrator.vibrate(ticks[settings.at(Settings.BUZZ)]) } }
    }
    /** Lets a choice be felt, even while haptics are off. */
    fun feel() = side.execute { runCatching { vibrator.vibrate(ticks[settings.at(Settings.BUZZ)]) } }
    fun close() { runCatching { context.unregisterReceiver(ringer) }; side.shutdown(); pool.release() }

    companion object {
        private fun folder(c: Context) = File(c.filesDir, "sounds").apply { mkdirs() }
        fun own(c: Context, k: Click) = folder(c).listFiles()?.firstOrNull { it.nameWithoutExtension == k.name.lowercase() }

        fun builtIn(k: Click) = when (k) { Click.KEY -> R.raw.key_click; Click.DELETE -> R.raw.key_delete; else -> R.raw.key_modifier }
        /** The name of the file chosen for these keys, or null for the built-in sound. */
        fun name(c: Context, s: Settings, k: Click) = own(c, k)?.let { s.store.getString("sound_${k.name}", null) ?: "Your file" }

        /** Before 1.5 the space bar and return had no sound of their own, but shared the one of shift. */
        private fun upgrade(c: Context, s: Settings) {
            if (s.store.getBoolean("sounds5", false)) return
            own(c, Click.MODIFIER)?.let { f -> for (k in listOf(Click.SPACE, Click.RETURN)) if (own(c, k) == null) f.copyTo(File(folder(c), "${k.name.lowercase()}.${f.extension}")) }
            s.store.edit().putBoolean("sounds5", true).apply()
        }

        /** Which keys a sound file is probably for, judged by its name. */
        fun guess(name: String): Set<Click> = name.lowercase().let {
            when {
                "delete" in it || "backspace" in it -> setOf(Click.DELETE)
                "space" in it -> setOf(Click.SPACE)
                "return" in it || "enter" in it -> setOf(Click.RETURN)
                "modifier" in it || "clear" in it -> setOf(Click.SPACE, Click.RETURN, Click.MODIFIER)
                "click" in it || "normal" in it || "tock" in it || "letter" in it -> setOf(Click.KEY)
                else -> emptySet()
            }
        }

        class Picked(val name: String, val ext: String, val bytes: ByteArray)
        /** Reads a chosen file. Null if it is too big or not a sound this phone can play. */
        fun read(c: Context, uri: Uri): Picked? = runCatching {
            val name = c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "sound.wav"
            var bytes = c.contentResolver.openInputStream(uri)!!.use { i ->
                val o = ByteArrayOutputStream(); val b = ByteArray(65536)
                while (o.size() <= MOST) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n) }
                o.toByteArray() }
            if (bytes.size < 4 || bytes.size > MOST) return null
            var ext = name.substringAfterLast('.', "wav").lowercase().filter { it.isLetterOrDigit() }.take(5)
            if (String(bytes, 0, 4, Charsets.ISO_8859_1) == "caff") { bytes = cafToWav(bytes) ?: return null; ext = "wav" }
            val p = Picked(name, ext, bytes)
            if (playable(c, p)) p else null
        }.getOrNull()
        private const val MOST = 3_000_000
        private fun playable(c: Context, p: Picked): Boolean {
            val f = File(c.cacheDir, "check.${p.ext}"); val x = android.media.MediaExtractor()
            try { f.writeBytes(p.bytes); x.setDataSource(f.path); return (0 until x.trackCount).any { x.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true } }
            finally { x.release(); f.delete() }
        }

        fun use(c: Context, s: Settings, p: Picked, kinds: Collection<Click>) {
            upgrade(c, s)
            for (k in kinds) { own(c, k)?.delete(); File(folder(c), "${k.name.lowercase()}.${p.ext}").writeBytes(p.bytes); s.store.edit().putString("sound_${k.name}", p.name).apply() }
            bump(s)
        }
        /** Back to the built-in sound: for one kind of key, or for all. */
        fun reset(c: Context, s: Settings, kinds: Collection<Click> = Click.entries) { upgrade(c, s); kinds.forEach { own(c, it)?.delete() }; bump(s) }
        private fun bump(s: Settings) = s.store.edit().putInt("sounds", s.store.getInt("sounds", 0) + 1).apply()

        /** Android can't read Apple's .caf wrapper. The plain 16-bit sound inside can go into a .wav unchanged. */
        fun cafToWav(caf: ByteArray): ByteArray? {
            val b = ByteBuffer.wrap(caf); var p = 8
            var rate = 0; var channels = 1; var little = true; var ok = false
            while (p + 12 <= caf.size) {
                val type = String(caf, p, 4, Charsets.ISO_8859_1); val size = b.getLong(p + 4); val at = p + 12
                if (type == "desc") {
                    rate = b.getDouble(at).toInt(); ok = String(caf, at + 8, 4, Charsets.ISO_8859_1) == "lpcm" && b.getInt(at + 28) == 16
                    val flags = b.getInt(at + 12); little = flags and 2 != 0; if (flags and 1 != 0) ok = false
                    channels = b.getInt(at + 24)
                }
                if (type == "data") {
                    if (!ok) return null
                    val from = at + 4; val to = if (size < 0) caf.size else minOf(caf.size.toLong(), at + size).toInt()
                    // A little silence at the end: some phones cut off very short sounds.
                    val data = caf.copyOfRange(from, to).copyOf(to - from + rate / 10 * channels * 2)
                    if (!little) for (i in 0 until to - from - 1 step 2) { val t = data[i]; data[i] = data[i + 1]; data[i + 1] = t }
                    val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                    h.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(channels.toShort())
                    h.putInt(rate).putInt(rate * channels * 2).putShort((channels * 2).toShort()).putShort(16).put("data".toByteArray()).putInt(data.size)
                    return ByteArrayOutputStream().apply { write(h.array()); write(data) }.toByteArray()
                }
                if (size < 0 || size > caf.size) return null
                p = at + size.toInt()
            }
            return null
        }
    }
}
