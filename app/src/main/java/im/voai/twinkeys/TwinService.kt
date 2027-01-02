package im.voai.twinkeys

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Region
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.CursorAnchorInfo
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.Toast
import java.io.File
import java.util.concurrent.Executors

class TwinService : InputMethodService(), Host {
    private lateinit var settings: Settings
    private lateinit var sounds: Sounds
    /** What was learned, one file for each language. English and Arabic share the first one: their letters cannot mix. */
    private val learned = HashMap<String, Learned>()
    private fun learnedFor(l: Lang): Learned {
        val name = if (l == Lang.EN || l == Lang.AR) "learned.txt" else "learned-${l.code}.txt"
        return learned.getOrPut(name) { Learned(File(filesDir, name), l) }
    }
    private lateinit var typist: Typist
    private lateinit var dictation: Dictation
    private lateinit var clips: ClipStore
    private var view: BoardView? = null
    private val work = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    /** The word lists used last. Each takes some memory, so only three are kept. */
    private val lists = object : LinkedHashMap<Lang, Words>(8, .75f, true) { override fun removeEldestEntry(e: Map.Entry<Lang, Words>) = size > 3 }
    /** What turns sounds into Japanese or Chinese. Only the last one is kept: it takes the most memory. */
    private var engine: Pair<String, Engine>? = null
    @Volatile private var turn = 0
    private var forgot = 0
    private var started = false
    private var owner: ImeOwner? = null
    private var glass: Glass? = null
    private var blur: BehindBlur? = null
    private var capital: Boolean? = null
    // The grey ending of a word: what was typed, the rest, where the app says its cursor is, and where it should be by now.
    private var ending: Pair<String, String>? = null
    private var anchor: CursorAnchorInfo? = null
    private var cursorAt = -2

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this); sounds = Sounds(this, settings)
        typist = Typist(settings, learnedFor(Lang.EN)) { currentInputConnection }
        clips = ClipStore(this, settings).also { it.changed = { view?.clipsChanged(); if (started) { view?.offer = clips.fresh; canPaste() } } }
        dictation = Dictation(this, { currentInputConnection }) { on, message ->
            view?.listening = on
            if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
        forgot = settings.store.getInt("forget", 0)
        settings.store.registerOnSharedPreferenceChangeListener(watch)
        work.execute { EmojiData.load(this) }
        loadWords(settings.lang)
    }

    private fun loadWords(lang: Lang) {
        typist.settle(); typist.forget()
        typist.lang = lang; typist.words = lists[lang]; typist.learned = learnedFor(lang)
        if (lang == Lang.TH24) {
            // The same words as in Thai.
            typist.words = lists[Lang.TH]; typist.engine = typist.words?.let(::Thai24)
            if (typist.words == null) work.execute {
                val w = Words(Packs.open(this, lang), Lang.TH)
                main.post { lists[Lang.TH] = w; if (typist.lang == lang) { typist.words = w; typist.engine = Thai24(w); typist.forget(); refresh(late = true) } }
            }
            return
        }
        if (lang.converts) {
            val name = if (lang.japanese) "ja.bin" else "${lang.code}.bin"
            typist.engine = engine?.takeIf { it.first == name }?.second
            if (typist.engine == null) work.execute {
                val e = assets.open(name).readBytes().let { if (lang.japanese) Japanese(it) else if (lang == Lang.ZB) Zhuyin(it) else Chinese(it) }
                main.post { engine = name to e; if (typist.lang == lang) { typist.engine = e; typist.forget(); refresh(late = true) } }
            }
            return
        }
        val has = Packs.has(this, lang); typist.listless = !has
        if (lists[lang] == null && has) work.execute {
            val w = runCatching { Words(Packs.open(this, lang), lang).apply { arrange(settings.at(Settings.ORDER)) } }.getOrNull() ?: return@execute
            main.post { lists[lang] = w; if (typist.lang == lang) { typist.words = w; refresh() } }
        }
    }

    override fun onCreateInputView(): View {
        val v = BoardView(this, this); view = v; started = false
        window.window?.let { w ->
            w.setDecorFitsSystemWindows(false); w.isNavigationBarContrastEnforced = false
            @Suppress("DEPRECATION") w.navigationBarColor = 0
        }
        return FrameLayout(this).apply {
            clipChildren = false; clipToPadding = false
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                val o = owner ?: ImeOwner().also { owner = it }
                // Compose looks for these on the top view of the window.
                window.window?.decorView?.let { o.attach(it) }; o.attach(this)
                glass = Glass(this@TwinService, v).also { addView(it.view, FrameLayout.LayoutParams(-1, -2)) }
                if (blur == null) blur = window.window?.let { w -> BehindBlur(w, { view?.panelTopPx ?: 0 }) { live -> glass?.let { if (it.live != live) it.live = live } } }
            }
            addView(v, FrameLayout.LayoutParams(-1, -2))
            setOnApplyWindowInsetsListener { f, i ->
                val n = i.getInsets(WindowInsets.Type.navigationBars())
                // On its side, a phone can have its buttons or its camera beside the keyboard.
                val cut = i.getInsets(WindowInsets.Type.displayCutout())
                val l = maxOf(n.left, cut.left); val r = maxOf(n.right, cut.right); f.setPadding(l, 0, r, 0)
                // Only the keys stay clear of them. The panel reaches both edges of the screen.
                glass?.view?.let { g -> (g.layoutParams as FrameLayout.LayoutParams).let { p -> if (p.leftMargin != -l || p.rightMargin != -r) { p.leftMargin = -l; p.rightMargin = -r; g.layoutParams = p } } }
                val dp = resources.displayMetrics.density; v.beside(l / dp, r / dp); val bar = WindowInsets.Type.captionBar()
                // Someone who wants less room below gets it where the phone does not say if its buttons are there.
                below = { roomBelow(android.os.Build.VERSION.SDK_INT, i.getInsetsIgnoringVisibility(bar).bottom / dp, i.isVisible(bar),
                    i.getInsets(WindowInsets.Type.tappableElement()).bottom / dp, n.bottom / dp, navigationMode(), if (settings.at(Settings.CHIN) < 2) 0f else 48f) }
                v.navigation = below()
                i
            }
        }
    }

    private fun dim() { blur?.let { b ->
        b.on = settings.on(Settings.GLASS) && settings.blur
        b.tooSlow = if (settings.blurOpen) ({ settings.slow(); b.on = false }) else null
    } }
    private var below = { 0f }
    /** 0 or 1: navigation buttons. 2: gestures. -1: the phone does not say. */
    private fun navigationMode(): Int {
        val id = resources.getIdentifier("config_navBarInteractionMode", "integer", "android")
        return runCatching { android.provider.Settings.Secure.getInt(contentResolver, "navigation_mode") }.getOrNull() ?: runCatching { resources.getInteger(id) }.getOrDefault(-1)
    }

    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val v = view ?: return
        // Apps restart the keyboard whenever they change the text themselves, such as a chat after sending.
        // Keep the page, caps lock and any finger that is down.
        if (restarting && started && v.field == fieldOf(info.inputType) && (v.lang == settings.lang || v.lang == langFor(info)) && v.hand == settings.hand && v.langs == settings.langs) {
            window.window?.insetsController?.hide(WindowInsets.Type.captionBar()); typist.start(info, true); v.enter = typist.enterKind(); val offer = v.offer; refresh(); v.offer = offer; cursorAt = info.initialSelStart; watchCursor(); return
        }
        started = true; capital = null
        dictation.stop(); sounds.refresh(); sounds.wake()
        settings.store.getInt("forget", 0).let { if (it != forgot) { forgot = it; learned.values.forEach { l -> l.forget() } } }
        dress(v); v.endSizing()
        glass?.let { g ->
            g.show(settings.on(Settings.GLASS)); dim()
        }
        // Hides the arrow and keyboard buttons that Android draws over a keyboard (Android 14 and newer).
        window.window?.insetsController?.hide(WindowInsets.Type.captionBar())
        clips.look()
        typist.start(info); val lang = langFor(info); loadWords(lang)
        v.langs = settings.langs
        v.setup(lang, fieldOf(info.inputType), v.langs.size > 1, typist.enterKind(), settings.hand)
        val offer = clips.fresh
        v.unlockShift(); v.bar = emptyList(); refresh(); cursorAt = info.initialSelStart; watchCursor()
        v.offer = offer; canPaste() // Typing puts the suggestions back.
        if (settings.takeAsk()) v.resize()
    }
    /** Passwords and e-mail addresses take Latin letters, and some apps take nothing that is still being put together. */
    private fun langFor(info: EditorInfo): Lang {
        val l = settings.lang; if (l.way == Way.WORDS && l.alts.isEmpty()) return l
        val kind = info.inputType and InputType.TYPE_MASK_VARIATION; val text = info.inputType and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT
        return if (info.inputType == InputType.TYPE_NULL || text && kind in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)) Lang.EN else l
    }
    private fun dress(v: BoardView) {
        if (v.isAttachedToWindow) v.navigation = below()
        v.dress(settings, resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
        val light = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.window?.insetsController?.setSystemBarsAppearance(if (v.look.dark) 0 else light, light)
    }
    /** The look was changed while the keyboard is open, in our own settings. Android keeps only a weak hold on this, so it needs a name. */
    private val watch = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        val v = view
        if (v != null && started && key == Settings.ASK && settings.takeAsk()) v.resize()
        if (key == null || key == Settings.BLUR || key == Settings.GLASS) { glass?.show(settings.on(Settings.GLASS)); dim() }
        if (key == Packs.NEWS) { lists.remove(typist.lang); if (!typist.lang.converts) { loadWords(typist.lang); if (started) refresh(late = true) } }
        // null: everything was changed at once.
        if (key == null || key == Settings.ORDER.key) lists[Lang.EN]?.arrange(settings.at(Settings.ORDER))
        if (v != null && started && key in Settings.LIVE) { dress(v); v.setup(v.lang, v.field, v.globe, v.enter, v.hand); refresh(late = true) }
    }
    private fun canPaste() { view?.canPaste = settings.on(Settings.PASTE) && clips.any }

    private fun fieldOf(type: Int): Field = when (type and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_PHONE -> Field.PHONE
        InputType.TYPE_CLASS_NUMBER -> if (type and InputType.TYPE_NUMBER_FLAG_DECIMAL != 0) Field.DECIMAL else Field.NUMBER
        InputType.TYPE_CLASS_DATETIME -> Field.TEXT
        InputType.TYPE_CLASS_TEXT -> when (type and InputType.TYPE_MASK_VARIATION) {
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> Field.EMAIL
            InputType.TYPE_TEXT_VARIATION_URI -> Field.URL
            else -> Field.TEXT
        }
        else -> Field.TEXT
    }

    override fun onUpdateCursorAnchorInfo(info: CursorAnchorInfo) { anchor = info; gauge.add(info); placeGhost() }
    private val gauge = Gauge()
    private fun watchCursor() {
        anchor = null; gauge.clear()
        if (!settings.on(Settings.INLINE) || !typist.wordy) return
        val c = currentInputConnection ?: return
        val mode = InputConnection.CURSOR_UPDATE_MONITOR or InputConnection.CURSOR_UPDATE_IMMEDIATE
        val sdk = android.os.Build.VERSION.SDK_INT
        val more = sdk >= 33 && c.requestCursorUpdates(mode, InputConnection.CURSOR_UPDATE_FILTER_INSERTION_MARKER or InputConnection.CURSOR_UPDATE_FILTER_EDITOR_BOUNDS or
            if (sdk >= 34) InputConnection.CURSOR_UPDATE_FILTER_TEXT_APPEARANCE else 0)
        if (!more) c.requestCursorUpdates(mode)
    }
    private fun placeGhost() {
        val v = view ?: return
        val e = ending; val a = anchor
        if (e == null || a == null) { v.ghost = null; return }
        val at = IntArray(2); v.getLocationOnScreen(at)
        v.ghost = Ghost.place(a, cursorAt, e.first, e.second, at[0], at[1], v.width, v.panelTopPx, resources.displayMetrics.density, gauge, resources.configuration.fontScale)
    }

    override fun onFinishInputView(finishing: Boolean) {
        typist.settle(); super.onFinishInputView(finishing); started = false; erasing = false; ending = null; anchor = null; view?.ghost = null
        dictation.stop(); view?.endSizing(); view?.reset(); val all = learned.values.toList(); work.execute { all.forEach { it.save() } }
    }
    override fun onDestroy() { settings.store.unregisterOnSharedPreferenceChangeListener(watch); owner?.close(); clips.close(); dictation.stop(); sounds.close(); work.shutdown(); super.onDestroy() }

    override fun onUpdateSelection(os: Int, oe: Int, s: Int, e: Int, cs: Int, ce: Int) { super.onUpdateSelection(os, oe, s, e, cs, ce); cursorAt = if (s == e) s else -2; typist.moved(s, e, cs, ce); if (!erasing) refresh(late = true) }

    override fun onComputeInsets(out: Insets) {
        super.onComputeInsets(out)
        val v = view ?: return
        if (!v.isShown) return
        val at = IntArray(2); v.getLocationInWindow(at)
        val top = at[1] + v.panelTopPx
        out.contentTopInsets = top; out.visibleTopInsets = top
        out.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
        out.touchableRegion.set(Region(at[0], if (v.menuOpen) at[1] else top, at[0] + v.width, at[1] + v.height))
    }

    /** Brings capitals and suggestions up to date with the text. The searching happens off the main thread. */
    private fun refresh(late: Boolean = false, letter: Boolean = false) {
        val v = view ?: return
        if (work.isShutdown) return
        v.slide = settings.on(Settings.SLIDE) && if (typist.lang == Lang.TH24) typist.guesses else typist.wordy
        if (!late) v.offer = null
        val mine = ++turn
        ending = null; if (!late) cursorAt = -2; placeGhost()
        if (typist.lang.converts) {
            capitals(false, late); v.bar = emptyList(); val raw = typist.raw
            if (raw.isEmpty() && (!settings.on(Settings.PREDICT) || typist.lang == Lang.TH24 && !typist.guesses)) { v.offerWays(emptyList(), -1, false); return }
            val done = typist.ready()
            if (done != null) { v.offerWays(done.map { it.text }, typist.at, raw.isNotEmpty()); return }
            val ask = typist.asking()
            work.execute { if (mine == turn) { val all = ask(); main.post { if (mine == turn && typist.raw == raw) { typist.remember(raw, all); v.offerWays(all.map { it.text }, typist.at, raw.isNotEmpty()) } } } }
            return
        }
        v.offerWays(emptyList(), -1, false)
        val c = currentInputConnection
        // The app is asked on the other thread, so that a slow app does not hold up the next key. Only where the next
        // letter may be a capital must the answer be there first.
        if (letter && !typist.shouts) capitals(false, false)
        val now = if (late || letter && !typist.shouts) null else typist.glance(c).also { capitals(typist.capital(it), false) }
        work.execute {
            if (mine != turn) return@execute
            val g = now ?: typist.glance(c)
            val s = if (settings.on(Settings.PREDICT) || settings.on(Settings.CORRECT)) typist.spot(g) else null
            val big = typist.capital(g)
            if (now == null) main.post { if (mine == turn) { capitals(big, true); if (s == null) v.bar = emptyList() } }
            if (s == null) { if (now != null) main.post { if (mine == turn) v.bar = emptyList() }; return@execute }
            val bar = typist.suggest(s); val rest = if (settings.on(Settings.INLINE) && g?.end == true) typist.ending(s, bar) else null
            main.post { if (mine == turn) { typist.remember(s, bar); v.bar = if (settings.on(Settings.PREDICT)) bar else emptyList(); if (rest != null) { ending = s.typed to rest; placeGhost() } } }
        }
    }
    /** News of an earlier key can arrive after a tap on shift, and must not undo it. */
    private fun capitals(on: Boolean, late: Boolean) { if (!late || on != capital) view?.autoShift(on); capital = on }

    // ---- From the keyboard ----

    override fun click(kind: Click) = sounds.play(kind)
    override fun text(s: String) { dictation.stop(); typist.text(s); refresh(letter = s.length == 1 && Typist.part(s[0])) }
    override fun space() { dictation.stop(); val e = ending; if (e == null || view?.ghostShown != true || !typist.accept(e.first, e.second)) typist.space(); refresh() }
    override fun enter() { dictation.stop(); typist.enter(); refresh() }
    private var erasing = false
    override fun delete(step: Int) {
        if (step == 0) dictation.stop()
        typist.delete(step)
        // Suggestions wait until the key is let go. Working them out for every letter would slow it down.
        if (step == 0) refresh() else if (!erasing) { erasing = true; turn++; ending = null; placeGhost(); view?.bar = emptyList() }
    }
    override fun deleted() { erasing = false; refresh(late = true) }
    override fun suggestion(index: Int) { if (typist.lang.converts) { view?.picks?.items?.getOrNull(index)?.let { t -> typist.ways().firstOrNull { it.text == t }?.let { c -> dictation.stop(); typist.take(c); refresh() } }; return }; view?.bar?.getOrNull(index)?.let { typist.pick(it); refresh() } }
    override fun emoji(s: String) { view?.offer = null; typist.emoji(s); if (typist.lang.converts) refresh(); settings.recent = (listOf(s) + settings.recent).distinct().take(30) }
    override fun drawn(line: List<FloatArray>, keys: Map<Char, FloatArray>, key: Float) {
        val v = view ?: return
        dictation.stop()
        typist.draw(line, keys, key, v.shift); refresh()
    }
    override fun clips() = clips.list()
    override fun paste(c: Clip) { dictation.stop(); clips.used(); typist.emoji(c.text); refresh() }
    override fun pasteLast() {
        dictation.stop(); typist.settle(); val t = clips.now(); clips.used()
        // A picture is for the app itself to paste, if it can.
        if (t.isNullOrEmpty()) currentInputConnection?.performContextMenuAction(android.R.id.paste) else typist.emoji(t)
        refresh()
    }
    override fun pin(c: Clip) = clips.pin(c)
    override fun dropClip(c: Clip?) { if (c == null) clips.clear() else clips.remove(c) }
    override fun recentEmoji() = settings.recent
    override fun resized() { view?.requestLayout() }
    override fun size(share: Float, left: Float, right: Float) = settings.resize(share, left, right)
    override fun standardSize() = settings.unsize()
    override fun language(lang: Lang) { dictation.stop(); settings.lang = lang; loadWords(lang); view?.let { it.setup(lang, it.field, it.globe, it.enter, it.hand) }; refresh() }
    override fun hand(side: Int) { settings.hand = side; view?.let { it.setup(it.lang, it.field, it.globe, it.enter, side) }; refresh() }
    override fun settings() { requestHideSelf(0); startActivity(Intent(this, SetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    override fun otherKeyboards() { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }

    override fun cursor(dx: Int, dy: Int) {
        if (typist.settle()) { refresh(); if (typist.lang.converts) return }
        val c = currentInputConnection ?: return
        // Arrow keys would jump out of the field at its ends, so check that there is text to move over.
        repeat(minOf(kotlin.math.abs(dx), 12)) {
            // Right to left: sliding right goes back in the text.
            val step = dx > 0
            val room = if (step != typist.lang.rtl) c.getTextAfterCursor(1, 0) else c.getTextBeforeCursor(1, 0)
            if (!room.isNullOrEmpty()) typist.press(if (step) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
        }
        repeat(minOf(kotlin.math.abs(dy), 4)) {
            val room = if (dy > 0) c.getTextAfterCursor(1, 0) else c.getTextBeforeCursor(1, 0)
            if (!room.isNullOrEmpty()) typist.press(if (dy > 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP)
        }
    }

    override fun hide() { dictation.stop(); requestHideSelf(0) }
    override fun selectAll() { dictation.stop(); typist.settle(); currentInputConnection?.performContextMenuAction(android.R.id.selectAll) }
    override fun edit(what: Tool) { dictation.stop(); typist.edit(what); refresh(late = true) }
    override fun mic() {
        if (dictation.on) return dictation.stop()
        if (typist.settle()) refresh()
        if (dictation.possible() && dictation.allowed()) return dictation.start(typist.lang)
        // Otherwise use a voice keyboard, if the phone has one.
        val imm = getSystemService(InputMethodManager::class.java)
        for (im in imm.enabledInputMethodList) for (sub in imm.getEnabledInputMethodSubtypeList(im, true)) if (sub.mode == "voice") { switchInputMethod(im.id, sub); return }
        if (!dictation.allowed()) { Toast.makeText(this, "Allow the microphone to dictate", Toast.LENGTH_LONG).show(); settings() }
        else Toast.makeText(this, "This phone has no speech service", Toast.LENGTH_LONG).show()
    }
}

/**
 * Space to leave under our own icons for buttons the system may draw there, in dp.
 * [caption] is the height of the button bar Android draws over keyboards, and [shown] tells if it is still there after we asked to hide it.
 */
internal fun roomBelow(sdk: Int, caption: Float, shown: Boolean, tappable: Float, navigation: Float, mode: Int = -1, guess: Float = 48f) = when {
    // The phone's own bar with back, home and recents. Android draws nothing more over the keyboard, so when an app hides the bar no room is needed.
    mode == 0 || mode == 1 -> maxOf(tappable, navigation)
    sdk >= 34 && caption > 0 && !shown -> tappable // Hidden. The gesture line alone needs no room.
    // Gestures, or a bar as thin as the gesture line, and nothing to tap down there. Our icons are clear of the gesture line as it is.
    sdk >= 34 && (mode == 2 || navigation in 1f..32f) && caption == 0f && tappable == 0f -> 0f
    caption > 0 || tappable > 0 -> maxOf(caption, tappable, navigation)
    else -> if (guess == 0f) 0f else maxOf(guess, navigation) // The phone does not say, so its buttons may well be there.
}
