package im.voai.twinkeys

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

/**
 * The words of each language: some are in the app, the others are downloaded from this project's GitHub page.
 * This is the only file that uses the internet, and only our settings start a download, never the keyboard.
 */
object Packs {
    /** NONE: there is no list for this language, only its letters. */
    enum class State { BUILT_IN, NONE, GET, LOADING, READY, FAILED }
    class Pack(val size: Int, val hash: String)

    /** Changes in the settings when a list arrived or was deleted. */
    const val NEWS = "packs"
    internal var base = "https://raw.githubusercontent.com/voai-llc/iKeyboard/languages/1/"
    private val work = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var index: Map<String, Pack>? = null
    private var inside: Set<String>? = null
    /** Parts of 100 that have arrived, for what is on its way or waiting. */
    private val coming = HashMap<Lang, Int>()
    private val failed = HashMap<Lang, String>()
    private val stopped = HashSet<Lang>()
    /** Called on the main thread whenever something here changes. */
    val watchers = LinkedHashSet<(Lang) -> Unit>()

    private fun index(c: Context) = index ?: c.assets.open("packs.txt").bufferedReader().readLines().associate { l -> l.split('\t').let { it[0] to Pack(it[1].toInt(), it[2]) } }.also { index = it }
    private fun inside(c: Context) = inside ?: c.assets.list("")!!.toSet().also { inside = it }
    private fun folder(c: Context) = File(c.filesDir, "packs")
    private fun name(l: Lang, p: Pack) = "${l.code}.${p.hash.take(8)}.txt"
    /** The downloaded list. An older one is still good when the app knows a newer one. */
    private fun file(c: Context, l: Lang) = folder(c).listFiles { f -> f.name.startsWith(l.code + ".") && f.name.endsWith(".txt") }?.maxByOrNull { it.lastModified() }

    fun size(c: Context, l: Lang) = index(c)[l.file]?.size ?: 0
    fun percent(l: Lang) = coming[l] ?: 0
    fun why(l: Lang) = failed[l] ?: ""
    /** Its words are on this phone. */
    fun has(c: Context, l: Lang) = l.file in inside(c) || file(c, l) != null
    fun open(c: Context, l: Lang): InputStream = if (l.file in inside(c)) c.assets.open(l.file) else file(c, l)!!.inputStream()
    fun state(c: Context, l: Lang) = when {
        l.file in inside(c) -> State.BUILT_IN
        l in coming -> State.LOADING
        file(c, l) != null -> State.READY
        l.file !in index(c) -> State.NONE
        l in failed -> State.FAILED
        else -> State.GET
    }

    fun get(context: Context, l: Lang) {
        val c = context.applicationContext; val p = index(c)[l.file] ?: return
        if (state(c, l) != State.GET && state(c, l) != State.FAILED) return
        failed.remove(l); stopped.remove(l); coming[l] = 0; tell(l)
        work.execute {
            val problem = runCatching { load(c, l, p) }.exceptionOrNull()
            main.post {
                coming.remove(l)
                if (l in stopped) { stopped.remove(l); delete(c, l) }
                else if (problem != null) failed[l] = when (problem) {
                    is java.net.UnknownHostException, is java.net.ConnectException -> "No internet connection"
                    is Broken -> "The download was damaged"
                    else -> if (folder(c).usableSpace < 20_000_000) "Not enough space on this phone" else "The download stopped"
                } else news(c)
                tell(l)
            }
        }
    }
    private class Broken : Exception()
    /** Nothing is used before all of it is here and is exactly what this version of the app expects. */
    private fun load(c: Context, l: Lang, p: Pack) {
        val dir = folder(c).apply { mkdirs() }; val part = File(dir, l.code + ".part"); val open = File(dir, l.code + ".new")
        try {
            val web = URL(base + l.code + ".gz").openConnection() as HttpURLConnection
            web.connectTimeout = 15_000; web.readTimeout = 20_000; web.setRequestProperty("User-Agent", "iKeyboard"); web.setRequestProperty("Accept-Encoding", "identity")
            val sum = MessageDigest.getInstance("SHA-256"); var got = 0
            try {
                if (web.responseCode != 200) throw java.io.IOException("HTTP ${web.responseCode}")
                web.inputStream.use { i -> part.outputStream().use { o ->
                    val b = ByteArray(16_384); var shown = 0
                    while (true) {
                        val n = i.read(b); if (n < 0) break
                        got += n; if (got > p.size) throw Broken()
                        sum.update(b, 0, n); o.write(b, 0, n)
                        val now = (got * 100L / p.size).toInt()
                        if (now >= shown + 4) { shown = now; main.post { if (l in coming) { coming[l] = now; tell(l) } } }
                    }
                } }
            } finally { web.disconnect() }
            if (got != p.size) throw java.io.IOException("cut off")
            if (sum.digest().joinToString("") { "%02x".format(it) } != p.hash) throw Broken()
            GZIPInputStream(part.inputStream()).use { i -> open.outputStream().use { i.copyTo(it) } }
            val old = file(c, l); val now = File(dir, name(l, p))
            if (!open.renameTo(now)) throw java.io.IOException("rename")
            if (old != null && old != now) old.delete()
        } finally { part.delete(); open.delete() }
    }
    /** Also stops one that is on its way. */
    fun remove(context: Context, l: Lang) {
        val c = context.applicationContext; failed.remove(l)
        if (l in coming) stopped += l else if (file(c, l) != null) { delete(c, l); news(c) }
        tell(l)
    }
    private fun delete(c: Context, l: Lang) { folder(c).listFiles { f -> f.name.startsWith(l.code + ".") }?.forEach { it.delete() } }
    private fun news(c: Context) = Settings(c).store.let { it.edit().putInt(NEWS, it.getInt(NEWS, 0) + 1).apply() }
    private fun tell(l: Lang) { watchers.toList().forEach { it(l) } }
}
