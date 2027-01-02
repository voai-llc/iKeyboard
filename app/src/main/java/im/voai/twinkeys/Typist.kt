package im.voai.twinkeys

import android.icu.text.BreakIterator
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

/** Turns key presses into text in the app: corrections, double-space period, smart quotes, deleting. */
class Typist(private val settings: Settings, var learned: Learned, private val connection: () -> InputConnection?) {
    var words: Words? = null
    var lang = Lang.EN
    private var info = EditorInfo()
    /** Off for passwords, addresses and fields that ask for no suggestions. */
    var wordy = false; private set
    /** The app asked for no suggestions. They are still offered, but nothing is changed or learned unasked. */
    private var careful = false
    var engine: Engine? = null
    /** What is being put together and can still change: key presses, or the sounds of Japanese and Chinese. */
    var raw = ""; private set
    /** The way to write it that the space bar is on, or -1. */
    var mark = -1; private set
    private var found: Pair<String, List<Cand>>? = null
    private var said = ""; set(v) { field = v; if (raw.isEmpty()) found = null }
    private val sound = StringBuilder(); private val wrote = StringBuilder()
    private val free get() = wordy && !careful
    private var private = false
    private val refused = HashSet<String>()
    private var undo: Pair<String, String>? = null
    private var autoSpace = false
    private var spaceAt = 0L
    private var drawn: Pair<String, List<String>>? = null
    /** What is being put together was drawn: one word that is taken or dropped as a whole. */
    private var swiped = false
    private var ready: Triple<String, String, List<Suggestion>>? = null
    /** This language has no list of words, so everything typed is worth learning. */
    var listless = false
    companion object {
        private val QUOTES = setOf("\"", "'", "-")
        /** Part of a word. Many scripts write vowels as marks, and some use invisible joiners. */
        fun part(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '\u200c' || c == '\u200d' || Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() && c < '\ufe00' || it == Character.COMBINING_SPACING_MARK.toInt() }
    }

    fun start(info: EditorInfo, again: Boolean = false) {
        this.info = info; undo = null; autoSpace = false; spaceAt = 0; ready = null; drawn = null
        // Apps may start again while something is put together. It goes on if it is still there.
        if (!again || raw.isEmpty() || before(shown().length) != shown()) clear()
        else shown().length.let { n -> if (info.initialSelEnd >= n) connection()?.setComposingRegion(info.initialSelEnd - n, info.initialSelEnd) else clear() }
        if (!again) said = ""
        if (!again) synchronized(refused) { refused.clear() }
        val type = info.inputType; val kind = type and InputType.TYPE_MASK_VARIATION
        val text = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT
        private = info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0 || type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        careful = type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        wordy = text && kind !in listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI)
    }

    // ---- Korean, Japanese and Chinese: text that is still being put together ----

    private fun clear() { raw = ""; mark = -1; found = null; swiped = false; sound.clear(); wrote.clear() }
    private fun shown(): String = when (lang.way) {
        Way.HANGUL -> Hangul.join(raw)
        Way.THAI24 -> if (raw.isEmpty()) "" else ways().firstOrNull()?.text ?: Thai24.literal(raw)
        Way.KANA, Way.ROMAJI -> ways().getOrNull(mark)?.let { it.text + raw.drop(it.used) } ?: Kana.show(raw)
        else -> raw
    }
    private fun show() { connection()?.setComposingText(shown(), 1) }
    /** Keeps what is there as it is. */
    fun settle(): Boolean {
        if (raw.isEmpty()) return false
        ways().getOrNull(mark)?.let { keep(raw.take(it.used), it.text); said = it.text }
        clear(); connection()?.finishComposingText(); return true
    }
    /** The app or a tap moved the cursor, or took the text away. */
    fun moved(start: Int, end: Int, from: Int, to: Int) {
        if (raw.isEmpty()) return
        if (from >= 0 && to >= 0) { if (start != end || end != to) settle() } else shown().let { if (before(it.length) != it) clear() }
    }
    private fun keep(sound: String, text: String) { if (!private && sound.length in 1..24) learned.saw("~$sound", text, true) }
    /** The ways to write [raw], or what may come next when there is nothing to write. */
    fun ways(raw: String = this.raw): List<Cand> {
        found?.let { if (it.first == raw) return it.second }
        return look(raw, said, engine, learned, lang)
    }
    private fun look(raw: String, said: String, engine: Engine?, learned: Learned, lang: Lang): List<Cand> {
        if (raw.isEmpty()) return (if (said.isEmpty()) Suggest.first(lang) else learned.after(said).take(8)).map { Cand(it, 0) }
        val all = (learned.after("~$raw").take(3).map { Cand(it, raw.length) } + (engine?.find(raw) ?: emptyList())).distinctBy { it.text }
        if (lang != Lang.TH24 || all.isEmpty()) return all
        // A remembered completion can be offered, but must not add untapped letters.
        val shown = if (settings.on(Settings.CORRECT)) all.firstOrNull { it.text.length == raw.length } else null
        return (listOf(shown ?: Cand(Thai24.literal(raw), raw.length)) + all).distinctBy { it.text }
    }
    fun forget() { said = ""; found = null }
    fun ready() = found?.takeIf { it.first == raw }?.second
    /** The same as [ways], to work out on another thread. */
    fun asking(): () -> List<Cand> { val r = raw; val s = said; val e = engine; val l = learned; val g = lang; return { look(r, s, e, l, g) } }
    /** The way that the next space takes, or has taken. */
    val at get() = if (raw.isEmpty()) -1 else if (lang.chinese || lang == Lang.TH24) 0 else mark
    fun remember(raw: String, all: List<Cand>) { found = raw to all }
    /** Puts in one of [ways]. What it does not stand for stays. */
    fun take(c: Cand) {
        val i = connection() ?: return
        mark = -1
        if (raw.isEmpty()) { i.commitText(c.text, 1); if (!private && said.isNotEmpty()) learned.saw(said, c.text, true); said = c.text; found = null; return }
        val part = raw.take(c.used)
        if (!swiped) keep(part, c.text); if (!private && said.isNotEmpty()) learned.saw(said, c.text, true)
        sound.append(part); wrote.append(c.text); said = c.text
        i.beginBatchEdit(); i.commitText(c.text, 1); raw = raw.drop(c.used).trimStart('\''); found = null
        if (raw.isEmpty()) { if (sound.length > part.length) keep(sound.toString(), wrote.toString()); clear() } else show()
        i.endBatchEdit()
    }
    private fun takeAll() { ways().firstOrNull { it.used == raw.length }?.let { take(it) } ?: settle() }
    val guesses get() = wordy && !careful && settings.on(Settings.PREDICT)
    private fun thai(s: String) {
        val c = connection() ?: return
        if (swiped) settle()
        undo = null; autoSpace = false; spaceAt = 0
        val ch = s.singleOrNull()
        if (!guesses || engine == null || ch == null || ch.lowercaseChar() !in 'a'..'x' && (ch !in 'ก'..'๎' || ch in "ๆฯ฿")) {
            settle(); said = ""; c.commitText(if (ch == null) s else Thai24.literal(s), 1); return
        }
        var all = ways(raw + s)
        // A key that cannot continue this word starts the next one, with no space.
        if (all.isEmpty() && raw.isNotEmpty()) { settle(); all = ways(s) }
        raw += s; remember(raw, all); show()
    }
    private fun sounds(s: String) {
        val c = connection() ?: return
        undo = null; autoSpace = false; spaceAt = 0
        if (mark >= 0) settle()
        if (raw.length > 40) takeAll()
        val one = s.singleOrNull()
        when {
            s == "゛" -> if (raw.isNotEmpty()) raw = Kana.mark(raw) else return
            one == null -> { takeAll(); c.commitText(s, 1); return }
            lang.way == Way.PINYIN -> if (one in 'a'..'z' || (one == '\'' && raw.isNotEmpty())) raw += one else { if (raw.isNotEmpty()) takeAll(); said = ""; c.commitText(s, 1); return }
            lang == Lang.ZB -> when {
                one in Zhuyin.LETTERS -> raw += one
                // A second tone takes the place of the first.
                one in Zhuyin.TONES && raw.isNotEmpty() -> raw = (if (raw.last() in Zhuyin.TONES) raw.dropLast(1) else raw) + one
                else -> { if (raw.isNotEmpty()) takeAll(); said = ""; c.commitText(s, 1); return }
            }
            lang.way == Way.ROMAJI && (one in 'a'..'z' || raw.isNotEmpty()) -> raw = Kana.add(raw, one)
            Kana.letter(one) || raw.isNotEmpty() -> raw += one
            else -> { said = ""; c.commitText(s, 1); return }
        }
        show()
    }
    private fun hangul(s: String) {
        val c = connection() ?: return
        undo = null; autoSpace = false; spaceAt = 0; drawn = null
        val all = raw + s; val b = Hangul.blocks(all)
        c.beginBatchEdit()
        if (b.size > 1) c.commitText(b.dropLast(1).joinToString("") { it.second }, 1)
        raw = all.substring(b.last().first); show(); c.endBatchEdit()
    }

    /** Vietnamese: the word so far is taken up again after a tap into it, so that marks can still be added. */
    private fun telex(s: String) {
        val c = connection() ?: return
        undo = null; autoSpace = false; spaceAt = 0; drawn = null
        c.beginBatchEdit()
        if (raw.isEmpty() && c.getSelectedText(0).isNullOrEmpty()) before(9).takeLastWhile { it.isLetter() }.let { if (it.length in 1..8) { c.deleteSurroundingText(it.length, 0); raw = it } }
        raw = Telex.add(raw, s[0]); show(); c.endBatchEdit()
    }
    private val gap get() = if (lang.joined) "" else " "
    /** Thai, Lao and Khmer have no spaces, so a word is what the phone's dictionary says it is. */
    private fun lastWord(s: String, typing: Boolean = false): String { val i = BreakIterator.getWordInstance(java.util.Locale.forLanguageTag(lang.code)); i.setText(s); i.last(); var start = maxOf(0, i.previous())
        if (!typing) return s.substring(start)
        drawn?.first?.let { if (s.endsWith(it)) return it }
        // An unfinished word can be split, such as ขอบ|คุ while typing ขอบคุณ.
        while (true) { val at = i.previous(); if (at == BreakIterator.DONE) break; if (words?.hasPrefix(s.substring(at)) == true) start = at }
        return s.substring(start)
    }
    private fun before(n: Int) = connection()?.getTextBeforeCursor(n, 0)?.toString() ?: ""

    class Spot(val previous: String, val typed: String, val capital: Boolean)

    /** The text around the cursor. Every question to the app is a wait for it, so this asks all of it at once. */
    data class Glance(val before: String, val after: Char?, val selected: Boolean) { val end get() = after == null || after == '\n' }
    /** May run on another thread, with the [c] of when it was asked for. */
    fun glance(c: InputConnection? = connection()): Glance? {
        c ?: return null
        if (android.os.Build.VERSION.SDK_INT >= 31) c.getSurroundingText(80, 1, 0)?.let { t ->
            val n = t.text.length; val a = minOf(t.selectionStart, t.selectionEnd); val b = maxOf(t.selectionStart, t.selectionEnd)
            if (a in 0..n && b in 0..n) return Glance(t.text.substring(0, a), t.text.getOrNull(b), a != b)
        }
        return Glance(c.getTextBeforeCursor(80, 0)?.toString() ?: "", c.getTextAfterCursor(1, 0)?.firstOrNull(), !c.getSelectedText(0).isNullOrEmpty())
    }

    /** The word being typed and the one before it. Null when suggestions make no sense here. */
    fun spot(): Spot? = if (wordy) spot(glance()) else null
    fun spot(g: Glance?): Spot? {
        if (!wordy || g == null || g.selected || g.after?.isLetterOrDigit() == true && !lang.joined || g.after?.category == CharCategory.NON_SPACING_MARK) return null
        val b = g.before
        val typed = b.takeLastWhile(Companion::part).trimStart('\'', '’').let { if (lang.joined && it.isNotEmpty()) lastWord(it, typing = true) else it }
        val rest = b.dropLast(typed.length)
        if (typed.isNotEmpty() && rest.lastOrNull()?.let { it in "@#/\\_.-:" } == true) return null
        val gap = rest.trimEnd()
        val previous = if (gap.isEmpty() || gap.last() in ".!?؟।॥\n" || '\n' in rest.substring(gap.length)) "" else gap.takeLastWhile(Companion::part).let { if (lang.joined && it.isNotEmpty()) lastWord(it) else it }
        return Spot(previous, typed, capital(g))
    }

    /** Puts in a word that was drawn, with a space before it when needed. The other guesses go in the bar. */
    fun draw(line: List<FloatArray>, keys: Map<Char, FloatArray>, key: Float, shift: Shift) {
        val guesses = Swipe.guess(words ?: return, line, keys, key, if (lang == Lang.TH24) 12 else 4)
        if (guesses.isEmpty()) return
        settle()
        val c = connection() ?: return
        // One word that can still be changed, even when the other choices have different lengths.
        if (lang == Lang.TH24) { raw = guesses.first(); swiped = true; remember(raw, guesses.map { Cand(it, raw.length) }); show(); return }
        val all = guesses.map { w -> curl(if (shift == Shift.LOCK) lang.up(w) else if (shift == Shift.ON) lang.title(w) else w) }
        val b = before(1); val space = if (b.isNotEmpty() && !b[0].isWhitespace() && b[0] !in "([{“‘\"'’/@#-") gap else ""
        c.commitText(space + all[0], 1)
        drawn = all[0] to all; undo = "" to all[0]; autoSpace = false; spaceAt = 0; ready = null
    }

    fun suggest(s: Spot): List<Suggestion> = drawn?.takeIf { it.first == s.typed }?.second?.take(3)?.map { Suggestion(it, Slot.PLAIN) } ?: Suggest.bar(words, learned, lang, s.previous, s.typed, s.capital, settings.on(Settings.CORRECT) && !careful, synchronized(refused) { refused.toSet() })
    fun ending(s: Spot, bar: List<Suggestion>): String? = if (s.typed.isEmpty() || drawn?.first == s.typed) null else
        Suggest.ending(words, learned, lang, s.typed, bar, synchronized(refused) { refused.toSet() })
    /** Space while [rest] is shown in grey after [typed]: takes the whole word. */
    fun accept(typed: String, rest: String): Boolean {
        settle(); val s = spot() ?: return false
        if (s.typed != typed) return false
        val end = curl(rest) + " "
        connection()?.commitText(end, 1)
        learn(s.previous, typed + rest); undo = typed to typed + end; autoSpace = true; spaceAt = 0; ready = null
        return true
    }
    fun remember(s: Spot, bar: List<Suggestion>) { ready = Triple(s.previous, s.typed, bar) }

    private val capitals get() = lang.cased && settings.on(Settings.CAPS) && info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT
    fun capital(): Boolean = capitals && capital(glance())
    fun capital(g: Glance?): Boolean = g != null && capitals && android.text.TextUtils.getCapsMode(g.before, g.before.length, info.inputType) != 0
    /** After a letter the next one is small, except where the app wants only capitals. */
    val shouts get() = info.inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0

    private fun curl(s: String) = if (settings.on(Settings.SMART) && free) s.replace('\'', '’') else s

    /** Called when a word ends. Puts in the correction, if there is one. */
    private fun close(end: String): Boolean {
        val s = spot() ?: return false
        if (s.typed.isEmpty()) return false
        val bar = ready?.takeIf { it.second == s.typed && it.first == s.previous }?.third ?: suggest(s)
        val fix = bar.firstOrNull { it.slot == Slot.FIX }?.text?.let(::curl)
        val word = fix ?: s.typed
        if (fix != null && fix != s.typed) {
            connection()?.apply { beginBatchEdit(); deleteSurroundingText(s.typed.length, 0); commitText(fix + end, 1); endBatchEdit() }
            undo = s.typed to fix + end
        }
        learn(s.previous, word)
        return fix != null && fix != s.typed
    }
    private fun learn(previous: String, word: String) {
        if (private || word.any { it.isDigit() }) return
        val plain = word.replace('’', '\'')
        val known = words?.has(lang.down(plain)) ?: !listless
        // A word at the start of a sentence says nothing about how it is normally written.
        learned.saw(previous, if (previous.isEmpty() && known) words?.display(lang.down(plain)) ?: plain else plain, known)
    }

    fun text(s: String) {
        if (lang == Lang.TH24) return thai(s)
        if (lang.converts) return sounds(s)
        if (lang.way == Way.HANGUL && s.length == 1 && Hangul.part(s[0])) return hangul(s)
        if (lang.way == Way.TELEX && s.length == 1 && s[0].isLetter()) return telex(s)
        settle(); undo = null
        val c = connection() ?: return
        var out = s
        val ends = s.length == 1 && s[0] in ".,!?;:)…،؟؛।॥\""
        if (autoSpace && s.length == 1 && s[0] in ".,!?;:)…،؟؛।॥" && before(1) == " ") c.deleteSurroundingText(1, 0)
        autoSpace = false
        if (s in QUOTES && settings.on(Settings.SMART) && free) {
            val last = before(1).lastOrNull(); val opens = last == null || last.isWhitespace() || last in "([{“‘-—"
            if (s == "\"") out = if (opens) "“" else "”"
            if (s == "'") out = if (opens) "‘" else "’"
            if (s == "-" && last == '-') { c.deleteSurroundingText(1, 0); out = "—" }
        }
        if (ends && close(out)) return
        c.commitText(out, 1)
    }

    fun space() {
        if (lang.converts) {
            undo = null
            if (raw.isEmpty()) { said = ""; connection()?.commitText(if (lang.japanese) "　" else " ", 1) }
            else if (lang.chinese || lang == Lang.TH24) ways().firstOrNull()?.let { take(it) } ?: settle()
            else { val all = ways(); if (all.isEmpty()) settle() else { remember(raw, all); mark = (mark + 1) % all.size; show() } }
            return
        }
        settle()
        val now = SystemClock.uptimeMillis(); val quick = now - spaceAt < 900; spaceAt = now
        val c = connection() ?: return
        autoSpace = false
        if (quick && free && settings.on(Settings.PERIOD)) {
            val b = before(2)
            if (b.length == 2 && b[1] == ' ' && (part(b[0]) || b[0] in ")”\"")) {
                c.beginBatchEdit(); c.deleteSurroundingText(1, 0); c.commitText(if (lang.script.danda) "। " else ". ", 1); c.endBatchEdit(); spaceAt = 0; undo = null; return
            }
        }
        undo = null
        if (!close(" ")) c.commitText(" ", 1)
    }

    fun pick(s: Suggestion) {
        settle()
        val spot = spot() ?: return
        val out = if (s.slot == Slot.TYPED) s.text else curl(s.text)
        connection()?.apply { beginBatchEdit(); if (spot.typed.isNotEmpty()) deleteSurroundingText(spot.typed.length, 0); commitText(out + gap, 1); endBatchEdit() }
        if (s.slot == Slot.TYPED) { synchronized(refused) { refused += lang.down(s.text).replace('’', '\'') }; if (!private) learned.keep(s.text.replace('’', '\'')) }
        learn(spot.previous, out); autoSpace = !lang.joined; undo = null; spaceAt = 0
    }

    fun emoji(s: String) { settle(); undo = null; autoSpace = false; connection()?.commitText(s, 1) }

    fun delete(step: Int) {
        val c = connection() ?: return
        autoSpace = false; spaceAt = 0
        if (raw.isNotEmpty()) {
            if (swiped) raw = "" else if (mark >= 0) mark = -1 else { raw = if (lang.way == Way.ROMAJI) Kana.drop(raw) else raw.dropLast(1); found = null }
            if (raw.isEmpty()) { clear(); c.commitText("", 1) } else show()
            return
        }
        if (lang.converts) said = ""
        if (info.inputType == InputType.TYPE_NULL) return press(KeyEvent.KEYCODE_DEL)
        val u = undo; undo = null
        if (step == 0 && u != null && before(u.second.length) == u.second) {
            c.beginBatchEdit(); c.deleteSurroundingText(u.second.length, 0); c.commitText(u.first, 1); c.endBatchEdit()
            if (u.first.isNotEmpty()) synchronized(refused) { refused += lang.down(u.first).replace('’', '\'') }; ready = null
            return
        }
        // Every question to the app takes time, so a held key asks only what it must.
        if (step == 0 && !c.getSelectedText(0).isNullOrEmpty()) { c.commitText("", 1); return }
        val b = before(if (step > BoardView.WORDS) 60 else 40)
        if (b.isEmpty()) return press(KeyEvent.KEYCODE_DEL) // Some fields do something of their own here.
        c.deleteSurroundingText(if (step > BoardView.WORDS) word(b) else last(b), 0)
    }
    private fun word(b: String): Int { val t = b.trimEnd(); val n = if (lang.joined) lastWord(t.takeLastWhile(Companion::part)).length else t.takeLastWhile { !it.isWhitespace() }.length; if (n == 0 && t.isNotEmpty()) return last(b); return maxOf(1, b.length - t.length + n) }
    /** Length of the last thing that looks like one character, such as a whole flag or family emoji. */
    private fun last(b: String): Int {
        // Scripts where several signs make up one shape: only the last sign goes, since the others may be right.
        if (b.last() in '\u0590'..'\u18ff') return if (b.length > 1 && b[b.length - 2] == '\u200d') 2 else 1
        val i = BreakIterator.getCharacterInstance(); i.setText(b); val end = i.last(); return maxOf(1, end - i.previous())
    }

    /** Copy and cut as from the app's own menu. Undo and redo as from a real keyboard, which more apps understand. */
    fun edit(what: Tool) {
        settle()
        when (what) {
            Tool.COPY -> connection()?.performContextMenuAction(android.R.id.copy)
            Tool.CUT -> connection()?.performContextMenuAction(android.R.id.cut)
            Tool.UNDO -> press(KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON)
            Tool.REDO -> press(KeyEvent.KEYCODE_Z, KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON)
            else -> {}
        }
    }
    fun press(code: Int, meta: Int = 0) {
        val now = SystemClock.uptimeMillis()
        connection()?.apply {
            sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta, -1, 0, KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE))
            sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta, -1, 0, KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE))
        }
    }

    /** What the return key does here. */
    fun enterKind(): Enter {
        val o = info.imeOptions
        if (o and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return Enter.RETURN
        return when (o and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEARCH -> Enter.SEARCH; EditorInfo.IME_ACTION_GO -> Enter.GO; EditorInfo.IME_ACTION_SEND -> Enter.SEND
            EditorInfo.IME_ACTION_NEXT -> Enter.NEXT; EditorInfo.IME_ACTION_DONE -> Enter.DONE; else -> Enter.RETURN
        }
    }
    fun enter() {
        if (lang == Lang.TH24 && raw.isNotEmpty()) return takeAll()
        val open = raw.isNotEmpty(); settle()
        if (open && lang.converts) return // The first tap only says that the text is right.
        said = ""
        undo = null; autoSpace = false; spaceAt = 0
        if (!lang.converts) close("")
        undo = null
        val c = connection() ?: return
        if (enterKind() != Enter.RETURN) c.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
        else if (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0 && info.inputType != InputType.TYPE_NULL) c.commitText("\n", 1)
        else press(KeyEvent.KEYCODE_ENTER)
    }
}
