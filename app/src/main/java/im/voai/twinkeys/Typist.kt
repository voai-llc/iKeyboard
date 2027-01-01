package im.voai.twinkeys

import android.icu.text.BreakIterator
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

/** Turns key presses into text in the app: corrections, double-space period, smart quotes, deleting. */
class Typist(private val settings: Settings, private val learned: Learned, private val connection: () -> InputConnection?) {
    var words: Words? = null
    var lang = Lang.EN
    private var info = EditorInfo()
    /** Off for passwords, addresses and fields that ask for no suggestions. */
    var wordy = false; private set
    /** The app asked for no suggestions. They are still offered, but nothing is changed or learned unasked. */
    private var careful = false
    private val free get() = wordy && !careful
    private var private = false
    private val refused = HashSet<String>()
    private var undo: Pair<String, String>? = null
    private var autoSpace = false
    private var spaceAt = 0L
    private var drawn: Pair<String, List<String>>? = null
    private var ready: Triple<String, String, List<Suggestion>>? = null

    fun start(info: EditorInfo, again: Boolean = false) {
        this.info = info; undo = null; autoSpace = false; spaceAt = 0; ready = null; drawn = null
        if (!again) synchronized(refused) { refused.clear() }
        val type = info.inputType; val kind = type and InputType.TYPE_MASK_VARIATION
        val text = type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT
        private = info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0 || type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        careful = type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        wordy = text && kind !in listOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_URI)
    }

    private fun part(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || Character.getType(c) == Character.NON_SPACING_MARK.toInt()
    private fun before(n: Int) = connection()?.getTextBeforeCursor(n, 0)?.toString() ?: ""

    class Spot(val previous: String, val typed: String, val capital: Boolean)

    /** The word being typed and the one before it. Null when suggestions make no sense here. */
    fun spot(): Spot? {
        if (!wordy) return null
        val c = connection() ?: return null
        if (!c.getSelectedText(0).isNullOrEmpty()) return null
        if (c.getTextAfterCursor(1, 0)?.firstOrNull()?.isLetterOrDigit() == true) return null
        val b = before(80)
        val typed = b.takeLastWhile(::part).trimStart('\'', '’')
        val rest = b.dropLast(typed.length)
        if (typed.isNotEmpty() && rest.lastOrNull()?.let { it in "@#/\\_.-:" } == true) return null
        val gap = rest.trimEnd()
        val previous = if (gap.isEmpty() || gap.last() in ".!?؟\n" || '\n' in rest.substring(gap.length)) "" else gap.takeLastWhile(::part)
        return Spot(previous, typed, capital())
    }

    /** Puts in a word that was drawn, with a space before it when needed. The other guesses go in the bar. */
    fun draw(guesses: List<String>, shift: Shift) {
        val c = connection() ?: return
        val all = guesses.map { w -> curl(if (shift == Shift.LOCK) w.uppercase() else if (shift == Shift.ON) w.replaceFirstChar { it.uppercase() } else w) }
        val b = before(1); val gap = if (b.isNotEmpty() && !b[0].isWhitespace() && b[0] !in "([{“‘\"'’/@#-") " " else ""
        c.commitText(gap + all[0], 1)
        drawn = all[0] to all; undo = "" to all[0]; autoSpace = false; spaceAt = 0; ready = null
    }

    fun suggest(s: Spot): List<Suggestion> = drawn?.takeIf { it.first == s.typed }?.second?.take(3)?.map { Suggestion(it, Slot.PLAIN) } ?: Suggest.bar(words, learned, lang, s.previous, s.typed, s.capital, settings.on(Settings.CORRECT) && !careful, synchronized(refused) { refused.toSet() })
    fun ending(s: Spot, bar: List<Suggestion>): String? = if (s.typed.isEmpty() || drawn?.first == s.typed) null else
        Suggest.ending(words, learned, s.typed, bar, synchronized(refused) { refused.toSet() })
    /** True when nothing follows the cursor on its line. */
    fun atEnd() = connection()?.getTextAfterCursor(1, 0)?.let { it.isEmpty() || it[0] == '\n' } ?: false
    /** Space while [rest] is shown in grey after [typed]: takes the whole word. */
    fun accept(typed: String, rest: String): Boolean {
        val s = spot() ?: return false
        if (s.typed != typed) return false
        val end = curl(rest) + " "
        connection()?.commitText(end, 1)
        learn(s.previous, typed + rest); undo = typed to typed + end; autoSpace = true; spaceAt = 0; ready = null
        return true
    }
    fun remember(s: Spot, bar: List<Suggestion>) { ready = Triple(s.previous, s.typed, bar) }

    fun capital(): Boolean = settings.on(Settings.CAPS) && info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT &&
        (connection()?.getCursorCapsMode(info.inputType) ?: 0) != 0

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
        val known = words?.has(plain.lowercase()) ?: true
        // A word at the start of a sentence says nothing about how it is normally written.
        learned.saw(previous, if (previous.isEmpty() && known) words?.display(plain.lowercase()) ?: plain else plain, known)
    }

    fun text(s: String) {
        undo = null
        val c = connection() ?: return
        var out = s
        val ends = s.length == 1 && s[0] in ".,!?;:)…،؟؛\""
        if (autoSpace && s.length == 1 && s[0] in ".,!?;:)…،؟؛" && before(1) == " ") c.deleteSurroundingText(1, 0)
        autoSpace = false
        if (settings.on(Settings.SMART) && free) {
            val last = before(1).lastOrNull(); val opens = last == null || last.isWhitespace() || last in "([{“‘-—"
            if (s == "\"") out = if (opens) "“" else "”"
            if (s == "'") out = if (opens) "‘" else "’"
            if (s == "-" && last == '-') { c.deleteSurroundingText(1, 0); out = "—" }
        }
        if (ends && close(out)) return
        c.commitText(out, 1)
    }

    fun space() {
        val now = SystemClock.uptimeMillis(); val quick = now - spaceAt < 900; spaceAt = now
        val c = connection() ?: return
        autoSpace = false
        if (quick && free && settings.on(Settings.PERIOD)) {
            val b = before(2)
            if (b.length == 2 && b[1] == ' ' && (b[0].isLetterOrDigit() || b[0] in ")”’\"'")) {
                c.beginBatchEdit(); c.deleteSurroundingText(1, 0); c.commitText(". ", 1); c.endBatchEdit(); spaceAt = 0; undo = null; return
            }
        }
        undo = null
        if (!close(" ")) c.commitText(" ", 1)
    }

    fun pick(s: Suggestion) {
        val spot = spot() ?: return
        val out = if (s.slot == Slot.TYPED) s.text else curl(s.text)
        connection()?.apply { beginBatchEdit(); if (spot.typed.isNotEmpty()) deleteSurroundingText(spot.typed.length, 0); commitText("$out ", 1); endBatchEdit() }
        if (s.slot == Slot.TYPED) { synchronized(refused) { refused += s.text.lowercase().replace('’', '\'') }; if (!private) learned.keep(s.text.replace('’', '\'')) }
        learn(spot.previous, out); autoSpace = true; undo = null; spaceAt = 0
    }

    fun emoji(s: String) { undo = null; autoSpace = false; connection()?.commitText(s, 1) }

    fun delete(step: Int) {
        val c = connection() ?: return
        autoSpace = false; spaceAt = 0
        if (info.inputType == InputType.TYPE_NULL) return press(KeyEvent.KEYCODE_DEL)
        val u = undo; undo = null
        if (step == 0 && u != null && before(u.second.length) == u.second) {
            c.beginBatchEdit(); c.deleteSurroundingText(u.second.length, 0); c.commitText(u.first, 1); c.endBatchEdit()
            if (u.first.isNotEmpty()) synchronized(refused) { refused += u.first.lowercase().replace('’', '\'') }; ready = null
            return
        }
        // Every question to the app takes time, so a held key asks only what it must.
        if (step == 0 && !c.getSelectedText(0).isNullOrEmpty()) { c.commitText("", 1); return }
        val b = before(if (step > BoardView.WORDS) 60 else 40)
        if (b.isEmpty()) return press(KeyEvent.KEYCODE_DEL) // Some fields do something of their own here.
        c.deleteSurroundingText(if (step > BoardView.WORDS) word(b) else last(b), 0)
    }
    private fun word(b: String): Int { val t = b.trimEnd(); val n = t.takeLastWhile { !it.isWhitespace() }.length; return maxOf(1, b.length - t.length + n) }
    /** Length of the last thing that looks like one character, such as a whole flag or family emoji. */
    private fun last(b: String): Int { val i = BreakIterator.getCharacterInstance(); i.setText(b); val end = i.last(); return maxOf(1, end - i.previous()) }

    fun press(code: Int) {
        val now = SystemClock.uptimeMillis()
        connection()?.apply {
            sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, 0, -1, 0, KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE))
            sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, 0, -1, 0, KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE))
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
        undo = null; autoSpace = false; spaceAt = 0
        close("")
        undo = null
        val c = connection() ?: return
        if (enterKind() != Enter.RETURN) c.performEditorAction(info.imeOptions and EditorInfo.IME_MASK_ACTION)
        else if (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0 && info.inputType != InputType.TYPE_NULL) c.commitText("\n", 1)
        else press(KeyEvent.KEYCODE_ENTER)
    }
}
