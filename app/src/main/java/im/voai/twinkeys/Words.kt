package im.voai.twinkeys

import java.io.File
import java.io.InputStream
import kotlin.math.abs

/** One language's word list, with completion and spelling correction. */
class Words(input: InputStream, private val lang: Lang) {
    private val low: Array<String>
    private val shown: Array<String>
    private val freq: IntArray
    private val spot = HashMap<Char, Pair<Float, Float>>()

    init {
        val a = ArrayList<String>(160_000); val b = ArrayList<String>(160_000); val f = ArrayList<Int>(160_000)
        input.bufferedReader().useLines { lines ->
            for (l in lines) {
                val t = l.indexOf('\t'); val w = l.substring(0, t); val k = w.lowercase()
                a += if (k == w) w else k; b += w; f += l.substring(t + 1).toInt()
            }
        }
        low = a.toTypedArray(); shown = b.toTypedArray(); freq = f.toIntArray()
        Layouts.rows(lang).forEachIndexed { r, row ->
            val shift = if (lang == Lang.EN) floatArrayOf(0f, .5f, 1.5f)[r] else 0f
            row.forEachIndexed { i, c -> spot[c] = Pair(i + shift, r.toFloat()) }
        }
    }

    private fun find(word: String): Int = low.binarySearch(word)
    fun has(word: String) = find(word) >= 0
    fun display(word: String): String? = find(word).let { if (it >= 0) shown[it] else null }

    fun complete(prefix: String, count: Int): List<String> {
        var i = find(prefix); if (i < 0) i = -i - 1
        val best = ArrayList<Int>()
        while (i < low.size && low[i].startsWith(prefix)) {
            if (freq[i] > 0 && low[i] != prefix) {
                val at = best.indexOfFirst { rank(it, prefix) < rank(i, prefix) }.let { if (it < 0) best.size else it }
                if (at < count) { best.add(at, i); if (best.size > count) best.removeAt(count) }
            }
            i++
        }
        return best.map { shown[it] }
    }
    /** How likely it is that [prefix] is just the beginning of [word]. */
    fun promise(word: String, prefix: String) = find(word.lowercase()).let { if (it < 0) 0 else rank(it, prefix) }
    fun weightOf(word: String) = find(word).let { if (it < 0) 0 else freq[it] }
    private fun rank(i: Int, prefix: String) = freq[i] - 4 * (low[i].length - prefix.length)

    val size get() = low.size
    fun key(i: Int) = low[i]
    fun weight(i: Int) = freq[i]
    fun shownAt(i: Int) = shown[i]
    fun plain(c: Char) = when (c) {
        'à', 'á', 'â', 'ä', 'ã', 'å' -> 'a'; 'è', 'é', 'ê', 'ë' -> 'e'; 'ì', 'í', 'î', 'ï' -> 'i'
        'ò', 'ó', 'ô', 'ö', 'õ' -> 'o'; 'ù', 'ú', 'û', 'ü' -> 'u'; 'ç' -> 'c'; 'ñ' -> 'n'
        'أ', 'إ', 'آ' -> 'ا'; 'ة' -> 'ه'; 'ى', 'ئ' -> 'ي'; 'ؤ' -> 'و'
        else -> c
    }

    private fun swap(typed: Char, meant: Char): Float {
        if (typed == meant) return 0f
        if (plain(typed) == plain(meant)) return .15f
        val a = spot[typed]; val b = spot[plain(meant)]
        if (a == null || b == null) return 1.2f
        return if (abs(a.first - b.first) <= 1.05f && abs(a.second - b.second) <= 1f) .6f else 1.2f
    }

    class Fix(val word: String, val cost: Float, val score: Float)

    /**
     * The closest known words. The list is sorted, so neighbours share their first letters and the table rows
     * for those are kept, and a hopeless beginning skips every word that starts with it.
     */
    fun fixes(typed: String, count: Int): List<Fix> {
        val n = typed.length
        val limit = when { n < 2 -> return emptyList(); n <= 3 -> .9f; n <= 5 -> 1.25f; else -> 1.9f }
        val rows = Array(n + 6) { FloatArray(n + 1) }
        for (j in 0..n) rows[0][j] = j * .9f
        val best = ArrayList<Fix>()
        var before = ""; var dead = Int.MAX_VALUE
        for (i in low.indices) {
            val w = low[i]
            var same = 0; val most = minOf(w.length, before.length)
            while (same < most && w[same] == before[same]) same++
            if (same >= dead) continue
            before = w; dead = Int.MAX_VALUE
            for (r in same + 1..w.length) {
                if (r > n + 4) { dead = r; break }
                val row = rows[r]; val up = rows[r - 1]; val c = w[r - 1]
                val skip = if (c == '\'' ) .15f else if (r > 1 && w[r - 2] == c) .3f else .9f
                row[0] = up[0] + skip
                var least = row[0]
                for (j in 1..n) {
                    val t = typed[j - 1]
                    var v = up[j - 1] + swap(t, c) + if (r == 1 && j == 1 && t != c) .3f else 0f
                    v = minOf(v, up[j] + skip)
                    v = minOf(v, row[j - 1] + if (j > 1 && typed[j - 2] == t) .5f else .9f)
                    if (r > 1 && j > 1 && t == w[r - 2] && typed[j - 2] == c) v = minOf(v, rows[r - 2][j - 2] + .6f)
                    row[j] = v; if (v < least) least = v
                }
                // Swapped letters reach back two rows, so allow for that before giving up.
                if (least > limit + .3f) { dead = r; break }
            }
            if (dead != Int.MAX_VALUE || w.length > n + 4 || freq[i] == 0) continue
            val cost = rows[w.length][n]
            if (cost > limit || w == typed) continue
            val score = freq[i] - cost * 85
            if (best.size < count || score > best.last().score) {
                best.add(Fix(shown[i], cost, score)); best.sortByDescending { it.score }
                if (best.size > count) best.removeAt(count)
            }
        }
        return best
    }
}

/** What the keyboard has learned. Stays in the app's private storage on this phone. */
class Learned(private val file: File) {
    private val words = HashMap<String, Int>()
    private val next = HashMap<String, HashMap<String, Int>>()

    init {
        runCatching {
            if (file.exists()) file.forEachLine { l ->
                val p = l.split('\t')
                if (p.size == 3 && p[0].isEmpty()) words[p[1]] = p[2].toInt()
                else if (p.size == 3) next.getOrPut(p[0]) { HashMap() }[p[1]] = p[2].toInt()
            }
        }
    }

    @Synchronized fun knows(word: String) = (words[word.lowercase()] ?: 0) >= 3
    @Synchronized fun keep(word: String) { words[word.lowercase()] = 3 }
    @Synchronized fun saw(before: String, word: String, known: Boolean) {
        val k = word.lowercase()
        if (!known && k.length in 2..30) words[k] = (words[k] ?: 0) + 1
        val m = next.getOrPut(before.lowercase()) { HashMap() }
        m[word] = (m[word] ?: 0) + 1
        if (m.size > 30) m.remove(m.minByOrNull { it.value }!!.key)
        if (next.size > 5000) next.keys.take(500).forEach { next.remove(it) }
        if (words.size > 5000) words.entries.filter { it.value < 3 }.take(1000).forEach { words.remove(it.key) }
    }
    @Synchronized fun after(before: String) = next[before.lowercase()]?.entries?.sortedByDescending { it.value }?.map { it.key } ?: emptyList()
    @Synchronized fun starting(prefix: String) = words.filter { it.value >= 3 && it.key.startsWith(prefix) && it.key != prefix }.keys.toList()
    @Synchronized fun forget() { words.clear(); next.clear(); file.delete() }
    @Synchronized fun save() = runCatching {
        val part = File(file.path + ".new")
        part.bufferedWriter().use { o ->
            words.forEach { (w, n) -> o.write("\t$w\t$n\n") }
            next.forEach { (b, m) -> if (b.isNotEmpty()) m.forEach { (w, n) -> o.write("$b\t$w\t$n\n") } }
        }
        part.renameTo(file)
    }.let { }
}

/** [TYPED] is what was typed, in quotes. [FIX] is what the next space puts in. */
enum class Slot { TYPED, FIX, PLAIN }
class Suggestion(val text: String, val slot: Slot)

object Suggest {
    /** The rest of the word being typed, when it is clear enough to let the space bar accept it. */
    fun ending(words: Words?, learned: Learned, typed: String, bar: List<Suggestion>, refused: Set<String>): String? {
        words ?: return null
        val low = typed.lowercase().replace('’', '\'')
        if (low.length < 3 || low in refused || low.any { !it.isLetter() && it != '\'' } || learned.knows(low)) return null
        val fix = bar.firstOrNull { it.slot == Slot.FIX }?.text
        val word = fix ?: learned.starting(low).firstOrNull() ?: run {
            val some = words.complete(low, 6); val first = some.firstOrNull() ?: return null
            // "school" before "schools", when both are about as common.
            val top = some.filter { it.length < first.length && first.startsWith(it, true) && words.weightOf(it.lowercase()) >= words.weightOf(first.lowercase()) - 20 }.minByOrNull { it.length } ?: first
            val w = words.weightOf(top.lowercase()); val own = words.weightOf(low)
            // What is typed may be a word of its own, such as "the" in "there". Then space must mean just that.
            if (w < 90 || own >= 110 || (own > 0 && w < own + 25)) return null
            if (low.length == 3 && some.any { !it.startsWith(top, true) && w < words.weightOf(it.lowercase()) + 15 }) return null
            top
        }
        val whole = case(word, typed).replace('’', '\'')
        return if (whole.length > low.length && whole.startsWith(typed.replace('’', '\''))) whole.substring(low.length) else null
    }

    /** Common slips where the nearest word is the wrong one. */
    private val slips = mapOf("helo" to "hello", "wierd" to "weird", "freind" to "friend", "alot" to "a lot", "seperate" to "separate", "untill" to "until", "noone" to "no one", "aswell" to "as well")
    private val starts = mapOf(
        Lang.EN to listOf("I", "The", "I'm"), Lang.AR to listOf("أنا", "السلام", "هل"))
    private val follow = mapOf(
        "i" to "am have don't", "i'm" to "not going so", "you" to "are can have", "how" to "are is do", "are" to "you the not", "thank" to "you God goodness",
        "the" to "first same best", "to" to "be the get", "of" to "the course a", "in" to "the a my", "on" to "the my a", "what" to "is are do", "good" to "morning night luck",
        "is" to "the a not", "it" to "is was will", "it's" to "a not the", "a" to "good lot few", "and" to "the I then", "see" to "you the it", "let" to "me you it", "will" to "be you have",
        "we" to "are can have", "can" to "you we I", "do" to "you it not", "don't" to "know think have", "for" to "the you a", "have" to "a to been", "be" to "a there able",
        "صباح" to "الخير النور الورد", "السلام" to "عليكم على عليك", "كيف" to "حالك الحال كان", "شو" to "في رأيك عم", "إن" to "شاء كان لم", "شاء" to "الله", "الحمد" to "لله", "أنا" to "في لا من",
    )

    fun case(word: String, like: String): String = when {
        like.length > 1 && like.any { it.isLetter() } && like == like.uppercase() && like != like.lowercase() -> word.uppercase()
        like.firstOrNull()?.isUpperCase() == true -> word.replaceFirstChar { it.uppercase() }
        else -> word
    }

    /** Suggestions for the word being typed, or for the next word when [typed] is empty. */
    fun bar(words: Words?, learned: Learned, lang: Lang, before: String, typed: String, capital: Boolean, correct: Boolean, refused: Set<String>): List<Suggestion> {
        if (typed.isEmpty()) {
            val list = (learned.after(before) + (follow[before.lowercase()]?.split(' ') ?: emptyList()) + starts[lang]!!).distinctBy { it.lowercase() }.take(3)
            return list.map { w -> Suggestion(if (capital) w.replaceFirstChar { it.uppercase() } else if (w == "The") "the" else w, Slot.PLAIN) }
        }
        words ?: return emptyList()
        val low = typed.lowercase().replace('’', '\'')
        val shown = words.display(low)
        val known = shown != null || learned.knows(low)
        val exact = if (shown != null) case(shown, typed) else typed
        var fix: String? = if (shown != null && exact != typed.replace('’', '\'')) exact else null
        val more = (learned.starting(low).take(1) + words.complete(low, 4)).map { case(it, typed) }
        val fixes = if (known && more.size >= 2) emptyList() else words.fixes(low, 4)
        // Half of a long word looks like a typo of a short one.
        val half = !known && low.length >= 4 && more.isNotEmpty() && words.promise(more[0], low) > (fixes.firstOrNull()?.score ?: 0f)
        if (!known && !half && lang == Lang.EN && fixes.isNotEmpty()) {
            val top = fixes[0]
            if (top.score > 0 || top.cost <= .7f) fix = case(top.word, typed)
        }
        slips[low]?.let { if (lang == Lang.EN) fix = case(it, typed) }
        if (!correct || low in refused || typed.any { it.isDigit() }) fix = null
        val out = ArrayList<Suggestion>()
        if (fix != null) { out += Suggestion(typed, Slot.TYPED); out += Suggestion(fix, Slot.FIX) }
        else out += Suggestion(typed, if (known) Slot.PLAIN else Slot.TYPED)
        val rest = if (known || half) more + fixes.map { case(it.word, typed) } else fixes.map { case(it.word, typed) } + more
        for (w in rest) if (out.size < 3 && out.none { it.text.equals(w, true) }) out += Suggestion(w, Slot.PLAIN)
        return out
    }
}
