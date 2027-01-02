package im.voai.twinkeys

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionSupport
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.KeyEvent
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
    private var others = 0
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
        override fun edit(what: Tool) { typist.edit(what); after() }
        override fun settings() { opened++ }
        override fun otherKeyboards() { others++ }
        override fun recentEmoji() = settings.recent
        override fun drawn(line: List<FloatArray>, keys: Map<Char, FloatArray>, key: Float) { typist.draw(line, keys, key, view.shift); after() }
        override fun deleted() { after() }
        override fun clips() = clipList.toList()
        override fun paste(c: Clip) { typist.emoji(c.text); after() }
        override fun pasteLast() { typist.emoji("last"); after() }
        override fun pin(c: Clip) { c.pinned = !c.pinned }
        override fun dropClip(c: Clip?) { if (c == null) clipList.removeAll { !it.pinned } else clipList.remove(c) }
        override fun size(share: Float, left: Float, right: Float) { settings.resize(share, left, right); again() }
        override fun standardSize() { settings.unsize(); again() }
        override fun resized() { if (::view.isInitialized) layout() }
    }
    private fun again() { view.dress(settings, view.look.dark); view.setup(view.lang, view.field, view.globe, view.enter, view.hand); view.unlockShift() }
    private fun speak(l: Lang) { typist.settle(); typist.forget(); typist.lang = l; if (l.converts) typist.engine = engine(l) else typist.words = words(l); if (l == Lang.TH24) typist.words = words(Lang.TH) }
    private fun after() { if (typist.lang.converts) { view.autoShift(false); view.bar = emptyList(); view.offerWays(typist.ways().also { typist.remember(typist.raw, it) }.map { it.text }, typist.at, typist.raw.isNotEmpty()); return }; view.autoShift(typist.capital()); view.bar = typist.spot()?.let { s -> typist.suggest(s).also { typist.remember(s, it) } } ?: emptyList() }

    companion object {
        private const val STRICT = true
        private val assets = File("src/main/assets")
        val en by lazy { Words(File(assets, "en.txt").inputStream(), Lang.EN) }
        private val lists = HashMap<Lang, Words>()
        private val ja by lazy { Japanese(File(assets, "ja.bin").readBytes()) }; private val zh by lazy { Chinese(File(assets, "zh.bin").readBytes()) }; private val zb by lazy { Zhuyin(File(assets, "zh-bopo.bin").readBytes()) }; private val zt by lazy { Chinese(File(assets, "zh-hant.bin").readBytes()) }
        fun engine(l: Lang): Engine = if (l == Lang.TH24) Thai24(words(Lang.TH)!!) else if (l.japanese) ja else if (l == Lang.ZB) zb else if (l == Lang.ZT) zt else zh
        /** The lists to download are not in git. Without them, their languages are tested as if they had none. */
        fun words(l: Lang): Words? = if (l == Lang.EN) en else lists[l] ?: (File(assets, l.file).takeIf { it.exists() }?.inputStream() ?: File("../packs/${l.code}.gz").takeIf { it.exists() }?.let { java.util.zip.GZIPInputStream(it.inputStream()) })?.let { i ->
            if (lists.size > 4) lists.clear(); Words(i, l).also { lists[l] = it } }
    }

    @Before fun start() {
        val a = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        settings = Settings(a); settings.set(Settings.MORE, false); edit = EditText(a); a.setContentView(edit); edit.requestFocus()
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
            if (!l.converts && l.way != Way.TELEX) { for (c in all) { view.unlockShift(); tap(c.toString()) }; assertEquals(l.name, if (l.way == Way.HANGUL) Hangul.join(all) else all, got) }
            val keys = view.board.keys; val right = 393f - view.board.m.side
            for (k in keys.filter { !it.strip }) { assertTrue("$l ${k.text} too narrow: ${k.w}", k.w > 21.5f); assertTrue("$l ${k.text} outside", k.x >= 0 && k.x + k.w <= right + .5f) }
            for (row in -1..3) keys.filter { it.row == row && !it.strip }.sortedBy { it.x }.zipWithNext { a, b -> assertTrue("$l ${a.text} ${b.text} overlap", a.x + a.w < b.x) }
            if (l.converts) { after(); shot("lang-${l.code}"); continue }
            val w = words(l); if (w != null) for (i in 1 until w.size) assertTrue("$l not sorted at ${w.key(i)}", w.key(i - 1) < w.key(i))
            view.bar = typist.suggest(Typist.Spot("", "", false)); shot("lang-${l.code}")
        }
    }
    /** All that can be typed in [l] by tapping, with shift, and by holding. */
    private fun reach(l: Lang): Set<Char> {
        val keys = (l.rows + l.top).joinToString("").map { it.toString() }; val all = HashSet<Char>()
        for (k in keys + keys.map { l.up(it) }) { all += k[0]; Layouts.more(k, Field.TEXT, l).forEach { all += it.toList() } }
        for (layer in listOf(Layer.NUMBERS, Layer.SYMBOLS)) Layouts.build(layer, l, Field.TEXT, true, Metrics(393f, false)).keys.filter { it.kind == Kind.CHAR }.forEach { all += it.text[0]; Layouts.more(it.text, Field.TEXT, l).forEach { all += it.toList() } }
        return all
    }
    private fun keys(w: String) { for (c in w) { if (c == ' ') { tap("SPACE"); pause(1000); continue }
        val k = view.board.keys.firstOrNull { it.kind == Kind.CHAR && it.text == c.toString() }
        if (k != null) tap(k.text) else { tap("SHIFT"); val t = view.board.keys.first { it.kind == Kind.CHAR && view.lang.up(it.text) == c.toString() }; tap(t.text); pause(400) } } }
    @Test fun `telex`() {
        val r = "tieengs=tiếng vieetj=việt nguowif=người dduwowcj=được khoong=không toans=toán toanf=toàn hoaf=hòa quas=quá quyeenf=quyền gif=gì giuwx=giữ muaf=mùa muwa=mưa muaw=mưa thuys=thúy nhw=như ddi=đi dd=đ ddd=dd aaa=aa ass=as tooi=tôi chaof=chào camr=cảm own=ơn nghieeng=nghiêng nghiengs=nghiéng Ddaf=Đà DDAF=ĐÀ hoawcj=hoặc quoocs=quốc khuyeen=khuyên uw=ư ow=ơ aw=ă aww=aw uww=uw www=www chuaws=chứa truongwf=trường toos=tố tots=tót lafm=làm ngayf=ngày"
        val bad = r.split(' ').map { it.split('=') }.map { (k, w) -> Triple(k, w, k.fold("") { a, c -> Telex.add(a, c) }) }.filter { it.second != it.third }; assertTrue(bad.toString(), bad.isEmpty())
        use(Lang.VI); keys("tieengs vieetj"); assertEquals("tiếng việt", got.lowercase()); tap("DELETE"); tap("DELETE"); assertEquals("tiếng vi", got.lowercase()); keys("eetj "); assertEquals("tiếng việt ", got.lowercase())
        // Tapping into a word takes it up again.
        edit.setText("toi"); edit.setSelection(3); typist.settle(); keys("o"); assertEquals("tôi", got)
    }
    @Test fun `words in many scripts`() {
        val r = mapOf(Lang.HI to "नमस्ते", Lang.BN to "ধন্যবাদ", Lang.TA to "நன்றி", Lang.TE to "ధన్యవాదాలు", Lang.ML to "നന്ദി", Lang.TH to "ขอบคุณ", Lang.EL to "καλημερα", Lang.HE to "שלום", Lang.FA to "ممنون", Lang.UR to "شکریہ", Lang.UK to "дякую", Lang.HY to "բարև", Lang.KA to "გამარჯობა", Lang.KK to "рақмет", Lang.KM to "អរគុណ", Lang.LO to "ຂອບໃຈ", Lang.SI to "ස්තුති", Lang.GU to "આભાર", Lang.PA to "ਧੰਨਵਾਦ", Lang.KN to "ಧನ್ಯವಾದ", Lang.OR to "ଧନ୍ୟବାଦ", Lang.SR to "хвала", Lang.BG to "благодаря")
        val bad = ArrayList<String>()
        for ((l, w) in r) { use(l); runCatching { keys(w) }.onFailure { bad += "$l $it" }; if (got.lowercase() != w) bad += "$l $got not $w"
            val bar = view.bar.map { it.text }; say("$l $w: $bar"); shot("word-${l.code}"); if (words(l) != null && bar.isEmpty()) bad += "$l no suggestions"
            val half = w.take(w.length - 2); edit.setText(half); edit.setSelection(half.length); typist.settle(); after(); say("   $half: ${view.bar.map { it.text }}")
            if (words(l) != null && view.bar.isEmpty()) bad += "$l nothing for $half"
            // Delete takes one sign at a time.
            if (l.alts.isNotEmpty()) { tap("DELETE"); if (got.length != half.length - 1) bad += "$l deletes ${half.length - got.length}" } }
        // Thai has no spaces: only the last word is replaced.
        use(Lang.TH); edit.setText("ฉันรักเธ"); edit.setSelection(edit.length()); after(); say("th ${typist.spot()?.typed}: ${view.bar.map { it.text }}")
        // No capitals: a new sentence must not start on the other page.
        use(Lang.HI); assertEquals(Shift.OFF, view.shift); tap("क"); tap("SPACE"); tap("SPACE"); assertEquals("क। ", got)
        use(Lang.EL); keys("και"); assertEquals("Και", got)
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
    @Test fun `no language misses a letter`() {
        val bad = ArrayList<String>()
        assertEquals(Lang.entries.size, Lang.entries.map { it.title }.toSet().size); assertEquals(Lang.entries.size, Lang.entries.map { it.code }.toSet().size)
        for (l in Lang.entries.filter { it.way == Way.WORDS }) {
            val rows = listOfNotNull(l.top.takeIf { it.isNotEmpty() }) + l.rows; val base = rows.joinToString("")
            if (base.toSet().size != base.length) bad += "$l twice: ${base.groupBy { it }.filter { it.value.size > 1 }.keys}"
            if (l.alts.isNotEmpty() && l.alts.map { it.length } != rows.map { it.length }) bad += "$l shift ${l.alts.map { it.length }} not ${rows.map { it.length }}"
            val can = reach(l)
            // What Unicode says this language is written with.
            val want = android.icu.util.ULocale.forLanguageTag(l.code).let { u -> runCatching { android.icu.util.LocaleData::class.java.getMethod("getExemplarSet", android.icu.util.ULocale::class.java, Int::class.java).invoke(null, u, 0) as android.icu.text.UnicodeSet }.onFailure { println("$l $it") }.getOrNull() }
            val own = want?.flatMap { it.toList() }?.toSet() ?: emptySet(); // Marks that are never typed by themselves, and another form of the apostrophe.
            val no = (own - can - "\u0301\u0304\u02bc\u09fa\u0cd5\u0cd6\u0c55\u0c56\u0e4e".toSet()).filter { l.cased || l.up(it.toString()) == it.toString() }
            if (no.isNotEmpty()) bad += "$l cannot type ${no.joinToString(" ") { "$it(${"%04x".format(it.code)})" }}"
            val w = words(l) ?: continue; var lost = 0
            val miss = HashMap<Char, String>(); (0 until w.size).sortedByDescending { w.weight(it) }.take(4000).forEach { i -> val n = w.key(i).filter { it !in can }; if (n.isNotEmpty()) { lost++; n.forEach { miss.putIfAbsent(it, w.key(i)) } } }
            if (lost > 0) bad += "$l $lost words: ${miss.entries.joinToString { "${it.key}(${"%04x".format(it.key.code)}) ${it.value}" }}"
        }
        File("../build/reach.txt").writeText(bad.joinToString("\n")); assertTrue(bad.size.toString(), bad.isEmpty())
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
            val g = Swipe.guess(words(l)!!, line, keys.associate { it.text[0] to floatArrayOf(it.cx, it.cy) }, keys[1].cx - keys[0].cx, 4); assertTrue("$l $w $g", w in g.take(2).map { l.down(it) })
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
        assertEquals((Lang.TH.top + Lang.TH.rows.joinToString("")).let { it + Lang.TH.up(it) }.toSet(), keys.joinToString("") { it.text }.toSet())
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
    @Test fun `zhuyin conversion`() {
        val good = listOf("ㄋㄧˇㄏㄠˇ" to "你好", "ㄋㄧㄏㄠ" to "你好", "ㄋㄏ" to "你好", "ㄊㄞˊㄨㄢ" to "台灣", "ㄌㄜˋㄙㄜˋ" to "垃圾", "ㄨㄛˇㄇㄣ˙" to "我們", "ㄨㄛㄇㄣ" to "我們", "ㄒㄧㄝˋㄒㄧㄝ˙" to "謝謝", "ㄒㄧㄝㄒㄧㄝ" to "謝謝",
            "ㄐㄧㄣㄊㄧㄢㄊㄧㄢㄑㄧˋㄏㄣˇㄏㄠˇ" to "今天天氣很好", "ㄨㄛˇㄒㄧㄤˇㄔㄈㄢˋ" to "我想吃飯", "ㄨㄛˇㄞˋㄋㄧˇ" to "我愛你", "ㄊㄡˊㄈㄚˇ" to "頭髮", "ㄈㄚㄒㄧㄢˋ" to "發現", "ㄕˊㄏㄡˋ" to "時候", "ㄊㄞˊㄅㄟˇ" to "台北", "ㄓㄨㄥㄨㄣˊ" to "中文",
            "ㄇㄧㄥˊㄊㄧㄢㄐㄧㄢˋ" to "明天見", "ㄉㄨㄟˋㄅㄨˋㄑㄧˇ" to "對不起", "ㄕㄜˊㄇㄜ˙" to "什麼", "ㄉㄜ˙" to "的", "ㄕˋ" to "是", "ㄉㄧㄢˋㄋㄠˇ" to "電腦", "ㄓㄨˋㄧㄣ" to "注音", "ㄎㄚㄈㄟ" to "咖啡", "ㄅㄧㄢˋㄉㄤ" to "便當")
        var ms = 0.0; val miss = good.mapNotNull { (a, b) -> val t = System.nanoTime(); val f = find(Lang.ZB, a); ms = maxOf(ms, (System.nanoTime() - t) / 1e6); if (f.firstOrNull() == b) null else "$a: ${f.take(6)}${if (b in f) "" else " MISSING $b"}" }
        say("zhuyin: ${good.size - miss.size} of ${good.size}, slowest $ms ms; $miss"); assertTrue(miss.toString(), miss.size <= 2 && miss.none { "MISSING" in it })
        // A tone that was typed is kept to, and both ways to write Taiwan are there.
        assertFalse("好" in find(Lang.ZB, "ㄏㄠˊ")); assertTrue("臺灣" in find(Lang.ZB, "ㄊㄞˊㄨㄢ").take(4)); assertTrue(find(Lang.ZB, "ㄒㄧㄢ").containsAll(listOf("先", "西安")))

        use(Lang.ZB); shot("zhuyin"); assertFalse(view.board.keys.any { it.kind == Kind.SHIFT }); assertEquals(41, view.board.keys.count { it.kind == Kind.CHAR })
        type("ㄋㄧˇㄏㄠˋ"); tap("ˇ"); assertEquals("ㄋㄧˇㄏㄠˇ", got); shot("zhuyin-typed"); tap("SPACE"); assertEquals("你好", got); assertFalse(view.composing)
        type("ㄊㄞˊㄨㄢ"); tap("DELETE"); assertEquals("你好ㄊㄞˊㄨ", got); type("ㄢ"); choose("台"); assertEquals("你好台ㄨㄢ", got); choose("灣"); assertEquals("你好台灣", got)
        tap("123"); shot("zhuyin-123"); tap("，"); tap("注音"); type("ㄅ"); tap("RETURN"); assertEquals("你好台灣，ㄅ", got)
        edit.setText(""); use(Lang.ZB); tap("ˊ"); assertEquals("ˊ", got); view.dress(settings, true); type("ㄨㄛˇ"); shot("zhuyin-dark")
    }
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
        settings.plain(); for ((i, s) in Settings.SHARES.withIndex()) { wear(Settings.HEIGHT to i); assertEquals(852 * s, view.heightPt - BoardView.HEAD, 1.5f); assertTrue(view.board.m.keyH > 32) }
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
            val k = Layouts.build(l, lang, Field.EMAIL, true, Metrics(393f, false), signs = 1).keys.filter { it.row == r && !it.strip }.sortedBy { it.x }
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
        fun tool(t: Tool, up: Boolean = true) { val p = Triple(0, view.leftPt + (t.ordinal + .5f) * view.board.m.width / Tool.BAR.size, view.board.m.bar / 2); send(MotionEvent.ACTION_DOWN, p); if (up) send(MotionEvent.ACTION_UP, p) }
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
        assertEquals(listOf(Lang.ID, Lang.TL, Lang.AR), Lang.of(listOf("in", "fil", "xx", "ar", "id")))
        assertEquals(listOf(Lang.KO, Lang.JA, Lang.ZB, Lang.ZT, Lang.ZH), Lang.of(listOf("ko", "ja", "zh-Hant-TW", "zh-HK", "zh-Hans-CN")))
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
    private fun screen(v: View, name: String, tall: Int = 3600) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1179, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tall, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1179, tall)
        val b = Bitmap.createBitmap(1179, tall, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File("../previews").mkdirs(); File("../previews/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun all(v: View): List<View> = listOf(v) + ((v as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun texts(v: View) = all(v).filterIsInstance<android.widget.TextView>().map { it.text.toString() }
    @Test fun `setup screen`() {
        for (p in listOf("", "look", "size", "keys", "under", "advanced", "typing", "sounds", "clipboard", "privacy", "tips")) {
            val a = Robolectric.buildActivity(SetupActivity::class.java, android.content.Intent().putExtra("page", p.ifEmpty { null })).setup().get(); screen(a.window.decorView, "setup" + if (p.isEmpty()) "" else "-$p")
            // Every row of the home page opens something.
            if (p.isEmpty()) for (t in listOf("Keyboard Style", "Advanced", "Icons Below Space", "Languages", "Look", "Size", "Keys", "Typing", "Sounds and Vibration", "Clipboard", "Tips", "Privacy")) {
                var v: View = all(a.window.decorView).first { (it as? android.widget.TextView)?.text == t }; while (!v.hasOnClickListeners()) v = v.parent as View
                v.performClick(); assertNotNull(t, shadowOf(a).nextStartedActivity)
            }
        }
    }
    @Test fun `finding settings`() {
        val c = Robolectric.buildActivity(SetupActivity::class.java).setup(); val a = c.get(); val v = a.window.decorView; val box = v.findViewWithTag<EditText>("search")
        fun seen() = all(v).filterIsInstance<android.widget.TextView>().filter { it.isShown && it !is EditText }.map { it.text.toString() }
        fun find(q: String): List<String> { box.setText(q); return seen() }
        fun press(t: String) { var r: View = all(v).first { it.isShown && (it as? android.widget.TextView)?.text == t }; while (!r.hasOnClickListeners()) r = r.parent as View; r.performClick() }
        for ((q, t) in listOf("globe" to "Language Button", "vibrat" to "Haptic", "autocorrect" to "Auto-Correction", "auto correction" to "Auto-Correction", "dark" to "Appearance", "gboard" to "Keyboard Style", "swipe" to "Slide to Type", "MIC" to "Microphone Button", "delete speed" to "Delete Speed", "undo" to "Undo", "one week" to "Nothing called “one week”", "1 week" to "Keep Copied Text", "license" to "Licenses", "arab" to "Arabic", "reset" to "Reset All Settings", "return" to "Return (Enter)", "number row" to "Number Row", "numbers" to "Number Row", "zzz" to "Nothing called “zzz”"))
            assertTrue("$q: ${find(q)}", t in find(q))
        assertFalse("TRY IT" in find("number")); screen(v, "setup-search", 2400)
        // A switch works right in the results, and stays there.
        press("Number Row"); assertTrue(settings.on(Settings.DIGITS)); assertEquals("number", box.text.toString()); find("numbe"); press("Number Row"); assertFalse(settings.on(Settings.DIGITS))
        find("hold time"); press("Hold Time"); assertEquals("hold", shadowOf(a).nextStartedActivity.getStringExtra("choice"))
        // Back from choosing, the search is as it was, with the new answer.
        settings.choose(Settings.HOLD, 2); c.pause().resume(); assertEquals("hold time", box.text.toString()); assertTrue("${seen()}", "Long  ›" in seen())
        find("arab"); press("Arabic"); assertEquals("Arabic", shadowOf(a).nextStartedActivity.getStringExtra("search"))
        find("remove all"); settings.under = listOf(Tool.COPY); press("Remove All"); assertEquals(emptyList<Tool>(), settings.under); assertTrue("Remove All" in seen())
        press("✕"); assertTrue("TRY IT" in seen() && "Keyboard Style" in seen()); assertFalse("Remove All" in seen())
        // Everything on every page is found by its own name.
        for (p in listOf("look", "size", "keys", "under", "advanced", "typing", "sounds", "clipboard", "privacy", "tips")) {
            val w = Robolectric.buildActivity(SetupActivity::class.java, android.content.Intent().putExtra("page", p)).setup().get().window.decorView
            val names = all(w).filter { it.tag == "about" }.map { ((it.parent as android.view.ViewGroup).getChildAt(0) as android.widget.TextView).text.toString() }; if (p != "sounds") assertTrue(p, names.isNotEmpty()); for (n in names) assertTrue("$p: $n", n in find(n))
        }
    }
    @Test fun `finding languages`() {
        fun f(s: String) = LanguagesActivity.find(s)
        assertEquals(Lang.entries.size, f("").size); assertEquals(Lang.FA, f("farsi")[0]); assertEquals(Lang.ES, f("espanol")[0]); assertEquals(Lang.HI, f("हिन्दी")[0]); assertEquals(Lang.HI, f("hin")[0]); assertEquals(Lang.TR, f("turkce")[0]); assertEquals(Lang.TL, f("tagalog")[0]); assertEquals(Lang.DE, f("ger")[0])
        assertEquals(listOf(Lang.PT, Lang.PP).toSet(), f("portu").toSet()); assertEquals(Lang.VI, f("viet")[0]); assertTrue(f("qqqq").isEmpty())
        val a = Robolectric.buildActivity(LanguagesActivity::class.java).setup().get(); val v = a.window.decorView; screen(v, "page-languages")
        v.findViewWithTag<EditText>("search").setText("ind"); screen(v, "page-languages-search", 1800); v.findViewWithTag<EditText>("search").setText("zzz"); assertTrue(texts(v).any { it.startsWith("No language") })
    }
    @Test fun `downloading a language`() {
        val c = view.context; val good = File("../packs/uk.gz"); org.junit.Assume.assumeTrue(good.exists()); var send = good.readBytes(); var code = 200; var asked = 0
        val site = java.net.ServerSocket(0, 5, java.net.InetAddress.getLoopbackAddress()); var long = send.size
        val t = Thread { runCatching { while (true) site.accept().use { s -> val r = s.getInputStream().bufferedReader(); val first = r.readLine(); while (r.readLine().isNotEmpty()) {}; asked++; assertTrue(first, first.startsWith("GET /uk.gz "))
            s.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Length: $long\r\nConnection: close\r\n\r\n".toByteArray()); write(send); flush() } } } }.apply { isDaemon = true; start() }
        val real = Packs.base; Packs.base = "http://127.0.0.1:${site.localPort}/"; val seen = ArrayList<Int>(); val watch = { l: Lang -> if (Packs.state(c, l) == Packs.State.LOADING) seen += Packs.percent(l) }; Packs.watchers += watch
        fun run() { Packs.get(c, Lang.UK); assertEquals(Packs.State.LOADING, Packs.state(c, Lang.UK)); val end = System.currentTimeMillis() + 15000; while (Packs.state(c, Lang.UK) == Packs.State.LOADING && System.currentTimeMillis() < end) { Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() } }
        fun left() = File(c.filesDir, "packs").list()?.toList() ?: emptyList()
        try {
            assertEquals(Packs.State.BUILT_IN, Packs.state(c, Lang.EN)); assertEquals(Packs.State.NONE, Packs.state(c, Lang.ZU)); assertEquals(Packs.State.GET, Packs.state(c, Lang.UK)); assertFalse(Packs.has(c, Lang.UK))
            code = 404; run(); assertEquals(Packs.State.FAILED, Packs.state(c, Lang.UK)); code = 200
            send = good.readBytes().copyOf(5000); run(); assertEquals(Packs.State.FAILED, Packs.state(c, Lang.UK)); assertEquals("The download stopped", Packs.why(Lang.UK))
            send = good.readBytes().also { it[9000] = (it[9000] + 1).toByte() }; run(); assertEquals("The download was damaged", Packs.why(Lang.UK)); assertTrue(left().toString(), left().isEmpty()); assertFalse(Packs.has(c, Lang.UK))
            // The keyboard is open in Ukrainian while the words arrive.
            settings.langs = listOf(Lang.EN, Lang.UK); settings.lang = Lang.UK; val s = Robolectric.buildService(TwinService::class.java).create().get(); val v = s.onCreateInputView() as android.view.ViewGroup; s.setInputView(v); val b = v.getChildAt(v.childCount - 1) as BoardView
            s.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }, false); assertEquals(Lang.UK, b.lang); s.text("д"); assertEquals(3, asked)
            send = good.readBytes(); run(); assertEquals(Packs.why(Lang.UK), Packs.State.READY, Packs.state(c, Lang.UK)); assertTrue(seen.toString(), seen.any { it in 20..100 }); assertEquals(1, left().size)
            assertTrue(Words(Packs.open(c, Lang.UK), Lang.UK).has("дякую")); val typist = TwinService::class.java.getDeclaredField("typist").apply { isAccessible = true }.get(s) as Typist
            val end = System.currentTimeMillis() + 10000; while (typist.words == null && System.currentTimeMillis() < end) { Thread.sleep(30); pause(30) }; assertTrue(typist.words!!.has("дякую")); s.onDestroy()
            val a = Robolectric.buildActivity(LanguagesActivity::class.java).setup().get(); assertTrue(texts(a.window.decorView).count { it.endsWith("Ready. Works offline.") } == 2)
            Packs.remove(c, Lang.UK); assertEquals(Packs.State.GET, Packs.state(c, Lang.UK)); assertTrue(left().isEmpty())
            site.close(); run(); assertEquals("No internet connection", Packs.why(Lang.UK)); screen(a.window.decorView, "page-languages-failed", 1800)
        } finally { Packs.base = real; Packs.watchers -= watch; site.close(); Packs.remove(c, Lang.UK) }
    }
    /** From the real address. Runs only when asked for: LIVE=1. */
    @Test fun `live download`() {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") == "1"); val c = view.context
        for (l in listOf(Lang.HI, Lang.PP)) { Packs.get(c, l); val end = System.currentTimeMillis() + 30000; while (Packs.state(c, l) == Packs.State.LOADING && System.currentTimeMillis() < end) { Thread.sleep(50); shadowOf(Looper.getMainLooper()).idle() }; assertEquals(Packs.why(l), Packs.State.READY, Packs.state(c, l)); assertTrue(Words(Packs.open(c, l), l).size > 5000); Packs.remove(c, l) }
    }
    @Test fun `the app trusts one server only`() {
        val c = view.context; val x = Class.forName("android.security.net.config.XmlConfigSource").getConstructor(android.content.Context::class.java, Int::class.java, android.content.pm.ApplicationInfo::class.java).newInstance(c, R.xml.network, c.applicationInfo)
        val app = Class.forName("android.security.net.config.ApplicationConfig").getConstructor(Class.forName("android.security.net.config.ConfigSource")).newInstance(x)
        fun anchors(host: String): Int { val g = app.javaClass.getMethod("getConfigForHostname", String::class.java).invoke(app, host); val f = g.javaClass.getDeclaredField("mCertificatesEntryRefs").apply { isAccessible = true }; assertEquals(false, g.javaClass.getMethod("isCleartextTrafficPermitted").invoke(g)); return (f.get(g) as List<*>).size }
        assertEquals(1, anchors("raw.githubusercontent.com")); assertEquals(0, anchors("example.com")); assertEquals(0, anchors("github.com"))
        // Only one file knows how to go online, and the keyboard never asks it to.
        val code = File("src/main/java/im/voai/twinkeys").listFiles()!!.associate { it.name to it.readText() }
        assertEquals(setOf("Packs.kt"), code.filter { "java.net.URL" in it.value || "Socket" in it.value || "openConnection" in it.value }.keys); assertEquals(setOf("SetupActivity.kt", "LanguagesActivity.kt"), code.filter { "Packs.get(" in it.value }.keys)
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
        // A camera on the left: the panel reaches the edge, the keys do not. White text behind must not show through.
        g.live = false; frame.background = object : android.graphics.drawable.Drawable() {
            val p = android.graphics.Paint().apply { color = 0xFFFFFFFF.toInt(); textSize = 15 * d; isFakeBoldText = true }
            override fun draw(c: Canvas) { c.drawColor(0xFF000000.toInt()); for (i in 1..60) c.drawText("search for videos one two three four", 6 * d, i * 26 * d, p) }
            override fun setAlpha(a: Int) {}
            override fun setColorFilter(f: android.graphics.ColorFilter?) {}
            @Deprecated("") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
        }
        frame.clipChildren = false; frame.clipToPadding = false; val side = (40 * d).toInt(); frame.setPadding(side, 0, 0, 0); (g.view.layoutParams as android.widget.FrameLayout.LayoutParams).leftMargin = -side; g.view.requestLayout(); view.beside(40f, 0f)
        view.look = Look(true); pause(300)
        run {
            val b = Bitmap.createBitmap(view.width + side, view.height, Bitmap.Config.ARGB_8888); val spot = IntArray(2)
            fun take(name: String) { pause(300); view.getLocationInWindow(spot); android.view.PixelCopy.request(a.window, android.graphics.Rect(spot[0] - side, spot[1], spot[0] + view.width, spot[1] + view.height), b, {}, android.os.Handler(Looper.getMainLooper())); pause(300); File("../previews/$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            take("glass-camera"); val y0 = b.height - (60 * d).toInt(); val x = (3 * d).toInt()
            assertTrue("the panel stops before the edge", (0 until (50 * d).toInt()).all { android.graphics.Color.green(b.getPixel(x, y0 + it)) in 10..60 })
            view.look = Look(false); take("glass-camera-light"); view.look = Look(true); send(MotionEvent.ACTION_DOWN, at("e")); pause(500); take("glass-camera-hold"); send(MotionEvent.ACTION_CANCEL, at("e"))
        }
        view.look = Look(false); frame.setPadding(0, 0, 0, 0); (g.view.layoutParams as android.widget.FrameLayout.LayoutParams).leftMargin = 0; g.view.requestLayout(); view.beside(0f, 0f); pause(300)
        g.live = false; frame.setBackgroundColor(0xFFFFFFFF.toInt())
        view.slide = true; trail("hello") { snap("glass-draw") }
        view.canPaste = true; snap("glass-paste"); view.look = Look(true); snap("glass-paste-dark"); view.look = Look(false); view.offer = clipList[1]; snap("glass-offer"); view.look = Look(true); snap("glass-offer-dark"); view.look = Look(false); view.offer = null
        view.resize(); pause(300); snap("glass-size"); view.endSizing()
        settings.choose(Settings.POPUP, 1); for (night in listOf(false, true)) { settings.set(Settings.DIGITS, night); settings.set(Settings.DOTS, true); view.dress(settings, night); again(); pause(300); send(MotionEvent.ACTION_DOWN, at("g")); snap("glass-classic-${if (night) "dark" else "light"}"); send(MotionEvent.ACTION_CANCEL, at("g")) }
        settings.choose(Settings.POPUP, 0); settings.set(Settings.DIGITS, false); settings.set(Settings.DOTS, false); view.dress(settings, false); again(); pause(300)
        for (i in 1..3) for (night in listOf(false, true)) { settings.choose(Settings.STYLE, i); view.dress(settings, night); again(); pause(300); snap("glass-style-$i${if (night) "-dark" else ""}") }
        settings.choose(Settings.STYLE, 0); view.dress(settings, false); again(); pause(300)
        menuPick("Clipboard"); snap("glass-clips"); tap("SPACE"); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); tap("EMOJI"); snap("glass-emoji")
        for ((n, i, night) in listOf(Triple("purple", 4, false), Triple("green", 8, false), Triple("pink-dark", 5, true), Triple("black", 2, true))) {
            settings.choose(Settings.COLOR, i); view.dress(settings, night); frame.setBackgroundColor(if (night) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()); view.setup(Lang.EN, Field.TEXT, true, Enter.SEND, 0); view.unlockShift(); pause(100)
            send(MotionEvent.ACTION_DOWN, at("h")); snap("glass-color-$n"); send(MotionEvent.ACTION_CANCEL, at("h"))
        }
    }
    /** Draws a word the way a finger does: corners cut, a bit off the keys. */
    private fun trail(word: String, miss: Float = 0f, random: java.util.Random = java.util.Random(4), before: () -> Unit = {}) {
        val pts = word.filter { it.isLetter() || it.category == CharCategory.NON_SPACING_MARK }.map { c -> at(if (view.lang == Lang.TH24) Thai24.groups.first { c in it } else c.toString()) }.map { Triple(0, it.second + (random.nextGaussian() * miss).toFloat(), it.third + (random.nextGaussian() * miss).toFloat()) }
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
        shot("clips-pinned"); touch(100f, 58f); touch(100f, 134f); assertEquals("", got) // The headings.
        touch(393f - 76, 172f); assertTrue(clipList[1].pinned); shot("clips-pinned-2"); touch(393f - 34, 220f); assertEquals(2, clipList.size)
        touch(100f, 260f); assertEquals("", got); touch(100f, 94f); assertEquals("See you at 7 by the old gate", got); assertEquals(Layer.LETTERS, view.layer)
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
        assertEquals(48f, tell(0, 144), 0f); assertEquals(0f, tell(0, 0), 0f); assertEquals(48f, tell(0, 144), 0f); assertEquals(0f, tell(2, 0), 0f); s.onDestroy()
    }
    /** The real service, with the camera on the left of a phone on its side. */
    @Test @Config(qualifiers = "w800dp-h360dp-land-xxhdpi") fun `the panel reaches the edge beside a camera`() {
        val s = Robolectric.buildService(TwinService::class.java).create().get(); val v = s.onCreateInputView() as android.view.ViewGroup; val b = v.getChildAt(v.childCount - 1) as BoardView
        v.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setInsets(android.view.WindowInsets.Type.displayCutout(), android.graphics.Insets.of(120, 0, 0, 0)).build())
        val g = v.getChildAt(0); val spec = View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        b.measure(View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST)); assertEquals(120, v.paddingLeft); assertEquals(40f, b.besideLeft, 0f)
        if (g !== b) assertEquals(-120, (g.layoutParams as android.widget.FrameLayout.LayoutParams).leftMargin)
        // Without glass the board draws the panel itself, past its own edge.
        b.glass = false; b.layout(120, 0, 2400, b.measuredHeight); val p = Bitmap.createBitmap(2400, b.height, Bitmap.Config.ARGB_8888); val c = Canvas(p); c.translate(120f, 0f); b.draw(c)
        assertTrue(android.graphics.Color.alpha(p.getPixel(20, b.height - 60)) > 200); assertEquals(0, android.graphics.Color.alpha(p.getPixel(20, 10))); File("../previews/side-camera.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) }; s.onDestroy()
    }
    @Test fun `room for system buttons`() {
        assertEquals(0f, roomBelow(36, 48f, false, 0f, 24f), 0f)   // Hidden, gesture line only.
        assertEquals(48f, roomBelow(36, 48f, false, 48f, 48f), 0f) // Hidden, but there are real navigation buttons.
        assertEquals(48f, roomBelow(36, 48f, true, 0f, 24f), 0f)   // The phone kept them.
        assertEquals(48f, roomBelow(36, 0f, true, 0f, 0f), 0f)     // The phone says nothing.
        assertEquals(0f, roomBelow(36, 0f, true, 0f, 0f, 2), 0f); assertEquals(0f, roomBelow(36, 0f, true, 0f, 15f), 0f) // Gestures, and no buttons.
        assertEquals(48f, roomBelow(33, 0f, true, 0f, 15f, 2), 0f) // Older Android cannot hide its buttons.
        assertEquals(48f, roomBelow(33, 0f, true, 0f, 24f), 0f)
        assertEquals(48f, roomBelow(36, 0f, true, 48f, 48f, 0), 0f) // Three buttons.
        for (sdk in listOf(30, 33, 36)) assertEquals(0f, roomBelow(sdk, 0f, true, 0f, 0f, 0), 0f) // Three buttons, hidden by the app.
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
    /** Every question to the app is a wait for it. Counts them for one letter, with the app's answer that its cursor moved. */
    @Test fun `a letter does not wait for the app`() {
        val s = Robolectric.buildService(TwinService::class.java).create().get(); val v = s.onCreateInputView(); s.setInputView(v)
        edit.setText(""); val main = Thread.currentThread(); val waits = java.util.concurrent.atomic.AtomicInteger(); val all = java.util.concurrent.atomic.AtomicInteger()
        fun ask() { all.incrementAndGet(); if (Thread.currentThread() === main) waits.incrementAndGet() }
        val c = object : android.view.inputmethod.InputConnectionWrapper(edit.onCreateInputConnection(EditorInfo())!!, true) {
            override fun getTextBeforeCursor(n: Int, f: Int): CharSequence? { ask(); return super.getTextBeforeCursor(n, f) }
            override fun getTextAfterCursor(n: Int, f: Int): CharSequence? { ask(); return super.getTextAfterCursor(n, f) }
            override fun getSelectedText(f: Int): CharSequence? { ask(); return super.getSelectedText(f) }
            override fun getCursorCapsMode(m: Int): Int { ask(); return super.getCursorCapsMode(m) }
            override fun getSurroundingText(a: Int, b: Int, f: Int): android.view.inputmethod.SurroundingText? { ask(); return super.getSurroundingText(a, b, f) }
        }
        org.robolectric.util.ReflectionHelpers.setField(s, "mStartedInputConnection", c)
        s.onStartInputView(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }, false); for (i in 0 until 30) { pause(50); Thread.sleep(20) }
        waits.set(0); all.set(0)
        "hello".forEach { s.text(it.toString()); val n = edit.selectionStart; s.onUpdateSelection(n - 1, n - 1, n, n, -1, -1); for (i in 0 until 5) { pause(20); Thread.sleep(20) } }
        assertEquals("hello", got); println("questions per letter: ${all.get() / 5f}, waited for: ${waits.get() / 5f}")
        if (STRICT) { assertEquals(0, waits.get()); assertTrue("${all.get()}", all.get() <= 10) }
    }
    private fun put(vararg on: String, chin: Int = 2, night: Boolean = false) { for (k in listOf(Settings.DIGITS, Settings.DOTS)) settings.set(k, k in on); settings.choose(Settings.CHIN, chin); view.dress(settings, night); view.setup(view.lang, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift(); layout() }
    private fun row(n: Int) = view.board.keys.filter { it.row == n && !it.strip }.sortedBy { it.x }.joinToString(" ") { if (it.kind == Kind.CHAR || it.kind == Kind.LAYER) it.text else it.kind.name }
    @Test fun `number row`() {
        val key = view.board.m.keyH; val high = view.heightPt; put(Settings.DIGITS); val m = view.board.m
        assertEquals(key, m.keyH, .01f); assertEquals(high + m.digitH + m.gapY, view.heightPt, .01f); assertEquals("1 2 3 4 5 6 7 8 9 0", row(-1))
        view.slide = true; type("a1b2"); tap("SPACE"); tap("0"); assertEquals("a1b2 0", got); edit.setText("x "); edit.setSelection(2); after(); trail("hello"); assertEquals("x hello", got)
        // Every key answers over all of its own area.
        for (k in view.board.keys.filter { !it.strip }) for (y in listOf(k.y + 1, k.cy, k.y + k.h - 1)) assertSame(k, view.board.at(k.cx, y))
        val h = view.heightPt; edit.setText(""); shot("digits"); tap("123"); assertEquals(h, view.heightPt, .01f); assertEquals(listOf("1 2 3 4 5 6 7 8 9 0", "[ ] { } # % ^ * + =", "- / : ; ( ) $ & @ \""), (-1..1).map(::row)); shot("digits-123")
        tap("#+="); assertEquals(h, view.heightPt, .01f); tap("ABC"); tap("EMOJI"); layout(); assertEquals(h, view.heightPt, .01f); shot("digits-emoji")
        view.setup(Lang.EN, Field.PHONE, true, Enter.DONE, 0); assertTrue(view.board.keys.none { it.row == -1 })
        view.setup(Lang.JA, Field.TEXT, true, Enter.RETURN, 0); assertTrue(view.board.keys.none { it.row == -1 })
        view.setup(Lang.AR, Field.TEXT, true, Enter.RETURN, 0); assertEquals("١ ٢ ٣ ٤ ٥ ٦ ٧ ٨ ٩ ٠", row(-1)); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0)
    }
    @Test fun `comma and period keys`() {
        put(Settings.DOTS); assertEquals("123 EMOJI , SPACE . RETURN", row(3)); type("hi"); tap(","); tap("SPACE"); type("ok"); tap("."); assertEquals("hi, ok.", got)
        val k = view.board.keys.filter { it.row == 3 && !it.strip }.sortedBy { it.x }; k.zipWithNext { a, b -> assertEquals(6.15f, b.x - a.x - a.w, .1f) }
        for ((l, t) in listOf(Lang.AR to "، .", Lang.ZH to "， 。", Lang.JR to "、 。", Lang.KO to ", .")) { view.setup(l, Field.TEXT, true, Enter.RETURN, 0); assertEquals(t, view.board.keys.filter { it.row == 3 && it.kind == Kind.CHAR }.joinToString(" ") { it.text }) }
        view.setup(Lang.EN, Field.EMAIL, true, Enter.RETURN, 0); assertEquals("123 EMOJI SPACE @ . RETURN", row(3)); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0)
        put(Settings.DOTS, Settings.DIGITS, night = true); shot("dots-digits-dark"); put(Settings.DOTS, Settings.DIGITS); shot("dots-digits")
    }
    @Test fun `space below the keys`() {
        val key = view.board.m.keyH; val high = view.heightPt; val got = (0..3).map { put(chin = it); assertEquals(key, view.board.m.keyH, .01f); shot("chin-$it"); tap("EMOJI"); layout(); shot("chin-$it-emoji"); view.heightPt }
        println("height by space below: $got"); assertEquals(high, got[2], .01f); assertTrue(got[0] < high - 30 && got[1] < high - 15 && got[3] > high + 15); put(chin = 0); tap("HIDE"); assertEquals(1, hidden)
        view.navigation = 48f; layout(); assertTrue(view.heightPt - BoardView.HEAD - find("HIDE").cy >= 60) // Real buttons of the phone keep their room.
    }
    @Test fun `key popups`() {
        for (i in 0..2) { settings.choose(Settings.POPUP, i); view.dress(settings, false); send(MotionEvent.ACTION_DOWN, at("g")); assertEquals(i != 2, view.callouts().isNotEmpty()); shot("popup-$i"); send(MotionEvent.ACTION_CANCEL, at("g")) }
        settings.choose(Settings.POPUP, 1); view.dress(settings, true); for (k in listOf("q", "p", "a")) { send(MotionEvent.ACTION_DOWN, at(k)); shot("popup-classic-$k"); send(MotionEvent.ACTION_CANCEL, at(k)) }
        settings.store.edit().remove("popup").putBoolean("preview", false).commit(); assertEquals(2, settings.at(Settings.POPUP)) // Turned off before 1.9.
    }
    @Test fun `dragging the edges`() {
        fun drag(x: Float, y: Float, dx: Float, dy: Float, name: String? = null) { send(MotionEvent.ACTION_DOWN, Triple(0, x, y)); for (i in 1..8) send(MotionEvent.ACTION_MOVE, Triple(0, x + dx * i / 8, y + dy * i / 8)); name?.let { shot(it) }; send(MotionEvent.ACTION_UP, Triple(0, x + dx, y + dy)); pause(50); layout() }
        val high = view.heightPt; menuPick("Resize Keyboard"); assertTrue(view.sizing); shot("size")
        drag(196f, 10f, 0f, -60f, "size-drag"); assertTrue(view.sizing); assertEquals(high + 60, view.heightPt, 1.5f)
        drag(196f, 10f, 0f, 25f); assertEquals(high + 35, view.heightPt, 1.5f)
        drag(5f, 150f, 30f, 0f); drag(388f, 150f, -20f, 0f); assertEquals(30f, view.leftPt, .5f); assertEquals(343f, view.board.m.width, .5f); shot("size-narrow"); assertEquals("", got)
        drag(35f, 150f, 300f, 0f); assertTrue(view.board.m.width >= 393 * .7f - .5f); drag(view.leftPt + 3, 150f, -300f, 0f); assertEquals(0f, view.leftPt, .5f)
        for (i in 0..5) drag(196f, 10f, 0f, 200f); println("lowest ${view.heightPt - BoardView.HEAD}"); assertTrue(view.board.m.keyH > 30)
        for (i in 0..8) drag(196f, 10f, 0f, -125f); println("highest ${view.heightPt - BoardView.HEAD}"); assertTrue(view.heightPt - BoardView.HEAD < 600)
        fun press(i: Int) { val x = view.leftPt + view.board.m.width / 2 + (i * 2 - 1) * 54; val y = (view.heightPt - BoardView.HEAD) * .56f; send(MotionEvent.ACTION_DOWN, Triple(0, x, y)); send(MotionEvent.ACTION_UP, Triple(0, x, y)); pause(50); layout() }
        press(0); assertEquals(high, view.heightPt, .5f); assertEquals(393f, view.board.m.width, .1f); assertTrue(view.sizing)
        drag(5f, 150f, 40f, 0f); drag(196f, 10f, 0f, -40f); press(1); assertFalse(view.sizing); view.slide = true; type("hey"); tap("SPACE"); edit.setText(""); after(); trail("hello"); assertEquals("hello", got.lowercase()); shot("size-done")
        // The same with the number row, and it lasts.
        put(Settings.DIGITS); val h = view.heightPt; view.resize(); drag(196f, 10f, 0f, -30f); assertEquals(h + 30, view.heightPt, 1.5f); press(1); assertEquals(Settings.MINE, settings.at(Settings.HEIGHT))
        settings.plain(); view.dress(settings, false); assertEquals(1, settings.at(Settings.HEIGHT)); assertEquals(0f, settings.size()[1], 0f)
    }
    /** Our settings open the keyboard with its edges ready, whether it was open or not. */
    @Test fun `resizing from the settings`() {
        val s = Robolectric.buildService(TwinService::class.java).create().get(); val v = s.onCreateInputView() as android.view.ViewGroup; s.setInputView(v); val b = v.getChildAt(v.childCount - 1) as BoardView
        val text = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        settings.askSize(); pause(50); s.onStartInputView(text, false); pause(50); assertTrue(b.sizing); s.onFinishInputView(true); assertFalse(b.sizing)
        s.onStartInputView(text, false); assertFalse(b.sizing); settings.askSize(); pause(50); assertTrue(b.sizing)
        s.size(.45f, .1f, 0f); pause(50); assertTrue(b.sizing); assertEquals(.45f, b.share, 0f); s.standardSize(); pause(50); assertEquals(.38f, b.share, .001f); s.onDestroy()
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
        val i = listOf("Keyboard Settings…", "English", "العربية", "Emoji", "Clipboard", "Resize Keyboard", "Other Keyboards…").indexOf(name)
        assertTrue(b.top >= -BoardView.HEAD)
        for (a in listOf(MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) send(a, Triple(0, 100f, b.top + 10 + (i + .5f) * (b.height() - 72) / 7)); pause(50)
    }

    private fun strip() = view.board.keys.filter { it.strip }.sortedBy { it.x }.joinToString(" ") { it.kind.name }
    private fun press(what: String, ms: Long = 500) { val k = at(what); send(MotionEvent.ACTION_DOWN, k); pause(ms); send(MotionEvent.ACTION_MOVE, k.copy(second = k.second + 1)); send(MotionEvent.ACTION_UP, k); pause(150) }
    private fun restyle(i: Int, night: Boolean = false, globe: Boolean = true, lang: Lang = Lang.EN) { settings.choose(Settings.STYLE, i); view.dress(settings, night); view.setup(lang, Field.TEXT, globe, Enter.RETURN, 0); view.unlockShift(); layout() }

    @Test fun `symbols on letters`() {
        settings.set(Settings.HINTS, true); again(); shot("hints"); val q = at("q")
        press("q"); press("p"); press("l"); press("m"); press("g"); assertEquals("10)?&", got.replace(" ", ""))
        // The accents are still there: e is 3, and the first one on its left is not the letter.
        edit.setText(""); val e = at("e"); send(MotionEvent.ACTION_DOWN, e); pause(500); shot("hints-hold"); send(MotionEvent.ACTION_MOVE, e.copy(second = e.second - 37)); send(MotionEvent.ACTION_UP, e.copy(second = e.second - 37)); assertTrue(got, got.length == 1 && got[0] in "ëéeèêěẽēėę" && got != "e")
        edit.setText(""); tap("q"); assertEquals("q", got)
        settings.set(Settings.DIGITS, true); again(); shot("hints-digits"); edit.setText(""); press("q"); press("a"); assertEquals("%@", got)
        assertEquals("", find("1").hint); settings.set(Settings.DIGITS, false)
        for (l in Lang.entries) for (i in 0..3) for (digits in listOf(false, true)) {
            val k = Layouts.build(Layer.LETTERS, l, Field.TEXT, true, Metrics(393f, false, digits = digits), signs = i, hints = true).keys.filter { it.hint.isNotEmpty() }
            if (l.way != Way.KANA && l.way != Way.THAI24) assertTrue("$l $i ${k.size}", k.size >= 22); assertTrue(k.all { it.kind == Kind.CHAR && it.row in 0..2 })
        }
        for (l in Lang.entries.filter { it.rtl }) for (i in 0..3) {
            val all = Layouts.build(Layer.LETTERS, l, Field.TEXT, true, Metrics(393f, false), signs = i, hints = true).keys.joinToString("") { it.hint }
            assertEquals("$l $i $all", l == Lang.HE, all.any { it in ";?," }); assertEquals("$l $i $all", l != Lang.HE, all.any { it in "؛؟،" })
        }
        speak(Lang.AR); view.setup(Lang.AR, Field.TEXT, true, Enter.RETURN, 0); edit.setText(""); press("و"); assertEquals("؟", got); edit.setText("")
        for (l in listOf(Lang.AR, Lang.HI, Lang.RU, Lang.DE)) { use(l); again(); shot("hints-${l.code}") }
        speak(Lang.EN); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); tap("EMOJI"); tap2(60f, 20f); assertTrue(view.query != null && view.board.keys.none { it.hint.isNotEmpty() })
    }
    private fun tap2(x: Float, y: Float) { send(MotionEvent.ACTION_DOWN, Triple(0, x, y)); send(MotionEvent.ACTION_UP, Triple(0, x, y)); pause(50) }

    /** Measured as Android does it, with the height there is. */
    private fun sideways(h: Int, name: String) {
        view.measure(View.MeasureSpec.makeMeasureSpec((800 * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.AT_MOST)); view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        assertTrue("$name ${view.measuredHeight / d} of $h", view.measuredHeight <= h * d + 1); val m = view.board.m; assertTrue("$name keys ${m.keyH}", m.keyH >= 20)
        val bottom = view.lift + view.board.keys.maxOf { it.y + it.h }; assertTrue("$name ends at $bottom", bottom <= h)
        val b = Bitmap.createBitmap(view.width, (h * d).toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFFFFFFFF.toInt()); c.translate(0f, (b.height - view.height).toFloat()); view.draw(c); File("../previews/side-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // A tap lands on the key under the finger, and its popup is not cut off.
        val k = view.board.keys.first { it.kind == Kind.CHAR || it.kind == Kind.KANA }; edit.setText("")
        val now = SystemClock.uptimeMillis(); for (a in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) view.dispatchTouchEvent(MotionEvent.obtain(now, now, a, k.cx * d, (view.lift + k.cy) * d, 0))
        assertTrue("$name typed nothing", got.isNotEmpty())
    }
    private fun allSideways(h: Int) { for (room in listOf(0f, 48f)) for (l in listOf(Lang.EN, Lang.ZB, Lang.TH24, Lang.TH, Lang.JA)) { speak(l); view.navigation = room; view.setup(l, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift(); sideways(h, "$h-${room.toInt()}-${l.code}") } }
    @Test @Config(qualifiers = "w800dp-h360dp-land-xxhdpi") fun `all of it fits sideways`() { allSideways(360); allSideways(336) }
    @Test @Config(qualifiers = "w640dp-h320dp-land-xxhdpi") fun `all of it fits sideways on a small phone`() = allSideways(296)
    @Test fun `slow phones do without the blur`() {
        assertTrue(Settings.weak(true, 0, 0, 0)); assertTrue(Settings.weak(false, 3_900_000_000, 2_800_000, 0)); assertTrue(Settings.weak(false, 8_000_000_000, 2_200_000, 0))
        assertFalse(Settings.weak(false, 8_000_000_000, 2_840_000, 0)); assertFalse(Settings.weak(false, 8_000_000_000, 2_000_000, 33)); assertFalse(Settings.weak(false, 8_000_000_000, 0, 0))
        val p = Pace(); assertFalse((1..600).any { p.slow(if (it % 5 == 0) 40_000_000 else 9_000_000) }); p.clear(); assertEquals(120, (1..600).first { p.slow(if (it % 2 == 0) 40_000_000 else 9_000_000) })
        // The user's own answer counts more.
        settings.set(Settings.BLUR, true); settings.slow(); assertTrue(settings.blur); assertFalse(settings.blurOpen); settings.fresh(); assertTrue(settings.blurOpen)
    }
    @Test @Config(qualifiers = "w800dp-h393dp-land") fun `the three dots, lying`() {
        settings.set(Settings.MORE, true); again(); fun lay() { view.measure(View.MeasureSpec.makeMeasureSpec((800 * d).toInt(), View.MeasureSpec.EXACTLY), 0); view.layout(0, 0, view.measuredWidth, view.measuredHeight) }
        lay(); assertTrue(strip().contains("MORE")); view.turn(Layer.MORE); lay(); shot("more-lying"); val (x, y) = view.morePane.middle(More.SETTINGS); assertEquals(8, view.morePane.at(x, y)) // Without the three that only work upright.
    }
    @Test @Config(qualifiers = "w800dp-h393dp-land") fun `symbols on letters, lying`() {
        settings.choose(Settings.STYLE, 1); again(); view.measure(View.MeasureSpec.makeMeasureSpec((800 * d).toInt(), View.MeasureSpec.EXACTLY), 0); view.layout(0, 0, view.measuredWidth, view.measuredHeight); assertTrue(view.board.m.compact)
        for (i in listOf(1, 3)) { settings.choose(Settings.STYLE, i); again(); val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888); view.draw(Canvas(b)); File("../previews/style-$i-lying.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    @Test fun `a comma in place of emoji`() {
        settings.set(Settings.COMMA, true); again(); assertEquals("123 , SPACE RETURN", row(3)); shot("comma"); type("hi"); tap(","); assertEquals("hi,", got)
        settings.set(Settings.DOTS, true); again(); assertEquals("123 , SPACE . RETURN", row(3)); shot("comma-dots")
        view.setup(Lang.EN, Field.EMAIL, true, Enter.RETURN, 0); assertEquals("123 EMOJI SPACE @ . RETURN", row(3))
        view.setup(Lang.EN, Field.TEXT, false, Enter.RETURN, 0); assertEquals("123 , SPACE . RETURN", row(3)); assertTrue(strip().startsWith("EMOJI"))
        view.setup(Lang.AR, Field.TEXT, true, Enter.RETURN, 0); assertTrue(row(3), "،" in row(3)); menuPick("Emoji"); assertEquals(Layer.EMOJI, view.layer)
    }
    @Test fun `a button to other keyboards`() {
        settings.set(Settings.SWITCH, true); again(); assertEquals("GLOBE SWITCH HIDE MIC", strip()); shot("switch"); tap("SWITCH"); assertEquals(1, others)
        for (side in listOf(-1, 1)) { view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, side); layout(); view.board.keys.filter { it.strip }.sortedBy { it.x }.zipWithNext { a, b -> assertTrue(b.cx - a.cx > 40) } }
        shot("switch-hand")
    }
    @Test fun `hiding the language button`() {
        settings.set(Settings.GLOBE, false); settings.set(Settings.MORE, true)
        for (i in 0..3) for (comma in listOf(false, true)) {
            restyle(i); settings.set(Settings.COMMA, comma); again(); layout(); assertTrue("$i", view.board.keys.none { it.kind == Kind.GLOBE }); if (!comma) shot("no-globe-$i")
            // The other languages can still be reached, always by the emoji key.
            val k = at("EMOJI"); send(MotionEvent.ACTION_DOWN, k); pause(450); assertTrue("$i $comma", view.menuOpen); val b = view.menuBox()!!
            for (a in listOf(MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) send(a, Triple(0, 100f, b.top + 10 + 2.5f * (b.height() - 72) / 7)); pause(50); assertEquals(Lang.AR, view.lang)
            speak(Lang.EN); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0)
        }
        settings.choose(Settings.STYLE, 0); again(); tap("EMOJI"); assertEquals(Layer.EMOJI, view.layer)
        settings.set(Settings.LABEL, false); again(); view.bar = emptyList(); shot("no-globe-label")
    }
    @Test fun `advanced settings`() {
        fun gone(i: Int): Int { settings.choose(Settings.ERASE, i); again(); edit.setText("x".repeat(400)); edit.setSelection(400); after(); send(MotionEvent.ACTION_DOWN, at("DELETE")); pause(1000); send(MotionEvent.ACTION_UP, at("DELETE")); return 400 - edit.length() }
        val n = (0..2).map { gone(it) }; println("deleted in a second: $n"); assertTrue("$n", n[0] < n[1] && n[1] < n[2]); settings.choose(Settings.ERASE, 1)
        for ((i, ms) in listOf(0 to 300L, 1 to 440L, 2 to 620L)) { settings.choose(Settings.HOLD, i); again(); val e = at("e"); send(MotionEvent.ACTION_DOWN, e); pause(ms - 40); assertNull("$i", view.popupBox()); pause(40); assertNotNull("$i", view.popupBox()); send(MotionEvent.ACTION_CANCEL, e) }
        settings.choose(Settings.HOLD, 1)
        fun slid(i: Int): Int { settings.choose(Settings.GLIDE, i); again(); edit.setText("x".repeat(40)); edit.setSelection(40); val s = at("SPACE"); send(MotionEvent.ACTION_DOWN, s); pause(500); send(MotionEvent.ACTION_MOVE, s.copy(second = s.second - 54)); send(MotionEvent.ACTION_UP, s); return 40 - edit.selectionStart }
        assertEquals(listOf(4, 6, 9), (0..2).map { slid(it) }); settings.set(Settings.TRACK, false); assertEquals(-1, slid(1)) // Only a space.
        val s = ClipStore(view.context, settings); val now = System.currentTimeMillis(); s.add("days", now - 3 * 86400_000L); assertTrue(s.list().none { it.text == "days" })
        settings.choose(Settings.KEEP, 2); s.add("days", now - 3 * 86400_000L); assertTrue(s.list().any { it.text == "days" }); settings.choose(Settings.KEEP, 0); assertTrue(s.list().none { it.text == "days" }); s.close()
        settings.langs = listOf(Lang.EN, Lang.DE); settings.choose(Settings.STYLE, 2); settings.under = listOf(Tool.COPY); settings.resize(.45f, .1f, 0f); settings.set(Settings.CORRECT, false); settings.fresh()
        assertEquals(listOf(Lang.EN, Lang.DE), settings.langs); assertTrue(settings.on(Settings.TRACK) && settings.on(Settings.GLOBE) && settings.on(Settings.CORRECT)); assertEquals(0, settings.at(Settings.STYLE)); assertEquals(emptyList<Tool>(), settings.under); assertEquals(0f, settings.size()[1], 0f)
        assertTrue((Settings.CHOICES - Settings.KEEP).all { settings.at(it) == it.start })
        // Every setting goes back, except how the clipboard is kept.
        settings.store.edit().clear().commit(); settings.langs = listOf(Lang.EN)
        val flags = Settings.Companion::class.java.declaringClass!!.declaredFields.filter { it.type == String::class.java }.map { it.isAccessible = true; it.get(null) as String } - setOf(Settings.SIZE, Settings.LEFT, Settings.RIGHT, Settings.ASK, Settings.UNDER)
        assertTrue("$flags", flags.size > 20); for (f in flags) settings.set(f, !settings.on(f)); for (c in Settings.CHOICES) settings.choose(c, c.names.lastIndex); settings.under = listOf(Tool.CUT); settings.resize(.4f, .1f, .1f); settings.hand = 1
        settings.set(Settings.CLIPS, false); val kept = ClipStore(view.context, settings); kept.add("days", now - 3 * 86400_000L); settings.fresh()
        assertEquals(setOf("langs", Settings.CLIPS, Settings.KEEP.key), settings.store.all.keys); assertFalse(settings.on(Settings.CLIPS)); assertTrue(kept.list().any { it.text == "days" }); kept.close()
    }
    @Test fun `cards are in English`() {
        settings.langs = listOf(Lang.EN, Lang.AR); settings.lang = Lang.AR
        for (c in listOf(Settings.STYLE, Settings.SYMBOLS)) { val v = Robolectric.buildActivity(PickActivity::class.java, android.content.Intent().putExtra("choice", c.key)).setup().get().window.decorView; pause(600); screen(v, "pick-${c.key}-arabic") }
        assertEquals(Lang.AR, settings.lang)
    }
    @Test fun `buttons under the keys can be hidden`() {
        fun places() = view.board.keys.filter { it.strip }.associate { it.kind to Math.round(it.cx) }
        settings.set(Settings.MORE, true); settings.set(Settings.SWITCH, true)
        for (globe in listOf(true, false)) {
            view.dress(settings, false); view.setup(Lang.EN, Field.TEXT, globe, Enter.RETURN, 0); val all = places(); assertEquals(5, all.size)
            // Each one alone goes away, and the others stay where they are.
            for ((key, kind) in listOf((if (globe) Settings.GLOBE else Settings.FACE) to (if (globe) Kind.GLOBE else Kind.EMOJI), Settings.MORE to Kind.MORE, Settings.MIC to Kind.MIC, Settings.CLOSE to Kind.HIDE)) {
                settings.set(key, false); again(); assertEquals("$globe $key", all - kind, places()); for (l in listOf(Layer.NUMBERS, Layer.SYMBOLS)) { view.turn(l); assertEquals("$globe $key $l", all - kind, places()) }; settings.set(key, true)
            }
        }
        view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); settings.set(Settings.GLOBE, false); settings.set(Settings.SWITCH, false); again(); shot("hide-globe"); assertEquals("123 EMOJI SPACE RETURN", row(3))
        for (k in listOf(Settings.MIC, Settings.CLOSE, Settings.FACE)) settings.set(k, false); again(); shot("hide-most"); assertEquals("MORE", strip())
        val dots = at("MORE"); send(MotionEvent.ACTION_DOWN, dots); pause(450); assertTrue(view.menuOpen); send(MotionEvent.ACTION_CANCEL, dots); again()
        // With nothing at all below, and no emoji key, 123 opens the menu.
        settings.set(Settings.MORE, false); settings.set(Settings.COMMA, true); again(); assertEquals("", strip()); shot("hide-all")
        val k = at("123"); send(MotionEvent.ACTION_DOWN, k); pause(300); assertEquals(Layer.NUMBERS, view.layer); pause(400); assertTrue(view.menuOpen); assertEquals(Layer.LETTERS, view.layer); send(MotionEvent.ACTION_CANCEL, k)
        again(); tap("123"); assertEquals(Layer.NUMBERS, view.layer); pause(700); assertFalse(view.menuOpen)
    }
    @Test fun `the three dots`() {
        settings.set(Settings.MORE, true); again(); layout(); assertEquals("GLOBE MORE HIDE MIC", strip()); shot("more-button")
        fun hit(t: More) { val (x, y) = view.morePane.middle(t); send(MotionEvent.ACTION_DOWN, Triple(0, x, y)); send(MotionEvent.ACTION_UP, Triple(0, x, y)); pause(50) }
        fun open() { tap("MORE"); assertEquals(Layer.MORE, view.layer) }
        open(); shot("more"); hit(More.SOUND); assertFalse(settings.on(Settings.SOUND)); assertEquals(Layer.MORE, view.layer); hit(More.HAPTIC); assertTrue(settings.on(Settings.HAPTIC)); view.look = Look(true); shot("more-dark"); view.look = Look(false)
        // Sliding off a tile does nothing.
        val (x, y) = view.morePane.middle(More.DIGITS); send(MotionEvent.ACTION_DOWN, Triple(0, x, y)); send(MotionEvent.ACTION_MOVE, Triple(0, x + 150, y)); send(MotionEvent.ACTION_UP, Triple(0, x + 150, y)); assertFalse(settings.on(Settings.DIGITS))
        for (t in listOf(More.DIGITS, More.HINTS, More.WORDS)) { val was = settings.on(t.key!!); if (view.layer != Layer.MORE) open(); hit(t); assertEquals(!was, settings.on(t.key!!)); assertEquals(Layer.LETTERS, view.layer); again() }
        open(); hit(More.SIZE); assertTrue(view.sizing); view.endSizing(); open(); hit(More.CLIPS); assertEquals(Layer.CLIPS, view.layer); view.turn(Layer.LETTERS)
        edit.setText("one two"); open(); hit(More.ALL); assertEquals(0, edit.selectionStart); assertEquals(7, edit.selectionEnd); assertEquals(Layer.LETTERS, view.layer)
        open(); hit(More.SWITCH); assertEquals(1, others); hit(More.SETTINGS); assertEquals(1, opened); hit(More.HAND); assertEquals(1, view.hand); assertEquals(Layer.LETTERS, view.layer); host1()
        view.turn(Layer.MORE); send(MotionEvent.ACTION_DOWN, Triple(0, 30f, view.board.m.keysBottom + 20)); send(MotionEvent.ACTION_UP, Triple(0, 30f, view.board.m.keysBottom + 20)); assertEquals(Layer.LETTERS, view.layer)
        settings.under = listOf(Tool.COPY, Tool.PASTE, Tool.UNDO, Tool.LEFT, Tool.RIGHT); settings.set(Settings.SWITCH, true); again(); shot("more-full")
        for (w in listOf(275f, 360f, 393f, 430f, 800f)) for (i in 0..7) {
            val m = Metrics(w, w > 700); val s = Layouts.build(Layer.LETTERS, Lang.EN, Field.TEXT, true, m, mic = i and 1 > 0, close = i and 2 > 0, switcher = i and 4 > 0, under = Tool.entries.take(Tool.MOST), more = true).keys.filter { it.strip }.sortedBy { it.x }
            s.zipWithNext { a, b -> assertTrue("$w $i ${b.cx - a.cx}", b.cx - a.cx > 31f * m.scale) }; if (w >= 393 && i < 4) assertEquals(Tool.MOST, s.count { it.kind == Kind.TOOL })
        }
    }
    private fun host1() { settings.hand = 0; view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0); view.unlockShift() }
    @Test fun `icons below space`() {
        assertEquals(emptyList<Tool>(), settings.under); assertEquals("GLOBE HIDE MIC", strip())
        settings.under = listOf(Tool.COPY, Tool.PASTE, Tool.UNDO, Tool.LEFT, Tool.RIGHT); again(); shot("under"); assertEquals("GLOBE TOOL TOOL TOOL TOOL TOOL HIDE MIC", strip())
        edit.setText("one two"); edit.setSelection(0, 3); val board = view.context.getSystemService(android.content.ClipboardManager::class.java)
        tap("COPY"); assertEquals("one", board.primaryClip!!.getItemAt(0).text.toString()); edit.setSelection(7); tap("PASTE"); assertEquals("one twolast", got.replace("last ", "last"))
        edit.setText("one two"); edit.setSelection(7); tap("LEFT"); tap("LEFT"); assertEquals(5, edit.selectionStart); tap("RIGHT"); assertEquals(6, edit.selectionStart)
        send(MotionEvent.ACTION_DOWN, at("LEFT")); pause(700); val x = edit.selectionStart; assertTrue("$x", x in 0..3); send(MotionEvent.ACTION_UP, at("LEFT")); pause(500); assertEquals(x, edit.selectionStart)
        // Sliding off an icon does nothing.
        edit.setSelection(0, 3); board.setPrimaryClip(android.content.ClipData.newPlainText("", "old")); val k = at("COPY"); send(MotionEvent.ACTION_DOWN, k); send(MotionEvent.ACTION_MOVE, Triple(0, k.second, k.third - 90)); send(MotionEvent.ACTION_UP, Triple(0, k.second, k.third - 90)); assertEquals("old", board.primaryClip!!.getItemAt(0).text.toString()); assertEquals("one two", got)

        settings.under = listOf(Tool.CUT, Tool.ALL, Tool.CLIPBOARD, Tool.HAND, Tool.SETTINGS); again(); shot("under-2"); tap("CUT"); assertEquals(" two", got)
        tap("ALL"); assertEquals(0, edit.selectionStart); assertEquals(4, edit.selectionEnd); tap("SETTINGS"); assertEquals(1, opened)
        tap("HAND"); assertEquals(1, view.hand); layout(); shot("under-hand"); for (want in listOf(-1, 0)) { val h = at("HAND").let { it.copy(second = it.second + view.leftPt) }; send(MotionEvent.ACTION_DOWN, h); send(MotionEvent.ACTION_UP, h); pause(50); assertEquals(want, view.hand) }; view.canPaste = true; tap("CLIPBOARD"); assertEquals(Layer.CLIPS, view.layer)
        settings.under = listOf(Tool.REDO, Tool.EMOJI, Tool.SIZE); again(); shot("under-3"); tap("SIZE"); assertTrue(view.sizing); view.endSizing()
        send(MotionEvent.ACTION_DOWN, view.board.keys.first { it.tool == Tool.EMOJI }.let { Triple(0, it.cx, it.cy) }); send(MotionEvent.ACTION_UP, view.board.keys.first { it.tool == Tool.EMOJI }.let { Triple(0, it.cx, it.cy) }); assertEquals(Layer.EMOJI, view.layer)
        tap2(200f, 25f); assertNotNull(view.query); assertTrue(view.board.keys.none { it.kind == Kind.TOOL })
        view.setup(Lang.EN, Field.TEXT, false, Enter.RETURN, 0); assertEquals("EMOJI TOOL TOOL HIDE MIC", strip()) // Emoji are there already.
        // No two icons too close to tell apart, on any width, with any buttons beside them.
        for (w in listOf(275f, 330f, 360f, 393f, 430f, 800f)) for (i in 0..15) for (g in listOf(true, false)) {
            val m = Metrics(w, w > 700); val s = Layouts.build(Layer.LETTERS, Lang.EN, Field.TEXT, g, m, mic = i and 1 > 0, close = i and 2 > 0, switcher = i and 4 > 0, style = if (i and 8 > 0) 1 else 0, under = Tool.entries.take(Tool.MOST)).keys.filter { it.strip }.sortedBy { it.x }
            s.zipWithNext { a, b -> assertTrue("$w $i ${b.cx - a.cx}", b.cx - a.cx > 31f * m.scale) }; if (w >= 393 && i and 4 == 0) assertEquals(Tool.MOST, s.count { it.kind == Kind.TOOL })
        }
    }
    @Test fun `undo and redo as a real keyboard`() {
        val sent = ArrayList<KeyEvent>(); val c = object : android.view.inputmethod.BaseInputConnection(edit, true) { override fun sendKeyEvent(e: KeyEvent): Boolean { sent += e; return true } }
        val t = Typist(settings, Learned(File.createTempFile("learned", ".txt"))) { c }; t.edit(Tool.UNDO); t.edit(Tool.REDO)
        assertEquals(4, sent.size); assertTrue(sent.all { it.keyCode == KeyEvent.KEYCODE_Z && it.isCtrlPressed }); assertEquals(listOf(false, false, true, true), sent.map { it.isShiftPressed })
    }
    @Test fun `choosing icons below space`() {
        val a = Robolectric.buildActivity(SetupActivity::class.java, android.content.Intent().putExtra("page", "under")).setup().get(); val v = a.window.decorView
        fun flip(t: String) { var r: View = all(v).first { (it as? android.widget.TextView)?.text == t }; while (!r.hasOnClickListeners()) r = r.parent as View; r.performClick() }
        for (t in listOf("Undo", "Copy", "Paste", "Cut", "Emoji", "Redo")) flip(t); assertEquals(listOf(Tool.UNDO, Tool.COPY, Tool.PASTE, Tool.CUT, Tool.EMOJI), settings.under)
        screen(v, "setup-under-on"); flip("Copy"); flip("Redo"); assertEquals(listOf(Tool.UNDO, Tool.PASTE, Tool.CUT, Tool.EMOJI, Tool.REDO), settings.under); flip("Remove All"); assertEquals(emptyList<Tool>(), settings.under)
    }
    @Test fun `styles of other keyboards`() {
        val size = view.heightPt; val key = view.board.m.keyH
        val rows = listOf("123 EMOJI SPACE RETURN", "?123 , EMOJI SPACE . RETURN", "!#1 GLOBE , SPACE . RETURN", "123 EMOJI , SPACE . RETURN")
        val strips = listOf("GLOBE HIDE MIC", "GLOBE HIDE MIC", "EMOJI HIDE MIC", "GLOBE HIDE MIC")
        for (i in 0..3) {
            restyle(i); assertEquals(rows[i], row(3)); assertEquals(strips[i], strip()); assertEquals(size, view.heightPt, .01f); assertEquals(key, view.board.m.keyH, .01f)
            shot("style-$i"); restyle(i, true); shot("style-$i-dark"); restyle(i)
            send(MotionEvent.ACTION_DOWN, at("RETURN")); shot("style-$i-press"); send(MotionEvent.ACTION_CANCEL, at("RETURN"))
            tap(rows[i].substringBefore(' ')); shot("style-$i-numbers"); val one = view.board.keys.filter { it.row == 1 && !it.strip }.joinToString("") { it.text }
            assertEquals(listOf("-/:;()$&@\"", "@#$\u005f&-+()/", "!@#$%^&*()", "@#$&_-()=%")[i], one)
            tap(listOf("#+=", "=\\<", "1/2", "{&=")[i]); assertEquals(Layer.SYMBOLS, view.layer); shot("style-$i-symbols"); tap(listOf("123", "?123", "2/2", "123")[i]); assertEquals(Layer.NUMBERS, view.layer); tap("ABC"); assertEquals(Layer.LETTERS, view.layer)
            // One language, the other fields, and every language: no key covers another, and rows end at the edge.
            restyle(i, globe = false); shot("style-$i-one"); assertEquals(1, view.board.keys.count { it.kind == Kind.EMOJI })
            for (l in Lang.entries) for (f in listOf(Field.TEXT, Field.EMAIL, Field.URL)) for (globe in listOf(true, false)) for (comma in listOf(true, false)) for (dots in listOf(true, false)) for (layer in listOf(Layer.LETTERS, Layer.NUMBERS, Layer.SYMBOLS)) {
                if (l.way == Way.KANA && layer == Layer.LETTERS) continue
                val k = Layouts.build(layer, l, f, globe, Metrics(393f, false), signs = i, dots = dots, style = i, comma = comma, hints = true).keys
                for (n in 0..3) { val r = k.filter { it.row == n && !it.strip }.sortedBy { it.x }; r.zipWithNext { a, b -> assertTrue("$i $l $f $layer $n ${a.text} ${b.text}", b.x - a.x - a.w > 3f) }; assertTrue(r.first().x >= 6f && r.last().let { it.x + it.w } <= 387f) }
                assertEquals("$i $l $f $globe $comma", 1, k.count { it.kind == Kind.EMOJI }.coerceAtMost(1).let { if (!globe && it == 0) 0 else 1 })
            }
        }
        // Turning the phone, and more symbols on the numbers' place when they have a row of their own.
        restyle(2); settings.set(Settings.DIGITS, true); again(); shot("style-2-digits"); settings.set(Settings.DIGITS, false)
    }
    @Test fun `a style leaves nothing of the one before`() {
        fun all() = settings.store.all.filterKeys { it in Settings.STYLES[0] || it == "style" }.toString()
        settings.resize(.45f, .1f, 0f); settings.choose(Settings.COLOR, 4); settings.set(Settings.DIGITS, true); settings.langs = listOf(Lang.EN, Lang.DE)
        assertEquals(1, Settings.STYLES.map { it.keys }.distinct().size); assertTrue(Settings.STYLES[0].keys.all { it in Settings.LIVE } && "style" in Settings.LIVE)
        for (b in 0..3) { settings.store.edit().apply { for (k in Settings.STYLES[0].keys + "style") remove(k) }.commit(); settings.choose(Settings.STYLE, b); val want = all(); for (a in 0..3) { settings.choose(Settings.STYLE, a); settings.choose(Settings.STYLE, b); assertEquals(want, all()) } }
        assertArrayEquals(floatArrayOf(.45f, .1f, 0f), settings.size(), 0f); assertEquals(4, settings.at(Settings.COLOR)); assertTrue(settings.on(Settings.DIGITS)); assertEquals(listOf(Lang.EN, Lang.DE), settings.langs)
        // What is changed afterwards stays, and the cards still show each style whole.
        settings.choose(Settings.STYLE, 1); settings.set(Settings.HINTS, false); settings.choose(Settings.CORNERS, 2); val again = Settings(view.context)
        assertEquals(1, again.at(Settings.STYLE)); assertFalse(again.on(Settings.HINTS)); assertEquals(2, again.at(Settings.CORNERS)); assertTrue(again.on(Settings.DOTS))
        val card = Settings(view.context, Settings.STYLE to 3); assertTrue(card.on(Settings.HINTS)); assertEquals(0, card.at(Settings.CORNERS)); assertEquals(3, card.at(Settings.SYMBOLS)); assertEquals(4, card.at(Settings.COLOR))
        settings.plain(); assertEquals(0, settings.at(Settings.STYLE)); assertFalse(settings.on(Settings.DOTS))
    }
    @Test fun `the menu opens from keys in the bottom row`() {
        for ((i, name, globe) in listOf(Triple(2, "GLOBE", true), Triple(1, "EMOJI", false), Triple(3, "EMOJI", false))) {
            restyle(i, globe = globe); val k = at(name); send(MotionEvent.ACTION_DOWN, k); pause(500); assertTrue(view.menuOpen)
            // A finger that only trembles chooses nothing, and the menu waits for a tap.
            send(MotionEvent.ACTION_MOVE, k.copy(second = k.second + 4)); send(MotionEvent.ACTION_UP, k.copy(second = k.second + 4)); assertTrue(view.menuOpen); assertEquals(0, others)
            tap2(300f, 100f); assertFalse(view.menuOpen)
        }
    }
    @Test fun `English on other layouts`() {
        val first = listOf("qwertyuiop", "azertyuiop", "qwertzuiop", "',.pyfgcrl", "qwfpgjluy;")
        try { for (i in Settings.ORDER.names.indices) {
            settings.choose(Settings.ORDER, i); en.arrange(i); again(); layout(); val name = Settings.ORDER.names[i]
            val k = view.board.keys.filter { it.kind == Kind.CHAR && !it.strip }
            assertEquals(name, first[i], k.filter { it.row == 0 }.sortedBy { it.x }.joinToString("") { it.text })
            assertEquals(name, ('a'..'z').toList(), k.map { it.text[0] }.filter { it in 'a'..'z' }.sorted())
            // Nothing lies over anything else or past the edge, with all styles and a row of numbers.
            for (style in 0..3) for (digits in listOf(false, true)) for (r in -1..3) { val row = Layouts.build(Layer.LETTERS, Lang.EN, Field.TEXT, true, Metrics(393f, false, digits = digits), signs = style, style = style, dots = true, hints = true, order = i).keys.filter { it.row == r && !it.strip }.sortedBy { it.x }
                row.zipWithNext().forEach { (a, b) -> assertTrue("$name $style $r", a.x + a.w <= b.x + .1f) }; row.forEach { assertTrue("$name $r", it.x > 0 && it.x + it.w < 393f && it.w > 20f) } }
            // Typing, capitals, and a word drawn over the letters.
            edit.setText(""); typist.start(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }); view.unlockShift(); after()
            type("the quick brown fox jumps "); assertEquals(name, "The quick brown fox jumps ", got)
            val at = k.associate { it.text[0] to floatArrayOf(it.cx, it.cy) }
            for (w in listOf("hello", "world", "keyboard", "because", "people")) {
                val line = ArrayList<FloatArray>(); w.map { at[it]!! }.zipWithNext().forEach { (a, b) -> for (n in 0..9) line += floatArrayOf(a[0] + (b[0] - a[0]) * n / 10 + n % 3, a[1] + (b[1] - a[1]) * n / 10 - n % 2) }; line += at[w.last()]!!
                assertTrue("$name $w", w in Swipe.guess(en, line, at, view.board.m.width / 10, 4).take(2))
            }
            shot("order-$i")
        }
        // A slip to the key beside it costs less, and which one that is depends on the layout: o and e touch only on Dvorak.
        fun cost(order: Int) = en.apply { arrange(order) }.fixes("kooping", 8).firstOrNull { it.word == "keeping" }?.cost ?: 9f
        assertTrue("${cost(3)} ${cost(0)}", cost(3) < cost(0))
        // Other languages keep theirs, and a full reset goes back.
        settings.choose(Settings.ORDER, 3); again(); view.setup(Lang.DE, Field.TEXT, true, Enter.RETURN, 0); assertTrue(view.board.keys.any { it.text == "ü" }); view.setup(Lang.EN, Field.TEXT, true, Enter.RETURN, 0)
        settings.fresh(); assertEquals(0, settings.at(Settings.ORDER)); assertTrue(Settings.ORDER.key in Settings.LIVE)
        val v = Robolectric.buildActivity(PickActivity::class.java, android.content.Intent().putExtra("choice", "order")).setup().get().window.decorView; pause(600); screen(v, "pick-order")
        } finally { en.arrange(0); settings.choose(Settings.ORDER, 0) }
    }
    @Test fun `signs on the letter page of Dvorak and Colemak`() {
        fun start(i: Int) { settings.choose(Settings.ORDER, i); en.arrange(i); again(); layout(); edit.setText(""); typist.start(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }); view.unlockShift(); after() }
        try {
            start(3); type("teh, teh. ok "); assertEquals("The, the. Ok ", got)
            start(3); type("i don't know "); assertEquals("I don’t know ", got.replace('\'', '’'))
            for (c in listOf(",", ".", "'")) { start(3); tap(c); assertEquals(c, got.replace('’', '\'').replace('‘', '\'')); assertEquals(Layer.LETTERS, view.layer) }
            start(4); type("teh; ok "); assertEquals("The; ok ", got)
            start(1); type("don't "); assertEquals("Don’t ", got.replace('\'', '’'))
        } finally { en.arrange(0); settings.choose(Settings.ORDER, 0) }
    }
    @Test fun `themed icon`() {
        val i = view.context.getDrawable(R.mipmap.icon) as android.graphics.drawable.AdaptiveIconDrawable
        val m = i.javaClass.getMethod("getMonochrome").invoke(i) as android.graphics.drawable.Drawable
        val b = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF2B4678.toInt()); m.setBounds(0, 0, 432, 432); m.setTint(0xFFD7E3FF.toInt()); m.draw(c); File("../previews/icon-mono.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(0xFF2B4678.toInt(), b.getPixel(61 * 4, 62 * 4)); assertEquals(0xFF2B4678.toInt(), b.getPixel(61 * 4, 48 * 4)); assertEquals(0xFFD7E3FF.toInt(), b.getPixel(50 * 4, 60 * 4))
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
