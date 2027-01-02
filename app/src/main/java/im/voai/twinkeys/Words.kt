package im.voai.twinkeys

import java.io.File
import java.io.InputStream
import kotlin.math.abs

/** One language's word list, with completion and spelling correction. */
class Words(input: InputStream, private val lang: Lang) {
    private val low: Array<String>
    private val shown: Array<String>
    private val freq: IntArray
    @Volatile private var spot: Map<Char, Pair<Float, Float>> = emptyMap()

    init {
        val a = ArrayList<String>(160_000); val b = ArrayList<String>(160_000); val f = ArrayList<Int>(160_000)
        input.bufferedReader().useLines { lines ->
            for (l in lines) {
                val t = l.indexOf('\t'); val w = l.substring(0, t); val k = lang.down(w)
                a += if (k == w) w else k; b += w; f += l.substring(t + 1).toInt()
            }
        }
        low = a.toTypedArray(); shown = b.toTypedArray(); freq = f.toIntArray()
        arrange(0)
    }

    /** Learns which keys are beside each other, for an answer of [Settings.ORDER]. */
    fun arrange(order: Int) {
        val o = lang.order(order); val spot = HashMap<Char, Pair<Float, Float>>()
        o.rows.forEachIndexed { r, row ->
            val shift = o.start(r)
            row.forEachIndexed { i, c -> spot[c] = Pair(i + shift, r.toFloat()); lang.alts.getOrNull(r + lang.alts.size - 3)?.get(i)?.let { spot.putIfAbsent(it, Pair(i + shift, r.toFloat())) } }
        }
        lang.top.forEachIndexed { i, c -> spot[c] = Pair(i + (lang.columns - lang.top.length) / 2f, -1f); if (lang.alts.size == 4) spot.putIfAbsent(lang.alts[0][i], Pair(i + (lang.columns - lang.top.length) / 2f, -1f)) }
        this.spot = spot
    }

    private fun find(word: String): Int = low.binarySearch(word)
    private fun first(prefix: String) = find(prefix).let { if (it < 0) -it - 1 else it }
    fun has(word: String) = find(word) >= 0
    fun hasPrefix(prefix: String) = low.getOrNull(first(prefix))?.startsWith(prefix) == true
    fun display(word: String): String? = find(word).let { if (it >= 0) shown[it] else null }

    fun complete(prefix: String, count: Int): List<String> {
        var i = first(prefix)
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
    /** Each tap can stand for any letter on that key. A held key has just one choice. */
    fun matching(keys: List<String>, literal: String): List<String> {
        val best = ArrayList<Pair<String, Int>>()
        for (c in keys.first()) {
            var i = first(c.toString())
            while (i < low.size && low[i][0] == c) {
                val word = low[i]; val weight = freq[i++]
                if (weight == 0 || word.length < keys.size || keys.indices.any { word[it] !in keys[it] }) continue
                // Prefer a whole word, then frequency and the side of each key that was tapped.
                val score = weight + 6 * keys.indices.count { word[it] == literal[it] } + if (word.length == keys.size) 120 else -6 * (word.length - keys.size)
                val at = best.indexOfFirst { it.second < score }.let { if (it < 0) best.size else it }
                if (at < 24) { best.add(at, word to score); if (best.size > 24) best.removeAt(24) }
            }
        }
        return best.map { it.first }
    }
    /** Like [complete], for a beginning typed without its accents. */
    fun loosely(prefix: String, count: Int): List<String> {
        if (prefix.length < 3) return emptyList()
        val p = String(CharArray(prefix.length) { plain(prefix[it]) })
        return low.indices.filter { i -> freq[i] > 0 && low[i].length > p.length && p.indices.all { plain(low[i][it]) == p[it] } }.sortedByDescending { rank(it, prefix) }.take(count).map { shown[it] }
    }
    /** How likely it is that [prefix] is just the beginning of [word]. */
    fun promise(word: String, prefix: String) = find(lang.down(word)).let { if (it < 0) 0 else rank(it, prefix) }
    fun weightOf(word: String) = find(word).let { if (it < 0) 0 else freq[it] }
    private fun rank(i: Int, prefix: String) = freq[i] - 4 * (low[i].length - prefix.length)

    /** What to offer before anything is typed, when nothing better is known. */
    val common: List<String> by lazy { freq.indices.sortedByDescending { freq[it] }.take(3).map { shown[it] } }

    val size get() = low.size
    fun key(i: Int) = low[i]
    fun weight(i: Int) = freq[i]
    fun shownAt(i: Int) = shown[i]
    fun plain(c: Char) = if (c.code < PLAIN.size) PLAIN[c.code] else if (c.code in 0x1E00..0x1EFF) PLAIN_VI[c.code - 0x1E00] else when (c) {
        'ㅃ' -> 'ㅂ'; 'ㅉ' -> 'ㅈ'; 'ㄸ' -> 'ㄷ'; 'ㄲ' -> 'ㄱ'; 'ㅆ' -> 'ㅅ'; 'ㅒ' -> 'ㅐ'; 'ㅖ' -> 'ㅔ'
        else -> c
    }
    private companion object {
        /** Letters without their accents. A table, because it is asked for every letter of every word. й and ї stay: they are letters of their own. */
        fun bare(c: Char): Char = java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD)[0]
        val PLAIN = CharArray(0x700) { i -> val c = i.toChar(); if (i in 0xC0..0x24F || i in 0x370..0x3FF) bare(c) else c }.also { t ->
            fun put(from: String, to: String) = from.forEachIndexed { i, c -> t[c.code] = to[i] }
            put("ßđðłøæœıþħəɓɗƙƴŋς", "sddloaoithebdkynσ"); put("ёъґ", "еьг"); put("أإآةىئؤ", "اااهييو")
        }
        val PLAIN_VI = CharArray(0x100) { bare((0x1E00 + it).toChar()) }
    }

    /** The same letters, give or take their accents. */
    fun same(a: String, b: String) = a.length == b.length && a.indices.all { plain(a[it]) == plain(b[it]) }

    private fun swap(typed: Char, meant: Char): Float {
        if (typed == meant) return 0f
        if (plain(typed) == plain(meant)) return .15f
        val a = spot[typed]; val b = spot[meant] ?: spot[plain(meant)]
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
class Learned(private val file: File, private val lang: Lang = Lang.EN) {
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

    @Synchronized fun knows(word: String) = (words[lang.down(word)] ?: 0) >= 3
    @Synchronized fun keep(word: String) { words[lang.down(word)] = 3 }
    @Synchronized fun saw(before: String, word: String, known: Boolean) {
        val k = lang.down(word)
        if (!known && k.length in 2..30) words[k] = (words[k] ?: 0) + 1
        val m = next.getOrPut(lang.down(before)) { HashMap() }
        m[word] = (m[word] ?: 0) + 1
        if (m.size > 30) m.remove(m.minByOrNull { it.value }!!.key)
        if (next.size > 5000) next.keys.take(500).forEach { next.remove(it) }
        if (words.size > 5000) words.entries.filter { it.value < 3 }.take(1000).forEach { words.remove(it.key) }
    }
    @Synchronized fun after(before: String) = next[lang.down(before)]?.entries?.sortedByDescending { it.value }?.map { it.key } ?: emptyList()
    @Synchronized fun starting(prefix: String) = words.filter { it.value >= 3 && it.key.startsWith(prefix) && it.key != prefix }.keys.map { if (lang.way == Way.HANGUL) Hangul.join(it) else it }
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
    fun ending(words: Words?, learned: Learned, lang: Lang, typed: String, bar: List<Suggestion>, refused: Set<String>): String? {
        if (words == null || lang.way != Way.WORDS) return null
        val low = lang.down(typed).replace('’', '\'')
        if (low.length < 3 || low in refused || low.any { !Typist.part(it) || it.isDigit() } || learned.knows(low)) return null
        val fix = bar.firstOrNull { it.slot == Slot.FIX }?.text
        val word = fix ?: learned.starting(low).firstOrNull() ?: run {
            val some = words.complete(low, 6); val first = some.firstOrNull() ?: return null
            // "school" before "schools", when both are about as common.
            val top = some.filter { it.length < first.length && first.startsWith(it, true) && words.weightOf(lang.down(it)) >= words.weightOf(lang.down(first)) - 20 }.minByOrNull { it.length } ?: first
            val w = words.weightOf(lang.down(top)); val own = words.weightOf(low)
            // What is typed may be a word of its own, such as "the" in "there". Then space must mean just that.
            if (w < 90 || own >= 110 || (own > 0 && w < own + 25)) return null
            if (low.length == 3 && some.any { !it.startsWith(top, true) && w < words.weightOf(lang.down(it)) + 15 }) return null
            top
        }
        val whole = case(word, typed, lang).replace('’', '\'')
        return if (whole.length > low.length && whole.startsWith(typed.replace('’', '\''))) whole.substring(low.length) else null
    }

    /** Common slips where the nearest word is the wrong one. */
    private val slips = mapOf("helo" to "hello", "wierd" to "weird", "freind" to "friend", "alot" to "a lot", "seperate" to "separate", "untill" to "until", "noone" to "no one", "aswell" to "as well")
    private val starts = mapOf(
        Lang.EN to "I The I'm", Lang.AR to "أنا السلام هل", Lang.ID to "aku saya ini", Lang.MS to "saya aku ini", Lang.TL to "ako ang hindi",
        Lang.ES to "yo no que", Lang.PT to "eu não o", Lang.FR to "je c'est les", Lang.DE to "ich das die", Lang.IT to "io non il", Lang.NL to "ik het de",
        Lang.PL to "ja nie to", Lang.TR to "ben bu bir", Lang.RU to "я не это", Lang.TH to "สวัสดี ผม ฉัน", Lang.KO to "나 오늘 네", Lang.JA to "私 今日 ありがとう はい お疲れ様です", Lang.JR to "私 今日 ありがとう はい お疲れ様です", Lang.ZH to "我 你 好的 在 谢谢", Lang.ZT to "我 你 好的 在 謝謝").mapValues { it.value.split(' ') }
    fun first(lang: Lang) = starts[when (lang) { Lang.TH24 -> Lang.TH; Lang.ZB -> Lang.ZT; else -> lang }] ?: emptyList()
    private val follow = mapOf(Lang.EN to mapOf(
        "i" to "am have don't", "i'm" to "not going so", "you" to "are can have", "how" to "are is do", "are" to "you the not", "thank" to "you God goodness",
        "the" to "first same best", "to" to "be the get", "of" to "the course a", "in" to "the a my", "on" to "the my a", "what" to "is are do", "good" to "morning night luck",
        "is" to "the a not", "it" to "is was will", "it's" to "a not the", "a" to "good lot few", "and" to "the I then", "see" to "you the it", "let" to "me you it", "will" to "be you have",
        "we" to "are can have", "can" to "you we I", "do" to "you it not", "don't" to "know think have", "for" to "the you a", "have" to "a to been", "be" to "a there able"),
        Lang.AR to mapOf("صباح" to "الخير النور الورد", "السلام" to "عليكم على عليك", "كيف" to "حالك الحال كان", "شو" to "في رأيك عم", "إن" to "شاء كان لم", "شاء" to "الله", "الحمد" to "لله", "أنا" to "في لا من"),
        Lang.ID to mapOf("aku" to "tidak mau akan", "saya" to "tidak akan mau", "kamu" to "tidak bisa mau", "terima" to "kasih", "selamat" to "pagi malam datang", "apa" to "kabar yang itu", "tidak" to "ada bisa tahu",
            "gak" to "ada bisa tahu", "nggak" to "ada bisa tahu", "sama" to "sama saya aku", "di" to "rumah sini mana", "ke" to "rumah sini mana", "yang" to "lain itu sama", "lagi" to "di apa makan", "mau" to "ke makan pergi", "gue" to "gak mau lagi", "sampai" to "jumpa nanti besok", "hati" to "hati saya"),
        Lang.MS to mapOf("saya" to "tidak akan nak", "aku" to "tak nak dah", "terima" to "kasih", "selamat" to "pagi malam datang", "apa" to "khabar yang itu", "tak" to "ada boleh tahu", "nak" to "pergi makan ke", "sama" to "sama dengan saya", "di" to "rumah sini mana", "jom" to "makan pergi lepak"),
        Lang.TL to mapOf("magandang" to "umaga gabi hapon", "maraming" to "salamat", "salamat" to "po sa", "mahal" to "kita ko na", "ano" to "ang ba na", "hindi" to "ko ako na", "ako" to "ay na po", "sa" to "akin iyo mga", "ang" to "mga aking", "gusto" to "ko mo kita", "kumusta" to "ka na po"),
        Lang.ES to mapOf("buenos" to "días", "buenas" to "noches tardes", "por" to "favor qué eso", "muchas" to "gracias", "te" to "quiero amo", "me" to "gusta voy", "no" to "me sé es", "de" to "la los que", "en" to "la el un", "a" to "la ver los", "qué" to "tal es haces", "cómo" to "estás está te"),
        Lang.PT to mapOf("bom" to "dia", "boa" to "noite tarde", "muito" to "obrigado bom bem", "tudo" to "bem bom", "por" to "favor que isso", "eu" to "não vou te", "não" to "sei é vou", "te" to "amo", "de" to "um uma que", "o" to "que meu", "você" to "está não pode"),
        Lang.FR to mapOf("bonne" to "nuit journée soirée", "je" to "suis ne t'aime", "merci" to "beaucoup pour", "s'il" to "te vous", "à" to "la demain toi", "de" to "la l' ma", "tu" to "es as vas", "ça" to "va fait", "c'est" to "pas bien un", "il" to "y est a"),
        Lang.DE to mapOf("guten" to "Morgen Tag Abend", "gute" to "Nacht Idee", "vielen" to "Dank", "ich" to "bin habe liebe", "du" to "bist hast kannst", "wie" to "geht's viel ist", "es" to "ist geht gibt", "das" to "ist war", "in" to "der die den", "bis" to "später morgen dann"),
        Lang.IT to mapOf("buona" to "notte giornata sera", "ti" to "amo voglio", "per" to "favore me la", "come" to "stai va", "non" to "è lo ho", "che" to "cosa è", "di" to "più un una", "a" to "casa dopo domani", "grazie" to "mille per"),
        Lang.NL to mapOf("goede" to "morgen avond nacht", "dank" to "je u", "ik" to "ben heb hou", "hoe" to "gaat is", "het" to "is gaat", "in" to "de het een", "van" to "de het mijn", "tot" to "morgen straks zo", "ja" to "is dat"),
        Lang.PL to mapOf("dzień" to "dobry", "dobry" to "wieczór", "do" to "zobaczenia domu jutra", "co" to "to słychać robisz", "nie" to "ma wiem jest", "kocham" to "cię", "na" to "pewno razie", "jak" to "się to", "w" to "domu tym"),
        Lang.TR to mapOf("günaydın" to "canım", "iyi" to "geceler akşamlar günler", "çok" to "teşekkürler güzel iyi", "seni" to "seviyorum çok", "ne" to "zaman var kadar", "bir" to "şey gün daha", "teşekkür" to "ederim ederiz", "ben" to "de bir seni", "nasıl" to "gidiyor oldu"),
        Lang.TH to mapOf("สวัสดี" to "ครับ ค่ะ", "ขอบคุณ" to "ครับ ค่ะ มาก", "ไม่" to "เป็นไร มี ได้", "สบาย" to "ดี", "เป็น" to "อะไร ยังไง", "ขอ" to "โทษ ให้"),
        Lang.RU to mapOf("доброе" to "утро", "добрый" to "день вечер", "спокойной" to "ночи", "я" to "не тебя в", "как" to "дела ты это", "у" to "меня нас тебя", "не" to "знаю могу надо", "в" to "этом", "до" to "завтра встречи", "спасибо" to "большое за", "что" to "это ты"),
    )

    fun case(word: String, like: String, lang: Lang): String = when {
        like.length > 1 && like.any { it.isLetter() } && like == lang.up(like) && like != lang.down(like) -> lang.up(word)
        like.firstOrNull()?.isUpperCase() == true -> lang.title(word)
        else -> word
    }

    /** Suggestions for the word being typed, or for the next word when [typed] is empty. */
    fun bar(words: Words?, learned: Learned, lang: Lang, before: String, typed: String, capital: Boolean, correct: Boolean, refused: Set<String>): List<Suggestion> {
        if (typed.isEmpty()) {
            val list = (learned.after(before) + (follow[lang]?.get(lang.down(before))?.split(' ') ?: emptyList()) + (starts[lang] ?: words?.common ?: emptyList())).distinctBy { lang.down(it) }.take(3)
            return list.map { w -> Suggestion(if (capital) lang.title(w) else if (w == "The") "the" else w, Slot.PLAIN) }
        }
        val low = lang.down(typed).replace('’', '\'')
        // No list for this language, or not yet. What was learned still helps.
        words ?: return learned.starting(low).take(2).let { l -> if (l.isEmpty()) l.map { Suggestion(it, Slot.PLAIN) } else listOf(Suggestion(typed, Slot.PLAIN)) + l.map { Suggestion(case(it, typed, lang), Slot.PLAIN) } }
        if (lang.way == Way.HANGUL) {
            // Korean words take so many endings that an unknown one is rarely wrong. So nothing is corrected.
            val more = (learned.starting(low).take(1) + words.complete(low, 4)).distinct().filter { it != typed }.take(2)
            return listOf(Suggestion(typed, if (words.has(low) || learned.knows(low)) Slot.PLAIN else Slot.TYPED)) + more.map { Suggestion(it, Slot.PLAIN) }
        }
        // l'ami, dell'arte: a short word glued on. What follows is looked up by itself.
        val cut = if (lang == Lang.FR || lang == Lang.IT) low.indexOf('\'') else -1
        if (cut in 1..6 && cut < low.length - 1 && words.complete(low, 1).isEmpty() && !words.has(low)) {
            val head = typed.substring(0, cut + 1); val rest = typed.substring(cut + 1)
            return bar(words, learned, lang, before, rest, false, correct && low !in refused, refused).map { Suggestion(head + it.text, it.slot) }
        }
        val shown = words.display(low)
        val known = shown != null || learned.knows(low)
        val exact = if (shown != null) case(shown, typed, lang) else typed
        var fix: String? = if (shown != null && exact != typed.replace('’', '\'')) exact else null
        val more = (learned.starting(low).take(1) + words.complete(low, 4)).ifEmpty { if (lang.cased && !lang.fixes) words.loosely(low, 2) else emptyList() }.map { case(it, typed, lang) }
        val fixes = if (known && more.size >= 2) emptyList() else words.fixes(low, 4)
        // Half of a long word looks like a typo of a short one.
        val half = !known && low.length >= 4 && more.isNotEmpty() && words.promise(more[0], low) > (fixes.firstOrNull()?.score ?: 0f)
        if (!known && !half && lang.fixes && fixes.isNotEmpty()) {
            val top = fixes[0]
            if (top.score > 0 || top.cost <= .7f) fix = case(top.word, typed, lang)
        }
        // The other lists are smaller, or miss many endings. There, only forgotten accents are put in.
        if (!known && !lang.fixes && !lang.rtl && low.length > 1) fixes.filter { words.same(lang.down(it.word), low) }.maxByOrNull { words.weightOf(lang.down(it.word)) }?.let { fix = case(it.word, typed, lang) }
        slips[low]?.let { if (lang == Lang.EN) fix = case(it, typed, lang) }
        if (!correct || low in refused || typed.any { it.isDigit() }) fix = null
        val out = ArrayList<Suggestion>()
        if (fix != null) { out += Suggestion(typed, Slot.TYPED); out += Suggestion(fix, Slot.FIX) }
        else out += Suggestion(typed, if (known) Slot.PLAIN else Slot.TYPED)
        val rest = if (known || half) more + fixes.map { case(it.word, typed, lang) } else fixes.map { case(it.word, typed, lang) } + more
        for (w in rest) if (out.size < 3 && out.none { it.text.equals(w, true) }) out += Suggestion(w, Slot.PLAIN)
        return out
    }
}
