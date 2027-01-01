package im.voai.twinkeys

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionSupport
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.io.File
import java.util.concurrent.TimeUnit

/** Types on the real keyboard view into a real text field, by touch. Also draws previews/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class BoardTest {
    private lateinit var view: BoardView
    private lateinit var edit: EditText
    private lateinit var typist: Typist
    private lateinit var settings: Settings
    private val clicks = ArrayList<Click>()
    private var hidden = 0
    private var opened = 0
    private val clipList = arrayListOf(Clip("See you at 7 by the old gate", 0, true), Clip("https://example.com/a/very/long/address/that/does/not/fit", 0, false), Clip("مرحبا كيف حالك", 0, false))
    private val d = 3f

    private inner class Fake : Host {
        override fun click(kind: Click) { clicks += kind }
        override fun text(s: String) { typist.text(s); after() }
        override fun space() { typist.space(); after() }
        override fun enter() { typist.enter(); after() }
        override fun delete(step: Int) { typist.delete(step); after() }
        override fun suggestion(index: Int) { if (typist.lang.converts) typist.take(typist.ways()[index]) else typist.pick(view.bar[index]); after() }
        override fun cursor(dx: Int, dy: Int) { edit.setSelection((edit.selectionStart + dx).coerceIn(0, edit.length())) }
        override fun emoji(s: String) { typist.emoji(s); after() }
        override fun language(lang: Lang) { speak(lang); view.setup(lang, view.field, view.globe, view.enter, view.hand); after() }
        override fun hand(side: Int) { view.setup(view.lang, view.field, view.globe, view.enter, side); after() }
        override fun mic() {}
        override fun hide() { hidden++ }
        override fun selectAll() { edit.selectAll() }
        override fun settings() { opened++ }
        override fun otherKeyboards() {}
        override fun recentEmoji() = settings.recent
        override fun drawn(line: List<FloatArray>, keys: Map<Char, FloatArray>, key: Float) { typist.draw(line, keys, key, view.shift); after() }
        override fun deleted() { after() }
        override fun clips() = clipList.toList()
        override fun paste(c: Clip) { typist.emoji(c.text); after() }
        override fun pasteLast() { typist.emoji("last"); after() }
        override fun pin(c: Clip) { c.pinned = !c.pinned }
        override fun dropClip(c: Clip?) { if (c == null) clipList.removeAll { !it.pinned } else clipList.remove(c) }
        override fun resized() { if (::view.isInitialized) layout() }
    }
    private fun speak(l: Lang) {
        typist.settle(); typist.forget(); typist.lang = l
        if (l.converts) typist.engine = engine(l) else typist.words = words(l)
        if (l == Lang.TH24) typist.words = words(Lang.TH)
    }
    private fun after() { if (typist.lang.converts) { view.autoShift(false); view.bar = emptyList(); view.offerWays(typist.ways().also { typist.remember(typist.raw, it) }.map { it.text }, typist.at, typist.raw.isNotEmpty()); return }; view.autoShift(typist.capital()); view.bar = typist.spot()?.let { s -> typist.suggest(s).also { typist.remember(s, it) } } ?: emptyList() }

    companion object {
        private val assets = File("src/main/assets")
        val en by lazy { Words(File(assets, "en.txt").inputStream(), Lang.EN) }
        private val lists = HashMap<Lang, Words>()
        private val ja by lazy { Japanese(File(assets, "ja.bin").readBytes()) }; private val zh by lazy { Chinese(File(assets, "zh.bin").readBytes()) }; private val zt by lazy { Chinese(File(assets, "zh-hant.bin").readBytes()) }
        fun engine(l: Lang): Engine = if (l == Lang.TH24) Thai24(words(Lang.TH)) else if (l.japanese) ja else if (l == Lang.ZT) zt else zh
        fun words(l: Lang) = if (l == Lang.EN) en else lists.getOrPut(l) { Words(File(assets, "${l.code}.txt").inputStream(), l) }
    }

    @Before fun start() {
        val a = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        settings = Settings(a); edit = EditText(a); a.setContentView(edit); edit.requestFocus()
        view = BoardView(a, Fake()); field(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
    }
    private fun field(type: Int, action: Int = 0, kind: Field = Field.TEXT, globe: Boolean = true) {
        edit.setText(""); edit.inputType = type
        val info = EditorInfo().apply { inputType = type; imeOptions = action }
        val c = edit.onCreateInputConnection(EditorInfo())!!
        typist = Typist(settings, Learned(File.createTempFile("learned", ".txt"))) { c }
        typist.words = en; typist.start(info)
        view.setup(Lang.EN, kind, globe, typist.enterKind(), 0); view.unlockShift(); layout(); after()
    }
    private fun layout() { view.measure(View.MeasureSpec.makeMeasureSpec((393 * d).toInt(), View.MeasureSpec.EXACTLY), 0); view.layout(0, 0, view.measuredWidth, view.measuredHeight) }

    private var downAt = 0L
    private fun send(action: Int, vararg at: Triple<Int, Float, Float>) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        val p = at.map { MotionEvent.PointerProperties().apply { id = it.first } }.toTypedArray()
        val c = at.map { MotionEvent.PointerCoords().apply { x = it.second * d; y = (it.third + BoardView.HEAD) * d } }.toTypedArray()
        view.dispatchTouchEvent(MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, at.size, p, c, 0, 0, 1f, 1f, 0, 0, 0, 0))
    }
    private fun pause(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun find(what: String) = view.board.keys.first { it.text == what || (it.kind.name == what) }
    private fun at(what: String, id: Int = 0) = find(what).let { Triple(id, it.cx, it.cy) }
    private fun tap(what: String) { val k = at(what); send(MotionEvent.ACTION_DOWN, k); send(MotionEvent.ACTION_UP, k); pause(150) }
    private fun type(s: String) = s.forEach { tap(if (it == ' ') "SPACE" else it.toString()); if (it == ' ') pause(1000) }
    private val got get() = edit.text.toString()

    private fun shot(name: String) {
        layout(); val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawColor(if (view.look.dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()); view.draw(c)
        File("../previews").mkdirs(); File("../previews/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `types with capitals and period shortcut`() {
        type("hello there"); assertEquals("Hello there", got)
        tap("SPACE"); tap("SPACE"); type("ok"); assertEquals("Hello there. Ok", got)
        assertTrue(Click.KEY in clicks && Click.SPACE in clicks)
    }
    @Test fun `corrects and takes it back`() {
        type("i dont know teh "); assertEquals("I don’t know the ", got)
        tap("DELETE"); assertEquals("I don’t know teh", got)
        tap("SPACE"); assertEquals("I don’t know teh ", got)
    }
    @Test fun `corrections are sensible`() {
        val l = Learned(File.createTempFile("learned", ".txt"))
        fun fix(w: String) = Suggest.bar(en, l, Lang.EN, "", w, false, true, emptySet()).firstOrNull { it.slot == Slot.FIX }?.text ?: w
        val t = System.nanoTime()
        val r = mapOf("teh" to "the", "wierd" to "weird", "definately" to "definitely", "becuase" to "because", "tomorow" to "tomorrow", "recieve" to "receive", "helo" to "hello", "thsi" to "this",
            "monday" to "Monday", "cafe" to "cafe", "hello" to "hello", "will" to "will", "Teh" to "The", "im" to "I'm", "wont" to "won't", "hapy" to "happy", "gppd" to "good", "zorbik" to "zorbik", "lol" to "lol", "ok" to "ok")
        val bad = r.filter { fix(it.key) != it.value }.map { "${it.key}->${fix(it.key)} not ${it.value}" }
        println("average ms per word: ${(System.nanoTime() - t) / 1e6 / r.size}"); println("wrong: $bad")
        assertTrue(bad.toString(), bad.size <= 2)
    }
    @Test fun `fast fingers keep their order`() {
        send(MotionEvent.ACTION_DOWN, at("w"))
        send(MotionEvent.ACTION_POINTER_DOWN or (1 shl 8), at("w"), at("e", 1))
        send(MotionEvent.ACTION_POINTER_UP, at("w"), at("e", 1))
        send(MotionEvent.ACTION_UP, at("e", 1)); assertEquals("We", got)
    }
    @Test fun `shift, caps lock and held shift`() {
        tap("a"); tap("SHIFT"); tap("b"); tap("c"); assertEquals("ABc", got)
        send(MotionEvent.ACTION_DOWN, at("SHIFT")); send(MotionEvent.ACTION_UP, at("SHIFT")); send(MotionEvent.ACTION_DOWN, at("SHIFT")); send(MotionEvent.ACTION_UP, at("SHIFT"))
        assertEquals(Shift.LOCK, view.shift); tap("d"); tap("e"); tap("SHIFT"); tap("f"); assertEquals("ABcDEf", got)
        pause(500)
        send(MotionEvent.ACTION_DOWN, at("SHIFT")); val s = at("SHIFT"); val g = at("g", 1)
        for (i in 1..2) { send(MotionEvent.ACTION_POINTER_DOWN or (1 shl 8), s, g); send(MotionEvent.ACTION_POINTER_UP or (1 shl 8), s, g) }
        send(MotionEvent.ACTION_UP, s); tap("h"); assertEquals("ABcDEfGGh", got)
    }
    @Test fun `numbers go back to letters`() {
        tap("123"); tap("5"); assertEquals(Layer.NUMBERS, view.layer); tap("SPACE"); assertEquals(Layer.LETTERS, view.layer); assertEquals("5 ", got)
        send(MotionEvent.ACTION_DOWN, at("123")); val seven = at("7"); send(MotionEvent.ACTION_MOVE, seven); send(MotionEvent.ACTION_UP, seven)
        assertEquals("5 7", got); assertEquals(Layer.LETTERS, view.layer)
    }
    @Test fun `holding e gives accents, delete repeats, whole emoji go`() {
        tap("a"); tap("a")
        send(MotionEvent.ACTION_DOWN, at("e")); pause(500); shot("hold")
        send(MotionEvent.ACTION_MOVE, Triple(0, 66f, 16f)); send(MotionEvent.ACTION_UP, Triple(0, 66f, 16f)); assertEquals("Aaé", got)
        edit.setText("a👨‍👩‍👧🇵🇸👍🏽"); edit.setSelection(edit.length())
        tap("DELETE"); assertEquals("a👨‍👩‍👧🇵🇸", got); tap("DELETE"); assertEquals("a👨‍👩‍👧", got); tap("DELETE"); assertEquals("a", got)
        edit.setText("one two three four five six seven eight"); edit.setSelection(edit.length())
        send(MotionEvent.ACTION_DOWN, at("DELETE")); pause(4000); send(MotionEvent.ACTION_UP, at("DELETE")); assertTrue(got, got.length < 12)
        val left = got; pause(2000); assertEquals(left, got)
    }
    @Test fun `suggestion tap and space before punctuation`() {
        type("tomor"); val i = view.bar.indexOfFirst { it.text == "Tomorrow" }; assertTrue(view.bar.map { it.text }.toString(), i >= 0)
        val x = 393f / 3 * (i + .5f); send(MotionEvent.ACTION_DOWN, Triple(0, x, 25f)); send(MotionEvent.ACTION_UP, Triple(0, x, 25f)); assertEquals("Tomorrow ", got)
        tap("123"); tap("!"); assertEquals("Tomorrow!", got)
    }
    @Test fun `space slides the cursor`() {
        type("hello"); val s = at("SPACE"); send(MotionEvent.ACTION_DOWN, s); pause(500); send(MotionEvent.ACTION_MOVE, Triple(0, s.second - 18, s.third)); shot("trackpad"); send(MotionEvent.ACTION_UP, s)
        assertEquals("Hello", got); assertEquals(3, edit.selectionStart)
    }
    @Test fun `suggestions where an app asked for none`() {
        field(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        type("hel"); assertTrue(view.bar.any { it.text.lowercase().startsWith("hel") }); assertTrue(view.bar.none { it.slot == Slot.FIX })
        type("lo teh "); assertEquals("hello teh ", got)
    }
    @Test fun `passwords are left alone`() {
        field(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD); type("teh "); assertEquals("teh ", got); assertTrue(view.bar.isEmpty())
    }
    @Test fun `arabic, emoji and search`() {
        EmojiData.load(view.context)
        send(MotionEvent.ACTION_DOWN, at("GLOBE")); send(MotionEvent.ACTION_UP, at("GLOBE")); assertEquals(Lang.AR, view.lang)
        "مرحبا".forEach { tap(it.toString()) }; assertEquals("مرحبا", got); shot("arabic")
        tap("GLOBE"); tap("EMOJI"); assertEquals(Layer.EMOJI, view.layer); shot("emoji"); val before = got
        send(MotionEvent.ACTION_DOWN, Triple(0, 60f, 90f)); send(MotionEvent.ACTION_UP, Triple(0, 60f, 90f)); assertTrue(got != before)
        send(MotionEvent.ACTION_DOWN, Triple(0, 200f, 25f)); send(MotionEvent.ACTION_UP, Triple(0, 200f, 25f)); val was = got; type("pizza"); assertEquals(was, got); shot("emoji-search")
        send(MotionEvent.ACTION_DOWN, Triple(0, 30f, 25f)); send(MotionEvent.ACTION_UP, Triple(0, 30f, 25f)); assertEquals("$was🍕", got)
    }
    private fun fixed(l: Lang, w: String, learned: Learned = Learned(File.createTempFile("learned", ".txt"), l)) =
        Suggest.bar(words(l), learned, l, "", w, false, true, emptySet()).firstOrNull { it.slot == Slot.FIX }?.text ?: w
    @Test fun `every language types all its letters`() {
        for (l in Lang.entries) {
            view.langs = listOf(Lang.EN, l).distinct(); field(InputType.TYPE_CLASS_TEXT); speak(l)
            view.setup(l, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift(); layout()
            val all = l.rows.joinToString("").filter { it.isLetter() }
            if (!l.converts) { for (c in all) { view.unlockShift(); tap(c.toString()) }; assertEquals(l.name, if (l.way == Way.HANGUL) Hangul.join(all) else all, got) }
            val keys = view.board.keys; val right = 393f - view.board.m.side
            for (k in keys.filter { !it.strip }) { assertTrue("$l ${k.text} too narrow: ${k.w}", k.w > 22); assertTrue("$l ${k.text} outside", k.x >= 0 && k.x + k.w <= right + .5f) }
            for (row in 0..l.rows.size) keys.filter { it.row == row && !it.strip }.sortedBy { it.x }.zipWithNext { a, b -> assertTrue("$l ${a.text} ${b.text} overlap", a.x + a.w < b.x) }
            if (l.converts) { after(); shot("lang-${l.code}"); continue }
            val w = words(l); for (i in 1 until w.size) assertTrue("$l not sorted at ${w.key(i)}", w.key(i - 1) < w.key(i))
            view.bar = typist.suggest(Typist.Spot("", "", false)); shot("lang-${l.code}")
        }
    }
    @Test fun `Thai dictation requests offline recognition only for an installed model`() {
        val mic = Dictation(edit.context, { null }) { _, _ -> }
        for ((lang, installed) in listOf(Lang.TH to "th-TH", Lang.TH24 to "th", Lang.TH to "th_TH", Lang.TH24 to "en-US")) {
            mic.start(lang)
            val service = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
            service.triggerSupportResult(RecognitionSupport.Builder().addInstalledOnDeviceLanguage(installed)
                .addOnlineLanguage("th-TH").build())
            pause(1)
            val intent = service.lastRecognizerIntent
            assertEquals("th-TH", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
            assertEquals(installed != "en-US", intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
            mic.stop()
        }
    }
    @Test fun `Thai dictation handles missing and late support replies`() {
        val mic = Dictation(edit.context, { null }) { _, _ -> }
        mic.start(Lang.TH24)
        val cancelled = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        mic.stop()
        mic.start(Lang.TH)
        val current = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        pause(1000)
        assertNull(cancelled.lastRecognizerIntent)
        val intent = current.lastRecognizerIntent
        assertNotNull(intent)
        current.triggerSupportResult(RecognitionSupport.Builder().addInstalledOnDeviceLanguage("th-TH").build())
        pause(1)
        assertSame(intent, current.lastRecognizerIntent)
        assertFalse(intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
        mic.stop()
        mic.start(Lang.TH)
        val unsupported = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        unsupported.triggerSupportError(SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT)
        pause(1)
        assertNotNull(unsupported.lastRecognizerIntent)
        mic.stop()
    }

    @Test fun `Thai shift types Kedmanee characters and delete removes one mark`() {
        view.langs = listOf(Lang.EN, Lang.TH); tap("GLOBE")
        assertEquals(Shift.OFF, view.shift)
        val height = view.heightPt
        tap("SHIFT"); shot("lang-th-shift"); tap("ด"); type("รง")
        assertEquals("โรง", got)
        tap("SHIFT"); tap("/"); assertEquals("โรง๑", got)
        tap("LAYER"); assertEquals(height, view.heightPt, .01f); tap("กขค")
        type("ที่"); tap("DELETE"); assertEquals("โรง๑ที", got)
        tap("DELETE"); assertEquals("โรง๑ท", got)
        tap("ี"); edit.setSelection(edit.length() - 1); assertNull(typist.spot())
    }
    @Test fun `Thai suggestions and swipes join words without spaces`() {
        view.langs = listOf(Lang.EN, Lang.TH); tap("GLOBE")
        type("สวัสด"); typist.pick(view.bar.first { it.text == "สวัสดี" })
        type("ขอบคุ"); typist.pick(view.bar.first { it.text == "ขอบคุณ" })
        assertEquals("สวัสดีขอบคุณ", got)
        typist.delete(BoardView.WORDS + 1); assertEquals("สวัสดี", got)
        view.slide = true; trail("ครับ"); assertEquals("สวัสดีครับ", got)
        tap("DELETE"); assertEquals("สวัสดี", got)
        tap("SPACE"); assertEquals("สวัสดี ", got)
        typist.emoji("👍🏽"); typist.delete(BoardView.WORDS + 1); assertEquals("สวัสดี ", got)
    }
    @Test fun `each language has its own letters and accents`() {
        assertEquals(listOf("i", "İ", "I"), listOf(Lang.TR.down("İ"), Lang.TR.up("i"), Lang.TR.up("ı")))
        val r = listOf(Lang.ES to "tambien" to "también", Lang.ES to "manana" to "mañana", Lang.PT to "voce" to "você", Lang.DE to "fur" to "für", Lang.DE to "haus" to "Haus", Lang.TR to "arkadas" to "arkadaş", Lang.PL to "dziekuje" to "dziękuję",
            Lang.ID to "jakarta" to "Jakarta", Lang.ID to "gak" to "gak", Lang.ID to "nggak" to "nggak", Lang.ID to "wkwkwk" to "wkwkwk", Lang.ID to "yg" to "yg", Lang.ID to "makann" to "makann", Lang.ID to "meeting" to "meeting", Lang.FR to "l'ecole" to "l'école", Lang.FR to "j'ai" to "j'ai", Lang.RU to "привет" to "привет", Lang.MS to "korang" to "korang", Lang.TL to "salamat" to "salamat")
        val bad = r.filter { fixed(it.first.first, it.first.second) != it.second }.map { "${it.first.first} ${it.first.second}->${fixed(it.first.first, it.first.second)} not ${it.second}" }
        assertTrue(bad.toString(), bad.isEmpty())
        for ((l, half) in listOf(Lang.ID to "seka", Lang.MS to "mala", Lang.TL to "sala", Lang.ES to "grac", Lang.PT to "obri", Lang.FR to "bonj", Lang.DE to "dank", Lang.IT to "graz", Lang.NL to "bed", Lang.PL to "dzie", Lang.TR to "teşe", Lang.RU to "спас"))
            println("$l $half: " + Suggest.bar(words(l), Learned(File.createTempFile("learned", ".txt"), l), l, "", half, false, true, emptySet()).map { it.text })
        assertTrue(Layouts.more("s", Field.TEXT, Lang.PL).let { it[1] == "ś" }); assertEquals("ó", Layouts.more("o", Field.TEXT, Lang.PL).let { it[it.size - 2] })
        for (l in Lang.entries.filter { it.way == Way.WORDS }) for (c in l.near) assertTrue("$l cannot type $c", l.rows.any { c in it } || l.rows.joinToString("").any { Layouts.more(it.toString(), Field.TEXT, l).contains(c.toString()) })
    }
    @Test fun `indonesian by globe, menu and drawing`() {
        view.langs = listOf(Lang.EN, Lang.ID, Lang.AR)
        tap("GLOBE"); assertEquals(Lang.ID, view.lang); type("aku gak tahu "); assertEquals("Aku gak tahu ", got)
        tap("GLOBE"); assertEquals(Lang.AR, view.lang); tap("GLOBE"); assertEquals(Lang.EN, view.lang)
        send(MotionEvent.ACTION_DOWN, at("GLOBE")); pause(500); shot("menu-langs"); val b = view.menuBox()!!; val row = (b.height() - 72) / 7
        val spot = Triple(0, 100f, b.top + 10 + row * 2.5f); send(MotionEvent.ACTION_MOVE, spot); send(MotionEvent.ACTION_UP, spot); assertEquals(Lang.ID, view.lang)
        for (l in Lang.entries) { view.langs = Lang.entries; view.setup(l, Field.TEXT, true, Enter.RETURN, 0) }
        send(MotionEvent.ACTION_DOWN, at("GLOBE")); pause(500); shot("menu-all"); send(MotionEvent.ACTION_CANCEL, at("SPACE"))
        for ((l, w) in listOf(Lang.ID to "sekarang", Lang.ID to "selamat", Lang.ES to "gracias", Lang.FR to "bonjour", Lang.DE to "danke", Lang.TR to "merhaba", Lang.RU to "спасибо")) {
            view.setup(l, Field.TEXT, true, Enter.RETURN, 0); val keys = view.board.keys.filter { it.kind == Kind.CHAR && it.row < 3 }
            val line = w.map { c -> keys.first { it.text[0] == c }.let { floatArrayOf(it.cx + 2, it.cy - 2) } }
            val g = Swipe.guess(words(l), line, keys.associate { it.text[0] to floatArrayOf(it.cx, it.cy) }, keys[1].cx - keys[0].cx, 4); assertTrue("$l $w $g", w in g.take(2).map { l.down(it) })
        }
    }
    /** Gradle's own output cannot show these letters on every computer. */
    private fun say(s: String) { File("../build/cjk-test.txt").appendText(s + "\n") }
    private fun use(l: Lang) { view.langs = listOf(Lang.EN, l); edit.setText(""); speak(l); view.setup(l, Field.TEXT, true, Enter.SEND, 0); view.unlockShift(); layout(); after() }
    private fun thaiKeys(s: String) = s.forEach { c -> tap(Thai24.groups.first { c in it }) }
    @Test fun `Thai 24 groups letters and accepts without adding a space or sending`() {
        use(Lang.TH24)
        val keys = view.board.keys.filter { it.grouped }
        assertEquals(listOf(6, 6, 6, 6), keys.groupingBy { it.row }.eachCount().values.toList())
        assertEquals(Lang.TH.shifted!!.flatMap { listOf(it.key, it.value) }.toSet() - ' ', keys.joinToString("") { it.text }.toSet())
        assertEquals("ปแฉ)", keys[19].text)
        assertFalse(view.board.keys.any { it.kind == Kind.SHIFT })
        thaiKeys("สวัสดีครับ"); assertEquals("สวัสดีครับ", got)
        tap("SPACE"); assertFalse(view.composing); assertEquals("สวัสดีครับ", got)
        tap("SPACE"); thaiKeys("วันนี้พาชมแป้นพิมพ์")
        assertEquals("สวัสดีครับ วันนี้พาชมแป้นพิมพ์", got)
        shot("thai24-accept"); tap("RETURN"); assertFalse(view.composing)
        assertEquals("สวัสดีครับ วันนี้พาชมแป้นพิมพ์", got)
        tap("DELETE"); assertEquals("สวัสดีครับ วันนี้พาชมแป้นพิมพ", got)
        tap("123"); tap("1"); tap("กขค"); assertEquals(Layer.LETTERS, view.layer)
    }
    @Test fun `Thai 24 holds a letter, offers completions and respects private fields`() {
        use(Lang.TH24); view.slide = true
        thaiKeys("สวัส"); assertTrue("สวัสดี" in view.picks.items); shot("thai24-choices")
        tap("DELETE"); assertEquals(3, typist.raw.length)
        choose("สวัสดี"); assertEquals("สวัสดี", got)
        val key = at("ปแฉ)")
        send(MotionEvent.ACTION_DOWN, key); pause(470); shot("thai24-hold")
        val p = view.popupBox()!!; val pick = Triple(0, p.left + 9 + (p.width() - 18) * .625f, p.centerY())
        send(MotionEvent.ACTION_MOVE, pick); send(MotionEvent.ACTION_UP, pick)
        assertEquals("สวัสดีฉ", got)
        field(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD); use(Lang.TH24)
        val right = key.copy(second = key.second + 10)
        send(MotionEvent.ACTION_DOWN, right); send(MotionEvent.ACTION_UP, right)
        assertEquals("แ", got); assertFalse(view.composing); assertTrue(typist.raw.isEmpty())
    }
    @Test fun `Thai 24 swipes offer alternatives and join with tapped words`() {
        use(Lang.TH24); view.slide = true
        val key = at("ปแฉ)")
        val right = key.copy(second = key.second + 19)
        send(MotionEvent.ACTION_DOWN, key.copy(second = key.second - 19))
        send(MotionEvent.ACTION_MOVE, right); send(MotionEvent.ACTION_UP, right)
        assertEquals("แ", got); tap("DELETE")
        trail("สวัสดี", 3f); assertEquals("สวัสดี", got)
        trail("ครับ", 3f); assertEquals("สวัสดีครับ", got)
        tap("DELETE"); assertEquals("สวัสดี", got)
        trail("กิน")
        assertTrue(view.picks.items.toString(), view.picks.items.containsAll(listOf("กิน", "ดิน")))
        choose("ดิน"); assertEquals("สวัสดีดิน", got)
        trail("ขอบคุณ"); thaiKeys("ครับ"); tap("RETURN")
        assertEquals("สวัสดีดินขอบคุณครับ", got)
        thaiKeys("ภาษา"); trail("ไทย"); tap("SPACE")
        assertEquals("สวัสดีดินขอบคุณครับภาษาไทย", got)
        assertFalse(view.composing)
    }
    @Test fun `Thai 24 expands choices and finishes the word when switching keyboards`() {
        use(Lang.TH24); thaiKeys("สวัส")
        val arrow = Triple(0, 370f, 20f)
        send(MotionEvent.ACTION_DOWN, arrow); send(MotionEvent.ACTION_UP, arrow)
        assertEquals(Layer.PICKS, view.layer); shot("thai24-expanded")
        choose("สวัสดี"); assertEquals(Layer.LETTERS, view.layer)
        thaiKeys("สวัส"); assertEquals("สวัสดีสวัส", got)
        tap("GLOBE"); assertEquals(Lang.EN, view.lang); assertTrue(typist.raw.isEmpty())
        type("a"); assertEquals("สวัสดีสวัสa", got)
    }
    private fun flick(kana: String) = kana.forEach { c ->
        val k = view.board.keys.first { it.kind == Kind.KANA && c in it.text }; val i = k.text.indexOf(c); val s = Triple(0, k.cx, k.cy); val to = Triple(0, k.cx + listOf(0, -30, 0, 30, 0)[i], k.cy + listOf(0, 0, -30, 0, 30)[i])
        send(MotionEvent.ACTION_DOWN, s); if (i > 0) send(MotionEvent.ACTION_MOVE, to); send(MotionEvent.ACTION_UP, to); pause(100)
    }
    private fun choose(w: String) { val i = view.picks.items.indexOf(w); assertTrue("$w not in ${view.picks.items.take(20)}", i >= 0); typist.take(typist.ways()[i]); after() }
    @Test fun `korean blocks`() {
        for (w in "안녕하세요 닭 닭이 값이 없었다 괜찮아요 읽다 의원 꿰뚫다 쌓이다 ㅋㅋㅋ ㅠㅠ 뷁 왜 앉아".split(' ')) assertEquals(w, Hangul.join(Hangul.split(w)))
        use(Lang.KO); type("ㄷㅏㄹㄱ"); assertEquals("닭", got); type("ㅣ"); assertEquals("달기", got)
        tap("DELETE"); assertEquals("달ㄱ", got); tap("DELETE"); assertEquals("달", got); tap("DELETE"); assertEquals("", got)
        type("ㅇㅏㄴㄴㅕㅇ"); shot("korean"); say("안녕: " + view.bar.map { it.text }); assertTrue(view.bar.any { it.text == "안녕하세요" })
        view.bar.indexOfFirst { it.text == "안녕하세요" }.let { typist.pick(view.bar[it]); after() }; assertEquals("안녕하세요 ", got)
        tap("SHIFT"); assertTrue(view.shift != Shift.OFF); tap("ㅈ"); pause(400); type("ㅣㄴ"); assertEquals("안녕하세요 찐", got); tap("SPACE"); type("ㅇ"); tap("123"); tap("."); assertEquals("안녕하세요 찐 ㅇ.", got)
        // Moving the cursor ends the block.
        edit.setText(""); typist.start(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }); view.setup(Lang.KO, Field.TEXT, true, Enter.RETURN, 0); type("ㄱㅏ"); edit.setSelection(0); typist.moved(0, 0, 0, 1); type("ㄴㅏ"); assertEquals("나가", got)
    }
    @Test fun `romaji`() {
        fun r(s: String) = Kana.reading(s.fold("") { a, c -> Kana.add(a, c) })
        for ((a, b) in listOf("konnichiha" to "こんにちは", "konnnichiha" to "こんにちは", "gakkou" to "がっこう", "kyouhaiitenkidesune" to "きょうはいいてんきですね", "hon" to "ほん", "honn" to "ほん", "kin'en" to "きんえん", "matcha" to "まっちゃ", "sennsei" to "せんせい", "shinbun" to "しんぶん", "jya" to "じゃ", "xtu" to "っ", "tanoshii" to "たのしい", "onna" to "おんな", "annyui" to "あんにゅい", "dhisuko" to "でぃすこ", "sa-" to "さ-", "konbanha" to "こんばんは", "kannna" to "かんな"))
            assertEquals(a, b, r(a))
    }
    @Test fun `japanese conversion`() {
        val good = listOf("きょうはいいてんきですね" to "今日はいい天気ですね", "わたしはがくせいです" to "私は学生です", "にほんごをべんきょうしています" to "日本語を勉強しています", "ありがとうございます" to "ありがとうございます", "あしたがっこうにいきます" to "明日学校に行きます", "でんしゃがおくれています" to "電車が遅れています",
            "なにをたべますか" to "何を食べますか", "とうきょうえきであいましょう" to "東京駅で会いましょう", "おつかれさまです" to "お疲れ様です", "しんぶんをよむ" to "新聞を読む", "よろしくおねがいします" to "よろしくお願いします", "けいたいでんわ" to "携帯電話", "かいしゃにいく" to "会社に行く", "こんばんは" to "こんばんは", "にほん" to "日本", "すまーとふぉん" to "スマートフォン", "いまなんじですか" to "今何時ですか", "あついのでみずをのみたい" to "暑いので水を飲みたい")
        var ms = 0.0; val miss = good.mapNotNull { (a, b) -> val t = System.nanoTime(); val f = engine(Lang.JA).find(a).map { it.text }; ms = maxOf(ms, (System.nanoTime() - t) / 1e6); if (f[0] == b) null else "$a: ${f.take(6)}${if (b in f) "" else " MISSING $b"}" }
        say("japanese: ${good.size - miss.size} of ${good.size}, slowest $ms ms; $miss"); assertTrue(miss.size <= 4 && miss.none { "MISSING" in it })
        say("ありg: " + engine(Lang.JR).find("ありg").take(8).map { it.text }); assertTrue(engine(Lang.JR).find("ありg").take(8).any { it.text == "ありがとう" })

        use(Lang.JA); shot("kana"); flick("きよ"); tap("MARK"); flick("うは"); assertEquals("きょうは", got); tap("DELETE"); flick("は"); shot("kana-typed")
        tap("SPACE"); assertEquals("今日は", got); val second = view.picks.items[1]; tap("SPACE"); assertEquals(second, got); tap("DELETE"); assertEquals("きょうは", got); tap("SPACE"); tap("RETURN"); assertEquals("今日は", got)
        flick("か"); tap("MARK"); assertEquals("今日はが", got); tap("MARK"); assertEquals("今日はか", got); tap("RIGHT"); assertEquals("今日はか", got)
        edit.setText(""); use(Lang.JR); type("nihongo"); assertEquals("にほんご", got); shot("romaji"); choose("日本語"); assertEquals("日本語", got); type("de"); tap("RETURN"); assertEquals("日本語で", got)
        tap("SPACE"); assertEquals("日本語で　", got)
        // Part of what was typed, and the rest goes on.
        use(Lang.JR); type("kyouhaame"); choose("今日"); assertEquals("今日はあめ", got); assertEquals("はあめ", typist.raw)
    }
    private fun find(l: Lang, s: String) = engine(l).find(s).map { it.text }
    @Test fun `pinyin conversion`() {
        val good = listOf("nihao" to "你好", "xiexie" to "谢谢", "woaini" to "我爱你", "jintiantianqihenhao" to "今天天气很好", "womenqunachifan" to "我们去哪吃饭", "zhongguo" to "中国", "xian" to "先", "xi'an" to "西安", "beijing" to "北京", "nh" to "你好", "zg" to "中国", "niha" to "你好", "mingtianjian" to "明天见", "wozaihuijialushang" to "我在回家路上", "shouji" to "手机", "weixin" to "微信", "nvhai" to "女孩", "shengrikuaile" to "生日快乐", "xm" to "项目")
        var ms = 0.0; val miss = good.mapNotNull { (a, b) -> val t = System.nanoTime(); val f = find(Lang.ZH, a); ms = maxOf(ms, (System.nanoTime() - t) / 1e6); if (f[0] == b) null else "$a: ${f.take(6)}${if (b in f) "" else " MISSING $b"}" }
        say("pinyin: ${good.size - miss.size} of ${good.size}, slowest $ms ms; $miss"); assertTrue(miss.size <= 5)
        for ((a, b) in listOf("toufa" to "頭髮", "faxian" to "發現", "xiexie" to "謝謝", "women" to "我們", "ganbei" to "乾杯", "houlai" to "後來", "taiwan" to "臺灣")) { say("$a ${find(Lang.ZT, a).take(4)}"); assertTrue("$a ${find(Lang.ZT, a).take(8)}", b in find(Lang.ZT, a).take(4)) }
        assertTrue(listOf("發", "髮").all { it in find(Lang.ZT, "fa") }); assertTrue(find(Lang.ZT, "hou").let { "後" in it && "后" in it })

        use(Lang.ZH); type("nihao"); assertEquals("nihao", got); shot("pinyin"); tap("SPACE"); assertEquals("你好", got); shot("pinyin-next")
        type("shi"); val k = Triple(0, 380f, 20f); send(MotionEvent.ACTION_DOWN, k); send(MotionEvent.ACTION_UP, k); assertEquals(Layer.PICKS, view.layer); shot("pinyin-page")
        send(MotionEvent.ACTION_DOWN, Triple(0, 30f, view.board.m.bar + 20)); send(MotionEvent.ACTION_UP, Triple(0, 30f, view.board.m.bar + 20)); pause(50); assertEquals(Layer.LETTERS, view.layer); assertEquals(3, got.length); assertFalse(view.composing)
        edit.setText(""); use(Lang.ZH); type("wo"); tap("123"); tap("，"); assertEquals("我，", got); tap("拼音"); type("ni"); tap("RETURN"); assertEquals("我，ni", got)
        // A phrase put together from parts is known the next time.
        use(Lang.ZH); type("mazan"); choose("马"); choose("赞"); assertEquals("马赞", got); type("mazan"); assertEquals("马赞", view.picks.items[0])
        // An app that starts the keyboard again in the middle of a word.
        use(Lang.ZH); type("ni"); edit.text.let { android.view.inputmethod.BaseInputConnection.removeComposingSpans(it) }
        typist.start(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT; initialSelStart = 2; initialSelEnd = 2 }, true); type("hao"); assertEquals("nihao", got); tap("SPACE"); assertEquals("你好", got)
        // Choosing by touch, sliding the line, and emoji search in Latin letters.
        use(Lang.ZH); type("ta"); shot("pinyin-ta"); val was = view.picks.items[0]; send(MotionEvent.ACTION_DOWN, Triple(0, 20f, 20f)); send(MotionEvent.ACTION_UP, Triple(0, 20f, 20f)); assertEquals(was, got)
        type("shi"); shot("pinyin-slid"); send(MotionEvent.ACTION_DOWN, Triple(0, 300f, 20f)); for (x in 290 downTo 60 step 10) send(MotionEvent.ACTION_MOVE, Triple(0, x.toFloat(), 20f)); send(MotionEvent.ACTION_UP, Triple(0, 60f, 20f)); shot("pinyin-slid"); assertEquals("shi", typist.raw)
        use(Lang.JA); tap("EMOJI"); send(MotionEvent.ACTION_DOWN, Triple(0, 200f, 25f)); send(MotionEvent.ACTION_UP, Triple(0, 200f, 25f)); type("pizza"); assertEquals("pizza", view.query); assertEquals("", got)
        settings.set(Settings.PREDICT, false); view.dress(settings, true); use(Lang.ZT); type("xiexie"); shot("pinyin-dark"); tap("SPACE"); assertEquals("謝謝", got)
    }
    @Test fun `the close button`() {
        tap("HIDE"); assertEquals(1, hidden); assertEquals("", got); val x = find("MIC").cx - find("HIDE").cx; assertTrue("$x", x in 48f..62f)
        // Each icon answers up to the middle between the two.
        assertEquals(Kind.MIC, view.board.at(find("MIC").cx - 20, find("MIC").cy)?.kind); assertEquals(Kind.HIDE, view.board.at(find("HIDE").cx + 20, find("MIC").cy)?.kind)
        field(InputType.TYPE_CLASS_PHONE, kind = Field.PHONE); tap("HIDE"); assertEquals(2, hidden); shot("close-phone")
        settings.set(Settings.MIC, false); view.dress(settings, false); field(InputType.TYPE_CLASS_TEXT); assertTrue(view.board.keys.none { it.kind == Kind.MIC }); tap("HIDE"); assertEquals(3, hidden)
        settings.set(Settings.CLOSE, false); view.dress(settings, false); field(InputType.TYPE_CLASS_TEXT); assertTrue(view.board.keys.none { it.kind == Kind.HIDE })
    }
    @Test fun `looks to choose from`() {
        fun wear(vararg c: Pair<Choice, Int>, night: Boolean = false) { settings.plain(); pause(10); c.forEach { settings.choose(it.first, it.second) }; view.dress(settings, night); view.setup(Lang.EN, Field.TEXT, true, Enter.SEND, 0); view.unlockShift(); after() }
        fun light(c: Int) = androidLuminance(c)
        for (night in listOf(false, true)) for (i in Settings.COLOR.names.indices) for (a in Settings.ACCENT.names.indices) {
            wear(Settings.COLOR to i, Settings.ACCENT to a, night = night); val l = view.look
            fun contrast(x: Int, y: Int) = (maxOf(light(x), light(y)) + .05) / (minOf(light(x), light(y)) + .05)
            assertTrue("$i $night letters ${contrast(l.ink, l.key)}", contrast(l.ink, l.key) > 6); assertTrue("$i $night panel", contrast(l.soft, l.panel) > 5)
            assertEquals(i == 2 || night, l.dark)
            if (a == 0) shot("look-$i-${if (night) "dark" else "light"}")
        }
        wear(); assertEquals(Look(false).panel, view.look.panel); assertEquals(0xFFE2E3E8.toInt(), view.look.panel); assertEquals(0xFF0088FF.toInt(), view.look.blue)
        for ((i, s) in Settings.SHARES.withIndex()) { wear(Settings.HEIGHT to i); assertEquals(852 * s, view.heightPt - BoardView.HEAD, 1.5f); assertTrue(view.board.m.keyH > 32) }
        wear(Settings.HEIGHT to 4); assertFalse(view.low); settings.choose(Settings.HEIGHT, 1); settings.store.edit().remove("height").putBoolean("short", false).commit(); assertEquals(4, settings.at(Settings.HEIGHT))
        wear(Settings.CORNERS to 2, Settings.LETTERS to 2, Settings.HEIGHT to 2, Settings.COLOR to 5); shot("look-round"); settings.set(Settings.BOLD, true); settings.choose(Settings.CORNERS, 0); view.dress(settings, true); shot("look-bold")
    }
    @Test fun `symbols in the places of gboard`() {
        settings.choose(Settings.SYMBOLS, 1); view.dress(settings, false); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift(); layout()
        fun row(n: Int) = view.board.keys.filter { it.row == n && !it.strip }.sortedBy { it.x }.joinToString(" ") { if (it.kind == Kind.CHAR || it.kind == Kind.LAYER) it.text else it.kind.name }
        tap("?123"); shot("gboard-1"); assertEquals(listOf("1 2 3 4 5 6 7 8 9 0", "@ # $ _ & - + ( ) /", "=\\< * \" ' : ; ! ? DELETE", "ABC , SPACE . RETURN"), (0..3).map(::row))
        tap("@"); tap("&"); tap("?"); tap(","); assertEquals("@&?,", got)
        tap("=\\<"); shot("gboard-2"); assertEquals(listOf("~ ` | • √ π ÷ × § ∆", "£ ¢ € ¥ ^ ° = { } \\", "?123 % © ® ™ ✓ [ ] DELETE", "ABC < SPACE > RETURN"), (0..3).map(::row))
        tap("π"); tap("✓"); tap("<"); assertEquals("@&?,π✓<", got); tap("?123"); assertEquals(Layer.NUMBERS, view.layer); tap("ABC"); assertEquals(Layer.LETTERS, view.layer)
        for (l in listOf(Layer.NUMBERS, Layer.SYMBOLS)) for (lang in listOf(Lang.EN, Lang.AR)) for (r in 0..3) {
            val k = Layouts.build(l, lang, Field.EMAIL, true, Metrics(393f, false), gboard = true).keys.filter { it.row == r && !it.strip }.sortedBy { it.x }
            k.zipWithNext { a, b -> assertEquals("$l $lang $r ${a.text} ${b.text}", 6.15f, b.x - a.x - a.w, .1f) }; assertEquals(393f - 6.2f, k.last().x + k.last().w, .1f)
        }
    }
    @Test fun `no bar or tools without predictions`() {
        fun wear(i: Int, night: Boolean = false, field: Field = Field.TEXT) { settings.set(Settings.PREDICT, false); settings.choose(Settings.BAR, i); view.canPaste = true; view.dress(settings, night); view.setup(Lang.EN, field, true, Enter.SEND, 0); view.unlockShift(); view.bar = emptyList(); layout() }
        val high = view.heightPt; val key = view.board.m.keyH; val bar = view.board.m.bar
        for (night in listOf(false, true)) { wear(0, night); shot("bar-none-${if (night) "dark" else "light"}") }
        assertEquals(key, view.board.m.keyH, .01f); assertEquals(high - bar + 10, view.heightPt, .01f)
        // The edge above the top keys types them, and nothing is offered where there is no place for it.
        view.offer = clipList[0]; layout(); val q = find("q"); send(MotionEvent.ACTION_DOWN, Triple(0, q.cx, 1f)); send(MotionEvent.ACTION_UP, Triple(0, q.cx, 1f)); assertEquals("q", got); view.offer = null
        val low = view.heightPt; tap("EMOJI"); layout(); assertEquals(low, view.heightPt, .01f)
        wear(0, field = Field.PHONE); shot("bar-none-phone")

        edit.setText("one two"); edit.setSelection(7)
        for (night in listOf(true, false)) { wear(1, night); shot("bar-tools-${if (night) "dark" else "light"}") }
        assertEquals(high, view.heightPt, .01f)
        fun tool(t: Tool, up: Boolean = true) { val p = Triple(0, view.leftPt + (t.ordinal + .5f) * view.board.m.width / Tool.entries.size, view.board.m.bar / 2); send(MotionEvent.ACTION_DOWN, p); if (up) send(MotionEvent.ACTION_UP, p) }
        tool(Tool.LEFT); tool(Tool.LEFT); assertEquals(5, edit.selectionStart); tool(Tool.RIGHT); assertEquals(6, edit.selectionStart)
        tool(Tool.LEFT, false); pause(700); val at = edit.selectionStart; assertTrue("$at", at in 0..3); send(MotionEvent.ACTION_CANCEL, Triple(0, 0f, 0f)); pause(500); assertEquals(at, edit.selectionStart)
        tool(Tool.ALL); assertEquals(0, edit.selectionStart); assertEquals(7, edit.selectionEnd)
        tool(Tool.HAND); assertEquals(1, view.hand); tool(Tool.HAND); assertEquals(-1, view.hand); tool(Tool.HAND); assertEquals(0, view.hand)
        tool(Tool.SETTINGS); assertEquals(1, opened)
        edit.setText(""); tool(Tool.CLIPBOARD); assertEquals("last", got); tool(Tool.CLIPBOARD, false); pause(600); assertEquals(Layer.CLIPS, view.layer); send(MotionEvent.ACTION_CANCEL, Triple(0, 0f, 0f))
        settings.set(Settings.PREDICT, true); view.dress(settings, false); assertEquals(Head.WORDS, view.head)
    }
    @Test fun `cards to choose from`() {
        for (c in Settings.CHOICES) {
            val act = Robolectric.buildActivity(PickActivity::class.java, android.content.Intent().putExtra("choice", c.key)).setup(); val v = act.get().window.decorView
            v.measure(View.MeasureSpec.makeMeasureSpec(1179, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(4000, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1179, 4000)
            fun cards(x: View): List<View> = (if (x.contentDescription in c.names) listOf(x) else emptyList()) + ((x as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { cards(g.getChildAt(it)) } } ?: emptyList())
            val all = cards(v); assertEquals(c.names.size, all.size); assertEquals(listOf(c.start), all.indices.filter { all[it].isSelected })
            all.last().performClick(); assertEquals(c.names.size - 1, settings.at(c)); assertEquals(listOf(all.size - 1), all.indices.filter { all[it].isSelected })
            val b = Bitmap.createBitmap(1179, 4000, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("../previews/pick-${c.key}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            settings.choose(c, c.start); act.pause().stop().destroy()
        }
    }
    private fun androidLuminance(c: Int) = android.graphics.Color.luminance(c).toDouble()
    @Test fun `languages are kept, and the phone's own is there at first`() {
        assertEquals(listOf(Lang.ID, Lang.TL, Lang.AR, Lang.TH), Lang.of(listOf("in", "fil", "xx", "ar", "id", "th")))
        assertEquals(listOf(Lang.KO, Lang.JA, Lang.ZT, Lang.ZH), Lang.of(listOf("ko", "ja", "zh-Hant-TW", "zh-HK", "zh-Hans-CN")))
        assertEquals(listOf(Lang.EN), settings.langs); settings.langs = listOf(Lang.EN, Lang.ID); settings.lang = Lang.ID; assertEquals(Lang.ID, settings.lang)
        settings.langs = listOf(Lang.EN); assertEquals(Lang.EN, settings.lang)
        // Someone who had 1.5 keeps Arabic.
        val app = view.context; settings.store.edit().clear().commit()
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).apply { firstInstallTime = 1; lastUpdateTime = 2 }
        assertEquals(listOf(Lang.EN, Lang.AR), settings.langs)
    }
    @Test fun `iphone sound files`() {
        val pcm = ByteArray(40) { it.toByte() }
        val b = java.nio.ByteBuffer.allocate(200); b.put("caff".toByteArray()).putInt(0x10000).put("desc".toByteArray()).putLong(32).putDouble(44100.0).put("lpcm".toByteArray()).putInt(2).putInt(2).putInt(1).putInt(1).putInt(16)
        b.put("free".toByteArray()).putLong(8).putLong(0).put("data".toByteArray()).putLong(44).putInt(0).put(pcm)
        val w = Sounds.cafToWav(b.array().copyOf(b.position()))!!
        assertEquals(84 + 8820, w.size); assertArrayEquals(pcm, w.copyOfRange(44, 84))
        System.getenv("CAF_DIR")?.let { dir -> File(dir).listFiles { f -> f.name.endsWith(".caf") }!!.forEach { val o = Sounds.cafToWav(it.readBytes())!!; println("${it.name} ${Sounds.guess(it.name)} ${o.size}") } }
    }
    @Test fun drawings() {
        view.bar = emptyList(); view.unlockShift(); shot("letters")
        view.setup(Lang.EN, Field.TEXT, false, Enter.RETURN, 0); view.unlockShift(); shot("letters-one")
        view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); view.autoShift(true); view.bar = listOf(Suggestion("I", Slot.PLAIN), Suggestion("The", Slot.PLAIN), Suggestion("I'm", Slot.PLAIN)); shot("capitals")
        view.unlockShift(); view.bar = listOf(Suggestion("teh", Slot.TYPED), Suggestion("the", Slot.FIX), Suggestion("tech", Slot.PLAIN))
        send(MotionEvent.ACTION_DOWN, at("h")); shot("press"); send(MotionEvent.ACTION_CANCEL, at("h"))
        send(MotionEvent.ACTION_DOWN, at("q")); shot("press-q"); view.look = Look(true); shot("press-q-dark"); send(MotionEvent.ACTION_CANCEL, at("q"))
        shot("dark"); view.look = Look(false)
        tap("123"); shot("numbers"); tap("#+="); shot("symbols")
        view.setup(Lang.EN, Field.TEXT, true, Enter.SEARCH, 1); shot("right-hand")
        view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); send(MotionEvent.ACTION_DOWN, at("GLOBE")); pause(500); shot("menu"); send(MotionEvent.ACTION_CANCEL, at("SPACE"))
        view.setup(Lang.EN, Field.PHONE, true, Enter.DONE, 0); shot("phone")
        view.setup(Lang.EN, Field.EMAIL, true, Enter.NEXT, 0); shot("email")
    }
    @Test fun `setup screen`() {
        val a = Robolectric.buildActivity(SetupActivity::class.java).setup().get(); val v = a.window.decorView
        v.measure(View.MeasureSpec.makeMeasureSpec(1179, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(8600, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1179, 8600)
        val b = Bitmap.createBitmap(1179, 8600, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("../previews").mkdirs(); File("../previews/setup.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun `the keyboard service starts`() {
        val s = Robolectric.buildService(TwinService::class.java).create().get()
        val v = s.onCreateInputView(); s.setInputView(v)
        for (type in listOf(InputType.TYPE_CLASS_TEXT, InputType.TYPE_CLASS_PHONE, InputType.TYPE_NULL)) s.onStartInputView(EditorInfo().apply { inputType = type }, false)
        val board = (v as android.view.ViewGroup).let { it.getChildAt(it.childCount - 1) } as BoardView
        val chat = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        s.onStartInputView(chat, false); board.openEmoji(); s.onStartInputView(chat, true); assertEquals(Layer.EMOJI, board.layer)
        s.onStartInputView(chat, false); assertEquals(Layer.LETTERS, board.layer)
        s.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("", "a link")); pause(50)
        s.onStartInputView(chat, false); assertEquals("a link", board.offer?.text); assertTrue(board.canPaste); s.onStartInputView(chat, true); assertEquals("a link", board.offer?.text)
        s.text("a"); assertNull(board.offer); s.onStartInputView(chat, false); s.paste(board.offer!!); assertNull(board.offer); s.onStartInputView(chat, false); assertNull(board.offer)
        s.onComputeInsets(android.inputmethodservice.InputMethodService.Insets())
        s.click(Click.KEY); for (l in Lang.entries) { s.language(l); s.text(l.rows[0].take(1)); pause(900); s.space(); s.delete(0); s.cursor(1, 0) }; s.language(Lang.AR); s.language(Lang.ID); s.text("x"); s.hand(1); s.text("a"); s.delete(0); s.enter(); s.cursor(2, 1); s.mic(); s.selectAll(); s.hide()
        pause(500); s.onFinishInputView(true); s.onDestroy()
    }
    /** Real glass, rendered the way a phone's graphics chip would. */
    @Test fun `glass drawings`() {
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
        val c = Robolectric.buildActivity(android.app.Activity::class.java).setup(); val a = c.get()
        val frame = android.widget.FrameLayout(a).apply { setBackgroundColor(0xFFFFFFFF.toInt()) }
        view = BoardView(a, Fake()); val o = ImeOwner(); o.attach(a.window.decorView)
        val g = Glass(a, view);
        frame.addView(g.view, android.widget.FrameLayout.LayoutParams(-1, -2)); frame.addView(view, android.widget.FrameLayout.LayoutParams(-1, -2)); a.setContentView(frame)
        fun snap(name: String) {
            pause(300)
            val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888); val at = IntArray(2); view.getLocationInWindow(at); var result = -1
            android.view.PixelCopy.request(a.window, android.graphics.Rect(at[0], at[1], at[0] + view.width, at[1] + view.height), b, { result = it }, android.os.Handler(Looper.getMainLooper())); pause(300)
            assertEquals(0, result); File("../previews").mkdirs(); File("../previews/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift(); pause(300)
        view.bar = listOf(Suggestion("teh", Slot.TYPED), Suggestion("the", Slot.FIX), Suggestion("tech", Slot.PLAIN)); snap("glass")
        send(MotionEvent.ACTION_DOWN, at("h")); snap("glass-press"); send(MotionEvent.ACTION_CANCEL, at("h"))
        send(MotionEvent.ACTION_DOWN, at("e")); pause(500); snap("glass-hold"); send(MotionEvent.ACTION_CANCEL, at("e"))
        send(MotionEvent.ACTION_DOWN, at("GLOBE")); pause(500); snap("glass-menu"); send(MotionEvent.ACTION_CANCEL, at("SPACE"))
        for (l in listOf(Lang.KO, Lang.JA, Lang.JR, Lang.ZT)) { use(l)
            when (l) { Lang.KO -> type("ㅇㅏㄴㄴㅕㅇ"); Lang.JA -> flick("にほん"); Lang.JR -> type("sakura"); else -> type("xiexie") }; snap("glass-${l.code}"); typist.settle() }
        speak(Lang.EN); edit.setText(""); view.offerWays(emptyList(), -1, false); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift(); view.bar = listOf(Suggestion("teh", Slot.TYPED), Suggestion("the", Slot.FIX), Suggestion("tech", Slot.PLAIN))
        view.look = Look(true); snap("glass-dark"); view.look = Look(false)
        // The same layout and size as the picture in Apple's guide, to lay over it.
        view.low = false; val b0 = view.bar; view.bar = emptyList(); view.setup(Lang.EN, Field.TEXT, false, Enter.RETURN, 0); view.unlockShift(); pause(300); snap("glass-apple"); view.look = Look(true); snap("glass-apple-dark"); view.look = Look(false)
        view.low = true; view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift(); view.bar = b0; pause(300)
        view.ghost = Ghost("row", 150f, 110f, 17f, false); snap("glass-ghost"); view.ghost = null
        val page = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFE1306C.toInt(), 0xFFF77737.toInt(), 0xFF405DE6.toInt()))
        frame.background = page
        for (live in listOf(true, false)) for (dark in listOf(true, false)) { g.live = live; view.look = Look(dark); snap("glass-over-${if (live) "blur" else "noblur"}-${if (dark) "dark" else "light"}") }
        g.live = false; frame.setBackgroundColor(0xFFFFFFFF.toInt())
        view.slide = true; trail("hello") { snap("glass-draw") }
        view.canPaste = true; snap("glass-paste"); view.look = Look(true); snap("glass-paste-dark"); view.look = Look(false); view.offer = clipList[1]; snap("glass-offer"); view.look = Look(true); snap("glass-offer-dark"); view.look = Look(false); view.offer = null
        menuPick("Clipboard"); snap("glass-clips"); tap("SPACE"); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); tap("EMOJI"); snap("glass-emoji")
        for ((n, i, night) in listOf(Triple("purple", 4, false), Triple("green", 8, false), Triple("pink-dark", 5, true), Triple("black", 2, true))) {
            settings.choose(Settings.COLOR, i); view.dress(settings, night); frame.setBackgroundColor(if (night) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()); view.setup(Lang.EN, Field.TEXT, true, Enter.SEND, 0); view.unlockShift(); pause(100)
            send(MotionEvent.ACTION_DOWN, at("h")); snap("glass-color-$n"); send(MotionEvent.ACTION_CANCEL, at("h"))
        }
    }
    /** Draws a word the way a finger does: corners cut, a bit off the keys. */
    private fun trail(word: String, miss: Float = 0f, random: java.util.Random = java.util.Random(4), before: () -> Unit = {}) {
        val pts = word.filter { it.isLetter() || it.category == CharCategory.NON_SPACING_MARK }.map { c ->
            at(if (view.lang == Lang.TH24) Thai24.groups.first { c in it } else c.toString())
        }.map { Triple(0, it.second + (random.nextGaussian() * miss).toFloat(), it.third + (random.nextGaussian() * miss).toFloat()) }
        val line = pts.zipWithNext().flatMap { (a, b) -> (0 until 10).map { i -> floatArrayOf(a.second + (b.second - a.second) * i / 10, a.third + (b.third - a.third) * i / 10) } } + listOf(floatArrayOf(pts.last().second, pts.last().third))
        val soft = line.indices.map { i -> val w = line.subList(maxOf(0, i - 2), minOf(line.size, i + 3)); if (i == 0 || i == line.size - 1) line[i] else floatArrayOf(w.map { it[0] }.average().toFloat(), w.map { it[1] }.average().toFloat()) }
        send(MotionEvent.ACTION_DOWN, Triple(0, soft[0][0], soft[0][1])); soft.drop(1).forEach { send(MotionEvent.ACTION_MOVE, Triple(0, it[0], it[1])) }
        before(); send(MotionEvent.ACTION_UP, Triple(0, soft.last()[0], soft.last()[1])); pause(50)
    }
    @Test fun `drawing words`() {
        view.slide = true
        trail("hello"); assertEquals("Hello", got); trail("world"); assertEquals("Hello world", got)
        tap("DELETE"); assertEquals("Hello ", got); trail("there"); tap("SPACE"); tap("a"); assertEquals("Hello there a", got)
        val words = "the and you that have with this from what about would there which people because think good morning happy where should today really going want need know time make please thanks friend phone keyboard tomorrow school".split(' ')
        val r = java.util.Random(7); var first = 0; var any = 0; val missed = ArrayList<String>(); val t = System.nanoTime()
        for (w in words) { edit.setText("x "); edit.setSelection(2); after(); trail(w, 5f, r); val g = got.drop(2).lowercase(); if (g == w) first++ else missed += "$w->$g"; if (view.bar.any { it.text.lowercase() == w }) any++ }
        println("drawn: $first right, $any in the bar, of ${words.size}; $missed; ms each ${(System.nanoTime() - t) / 1e6 / words.size}")
        assertTrue(first >= words.size * .8 && any >= words.size * .9)
        tap("GLOBE"); edit.setText(""); after(); trail("مرحبا"); assertEquals("مرحبا", got)
    }
    @Test fun `clipboard page`() {
        menuPick("Clipboard"); assertEquals(Layer.CLIPS, view.layer)
        fun touch(x: Float, y: Float) { send(MotionEvent.ACTION_DOWN, Triple(0, x, y)); send(MotionEvent.ACTION_UP, Triple(0, x, y)); pause(50) }
        touch(393f - 76, 44f + 48 * 1.5f); assertTrue(clipList[1].pinned); touch(393f - 34, 44f + 48 * 2.5f); assertEquals(2, clipList.size)
        touch(100f, 60f); assertEquals("See you at 7 by the old gate", got); assertEquals(Layer.LETTERS, view.layer)
        val s = ClipStore(view.context, settings); val c = view.context.getSystemService(android.content.ClipboardManager::class.java)
        c.setPrimaryClip(android.content.ClipData.newPlainText("", "copied")); pause(50); s.look(); assertEquals("copied", s.list().first { !it.pinned }.text); assertEquals("copied", s.fresh?.text); s.used(); assertNull(s.fresh)
        c.setPrimaryClip(android.content.ClipData.newPlainText("", "secret").apply { description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) } }); pause(50); s.look()
        assertTrue(s.list().none { it.text == "secret" }); assertNull(s.fresh); s.close()
    }
    @Test fun `paste offer`() {
        fun press(ms: Long) { send(MotionEvent.ACTION_DOWN, Triple(0, 60f, 20f)); pause(ms); send(MotionEvent.ACTION_UP, Triple(0, 60f, 20f)); pause(50) }
        view.offer = clipList[1]; press(40); assertEquals(clipList[1].text, got)
        edit.setText(""); view.offer = clipList[1]; press(600); assertEquals("", got); assertEquals(Layer.CLIPS, view.layer)
        view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); view.offer = null; view.canPaste = true
        fun end(ms: Long) { send(MotionEvent.ACTION_DOWN, Triple(0, 375f, 20f)); pause(ms); send(MotionEvent.ACTION_UP, Triple(0, 375f, 20f)); pause(50) }
        end(40); assertEquals("last", got); end(600); assertEquals("last", got); assertEquals(Layer.CLIPS, view.layer)
    }
    /** The real service, told by the phone that the bar is there, and then that an app hid it. */
    @Test fun `hidden navigation bar`() {
        val s = Robolectric.buildService(TwinService::class.java).create().get(); val v = s.onCreateInputView() as android.view.ViewGroup; val b = v.getChildAt(v.childCount - 1) as BoardView
        fun tell(mode: Int, bar: Int): Float {
            android.provider.Settings.Secure.putInt(s.contentResolver, "navigation_mode", mode); val i = android.graphics.Insets.of(0, 0, 0, bar)
            v.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setInsets(android.view.WindowInsets.Type.navigationBars(), i).setInsets(android.view.WindowInsets.Type.tappableElement(), i).build()); return b.navigation
        }
        assertEquals(48f, tell(0, 144), 0f); assertEquals(0f, tell(0, 0), 0f); assertEquals(48f, tell(0, 144), 0f); assertEquals(48f, tell(2, 0), 0f); s.onDestroy()
    }
    @Test fun `room for system buttons`() {
        assertEquals(0f, roomBelow(36, 48f, false, 0f, 24f), 0f)   // Hidden, gesture line only.
        assertEquals(48f, roomBelow(36, 48f, false, 48f, 48f), 0f) // Hidden, but there are real navigation buttons.
        assertEquals(48f, roomBelow(36, 48f, true, 0f, 24f), 0f)   // The phone kept them.
        assertEquals(48f, roomBelow(36, 0f, true, 0f, 15f), 0f)    // The phone says nothing.
        assertEquals(48f, roomBelow(33, 0f, true, 0f, 24f), 0f)
        assertEquals(48f, roomBelow(36, 0f, true, 48f, 48f, true), 0f) // Three buttons.
        for (sdk in listOf(30, 33, 36)) assertEquals(0f, roomBelow(sdk, 0f, true, 0f, 0f, true), 0f) // Three buttons, hidden by the app.
        settings.choose(Settings.HEIGHT, 4); view.dress(settings, true); field(InputType.TYPE_CLASS_TEXT); view.navigation = 48f; layout(); shot("bar-shown"); val high = view.heightPt
        view.navigation = 0f; layout(); shot("bar-hidden"); println("bar hidden: $high to ${view.heightPt}"); assertTrue(high - view.heightPt > 25); settings.choose(Settings.HEIGHT, 1); view.dress(settings, false)
        for (room in listOf(0f, 24f, 48f)) for (type in listOf(InputType.TYPE_CLASS_TEXT, InputType.TYPE_CLASS_PHONE)) {
            field(type); view.navigation = room; assertEquals(852 * .38f, view.heightPt - BoardView.HEAD, 1f)
            println("room $room: keys ${view.board.m.keyH} high")
        }
    }
    /** Runs Android's real window code with blur allowed, as on a phone that has it. */
    @Test fun `the blur behind turns on and stays under the panel`() {
        val listeners = Class.forName("android.view.CrossWindowBlurListeners")
        org.robolectric.util.ReflectionHelpers.setStaticField(listeners, "CROSS_WINDOW_BLUR_SUPPORTED", true)
        val one = org.robolectric.util.ReflectionHelpers.callStaticMethod<Any>(listeners, "getInstance")
        fun allow(yes: Boolean) { org.robolectric.util.ReflectionHelpers.setField(one, "mCrossWindowBlurEnabled", yes); org.robolectric.util.ReflectionHelpers.setField(one, "mInternalListenerAttached", true) }
        allow(true)
        val dialog = android.app.Dialog(view.context, android.R.style.Theme_DeviceDefault_InputMethod); dialog.setContentView(View(view.context)); dialog.show(); pause(50)
        var live = false; var top = 390
        val blur = BehindBlur(dialog.window!!, { top }) { live = it }
        blur.on = true; blur.check(); assertFalse(live) // Not yet: Android answers later. The old code gave up here.
        pause(50); blur.check()
        assertTrue(live)
        fun box() = blur.layers()!!.let { it.setBounds(0, 0, 1179, 1400); top++; blur.check(); it.getDrawable(0).bounds }
        val b = box(); assertEquals(top, b.top); assertTrue(b.bottom > 1400); assertEquals("BackgroundBlurDrawable", blur.layers()!!.getDrawable(0).javaClass.simpleName)
        allow(false); blur.check(); assertFalse(live); allow(true)
        blur.on = false; pause(50); blur.check(); assertFalse(live); assertNull(blur.layers())
        allow(true) // Android lets go of its listener when the last one leaves, and the simulator then answers "no".
        blur.on = true; pause(50); blur.check(); assertTrue(live); assertNotNull(blur.layers()); dialog.dismiss()
    }
    @Test fun `grey endings`() {
        fun rest(t: String): String? { edit.setText(t); edit.setSelection(t.length); after(); return typist.spot()?.let { typist.ending(it, view.bar) } }
        println("endings: " + "the can goo hel help tomor Tomor work instea beaut Wednes thi teh becau restaur you wan there want schoo birthd".split(' ').map { it to rest(it) })
        assertEquals("row", rest("tomor")); assertEquals("row", rest("Tomor")); assertEquals("se", rest("becau")); assertEquals("l", rest("schoo")); assertNull(rest("hel"))
        for (w in listOf("the", "can", "work", "you", "there", "want", "help", "to", "teh", "this", "and", "for", "ok", "some", "any")) assertNull(w, rest(w))
        edit.setText("see you tomor"); edit.setSelection(13); after(); assertFalse(typist.accept("tomo", "rrow")); assertTrue(typist.accept("tomor", "row")); after(); assertEquals("see you tomorrow ", got)
        tap("DELETE"); assertEquals("see you tomor", got); assertNull(typist.ending(typist.spot()!!, view.bar))
    }
    @Test fun `grey endings sit at the cursor`() {
        fun info(x: Float, top: Float, at: Int = 5) = android.view.inputmethod.CursorAnchorInfo.Builder().setSelectionRange(at, at).setMatrix(android.graphics.Matrix().apply { setTranslate(100f, 1500f) })
            .setInsertionMarkerLocation(x, top, top + 45, top + 56, android.view.inputmethod.CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION).build()
        fun put(i: android.view.inputmethod.CursorAnchorInfo, t: String = "tomor", r: String = "row") = Ghost.place(i, 5, t, r, 0, 1400, 1179, 390, 3f)
        val g = put(info(200f, 100f))!!; assertEquals(100f, g.x, .1f); assertEquals((1500f + 145 - 1400) / 3, g.base, .1f); assertEquals(16f, g.size, .6f)
        assertNull(put(info(200f, 100f, 4))) // The app has not caught up.
        assertNull(put(info(200f, 300f)))    // Would be under the keys.
        assertNull(put(info(200f, -200f)))   // Too far up.
        assertNull(put(info(860f, 100f)))    // No room left.
        assertTrue(put(info(600f, 100f), "مرح", "با")!!.text.startsWith("\u200d")); view.ghost = g; assertTrue(view.ghostShown); tap("EMOJI"); assertFalse(view.ghostShown)
    }
    /** Compose and Chrome give the bottom of the cursor as its baseline. The numbers are from a picture of the Claude app. */
    @Test fun `grey endings in apps that do not tell the baseline`() {
        val w = android.graphics.Paint().apply { textSize = 48f }
        fun info(t: String, top: Float = 4f, high: Float = 67f) = android.view.inputmethod.CursorAnchorInfo.Builder().setSelectionRange(t.length, t.length).setMatrix(android.graphics.Matrix())
            .setInsertionMarkerLocation(40 + w.measureText(t), top, top + high, top + high, android.view.inputmethod.CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION).build()
        fun put(t: String, g: Gauge?, high: Float = 67f) = Ghost.place(info(t, high = high), t.length, t.substringAfterLast(' '), "s", 0, 0, 1179, 390, 3f, g)!!
        val g = Gauge(); for (t in listOf("fix", "fix ", "fix t", "fix th", "fix thi")) g.add(info(t))
        put("fix thi", g).let { assertEquals(16f, it.size, .4f); assertEquals(54.5f / 3, it.base, .5f) }
        put("fix thi", null).let { assertEquals(16f, it.size, .1f); assertEquals(54.5f / 3, it.base, .5f) } // Nothing seen yet.
        // Chrome: a cursor as high as the letters' own line.
        put("fix thi", g, 56.3f).let { assertEquals(16f, it.size, .4f); assertEquals((4 + .928f * 48) / 3, it.base, .5f) }
        // Big text in a big line.
        w.textSize = 72f; g.clear(); for (t in listOf("t", "th", "thi")) g.add(info(t, high = 100f)); assertEquals(24f, put("thi", g, 100f).size, .5f)
        // On a new line, and after deleting, older places do not count.
        g.clear(); g.add(info("t", top = 4f)); g.add(info("th", top = 90f)); assertNull(g.size(info("th", top = 90f), "th"))
        g.add(info("t", top = 90f)); assertNull(g.size(info("th"), "th"))
    }
    /** The real service with a real text field: type, see the grey ending, press space. */
    @Test fun `space takes the grey ending`() {
        val s = Robolectric.buildService(TwinService::class.java).create().get(); val v = s.onCreateInputView(); s.setInputView(v)
        val board = (v as android.view.ViewGroup).let { it.getChildAt(it.childCount - 1) } as BoardView
        edit.setText(""); val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        val asked = ArrayList<Int>()
        val c = object : android.view.inputmethod.InputConnectionWrapper(edit.onCreateInputConnection(EditorInfo())!!, true) {
            override fun requestCursorUpdates(mode: Int, filter: Int): Boolean { asked += filter; return true }
        }
        org.robolectric.util.ReflectionHelpers.setField(s, "mStartedInputConnection", c)
        s.onStartInputView(info, false); assertTrue(asked.single() != 0)
        for (i in 0 until 100) { pause(50); Thread.sleep(30); if (board.bar.isNotEmpty()) break }
        view = board; board.measure(View.MeasureSpec.makeMeasureSpec(1179, View.MeasureSpec.EXACTLY), 0); board.layout(0, 0, board.measuredWidth, board.measuredHeight)
        fun told() { // What the app would report.
            val n = edit.selectionStart; s.onUpdateSelection(0, 0, n, n, -1, -1)
            s.onUpdateCursorAnchorInfo(android.view.inputmethod.CursorAnchorInfo.Builder().setSelectionRange(n, n).setMatrix(android.graphics.Matrix()).setInsertionMarkerLocation(60f + n * 25, 200f, 245f, 256f, android.view.inputmethod.CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION).build())
            for (i in 0 until 12) { pause(20); Thread.sleep(25) }
        }
        fun press(w: String) { tap(w); told() }
        "tomor".forEach { press(it.toString()) }
        assertEquals("row", board.ghost?.text); assertTrue(board.ghostShown); assertEquals("tomor", got) // Nothing extra in the app's text.
        press("SPACE"); assertEquals("tomorrow ", got); assertNull(board.ghost)
        "the".forEach { press(it.toString()) }; assertNull(board.ghost); press("SPACE"); assertEquals("tomorrow the ", got)
        "tomor".forEach { press(it.toString()) }; assertNotNull(board.ghost); tap("a"); assertNull(board.ghost) // Gone at once with the next letter.
    }
    @Test fun `holding delete is quick`() {
        edit.setText("one two three four five six seven eight nine ten eleven twelve thirteen fourteen"); edit.setSelection(edit.length()); after(); clicks.clear()
        val all = edit.length(); fun gone() = all - edit.length()
        send(MotionEvent.ACTION_DOWN, at("DELETE")); pause(250); assertEquals(1, gone())
        pause(750); println("held 1 s: ${gone()} letters, ${clicks.size} clicks"); assertTrue(gone() in 13..20); assertEquals(gone(), clicks.size)
        pause(1000); println("held 2 s: ${gone()} letters, ${clicks.size} clicks"); assertTrue(gone() > 45)
        send(MotionEvent.ACTION_UP, at("DELETE")); val left = got; pause(500); assertEquals(left, got)
    }

    private fun menuPick(name: String) {
        send(MotionEvent.ACTION_DOWN, at("GLOBE")); pause(500); val b = view.menuBox()!!
        val i = listOf("Keyboard Settings…", "English", "العربية", "Emoji", "Clipboard", "Other Keyboards…").indexOf(name)
        assertTrue(b.top >= -BoardView.HEAD)
        for (a in listOf(MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) send(a, Triple(0, 100f, b.top + 10 + (i + .5f) * (b.height() - 72) / 6)); pause(50)
    }

    @Test fun `each key has its own sound`() {
        clicks.clear(); tap("h"); tap("SPACE"); tap("RETURN"); tap("DELETE"); tap("SHIFT")
        assertEquals(listOf(Click.KEY, Click.SPACE, Click.RETURN, Click.DELETE, Click.MODIFIER), clicks)
        val c = view.context; File(c.filesDir, "sounds").mkdirs(); File(c.filesDir, "sounds/modifier.wav").writeBytes(byteArrayOf(1)) // From before 1.5.
        Sounds.use(c, settings, Sounds.Companion.Picked("My click.mp3", "mp3", byteArrayOf(2)), listOf(Click.KEY, Click.RETURN))
        fun sound(k: Click) = Sounds.own(c, k)?.readBytes()?.single()?.toInt()
        assertEquals(listOf(2, 1, 2, null, 1), Click.entries.map { sound(it) }); assertEquals("My click.mp3", Sounds.name(c, settings, Click.RETURN))
        Sounds.reset(c, settings, listOf(Click.MODIFIER)); assertEquals(listOf(2, 1, 2, null, null), Click.entries.map { sound(it) })
        Sounds.reset(c, settings); assertTrue(Click.entries.all { sound(it) == null })
        assertEquals(setOf(Click.SPACE, Click.RETURN, Click.MODIFIER), Sounds.guess("key_press_modifier.caf")); assertEquals(setOf(Click.KEY), Sounds.guess("key_press_click.caf"))
    }
}
