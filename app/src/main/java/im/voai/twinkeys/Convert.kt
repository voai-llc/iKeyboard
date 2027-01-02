package im.voai.twinkeys

import java.nio.ByteBuffer
import java.util.PriorityQueue

/** Korean: key presses such as ㅎㅏㄴ make the block 한. */
object Hangul {
    private const val L = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"; private const val V = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"; private const val T = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"
    private val two = "ㅘㅗㅏ ㅙㅗㅐ ㅚㅗㅣ ㅝㅜㅓ ㅞㅜㅔ ㅟㅜㅣ ㅢㅡㅣ ㄳㄱㅅ ㄵㄴㅈ ㄶㄴㅎ ㄺㄹㄱ ㄻㄹㅁ ㄼㄹㅂ ㄽㄹㅅ ㄾㄹㅌ ㄿㄹㅍ ㅀㄹㅎ ㅄㅂㅅ".split(' ').associate { it[0] to it.substring(1) }
    private val one = two.entries.associate { it.value to it.key }
    fun part(c: Char) = c in 'ㄱ'..'ㅣ'
    private fun vowel(c: Char?) = c != null && c in 'ㅏ'..'ㅣ'

    /** The blocks that [keys] make: where each one starts, and its text. A consonant before a vowel always begins a new block. */
    fun blocks(keys: String): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>(); var i = 0
        fun at(j: Int) = keys.getOrNull(j)
        fun vowelAt(j: Int): Pair<Char, Int> = one["${keys[j]}${at(j + 1) ?: ' '}"]?.takeIf { vowel(it) }?.let { it to j + 2 } ?: (keys[j] to j + 1)
        while (i < keys.length) {
            val from = i; val c = keys[i]
            if (!part(c)) { out += from to c.toString(); i++; continue }
            if (vowel(c)) { val (v, n) = vowelAt(i); out += from to v.toString(); i = n; continue }
            if (!vowel(at(i + 1)) || c !in L) { out += from to c.toString(); i++; continue }
            val (v, n) = vowelAt(i + 1); i = n; var t = 0
            val a = at(i)
            if (a != null && T.indexOf(a) > 0 && !vowel(at(i + 1))) {
                val both = at(i + 1)?.let { one["$a$it"] }
                if (both != null && !vowel(at(i + 2))) { t = T.indexOf(both); i += 2 } else { t = T.indexOf(a); i++ }
            }
            out += from to (0xAC00 + (L.indexOf(c) * 21 + V.indexOf(v)) * 28 + t).toChar().toString()
        }
        return out
    }
    fun join(keys: String) = blocks(keys).joinToString("") { it.second }
    fun split(s: String): String {
        if (s.none { it in '가'..'힣' || it in two }) return s
        val o = StringBuilder()
        fun put(c: Char) { if (c != ' ') o.append(two[c] ?: c) }
        for (c in s) if (c in '가'..'힣') { val n = c.code - 0xAC00; put(L[n / 588]); put(V[n / 28 % 21]); put(T[n % 28]) } else put(c)
        return o.toString()
    }
}

/** Japanese letters typed in Latin ones, and the marks of the kana keyboard. */
object Kana {
    private val table = HashMap<String, String>().apply {
        fun row(c: String, kana: String) = "aiueo".forEachIndexed { i, v -> val k = kana.split(' ')[i]; if (k != "-") put("$c$v", k) }
        row("", "あ い う え お"); row("k", "か き く け こ"); row("s", "さ し す せ そ"); row("t", "た ち つ て と"); row("n", "な に ぬ ね の"); row("h", "は ひ ふ へ ほ"); row("m", "ま み む め も")
        row("y", "や い ゆ いぇ よ"); row("r", "ら り る れ ろ"); row("w", "わ うぃ う うぇ を"); row("g", "が ぎ ぐ げ ご"); row("z", "ざ じ ず ぜ ぞ"); row("d", "だ ぢ づ で ど"); row("b", "ば び ぶ べ ぼ"); row("p", "ぱ ぴ ぷ ぺ ぽ")
        row("f", "ふぁ ふぃ ふ ふぇ ふぉ"); row("v", "ゔぁ ゔぃ ゔ ゔぇ ゔぉ"); row("j", "じゃ じ じゅ じぇ じょ"); row("sh", "しゃ し しゅ しぇ しょ"); row("ch", "ちゃ ち ちゅ ちぇ ちょ"); row("ts", "つぁ つぃ つ つぇ つぉ")
        for ((c, k) in listOf("k" to "き", "s" to "し", "t" to "ち", "n" to "に", "h" to "ひ", "m" to "み", "r" to "り", "g" to "ぎ", "z" to "じ", "j" to "じ", "d" to "ぢ", "b" to "び", "p" to "ぴ", "f" to "ふ", "v" to "ゔ", "c" to "ち")) row("${c}y", "${k}ゃ ${k}ぃ ${k}ゅ ${k}ぇ ${k}ょ")
        row("th", "てゃ てぃ てゅ てぇ てょ"); row("dh", "でゃ でぃ でゅ でぇ でょ"); row("tw", "- - とぅ - -"); row("dw", "- - どぅ - -"); row("q", "くぁ くぃ く くぇ くぉ")
        for (x in listOf("x", "l")) { row(x, "ぁ ぃ ぅ ぇ ぉ"); row("${x}y", "ゃ - ゅ - ょ"); put("${x}tu", "っ"); put("${x}tsu", "っ"); put("${x}wa", "ゎ") }
    }
    private val starts = HashSet<String>().apply { for (k in table.keys) for (i in 1 until k.length) add(k.substring(0, i)); add("nn") }
    private fun latin(c: Char) = c in 'a'..'z'

    /** [raw] is kana with the letters that do not make one yet at its end. */
    fun add(raw: String, c: Char): String {
        val tail = raw.takeLastWhile(::latin); val head = raw.dropLast(tail.length)
        if (!latin(c)) return if (tail == "n" || tail == "nn") head + "ん" + (if (c == '\'') "" else c) else raw + c
        return head + work(tail + c)
    }
    private fun work(t: String): String = when {
        t.isEmpty() -> ""
        t in table -> table[t]!!
        // こんにちは is often typed konnichiha, with the n counted for both.
        t.length == 3 && t.startsWith("nn") -> "ん" + work(if (t[2] in "aiueoyn") t.substring(1) else t.substring(2)).let { if (t[2] == 'n') "n" else it }
        t in starts -> t
        t[0] == 'n' -> "ん" + work(t.substring(1))
        t[0] == t[1] && t[0] !in "aiueo" || t.startsWith("tc") -> "っ" + work(t.substring(1))
        else -> t[0] + work(t.substring(1))
    }
    fun show(raw: String) = if (raw.endsWith("nn")) raw.dropLast(2) + "ん" else raw
    fun reading(raw: String) = show(raw).let { if (it.endsWith("n")) it.dropLast(1) + "ん" else it }
    fun drop(raw: String) = raw.dropLast(if (raw.endsWith("nn")) 2 else 1)
    /** The kana that can come out of a few Latin letters. */
    fun after(tail: String): Set<Char> = table.entries.filter { it.key.startsWith(tail) }.map { it.value[0] }.toSet()

    private val marks = "かが きぎ くぐ けげ こご さざ しじ すず せぜ そぞ ただ ちぢ つっづ てで とど はばぱ ひびぴ ふぶぷ へべぺ ほぼぽ あぁ いぃ うぅゔ えぇ おぉ やゃ ゆゅ よょ わゎ".split(' ')
    /** The ゛゜小 key: the last letter in its next form. */
    fun mark(raw: String): String { val c = raw.lastOrNull() ?: return raw; val g = marks.firstOrNull { c in it } ?: return raw; return raw.dropLast(1) + g[(g.indexOf(c) + 1) % g.length] }
    fun letter(c: Char) = c in 'ぁ'..'ゖ' || c == 'ー'
    fun kata(s: String) = String(CharArray(s.length) { if (s[it] in 'ぁ'..'ゖ') s[it] + 0x60 else s[it] })
}

/** One way to write what was typed. It stands for the first [used] letters. */
class Cand(val text: String, val used: Int)
interface Engine { fun find(raw: String): List<Cand> }

/** All words that fit somewhere in what was typed, to find the likeliest rows of them. */
private class Lattice(private val size: Int, private val classes: Int, private val startR: Int, private val endL: Int, private val link: (Int, Int) -> Int) {
    class Node(val from: Int, val to: Int, val text: String, val cost: Int, val l: Int, val r: Int) { var best = NEVER }
    private class Row(val node: Node, val after: Row?, val cost: Int, val total: Int)
    val starts = Array(size + 1) { ArrayList<Node>() }; private val ends = Array(size + 1) { ArrayList<Node>() }
    fun add(n: Node) { starts[n.from] += n }

    fun rows(count: Int): List<String> {
        for (i in 0 until size) {
            if (i > 0 && ends[i].isEmpty()) continue
            val known = IntArray(classes) { -1 }
            for (n in starts[i]) {
                if (known[n.l] < 0) known[n.l] = if (i == 0) link(startR, n.l) else ends[i].minOf { it.best + link(it.r, n.l) }
                n.best = known[n.l] + n.cost; ends[n.to] += n
            }
        }
        // Backwards from the end, the likeliest first.
        val open = PriorityQueue<Row>(64) { a, b -> a.total.compareTo(b.total) }; val out = LinkedHashSet<String>()
        for (n in ends[size]) { val c = link(n.r, endL); open += Row(n, null, c, c + n.best) }
        var steps = 0
        while (open.isNotEmpty() && out.size < count && steps++ < 1500) {
            val r = open.poll()!!
            if (r.node.from == 0) { val s = StringBuilder(); var x: Row? = r; while (x != null) { s.append(x.node.text); x = x.after }; out += s.toString(); continue }
            for (n in ends[r.node.from]) { val c = r.cost + r.node.cost + link(n.r, r.node.l); open += Row(n, r, c, c + n.best) }
        }
        return out.toList()
    }
    companion object { const val NEVER = 100_000_000 }
}

private fun ByteBuffer.small(n: Int) = ByteArray(n).also { get(it) }
private fun ByteBuffer.shorts(n: Int) = ShortArray(n).also { asShortBuffer().get(it); position(position() + 2 * n) }
private fun ByteBuffer.chars(n: Int) = CharArray(n).also { asCharBuffer().get(it); position(position() + 2 * n) }
private fun Short.up() = toInt() and 0xFFFF
private fun Byte.up() = toInt() and 0xFF

/** Kana to kanji, with the words and costs of Google's Mozc. tools/make_cjk.py writes the file. */
class Japanese(data: ByteArray) : Engine {
    private val b = ByteBuffer.wrap(data)
    private val readings = b.int; private val ways = b.int; private val letters = b.int; private val chars = b.int
    private val rows = b.int; private val columns = b.int; private val startR = b.int; private val endL = b.int; private val nounR = b.int; private val nounL = b.int
    private val from = IntArray(readings + 1); private val first = IntArray(readings + 1)
    private val let: ByteArray; private val right: ShortArray; private val left: ShortArray; private val cost: ShortArray
    private val size: ByteArray; private val text: CharArray; private val at = IntArray(ways + 1); private val link: ByteArray
    init {
        val a = b.small(readings); val c = b.small(readings)
        for (i in 0 until readings) { from[i + 1] = from[i] + a[i]; first[i + 1] = first[i] + c[i].up() }
        let = b.small(letters); right = b.shorts(ways); left = b.shorts(ways); cost = b.shorts(ways); size = b.small(ways); text = b.chars(chars); link = b.small(rows * columns)
        for (i in 0 until ways) at[i + 1] = at[i] + size[i].up().let { if (it == 255) 0 else it }
    }
    private fun link(r: Int, l: Int) = link[r * columns + l].up() * 64
    private fun code(c: Char) = if (c == 'ー') 0x60 else if (c in 'ぁ'..'ゖ') c.code - 0x3040 else -1
    /** The first reading in [lo] until [hi] whose letter [d] is not below [c]. They share the letters before it. */
    private fun seek(lo: Int, hi: Int, d: Int, c: Int): Int { var a = lo; var z = hi; while (a < z) { val m = (a + z) / 2; if (from[m + 1] - from[m] <= d || let[from[m] + d] < c) a = m + 1 else z = m }; return a }
    private fun write(w: Int, kana: String) = when (val n = size[w].up()) { 0 -> kana; 255 -> Kana.kata(kana); else -> String(text, at[w], n) }
    private fun kana(r: Int) = String(CharArray(from[r + 1] - from[r]) { let[from[r] + it].let { c -> if (c.toInt() == 0x60) 'ー' else (c + 0x3040).toChar() } })

    override fun find(raw: String): List<Cand> {
        val s = Kana.reading(raw); val n = s.length; if (n == 0) return emptyList()
        val net = Lattice(n, columns, startR, endL, ::link); val whole = ArrayList<Pair<Int, String>>(); val begin = ArrayList<Triple<Int, Int, String>>()
        for (i in 0 until n) {
            var lo = 0; var hi = readings; var d = 0
            while (i + d < n) {
                val c = code(s[i + d]); if (c < 0) break
                lo = seek(lo, hi, d, c); hi = seek(lo, hi, d, c + 1); if (lo >= hi) break
                d++
                if (from[lo + 1] - from[lo] != d) continue
                val k = s.substring(i, i + d); val all = i == 0 && d == n
                for (w in first[lo] until first[lo + 1]) {
                    val t = write(w, k); val l = left[w].up(); val r = right[w].up()
                    if (w - first[lo] < 40 || all) net.add(Lattice.Node(i, i + d, t, cost[w].up(), l, r))
                    if (i == 0) { val sum = cost[w].up() + link(startR, l) + if (all) link(r, endL) else 0; if (all) whole += sum to t else begin += Triple(d, sum, t) }
                }
            }
            net.add(Lattice.Node(i, i + 1, s[i].toString(), if (code(s[i]) < 0) 3000 else 12000, nounL, nounR))
        }
        val out = LinkedHashMap<String, Cand>(); fun put(t: String, used: Int) { if (t !in out) out[t] = Cand(t, used) }
        net.rows(4).forEach { put(it, raw.length) }
        whole.sortBy { it.first }; whole.take(5).forEach { put(it.second, raw.length) }
        more(raw, 6).forEach { put(it, raw.length) }
        put(s, raw.length); put(Kana.kata(s), raw.length)
        whole.forEach { put(it.second, raw.length) }
        begin.sortWith(compareBy({ -it.first }, { it.second })); begin.take(120).forEach { put(it.third, it.first) }
        return out.values.toList()
    }
    /** Words that only begin like this. */
    private fun more(raw: String, count: Int): List<String> {
        val tail = raw.takeLastWhile { it in 'a'..'z' }; val s = raw.dropLast(tail.length); if (s.length < 2) return emptyList()
        var lo = 0; var hi = readings
        s.forEachIndexed { d, c -> val k = code(c); if (k < 0) return emptyList(); lo = seek(lo, hi, d, k); hi = seek(lo, hi, d, k + 1) }
        val next = if (tail.isEmpty()) null else Kana.after(tail).map { code(it) }.toSet(); val best = ArrayList<Pair<Int, Int>>()
        for (r in lo until hi) {
            val extra = from[r + 1] - from[r] - s.length; if (extra == 0 || (next != null && let[from[r] + s.length].toInt() !in next)) continue
            val w = first[r]; val sum = cost[w].up() + link(startR, left[w].up()) + link(right[w].up(), endL) + 250 * extra
            if (sum < 9000 && (best.size < count || sum < best.last().first)) { best += sum to r; best.sortBy { it.first }; if (best.size > count) best.removeAt(count) }
        }
        return best.map { write(first[it.second], kana(it.second)) }
    }
}

/** Pinyin to Chinese characters, with the words of Android's own Pinyin keyboard. Whole syllables, or only how they begin. */
open class Chinese(data: ByteArray) : Engine {
    private val b = ByteBuffer.wrap(data)
    private val words = b.int; private val total = b.int
    protected val syllables = String(b.small(b.int)).split(' ')
    private val at = IntArray(words + 1); private val syl: ShortArray; private val cost: ShortArray; private val text: CharArray
    init { val a = b.small(words); for (i in 0 until words) at[i + 1] = at[i] + a[i]; syl = b.shorts(total); cost = b.shorts(words); text = b.chars(total) }

    protected class Step(val id: Int, val to: Int, val extra: Int)
    protected open fun steps(raw: String, from: Int): List<Step> {
        var i = from; while (i < raw.length && raw[i] == '\'') i++
        if (i == raw.length) return emptyList()
        val out = ArrayList<Step>()
        syllables.forEachIndexed { id, s ->
            if (s[0] != raw[i]) return@forEachIndexed
            var n = 1; while (n < s.length && i + n < raw.length && s[n] == raw[i + n]) n++
            val end = i + n == raw.length
            if (n == s.length) out += Step(id, i + n, 0)
            else if (end && !(n == 1 && s[0] in "aeo")) out += Step(id, i + n, if (n == 1) 1200 else 600)
            // nh for 你好. A vowel after it means that the syllable goes on.
            for (lead in if (s.length > 1 && s[1] == 'h') 1..2 else 1..1) // z alone may mean zh too.
                if (n >= lead && s.length > lead && s[0] !in "aeo" && i + lead < raw.length && raw[i + lead] !in "aeiouv" && !(lead == 1 && raw[i + 1] == 'h' && s[0] in "zcs")) out += Step(id, i + lead, 2200)
        }
        return out
    }
    private fun seek(lo: Int, hi: Int, d: Int, id: Int): Int { var a = lo; var z = hi; while (a < z) { val m = (a + z) / 2; if (at[m + 1] - at[m] <= d || syl[at[m] + d] < id) a = m + 1 else z = m }; return a }

    override fun find(raw: String): List<Cand> {
        val n = raw.length; val net = Lattice(n, 1, 0, 0) { _, _ -> 0 }; val all = List(n) { steps(raw, it) }
        for (i in 0 until n) {
            val best = HashMap<Pair<Int, String>, Int>()
            fun walk(lo: Int, hi: Int, d: Int, j: Int, extra: Int) {
                var w = lo
                while (d > 0 && w < hi && at[w + 1] - at[w] == d) {
                    if (extra == 0 || w - lo < 6) { val k = j to String(text, at[w], d); val c = cost[w].up() + extra; if (c < (best[k] ?: Int.MAX_VALUE)) best[k] = c }
                    w++
                }
                if (w < hi && j < n) for (s in all[j]) { val a = seek(w, hi, d, s.id); val z = seek(a, hi, d, s.id + 1); if (a < z) walk(a, z, d + 1, s.to, extra + s.extra) }
            }
            walk(0, words, 0, i, 0)
            best.forEach { (k, c) -> net.add(Lattice.Node(i, k.first, k.second, c, 0, 0)) }
            net.add(Lattice.Node(i, i + 1, if (raw[i] == '\'') "" else raw[i].toString(), if (raw[i] == '\'') 0 else 20000, 0, 0))
        }
        val out = LinkedHashMap<String, Cand>()
        net.rows(3).forEach { if (it.isNotEmpty()) out[it] = Cand(it, n) }
        net.starts[0].filter { it.cost < 20000 && it.text.isNotEmpty() }.sortedWith(compareBy({ -it.to }, { it.cost })).take(300).forEach { if (it.text !in out) out[it.text] = Cand(it.text, it.to) }
        return out.values.toList()
    }
}

/** Traditional Chinese by the signs of Zhuyin (Bopomofo). tools/make_zhuyin.py writes the file. Tones can be left out, and the first has no sign. */
class Zhuyin(data: ByteArray) : Chinese(data) {
    companion object { val LETTERS = 'ㄅ'..'ㄩ'; const val TONES = "ˇˋˊ˙" }
    private val plain = syllables.map { it.trimEnd { c -> c in TONES } }
    override fun steps(raw: String, from: Int): List<Step> {
        val out = ArrayList<Step>()
        plain.forEachIndexed { id, s ->
            if (s.isEmpty() || s[0] != raw[from]) return@forEachIndexed
            var n = 1; while (n < s.length && from + n < raw.length && s[n] == raw[from + n]) n++
            val to = from + n; val next = raw.getOrNull(to)
            if (n == s.length) {
                if (next == null || next !in TONES) out += Step(id, to, 0) else if (syllables[id].last() == next) out += Step(id, to + 1, 0)
            }
            else if (next == null) out += Step(id, to, if (n == 1) 1200 else 600)
            // ㄋㄏ for 你好, where another syllable starts right after the first sign.
            if (s.length > 1 && s[0] <= 'ㄙ' && raw.getOrNull(from + 1)?.let { it <= 'ㄙ' && it in LETTERS } == true) out += Step(id, from + 1, 2200)
        }
        return out
    }
}

/** Vietnamese, typed the way phones and computers there do it: letters that are not needed for sounds add the marks. "tieengs" makes "tiếng". */
object Telex {
    private const val BASE = "aăâeêioôơuưy"
    // For each vowel above: without a tone, and then with s, f, r, x and j.
    private val TONES = "aáàảãạ ăắằẳẵặ âấầẩẫậ eéèẻẽẹ êếềểễệ iíìỉĩị oóòỏõọ ôốồổỗộ ơớờởỡợ uúùủũụ ưứừửữự yýỳỷỹỵ".split(' ')
    private const val KEYS = "zsfrxj"
    private fun part(c: Char): Pair<Char, Int>? { val l = c.lowercaseChar(); for ((i, t) in TONES.withIndex()) { val n = t.indexOf(l); if (n >= 0) return BASE[i] to n }; return null }
    private fun like(c: Char, was: Char) = if (was.isUpperCase()) c.uppercaseChar() else c

    /** The word [w] after the key [k]. Pressing a mark's key again takes the mark back. */
    fun add(w: String, k: Char): String {
        if (w.length > 12) return w + k
        val s = StringBuilder(); var tone = 0
        for (c in w) { val p = part(c); if (p == null) s.append(c) else { if (p.second > 0) tone = p.second; s.append(like(p.first, c)) } }
        val key = k.lowercaseChar(); val low = s.toString().lowercase()
        val vowels = low.indices.filter { low[it] in BASE }
        // "qu" and "gi" count as consonants when a vowel follows.
        val skip = if (vowels.size > 1 && (low.startsWith("qu") || low.startsWith("gi")) && vowels[0] == 1) 1 else 0
        val run = vowels.drop(skip).let { v -> v.takeWhile { it - v[0] == v.indexOf(it) } }
        // Vowels in two places: an English word or a name.
        if (run.isEmpty() || run.size != vowels.size - skip) return if (key == 'd' && low == "d") like('đ', s[0]).toString() else if (key == 'd' && low == "đ") like('d', s[0]).toString() + k else if (key == 'w' && run.isEmpty() && low.isNotEmpty() && low.all { it in "bcdđghklmnpqrstvx" }) w + like('ư', k) else w + k
        fun done() = place(s.toString(), run, tone)
        val t = KEYS.indexOf(key)
        if (t == 0) return if (tone == 0) w + k else { tone = 0; done() }
        if (t > 0) return if (tone == t) { tone = 0; done() + k } else { tone = t; done() }
        fun swap(from: String, to: String): Boolean { for (i in run.reversed()) { val n = from.indexOf(low[i]); if (n >= 0) { s[i] = like(to[n], s[i]); return true } }; return false }
        when (key) {
            'a', 'e', 'o' -> {
                val hat = when (key) { 'a' -> 'â'; 'e' -> 'ê'; else -> 'ô' }
                if (run.any { low[it] == hat }) { swap(hat.toString(), key.toString()); return done() + k }
                if (run.any { low[it] == key || key == 'a' && low[it] == 'ă' || key == 'o' && low[it] == 'ơ' } && !(key == 'o' && low[run.last()] == 'a')) { swap(if (key == 'a') "aă" else if (key == 'o') "oơ" else "e", if (key == 'a') "ââ" else if (key == 'o') "ôô" else "ê"); return done() }
            }
            'w' -> {
                val both = low.indexOf("uo").takeIf { it in run } ?: low.indexOf("ưo").takeIf { it in run } ?: -1
                if (both >= 0) { s[both] = like('ư', s[both]); s[both + 1] = like('ơ', s[both + 1]); return done() }
                if (low.contains("ươ")) { swap("ơ", "o"); val i = low.indexOf("ươ"); s[i] = like('u', s[i]); return done() + k }
                if (run.any { low[it] in "ăơư" }) { swap("ăơư", "aou"); return done() + k }
                if (swap(if (low[run.last()] in "aâ" && run.size > 1 && low[run.last() - 1] == 'o') "aâ" else if (run.any { low[it] == 'u' } && low[run.last()] in "ai") "u" else "aâoôu", if (low[run.last()] in "aâ" && run.size > 1 && low[run.last() - 1] == 'o') "ăă" else if (run.any { low[it] == 'u' } && low[run.last()] in "ai") "ư" else "ăăơơư")) return done()
            }
            'd' -> if (low[0] == 'd') { s[0] = like('đ', s[0]); return done() } else if (low[0] == 'đ') { s[0] = like('d', s[0]); return done() + k }
        }
        // A new letter can move the tone: toá, toán.
        val next = s.toString() + k; val more = if (key in BASE && run.last() == s.length - 1) run + s.length else run
        return if (key in BASE && more === run) w + k else place(next, more, tone)
    }
    /** Writes the [tone] on the vowel where it belongs. */
    private fun place(s: String, run: List<Int>, tone: Int): String {
        if (tone == 0) return s
        val low = s.lowercase()
        val at = run.lastOrNull { low[it] in "ăâêôơư" && !(low[it] == 'ư' && run.any { j -> low[j] == 'ơ' }) }
            ?: if (run.size == 1) run[0] else if (run.size > 2) run[1] else if (run.last() < s.length - 1) run[1] else run[0]
        return s.substring(0, at) + like(TONES[BASE.indexOf(low[at])][tone], s[at]) + s.substring(at + 1)
    }
}
