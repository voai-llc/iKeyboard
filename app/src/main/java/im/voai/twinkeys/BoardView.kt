package im.voai.twinkeys

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import kotlin.math.abs

enum class Shift { OFF, ON, LOCK }
/** Which sound a key makes. [title] names it in the settings. */
enum class Click(val title: String) { KEY("Letters, Numbers, Symbols"), SPACE("Space Bar"), RETURN("Return (Enter)"), DELETE("Delete"), MODIFIER("Shift, 123 and Others") }
enum class Enter { RETURN, SEARCH, GO, SEND, NEXT, DONE }

interface Host {
    fun click(kind: Click)
    fun text(s: String)
    fun space()
    fun enter()
    /** [step] counts up while the key is held. */
    fun delete(step: Int)
    fun suggestion(index: Int)
    fun cursor(dx: Int, dy: Int)
    fun emoji(s: String)
    fun language(lang: Lang)
    fun hand(side: Int)
    fun mic()
    /** Puts the keyboard away. */
    fun hide()
    fun selectAll()
    /** Copy, cut, undo or redo. */
    fun edit(what: Tool)
    fun settings()
    fun otherKeyboards()
    fun recentEmoji(): List<String>
    /** A held delete key was let go. */
    fun deleted()
    /** A word drawn over the letters: the finger's line, and where the letters are. */
    fun drawn(line: List<FloatArray>, keys: Map<Char, FloatArray>, key: Float)
    fun clips(): List<Clip>
    fun paste(c: Clip)
    /** What was copied last, whatever it is. */
    fun pasteLast()
    fun pin(c: Clip)
    /** Null: everything that is not pinned. */
    fun dropClip(c: Clip?)
    fun resized()
    /** The edges were dragged. See [Settings.size]. */
    fun size(share: Float, left: Float, right: Float)
    fun standardSize()
}

/**
 * The whole keyboard. Everything is in points (the same size as dp). The view is taller than the keyboard:
 * the see-through part on top leaves room for key previews and the globe menu.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class BoardView(context: Context, private val host: Host) : View(context) {
    companion object { const val HEAD = 130f; const val SEARCH = 48f; const val SHARE = .38f; const val WORDS = 18 }

    var look = Look(false); set(v) { field = v; invalidate() }
    var layer = Layer.LETTERS; private set
    var lang = Lang.EN; private set
    /** The keyboards the globe switches between. */
    var langs = listOf(Lang.EN, Lang.AR)
    var shift = Shift.OFF; private set
    var field = Field.TEXT; private set
    var globe = true; private set
    /** The globe is there to tap. Without it, holding the emoji key opens the menu, or the three dots, or 123 if that is all there is. */
    private var button = true; private val globeKey get() = globe && button
    private var smile = true; private var label = true; private var track = true; private var wait = 1f; private var pace = 1f; private var stepX = 8.5f
    private fun held(ms: Long) = (ms * wait).toLong()
    var enter = Enter.RETURN; set(v) { field = v; invalidate() }
    var hand = 0; private set
    var preview = true
    /** The bubble with a neck that iPhones had before iOS 27. */
    var classic = false
    /** Shows this key as if it were pressed, for the pictures on the cards. */
    var demo: String? = null
    /** The rest of a word, in grey after the app's cursor. The space bar takes it. */
    var ghost: Ghost? = null; set(v) { if (field !== v) { field = v; invalidate() } }
    val ghostShown get() = ghost != null && !page && query == null && !menu
    private val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { color = 0xB08A8A8E.toInt() }
    /** Needs (0, 0) to be the top left of this view. */
    private fun drawGhost(c: Canvas) {
        val g = ghost ?: return
        if (!ghostShown) return
        ghostPaint.textSize = g.size; ghostPaint.textAlign = if (g.rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        c.drawText(g.text, g.x, g.base, ghostPaint)
    }
    var slide = false
    var low = true
    /** How much of the screen the keyboard takes when [low]. */
    var share = SHARE
    var mic = true; var close = true; private var signs = 0; private var style = 0; private var function = 0
    private var hints = false; private var comma = false; private var switcher = false; private var under: List<Tool> = emptyList(); private var dots = false; private var digits = false; private var chin = 2; private var order = 0
    /** How far the sides are moved in, as parts of the width. */
    private var inLeft = 0f; private var inRight = 0f
    /** What is above the keys. */
    var head = Head.WORDS; private set
    private val toolW get() = m.width / Tool.BAR.size
    private var round = 1f; private var grow = 1f
    val keyRadius get() = m.radius * round
    /** On Gboard the keys at both ends of the bottom row are round. */
    fun radius(k: Key) = if (style == 1 && round > .5f && (k.kind == Kind.RETURN || k.kind == Kind.LAYER && k.row == 3)) k.h / 2 else keyRadius
    private val pad get() = layer == Layer.PAD || layer == Layer.PAD_SYMBOLS
    /** Not a letter or a space bar. Gboard and SwiftKey count the comma and the period too. */
    private fun other(k: Key) = function > 0 && !k.strip && !strong(k) && !pad && when (k.kind) { Kind.SPACE, Kind.KANA -> false; Kind.CHAR -> k.row == 3 && (style == 1 || style == 3); else -> true }
    /** Keys in another color than the letters, and keys that are only a sign. */
    fun side(k: Key) = function == 1 && other(k)
    fun bare(k: Key) = function == 2 && other(k)
    /** Takes over how the user wants the keyboard to look. [setup] has to follow. */
    private var prefs: Settings? = null; private var more = false
    fun dress(s: Settings, night: Boolean) {
        prefs = s; more = s.on(Settings.MORE)
        val h = s.at(Settings.HEIGHT); val size = s.size(); low = h != 4; if (low) share = if (h == Settings.MINE) size[0] else Settings.SHARES[h]
        inLeft = size[1].coerceIn(0f, .3f); inRight = size[2].coerceIn(0f, .3f - inLeft); chin = s.at(Settings.CHIN); digits = s.on(Settings.DIGITS); dots = s.on(Settings.DOTS)
        s.at(Settings.POPUP).let { preview = it != 2; classic = it == 1 }
        mic = s.on(Settings.MIC); close = s.on(Settings.CLOSE); signs = s.at(Settings.SYMBOLS); style = s.at(Settings.STYLE); function = s.at(Settings.FUNCTION); hints = s.on(Settings.HINTS); comma = s.on(Settings.COMMA); switcher = s.on(Settings.SWITCH); under = s.under; head = s.head; order = s.at(Settings.ORDER)
        round = Settings.ROUND[s.at(Settings.CORNERS)]; grow = Settings.GROW[s.at(Settings.LETTERS)]
        button = s.on(Settings.GLOBE); smile = s.on(Settings.FACE); label = s.on(Settings.LABEL); track = s.on(Settings.TRACK)
        wait = Settings.WAIT[s.at(Settings.HOLD)]; pace = Settings.PACE[s.at(Settings.ERASE)]; stepX = Settings.STEP[s.at(Settings.GLIDE)]
        text.fontVariationSettings = if (s.on(Settings.BOLD)) "'wght' 640" else "'wght' 420"
        look = Look.of(context, s, night)
    }
    var listening = false; set(v) { field = v; invalidate() }
    var bar: List<Suggestion> = emptyList(); set(v) { field = v; invalidate() }
    /** For Japanese and Chinese, in place of the suggestions. */
    val picks = Picks(this)
    /** Something typed is still waiting for its final form. */
    var composing = false; private set
    fun offerWays(items: List<String>, mark: Int, composing: Boolean) { this.composing = composing; picks.set(items, mark); if (layer == Layer.PICKS && !composing) show(home()); invalidate() }
    private val above get() = if (lang.converts && query == null) Head.WORDS else head
    /** Emoji are searched for in English, which needs Latin letters. */
    private val typing get() = if (query != null && (lang.way != Way.WORDS || lang.script != Script.LATIN)) Lang.EN else lang
    /** Just copied: iOS 27 offers it above the keys, in place of the suggestions. Holding it opens everything copied. */
    var offer: Clip? = null; set(v) { if (field !== v) { field = v; invalidate() } }
    /** Not null while searching emoji: the letters go here and not into the app. */
    var query: String? = null; private set
    private var found: List<String> = emptyList()
    private var foundScroll = 0f
    var navigation = 0f; set(v) { if (field != v) { field = v; rebuild(); if (page) reopen() } }

    private val d = resources.displayMetrics.density
    private var full = 393f
    private var left = 0f
    /** Room beside the keyboard for the camera or the phone's buttons, in points. The panel covers it, the keys stay out. */
    var besideLeft = 0f; private set
    var besideRight = 0f; private set
    fun beside(l: Float, r: Float) { if (l != besideLeft || r != besideRight) { besideLeft = l; besideRight = r; invalidate() } }
    var board = Layouts.build(layer, lang, field, globe, Metrics(393f, false)); private set
    private val m get() = board.m
    val pane = EmojiPane(this)
    val clipPane = ClipPane(this)
    val morePane = MorePane(this)
    private val moreItems get() = More.entries.filter { !lying || it != More.SIZE && it != More.HAND && it != More.DIGITS } // Those only work upright.
    private val page get() = layer == Layer.EMOJI || layer == Layer.CLIPS || layer == Layer.PICKS || layer == Layer.MORE
    fun clipsChanged() { if (layer == Layer.CLIPS) { clipPane.update(host.clips()); invalidate() } }
    private val icons = Icons()
    private val face: Typeface = resources.getFont(R.font.inter_tight)
    private val text = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face; fontVariationSettings = "'wght' 420" }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val box = RectF()
    private val timer = Handler(Looper.getMainLooper())

    /** The height that Android has for this view, in points, or 0 when it did not say. */
    private var space = 0f
    /** For pictures of the keyboard in the settings, which may be as high as they like. */
    var free = false
    /** The see-through part above the keys. It may not push the keyboard out of a phone on its side. */
    val lift get() = if (!lying || free) HEAD else ((if (space > 0) minOf(space, screen) else screen - 24) - m.keysBottom - stripH).coerceIn(SEARCH + 4, HEAD)

    /** Where the keyboard itself starts, in points from the top of the view. */
    val top get() = lift - if (query != null) SEARCH else 0f
    val panelTopPx get() = (top * d).toInt()
    val menuOpen get() = menu
    private val stripH get() = m.stripWith(navigation)

    /** On: [Glass] draws the panel, keys and popups, and asks this view only for what goes on them. */
    var glass = false; set(v) { field = v; invalidate() }
    var changed: (() -> Unit)? = null
    override fun invalidate() { super.invalidate(); changed?.invoke() }
    val headPt get() = top
    val fullPt get() = full
    val leftPt get() = left
    val heightPt get() = lift + m.keysBottom + stripH
    val keysShown get() = !page
    /** There is something to paste: shows a button at the end of the bar. */
    var canPaste = false; set(v) { if (field != v) { field = v; invalidate() } }
    /** The width of one suggestion. */
    val slotW get() = (m.width - if (canPaste) 42 * m.scale else 0f) / 3
    val fixSlot get() = if (offer == null && keysShown && query == null && home() != Layer.PAD) bar.indexOfFirst { it.slot == Slot.FIX } else -1
    fun held(k: Key) = touches.values.any { it.key === k && (it.mode == Mode.KEY || it.mode == Mode.HELD || it.mode == Mode.POPUP) }
    fun strong(k: Key) = k.kind == Kind.RETURN && (enter != Enter.RETURN || style == 1 && !pad) && !composing
    /** Keys that show a preview right now. */
    fun callouts(): List<Key> = if (!preview || !keysShown || layer == Layer.PAD || layer == Layer.PAD_SYMBOLS || typing == Lang.TH24 && layer == Layer.LETTERS) emptyList()
        else (touches.values.filter { it.mode == Mode.KEY }.mapNotNull { it.key } + listOfNotNull(lingering, demo?.let { d -> board.keys.firstOrNull { it.text == d } })).filter { it.kind == Kind.CHAR || it.kind == Kind.KANA }.distinct()
    fun popupBox(): RectF? = popup?.let { RectF(it.x, it.y, it.x + it.w, it.y + 66) }
    fun menuBox(): RectF? = if (menu) RectF(4.5f, menuY, 233.5f, menuY + menuH) else null
    fun drawBase(c: Canvas) { pane.tick(); clipPane.tick(); picks.tick(); c.save(); c.scale(d, d); drawBoard(c); c.restore() }
    fun drawOver(c: Canvas, what: Int) {
        c.save(); c.scale(d, d); if (what == 0) drawGhost(c); c.translate(0f, lift)
        when (what) { 0 -> { drawTrail(c); c.translate(left, 0f); callouts().forEach { drawCallout(c, it) }; if (sizing) { c.translate(-left, 0f); drawSizer(c) } }; 1 -> popup?.let { drawPopup(c, it) }; 2 -> if (menu) drawMenu(c) }
        c.restore()
    }

    // ---- State ----

    fun setup(lang: Lang, field: Field, globe: Boolean, enter: Enter, hand: Int) {
        if (lang.cased != this.lang.cased) unlockShift()
        reset(); composing = false; picks.set(emptyList(), -1); this.lang = lang; this.field = field; this.globe = globe; this.enter = enter; this.hand = hand
        query = null; layer = home(); rebuild(); if (sizing) { if (lying || hand != 0) sizing = false else frame = edges() }; host.resized()
    }
    fun reset() {
        touches.values.forEach { it.stop() }; touches.clear(); popup = null; menu = false; lingering = null; pane.pressed = null; invalidate()
    }
    private fun home() = if (field == Field.NUMBER || field == Field.DECIMAL || field == Field.PHONE) Layer.PAD else Layer.LETTERS
    fun autoShift(on: Boolean) { if (shift != Shift.LOCK && !shiftHeld) { val s = if (on) Shift.ON else Shift.OFF; if (s != shift) { shift = s; invalidate() } } }
    fun unlockShift() { shift = Shift.OFF; invalidate() }

    private fun show(l: Layer) {
        layer = l; picks.open(l == Layer.PICKS)
        if (l == Layer.MORE) { query = null; rebuild(); morePane.open(full, m, moreItems); host.resized() }
        else if (l == Layer.CLIPS) { query = null; rebuild(); clipPane.open(full, m, host.clips()); host.resized() }
        else if (l == Layer.EMOJI) { query = null; rebuild(); pane.open(full, m, host.recentEmoji()); host.resized() } else rebuild()
    }
    private val lying get() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && resources.configuration.smallestScreenWidthDp < 600
    private fun rebuild() {
        val compact = lying
        val oneHand = hand != 0 && !compact && !page
        val own = !oneHand && !compact && !page
        val w = if (oneHand) full * .84f else if (own) full * (1 - inLeft - inRight) else full
        left = if (oneHand && hand > 0) full - w else if (own) full * inLeft else 0f
        // Searching emoji needs the bar for what it finds.
        val pad = home() == Layer.PAD; val bare = above == Head.NONE && query == null
        board = Layouts.build(if (page) Layer.LETTERS else layer, typing, field, globe, sizes(w, compact, pad, bare), mic, close, signs, dots, style, comma, hints && query == null, switcher, if (query == null) under else emptyList(), more && query == null, listOfNotNull(Kind.GLOBE.takeIf { !button }, Kind.EMOJI.takeIf { !smile }).toSet(), order)
        requestLayout(); invalidate()
    }
    /** Upright, the keyboard takes [share] of the screen. On its side that would leave no usable keys. */
    private fun sizes(w: Float, compact: Boolean, pad: Boolean, bare: Boolean): Metrics {
        val topRoom = if (pad) 10f else 0f
        val plain = if (compact || !low) Metrics(w, compact, topRoom) else fitted(w, topRoom, navigation, screen * share)
        // The keys get their size from the plain keyboard. Without the bar, with a row of numbers or with less room below,
        // they keep it, and the keyboard gets lower or higher.
        val all = plain.with(if (bare || pad) 10f else 0f, chin, (digits && !compact && lang.way != Way.KANA || typing.top.isNotEmpty()) && !pad)
        // Two thirds of a phone on its side, a bit more over its own buttons, and never so much that there is no room for a popup.
        return if (compact) lowered(all, navigation, minOf(screen * .66f + navigation * .6f, (if (space > 0) space else screen) - SEARCH - 4)) else all
    }
    /** The largest answer: some of these leave out the system bars. */
    private val screen get() = maxOf(context.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds.height() / d,
        resources.displayMetrics.heightPixels / d, resources.configuration.screenHeightDp.toFloat())

    // ---- Dragging the edges ----

    /** The edges can be dragged, and the keys do nothing. */
    var sizing = false; private set
    /** Left, top and right while an edge is dragged. The keyboard itself changes when the finger is lifted. */
    private var frame = floatArrayOf(0f, 0f, 0f)
    private val low0 get() = m.keysBottom + stripH
    fun resize() {
        if (lying) return
        if (hand != 0) host.hand(0)
        reset(); if (page || query != null) { query = null; show(home()); host.resized() }
        sizing = true; frame = edges(); invalidate()
    }
    fun endSizing() { if (sizing) { sizing = false; reset() } }
    private fun edges() = floatArrayOf(left, 0f, left + m.width)
    /** Buttons: back to normal, and done. */
    private fun sizeButton(i: Int): RectF { val x = (frame[0] + frame[2]) / 2 + (i * 2 - 1) * 54f; val y = low0 * .56f; return RectF(x - 48, y - 20, x + 48, y + 20) }
    private fun sizeDown(t: Touch) {
        t.mode = Mode.DONE
        for (i in 0..1) if (sizeButton(i).let { it.inset(-3f, -8f); it.contains(t.x, t.y) }) {
            host.click(Click.MODIFIER); if (i == 0) host.standardSize() else endSizing()
            return
        }
        t.slot = if (abs(t.x - frame[0]) < 44) 0 else if (abs(t.x - frame[2]) < 44) 2 else if (t.y < 60) 1 else return
        t.mode = Mode.SIZE; t.ax = frame[t.slot] - if (t.slot == 1) t.y else t.x
    }
    private fun sizeMove(t: Touch) {
        when (t.slot) {
            0 -> frame[0] = (t.x + t.ax).coerceIn(0f, maxOf(0f, frame[2] - full * .7f)).let { if (it < 5) 0f else it }
            2 -> frame[2] = (t.x + t.ax).coerceIn(minOf(full, frame[0] + full * .7f), full).let { if (it > full - 5) full else it }
            else -> frame[1] = (t.y + t.ax).coerceIn(4 - lift, low0 - shareOf(.74f).let { it / shareNow * low0 })
        }
    }
    /** The share of the screen that the plain keyboard has with keys this [tall]. */
    private fun shareOf(tall: Float) = Metrics(m.width, false, if (home() == Layer.PAD) 10f else 0f, tall).let { it.keysBottom + it.stripWith(navigation) } / screen
    private val shareNow get() = shareOf(m.tall)
    private fun sizeUp() = host.size((shareNow * (low0 - frame[1]) / low0).coerceIn(shareOf(.74f), shareOf(1.6f)), frame[0] / full, 1 - frame[2] / full)

    private fun drawSizer(c: Canvas) {
        path.rewind(); path.addRoundRect(0f, 0f, full, low0 + 40, 27f, 27f, Path.Direction.CW); fill.color = look.panel; fill.alpha = 205; c.drawPath(path, fill)
        val l = frame[0] + 3; val t = frame[1] + 3; val r = frame[2] - 3; val b = low0 - 3
        fill.color = look.blue; fill.alpha = 36; c.drawRoundRect(l, t, r, b, 24f, 24f, fill)
        fill.color = look.blue; fill.style = Paint.Style.STROKE; fill.strokeWidth = 2.5f; c.drawRoundRect(l, t, r, b, 24f, 24f, fill); fill.style = Paint.Style.FILL
        val x = (l + r) / 2; val y = (t + b) / 2
        // A grip on each edge that moves.
        for (g in listOf(RectF(x - 24, t - 1, x + 24, t + 7), RectF(l - 1, y - 24, l + 7, y + 24), RectF(r - 7, y - 24, r + 1, y + 24))) c.drawRoundRect(g, 4f, 4f, fill)
        label(c, "Drag the top or the sides", x, sizeButton(0).top - 20, 15.5f, look.ink, r - l - 40)
        for (i in 0..1) sizeButton(i).let { q -> fill.color = if (i == 1) look.blue else look.key; c.drawRoundRect(q, 20f, 20f, fill); label(c, if (i == 1) "Done" else "Reset", q.centerX(), q.centerY() + 6, 17f, if (i == 1) 0xFFFFFFFF.toInt() else look.ink) }
    }
    private fun reopen() { if (layer == Layer.EMOJI) pane.open(full, m, host.recentEmoji()); if (layer == Layer.CLIPS) clipPane.open(full, m, host.clips()); if (layer == Layer.MORE) morePane.open(full, m, moreItems) }
    /** For pictures of the other pages. */
    fun turn(l: Layer) = show(l)
    fun openEmoji() = show(Layer.EMOJI)
    private fun search(s: String?) {
        val was = query != null; query = s; found = if (s == null) emptyList() else EmojiData.search(s).ifEmpty { if (s.isBlank()) host.recentEmoji() else emptyList() }; foundScroll = 0f
        if (was != (s != null)) { if (hints || under.isNotEmpty() || head == Head.NONE || lang.way != Way.WORDS || lang.script != Script.LATIN) rebuild(); host.resized(); requestLayout() }
        invalidate()
    }

    override fun onMeasure(ws: Int, hs: Int) {
        val w = MeasureSpec.getSize(ws)
        val h = if (MeasureSpec.getMode(hs) == MeasureSpec.UNSPECIFIED) 0f else MeasureSpec.getSize(hs) / d
        val other = lying && !free && abs(h - space) > .5f; space = h
        if (w > 0 && (abs(w / d - full) > .5f || other)) { full = w / d; rebuild(); reopen() }
        setMeasuredDimension(w, ((lift + m.keysBottom + stripH) * d).toInt())
    }

    // ---- Drawing ----

    private class Popup(val items: List<String>, val x: Float, val y: Float, val cell: Float, var pick: Int) { val w get() = items.size * cell + 18 }
    private var popup: Popup? = null
    private var lingering: Key? = null
    private var menu = false
    private var menuPick = -1
    private val trackpad get() = touches.values.any { it.mode == Mode.TRACKPAD }

    override fun onDraw(c: Canvas) {
        if (glass) return
        pane.tick(); clipPane.tick(); picks.tick()
        c.save(); c.scale(d, d)
        drawGhost(c)
        val h = height / d
        path.rewind(); val r = 27f * if (m.compact) .7f else 1f
        path.addRoundRect(-besideLeft, top, full + besideRight, h + 40, r, r, Path.Direction.CW)
        fill.style = Paint.Style.FILL; fill.color = look.panel; c.drawPath(path, fill)
        fill.style = Paint.Style.STROKE; fill.strokeWidth = .8f; fill.color = look.edge; c.drawPath(path, fill); fill.style = Paint.Style.FILL
        drawBoard(c)
        c.translate(0f, lift)
        drawTrail(c)
        c.save(); c.translate(left, 0f); callouts().forEach { drawCallout(c, it) }; c.restore()
        popup?.let { drawPopup(c, it) }
        if (menu) drawMenu(c)
        if (sizing) drawSizer(c)
        c.restore()
    }

    private fun drawBoard(c: Canvas) {
        c.save()
        if (query != null) drawSearch(c)
        c.translate(0f, lift)
        if (layer == Layer.EMOJI) pane.draw(c, look, text, icons)
        else if (layer == Layer.MORE) morePane.draw(c, look, text, icons, touches.values.firstOrNull { it.mode == Mode.MORE }?.slot ?: -1, hand) { prefs?.on(it) == true }
        else if (layer == Layer.CLIPS) clipPane.draw(c, look, text, icons)
        else if (layer == Layer.PICKS) { picks.drawPage(c, full, m, look, text, touches.values.firstOrNull { it.mode == Mode.PICK }?.slot ?: -1); down(c, full - 23, true) }
        else {
            c.save(); c.translate(left, 0f)
            if (query == null && home() != Layer.PAD && above != Head.NONE) drawBar(c)
            for (k in board.keys) drawKey(c, k)
            c.restore()
            if (hand != 0 && (left > 0 || m.width < full - 1)) {
                val x = if (left > 0) left / 2 else (full + m.width) / 2
                icons.chevron(c, x, m.rowsTop + 2 * m.pitchY - m.gapY / 2, look.faint, left == 0f)
            }
        }
        c.restore()
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, maxWidth: Float = 0f, spread: Float = 0f) {
        if (spread > 0) text.letterSpacing = spread
        text.textAlign = Paint.Align.CENTER; text.color = color; text.textSize = size; text.isFakeBoldText = false
        if (maxWidth > 0) { val w = text.measureText(s); if (w > maxWidth) text.textSize = size * maxOf(.62f, maxWidth / w) }
        val s2 = if (maxWidth > 0 && text.measureText(s) > maxWidth) "…" + s.takeLast(text.breakText(s, false, maxWidth - 12, null)) else s
        c.drawText(s2, x, y, text); text.letterSpacing = 0f
    }

    private fun drawOffer(c: Canvas, o: Clip) {
        val y = m.bar / 2; val x = m.width / 2; val edge = m.width * .07f
        fill.color = look.line
        for (e in listOf(edge, m.width - edge)) c.drawRect(e - .4f, y - 12, e + .4f, y + 12, fill)
        if (touches.values.any { it.mode == Mode.BAR }) { fill.color = look.held; c.drawRoundRect(edge + 4, y - 20, m.width - edge - 4, y + 20, 18f, 18f, fill) }
        text.letterSpacing = .02f; text.textAlign = Paint.Align.CENTER; text.textSize = 15.5f; text.color = look.ink
        val line = o.text.take(200).replace(Regex("\\s+"), " ")
        val room = m.width - 2 * edge - 28
        c.drawText(if (text.measureText(line) <= room) line else line.take(text.breakText(line, true, room - 14, null)).trimEnd() + "…", x, y - 1.5f, text)
        text.textSize = 12.5f; text.color = look.soft; c.drawText("Paste from Clipboard", x, y + 14.5f, text); text.letterSpacing = 0f
    }

    /** The little arrow that opens the page with all ways to write it, and closes it. */
    private fun down(c: Canvas, x: Float, up: Boolean) { c.save(); c.rotate(if (up) -90f else 90f, x, m.bar / 2); icons.chevron(c, x, m.bar / 2, look.soft, true); c.restore() }
    private fun drawBar(c: Canvas) {
        offer?.let { return drawOffer(c, it) }
        if (lang.converts) {
            picks.drawLine(c, m.width, m, look, text, touches.values.firstOrNull { it.mode == Mode.PICK }?.slot ?: -1)
            val x = m.width - 21
            if (touches.values.any { it.mode == Mode.BAR }) { fill.color = look.held; c.drawCircle(x, m.bar / 2, 18f, fill) }
            if (composing) down(c, x, false) else if (canPaste) icons.clipboard(c, x, m.bar / 2, look.soft, .82f)
            return
        }
        if (above == Head.TOOLS) return Tool.BAR.forEachIndexed { i, t ->
            val x = (i + .5f) * toolW
            if (touches.values.any { it.mode == Mode.BAR && it.slot == i }) { fill.color = look.held; c.drawCircle(x, m.bar / 2, 19f, fill) }
            icons.tool(c, t, x, m.bar / 2, look.soft, hand)
        }
        val w = slotW; val y = m.bar / 2
        if (canPaste) {
            val x = (3 * w + m.width) / 2 - 1
            if (touches.values.any { it.mode == Mode.BAR && it.slot == 3 }) { fill.color = look.held; c.drawCircle(x, y, 18f, fill) }
            icons.clipboard(c, x, y, look.soft, .82f)
        }
        val fix = bar.indexOfFirst { it.slot == Slot.FIX }
        fill.color = look.line
        for (i in 1..2) if (fix < 0 || (fix != i && fix != i - 1)) c.drawRect(i * w - .4f, y - 12, i * w + .4f, y + 12, fill)
        // iOS puts what you typed on the left, or in the middle when there is nothing to fix.
        bar.forEachIndexed { i, s ->
            val x = (i + .5f) * w
            if (s.slot == Slot.FIX && !glass) { fill.color = look.pill; c.drawRoundRect(i * w + 3, y - 18, (i + 1) * w - 3, y + 18, 18f, 18f, fill) }
            if (touches.values.any { it.mode == Mode.BAR && it.slot == i }) { fill.color = look.held; c.drawRoundRect(i * w + 3, y - 18, (i + 1) * w - 3, y + 18, 18f, 18f, fill) }
            text.letterSpacing = .02f // Inter Tight is made for big text.
            label(c, if (s.slot == Slot.TYPED) "“${s.text}”" else s.text, x, y + 6, 17f, if (s.slot == Slot.FIX) look.ink else look.soft, w - 16)
        }
    }

    private fun drawSearch(c: Canvas) {
        fill.color = if (glass) look.veil else if (look.dark) 0xFF333336.toInt() else 0xFFD3D4DA.toInt()
        c.drawRoundRect(12f, top + 10, full - 12, top + 46, 18f, 18f, fill)
        icons.search(c, 30f, top + 28, look.faint, .8f)
        val q = query!!
        text.textAlign = Paint.Align.LEFT; text.textSize = 17f; text.color = if (q.isEmpty()) look.faint else look.ink
        c.drawText(q.ifEmpty { "Search Emoji" }, 44f, top + 34, text)
        val x = 45f + if (q.isEmpty()) 0f else text.measureText(q)
        fill.color = look.blue; c.drawRect(x, top + 18, x + 2, top + 38, fill)
        fill.color = look.faint; c.drawCircle(full - 30, top + 28, 9f, fill)
        fill.color = look.panel; fill.strokeWidth = 1.8f; c.drawLine(full - 33, top + 25, full - 27, top + 31, fill); c.drawLine(full - 27, top + 25, full - 33, top + 31, fill)
        text.textAlign = Paint.Align.CENTER; text.textSize = 30f; text.color = 0xFF000000.toInt()
        c.save(); c.clipRect(0f, top + 48, full, lift + m.bar)
        found.forEachIndexed { i, e -> c.drawText(e, 30f + i * 44 - foundScroll, lift + m.bar / 2 + 9, text) }
        c.restore()
    }

    private fun shown(k: Key) = if (k.kind == Kind.KANA) k.text[(touches.values.firstOrNull { it.key === k }?.flick ?: 0).coerceAtMost(k.text.length - 1)].toString()
        else if (k.kind == Kind.CHAR && layer == Layer.LETTERS && shift != Shift.OFF) typing.up(k.text) else k.text

    private fun drawKey(c: Canvas, k: Key) {
        val s = m.scale
        val down = touches.values.any { it.key === k && (it.mode == Mode.KEY || it.mode == Mode.HELD || it.mode == Mode.POPUP) }
        val ink = if (trackpad) 0 else look.ink
        if (k.strip) {
            val color = if (k.kind == Kind.MIC && listening) look.blue else ink
            when (k.kind) {
                Kind.GLOBE -> icons.globe(c, k.cx, k.cy, color); Kind.EMOJI -> icons.smile(c, k.cx, k.cy, color); Kind.MIC -> icons.mic(c, k.cx, k.cy - 1.1f, color); Kind.HIDE -> icons.hide(c, k.cx, k.cy, color); Kind.SWITCH -> icons.swap(c, k.cx, k.cy, color)
                Kind.MORE -> if (!trackpad) icons.dots(c, k.cx, k.cy, color)
                Kind.TOOL -> if (!trackpad) { if (down) { fill.color = look.held; c.drawCircle(k.cx, k.cy, 17f, fill) }; c.save(); if (k.tool == Tool.HAND) c.scale(.8f, .8f, k.cx, k.cy); icons.tool(c, k.tool!!, k.cx, k.cy, color, hand); c.restore() }
                Kind.RETURN -> enterIcon(c, k, color); else -> {}
            }
            return
        }
        val strong = strong(k)
        fill.color = if (strong) look.blue else if (side(k)) (if (down) look.key else look.side) else if (down) look.held else look.key
        if (strong && down) fill.alpha = 170
        if (!glass && (!bare(k) || down)) radius(k).let { c.drawRoundRect(k.x, k.y, k.x + k.w, k.y + k.h, it, it, fill) }
        if (k.grouped) return drawGroup(c, k, ink)
        if (typing == Lang.TH24 && layer == Layer.LETTERS && !trackpad && (k.kind == Kind.SPACE || k.kind == Kind.RETURN && composing)) {
            val size = if (k.kind == Kind.SPACE) 15f else 11f
            return label(c, if (composing) "รับคำเสนอ" else "วรรค", k.cx, k.cy + size * .32f * s, size * s, ink, k.w - 5)
        }
        when (k.kind) {
            Kind.CHAR -> {
                val t = shown(k)
                if (pad) { label(c, t, k.cx, k.cy + if (k.sub.isEmpty()) 9f else 4f, 25 * s, ink); if (k.sub.isNotEmpty()) label(c, k.sub, k.cx, k.cy + 16, 10f, ink) }
                else {
                    // SwiftKey has the small symbol in the middle, the others in the corner. Low keys have room only there.
                    val middle = style == 3 && !m.compact; val narrow = k.w < 31 * s
                    val low = if (k.hint.isEmpty()) 0f else if (middle) 4.5f else 2f
                    glyph(c, t, k.cx, k.cy + (.25f + low * if (m.compact) .7f else 1f) * s, 1f, ink, k.w - 3)
                    if (k.hint.isNotEmpty() && !trackpad) label(c, k.hint, if (middle) k.cx else k.x + k.w - (if (narrow) 5.5f else 7.2f) * s, k.y + (if (m.compact) 9.5f else if (narrow) 11f else 12.5f) * s, (if (m.compact || narrow) 9f else 11f) * s, look.hint)
                }
            }
            Kind.SHIFT -> icons.shift(c, k.cx, k.cy, ink, shift != Shift.OFF, shift == Shift.LOCK)
            Kind.DELETE -> icons.delete(c, k.cx, k.cy, ink)
            Kind.LAYER -> label(c, k.text, k.cx, k.cy + 5.7f * s, 18f * s, ink, if (k.w < 46 * s) k.w - 4 else 0f, spread = .035f)
            Kind.EMOJI -> icons.smile(c, k.cx, k.cy, ink, .76f)
            Kind.GLOBE -> { c.save(); c.scale(.76f, .76f, k.cx, k.cy); icons.globe(c, k.cx, k.cy, ink); c.restore() }
            Kind.KANA -> if (k.text[0] == '、') label(c, "、。？！", k.cx + 2 * s, k.cy + 4 * s, 17 * s, ink) else glyph(c, k.text.take(1), k.cx, k.cy + .25f * s, 1.05f, ink)
            Kind.MARK -> label(c, "゛゜小", k.cx + 3 * s, k.cy + 6 * s, 17 * s, if (composing || trackpad) ink else look.faint)
            Kind.LEFT, Kind.RIGHT -> icons.tool(c, if (k.kind == Kind.LEFT) Tool.LEFT else Tool.RIGHT, k.cx, k.cy, ink, 0)
            Kind.RETURN -> if (composing && lang.converts) label(c, if (lang.japanese) "確定" else if (lang.taiwan) "確認" else "确认", k.cx, k.cy + 6 * s, 17 * s, ink) else enterIcon(c, k, if (strong) 0xFFFFFFFF.toInt() else ink)
            Kind.SPACE -> if (lang.converts && !trackpad && (composing || lang.way == Way.KANA)) label(c, if (!composing) "空白" else if (lang.japanese) "次候補" else if (lang.taiwan) "選定" else "选定", k.cx, k.cy + 6 * s, 17 * s, ink)
                else if (!label) {} else if (style == 2 && !trackpad) label(c, typing.title, k.cx, k.cy + 5 * s, 14.5f * s, look.soft, k.w - 16)
                else if (globe && !trackpad) { text.textScaleX = .8f; text.textSize = 13 * s; label(c, typing.mark, k.x + k.w - (if (lang.converts && query == null) 5 + 5.2f * typing.mark.length else maxOf(11f, text.measureText(typing.mark) / 2 / s + 4f)) * s, k.y + k.h - 6.5f * s, 13 * s, look.faint); text.textScaleX = 1f }
            else -> {}
        }
    }

    /** The letters in the lower line, and what shift has for them above. */
    private fun drawGroup(c: Canvas, k: Key, ink: Int) {
        val s = minOf(k.h / 39, k.w / 50, m.scale * grow); val n = k.text.length / 2
        for (i in 0 until n) {
            val right = if (n == 1) k.cx < m.width / 2 else i == 1
            val x = k.cx + (if (right) .19f else -.19f) * k.w
            thaiLabel(c, k.text[k.text.lastIndex - i], x, k.cy - 9 * s, 12 * s, ink); thaiLabel(c, k.text[i], x, k.cy + 8 * s, 17 * s, ink)
        }
    }
    private val markBounds = android.graphics.Rect()
    private fun thaiLabel(c: Canvas, ch: Char, x: Float, y: Float, size: Float, color: Int) {
        val t = ch.toString()
        if (ch.category != CharCategory.NON_SPACING_MARK && ch !in "ˇˋˊ˙") return label(c, t, x, y + .3f * size, size, color)
        // A mark alone has no width, and sits above or below a letter that is not there.
        text.textAlign = Paint.Align.LEFT; text.color = color; text.textSize = size * 1.2f
        text.getTextBounds(t, 0, 1, markBounds); c.drawText(t, x - markBounds.exactCenterX(), y - markBounds.exactCenterY(), text)
    }

    private fun enterIcon(c: Canvas, k: Key, color: Int) = when (enter) {
        Enter.RETURN -> icons.enter(c, k.cx, k.cy, color)
        Enter.SEARCH -> icons.search(c, k.cx, k.cy, color, 1f)
        Enter.GO, Enter.NEXT -> icons.arrow(c, k.cx, k.cy, color, false)
        Enter.SEND -> icons.arrow(c, k.cx, k.cy, color, true)
        Enter.DONE -> icons.check(c, k.cx, k.cy, color)
    }

    /** The line a finger draws while sliding over letters: thin and faint at its tail. */
    private fun drawTrail(c: Canvas) {
        val line = touches.values.firstOrNull { it.mode == Mode.DRAW }?.trace ?: return
        // The last stretch by distance, since fast screens report many more points.
        var from = line.size; var long = 0f
        while (from > 1 && long < 240f) { from--; long += kotlin.math.hypot(line[from][0] - line[from - 1][0], line[from][1] - line[from - 1][1]) }
        val n = line.size - from
        // Solid in a layer of its own, or the overlapping ends would show as dots.
        c.saveLayerAlpha(0f, 0f, full, height / d, 190)
        fill.style = Paint.Style.STROKE; fill.strokeCap = Paint.Cap.ROUND; fill.color = look.blue
        for (i in from until line.size) {
            val t = (i - from + 1f) / n
            fill.strokeWidth = .5f + 7f * t
            c.drawLine(line[i - 1][0], line[i - 1][1], line[i][0], line[i][1], fill)
        }
        fill.style = Paint.Style.FILL; c.restore()
    }

    private fun glyph(c: Canvas, t: String, x: Float, y: Float, grow: Float, color: Int, room: Float = 0f) {
        val s = m.scale * grow * this.grow * if (m.compact) .88f * minOf(1f, m.tall * 1.12f) else .98f
        val ch = t[0]
        val arabic = ch in '\u0600'..'\u06ff'
        when {
            // Joiners cannot be seen: a small gap between two lines, or a plus.
            ch == '\u200c' || ch == '\u200d' -> { fill.color = color; fill.strokeWidth = 1.7f; val w = 6.5f * s
                c.drawLine(x - w, y + 4 * s, x + w, y + 4 * s, fill); for (e in listOf(-w, w)) c.drawLine(x + e, y - 1 * s, x + e, y + 4.8f * s, fill); if (ch == '\u200d') c.drawLine(x, y - 5 * s, x, y + 4 * s, fill) }
            ch in 'ก'..'๎' && ch.category == CharCategory.NON_SPACING_MARK -> thaiLabel(c, ch, x, y, 20 * s, color)
            // The tones of Zhuyin are drawn for the top of a line, and as small as an accent.
            ch in "ˇˋˊ˙" -> thaiLabel(c, ch, x, y, 25 * s, color)
            // Signs need a letter to sit on.
            Character.getType(ch).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() } -> { text.textSize = 20 * s; val w = text.measureText("◌$t"); val fit = if (room > 0 && w > room) room / w else 1f; label(c, "◌$t", x, y + (if (arabic) 7f else 6.4f) * s, 20 * s * fit, color) }
            ch in '\u0900'..'\u0eff' || ch in '\u1780'..'\u17ff' -> { text.textSize = 20.5f * s; val w = text.measureText(t); val fit = if (room > 0 && w > room) room / w else 1f; label(c, t, x, y + 7f * s, 20.5f * s * fit, color) }
            arabic && ch.isLetter() -> label(c, t, x, y + 5.5f * s, 23 * s, color)
            ch.isLowerCase() -> label(c, t, x, y + 6.4f * s, 24 * s, color)
            ch.isLetter() -> label(c, t, x, y + 6.2f * s, 21.6f * s, color)
            else -> label(c, t, x, y + 7.4f * s, 22 * s, color)
        }
    }

    private fun drawCallout(c: Canvas, k: Key) {
        if (classic) {
            val x = neck(k); shade(c); fill.color = look.bubble; c.drawPath(path, fill); glyph(c, shown(k), x, k.y - 32 * m.scale, 1.42f, look.ink); return
        }
        val b = calloutBox(k)
        path.rewind(); path.addRoundRect(b, calloutRadius, calloutRadius, Path.Direction.CW)
        if (glass) { shadow.color = look.float; shadow.setShadowLayer(13f, 0f, 3f, if (look.dark) 0x52000000 else 0x26000000); c.drawPath(path, shadow) } else shade(c)
        fill.color = if (glass) look.float else look.bubble; c.drawPath(path, fill)
        glyph(c, shown(k), b.centerX(), b.centerY() + .8f * m.scale, 1.65f, look.ink)
    }
    /** Puts the outline of the classic bubble in [path]: wide above the key, and down around it. Returns the middle of its letter. */
    private fun neck(k: Key): Float {
        val s = m.scale; val out = 11 * s; val l = maxOf(k.x - out, 1.5f - left); val r = minOf(k.x + k.w + out, full - left - 1.5f)
        val t = k.y - 57 * s; val b = k.y - 11 * s; val rad = 15 * s; val kr = minOf(keyRadius, k.w / 2, k.h / 2); val kl = k.x; val rr = k.x + k.w; val kb = k.y + k.h; val neck = k.y + 5 * s
        path.rewind(); path.moveTo(l + rad, t); path.lineTo(r - rad, t); path.quadTo(r, t, r, t + rad); path.lineTo(r, b - 4 * s)
        path.cubicTo(r, b + 7 * s, rr, b + 5 * s, rr, neck); path.lineTo(rr, kb - kr); path.quadTo(rr, kb, rr - kr, kb)
        path.lineTo(kl + kr, kb); path.quadTo(kl, kb, kl, kb - kr); path.lineTo(kl, neck)
        path.cubicTo(kl, b + 5 * s, l, b + 7 * s, l, b - 4 * s); path.lineTo(l, t + rad); path.quadTo(l, t, l + rad, t); path.close()
        return (l + r) / 2
    }
    /** Since iOS 27 the pressed letter shows in a rounded square that floats over its key. Measured from a screenshot. */
    fun calloutBox(k: Key): RectF {
        val s = m.scale; val w = 57 * s; val b = k.y - 3.4f * s
        val x = (k.cx - w / 2).coerceIn(3f - left, maxOf(3f - left, full - left - w - 3))
        return RectF(x, b - 65 * s, x + w, b)
    }
    val calloutRadius get() = 14 * m.scale

    private fun shade(c: Canvas) {
        shadow.color = look.bubble; shadow.setShadowLayer(9f, 0f, 2f, if (look.dark) 0x66000000 else 0x38000000); c.drawPath(path, shadow)
    }

    private fun drawPopup(c: Canvas, p: Popup) {
        path.rewind(); path.addRoundRect(p.x, p.y, p.x + p.w, p.y + 66, 24f, 24f, Path.Direction.CW)
        if (!glass) { shade(c); fill.color = look.bubble; c.drawPath(path, fill) }
        p.items.forEachIndexed { i, t ->
            val x = p.x + 9 + (i + .5f) * p.cell
            val blue = typing == Lang.TH24 && layer == Layer.LETTERS && i == p.pick
            if (i == p.pick) { fill.color = if (blue) look.blue else if (glass) look.veil else look.pick; c.drawRoundRect(x - p.cell / 2, p.y + 9.5f, x + p.cell / 2, p.y + 56.5f, 10f, 10f, fill) }
            when {
                t.length > 1 && t[0] == '.' -> label(c, t, x, p.y + 39, 18f, look.ink)
                layer == Layer.EMOJI -> label(c, t, x, p.y + 44, 29f, 0xFF000000.toInt())
                else -> glyph(c, t, x, p.y + 33, .95f, if (blue) 0xFFFFFFFF.toInt() else look.ink)
            }
        }
    }

    /** The menu has room for five. With more, it starts at the one in use. */
    private val menuLangs get() = if (langs.size <= 5) langs else langs.indexOf(lang).coerceAtLeast(0).let { i -> List(5) { langs[(i + it) % langs.size] } }
    private val menuItems get() = listOf("Keyboard Settings…") + menuLangs.map { it.title } + listOf("Emoji", "Clipboard") + (if (lying) emptyList() else listOf("Resize Keyboard")) + "Other Keyboards…"
    private val menuRow get() = minOf(50.3f, (lift + m.keysBottom - 76) / menuItems.size) // Less on low screens, so that all of it fits.
    private val menuH get() = 10 + menuItems.size * menuRow + 62
    private val menuY get() = m.keysBottom + 4 - menuH

    private fun drawMenu(c: Canvas) {
        path.rewind(); path.addRoundRect(4.5f, menuY, 233.5f, menuY + menuH, 24f, 24f, Path.Direction.CW)
        if (!glass) { shade(c); fill.color = look.menu; c.drawPath(path, fill) }
        menuItems.forEachIndexed { i, t ->
            val y = menuY + 10 + i * menuRow
            val on = menuPick == i || (menuPick < 0 && t == lang.title)
            if (on) { fill.color = if (glass) look.veil else if (look.dark) 0xFF48484C.toInt() else 0xFFE9E9ED.toInt(); c.drawRoundRect(14f, y, 224f, y + menuRow - .3f, 25f, 25f, fill) }
            text.textAlign = Paint.Align.LEFT; text.textSize = 17f; text.letterSpacing = .02f; text.color = look.ink; c.drawText(t, 31f, y + menuRow / 2 + 6, text); text.letterSpacing = 0f
        }
        val y = menuY + 10 + menuItems.size * menuRow + 28
        for (i in -1..1) {
            val x = 119f + i * 73
            if (hand == i) { fill.color = if (glass) look.veil else if (look.dark) 0xFF48484C.toInt() else 0xFFE9E9ED.toInt(); c.drawRoundRect(x - 32, y - 20, x + 32, y + 20, 20f, 20f, fill) }
            icons.board(c, x, y, look.ink, i)
        }
    }

    // ---- Touch ----

    private enum class Mode { KEY, HELD, POPUP, TRACKPAD, BAR, MENU, GRID, SCROLL, FOUND, DRAW, CLIP, CLIP_SCROLL, MORE, PICK, PICK_SCROLL, SIZE, DONE }
    private inner class Touch(val id: Int, var x: Float, var y: Float) {
        var key: Key? = null
        var mode = Mode.KEY
        /** Started on 123 or shift: sliding to a key types it and goes back. */
        var slide = false
        var slot = -1
        /** Which of a kana key's letters: 0 its own, then left, up, right, down. */
        var flick = 0
        /** What is under the finger right after 123 was pressed. Letting go there does nothing. */
        var origin: Key? = null
        var step = 0
        val trace = arrayListOf(floatArrayOf(x, y))
        var clip: Clip? = null
        var ax = 0f; var ay = 0f
        val sx = x; val sy = y
        var wait: Runnable? = null
        fun later(ms: Long, block: () -> Unit) { stop(); wait = Runnable { block() }.also { timer.postDelayed(it, ms) } }
        private var due = 0L
        /** Like [later], but counts from when this step was due, so slow apps do not slow the rhythm. */
        fun next(ms: Long, block: () -> Unit) { val now = SystemClock.uptimeMillis(); due = maxOf(now, (if (now - due < 200) due else now) + ms); later(due - now, block) }
        fun stop() { wait?.let { timer.removeCallbacks(it) }; wait = null }
    }
    private val touches = LinkedHashMap<Int, Touch>()
    private var shiftHeld = false; private var shiftUsed = false; private var shiftAt = -1000L
    private var speed: VelocityTracker? = null

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        fun x(n: Int) = e.getX(n) / d
        fun y(n: Int) = e.getY(n) / d - lift
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { speed?.recycle(); speed = VelocityTracker.obtain() }
        speed?.addMovement(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> down(e.getPointerId(i), x(i), y(i))
            MotionEvent.ACTION_MOVE -> { for (n in 0 until e.pointerCount) touches[e.getPointerId(n)]?.let { t -> if (t.mode == Mode.DRAW) for (h in 0 until e.historySize) t.trace += floatArrayOf(e.getHistoricalX(n, h) / d, e.getHistoricalY(n, h) / d - lift) }
                for (n in 0 until e.pointerCount) touches[e.getPointerId(n)]?.let { t -> if (abs(t.x - x(n)) + abs(t.y - y(n)) > .1f) move(t, x(n), y(n)) } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> touches[e.getPointerId(i)]?.let { up(it, x(i), y(i)) }
            MotionEvent.ACTION_CANCEL -> { shiftHeld = false; reset() }
        }
        if (repeating && touches.values.none { it.mode == Mode.HELD && it.key?.kind == Kind.DELETE }) { repeating = false; host.deleted() }
        invalidate()
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        // The next finger finishes the key before it, so fast typing keeps its order.
        touches.values.filter { it.mode == Mode.KEY && it.key?.kind.let { k -> k == Kind.CHAR || k == Kind.SPACE || k == Kind.KANA } }.forEach { finish(it); it.mode = Mode.DONE }
        val t = Touch(id, x, y); touches[id] = t
        if (menu) { t.mode = Mode.MENU; menuMove(x, y); return }
        if (sizing) return sizeDown(t)
        if (layer == Layer.EMOJI) return paneDown(t)
        if (layer == Layer.CLIPS) return clipDown(t)
        if (layer == Layer.MORE) { t.mode = Mode.DONE; if (morePane.back(x, y)) { host.click(Click.MODIFIER); show(home()) } else { t.slot = morePane.at(x, y); if (t.slot >= 0) t.mode = Mode.MORE }; return }
        if (layer == Layer.PICKS) {
            picks.stop(); t.mode = Mode.DONE
            if (y < m.bar) { if (x > full - 60) { host.click(Click.MODIFIER); show(home()) } } else { t.slot = picks.at(x, y); t.mode = Mode.PICK }
            return
        }
        if (query != null && y < m.bar - 4) {
            t.mode = Mode.FOUND
            if (y < 0 && x > full - 54) { t.mode = Mode.DONE; host.click(Click.MODIFIER); search(null) }
            return
        }
        if (hand != 0 && (x < left || x > left + m.width)) { t.mode = Mode.DONE; host.click(Click.MODIFIER); host.hand(0); return }
        val k = board.at(x - left, if (above == Head.NONE && query == null && y >= 0) maxOf(y, m.bar) else y)
        if (k == null && y in 0f..m.bar && lang.converts && offer == null && query == null && home() != Layer.PAD) {
            if (x - left < m.width - 42) { picks.stop(); t.slot = picks.at(x - left, y); t.mode = Mode.PICK }
            else if (composing) { t.mode = Mode.DONE; host.click(Click.MODIFIER); show(Layer.PICKS) }
            else if (canPaste) { t.mode = Mode.BAR; t.slot = 3; t.later(held(450)) { if (t.mode == Mode.BAR) { t.mode = Mode.DONE; host.click(Click.MODIFIER); show(Layer.CLIPS) } } }
            else t.mode = Mode.DONE
            return
        }
        if (k == null && y in 0f..m.bar && above == Head.TOOLS && offer == null && home() != Layer.PAD) {
            t.mode = Mode.BAR; t.slot = ((x - left) / toolW).toInt().coerceIn(Tool.BAR.indices)
            when (val tool = Tool.BAR[t.slot]) {
                Tool.LEFT, Tool.RIGHT -> { host.click(Click.MODIFIER); step(t, if (tool == Tool.LEFT) -1 else 1, 380) }
                Tool.CLIPBOARD -> t.later(held(450)) { if (t.mode == Mode.BAR) { t.mode = Mode.DONE; host.click(Click.MODIFIER); show(Layer.CLIPS) } }
                else -> {}
            }
            return
        }
        if (k == null) {
            if (y in 0f..m.bar) { t.mode = Mode.BAR; t.slot = ((x - left) / slotW).toInt().coerceIn(0, if (canPaste) 3 else 2)
                if (offer != null || t.slot == 3) t.later(held(450)) { if (t.mode == Mode.BAR) { t.mode = Mode.DONE; host.click(Click.MODIFIER); show(Layer.CLIPS) } } } else t.mode = Mode.DONE
            return
        }
        t.key = k
        when (k.kind) {
            Kind.CHAR -> { host.click(Click.KEY); hold(t) }
            Kind.KANA, Kind.MARK -> host.click(Click.KEY)
            Kind.LEFT, Kind.RIGHT -> { host.click(Click.MODIFIER); t.mode = Mode.HELD; arrow(t, if (k.kind == Kind.LEFT) -1 else 1, 380) }
            Kind.SPACE -> { host.click(Click.SPACE); if (query == null && track) t.later(held(450)) { t.mode = Mode.TRACKPAD; t.ax = t.x; t.ay = t.y; invalidate() } }
            Kind.RETURN, Kind.MIC, Kind.HIDE, Kind.SWITCH, Kind.MORE, Kind.EMOJI -> { host.click(if (k.kind == Kind.RETURN) Click.RETURN else Click.MODIFIER); if (k.kind == Kind.MORE || k.kind == Kind.EMOJI && (k.strip || !globeKey)) t.later(held(400)) { openMenu(t) } }
            Kind.TOOL -> { t.mode = Mode.HELD; if (k.tool == Tool.LEFT || k.tool == Tool.RIGHT) { host.click(Click.MODIFIER); arrow(t, if (k.tool == Tool.LEFT) -1 else 1, 380) } }
            Kind.GLOBE -> { host.click(Click.MODIFIER); t.later(held(400)) { openMenu(t) } }
            Kind.DELETE -> { host.click(Click.DELETE); erase(0); t.mode = Mode.HELD; t.later(300) { repeat(t) } }
            Kind.LAYER -> { host.click(Click.MODIFIER)
                if (query == null && board.keys.none { it.kind == Kind.GLOBE || it.kind == Kind.EMOJI || it.kind == Kind.MORE }) t.later(held(600)) { if (t.key != null && t.key === t.origin) { show(home()); openMenu(t) } }
                show(k.to); t.key = board.at(x - left, y); t.origin = t.key; t.slide = true; t.mode = Mode.HELD }
            Kind.SHIFT -> {
                host.click(Click.MODIFIER)
                val now = SystemClock.uptimeMillis()
                shift = if (now - shiftAt < 320 && shift != Shift.LOCK) Shift.LOCK else if (shift == Shift.OFF) Shift.ON else Shift.OFF
                shiftAt = if (shift == Shift.LOCK) -1000L else now
                shiftHeld = true; shiftUsed = false; t.slide = true; t.mode = Mode.HELD
            }
        }
    }

    private fun step(t: Touch, by: Int, wait: Long) { host.cursor(by, 0); t.later(wait) { if (t.mode == Mode.BAR) step(t, by, 70) } }
    private fun arrow(t: Touch, by: Int, wait: Long) { host.cursor(by, 0); t.later(wait) { if (t.mode == Mode.HELD) arrow(t, by, 70) } }
    /** [bar]: from above the keys, where the clipboard's icon pastes and has to be held for the page. */
    private fun use(tool: Tool, bar: Boolean = true) {
        if (tool == Tool.LEFT || tool == Tool.RIGHT) return // Already done on touch.
        host.click(Click.MODIFIER)
        when (tool) {
            Tool.CLIPBOARD -> if (bar && canPaste) host.pasteLast() else show(Layer.CLIPS)
            Tool.ALL -> host.selectAll()
            Tool.HAND -> host.hand(if (hand == 0) 1 else if (hand > 0) -1 else 0)
            Tool.PASTE -> host.pasteLast()
            Tool.EMOJI -> show(Layer.EMOJI)
            Tool.SIZE -> resize()
            Tool.SETTINGS -> host.settings()
            else -> host.edit(tool)
        }
    }
    /** A tile behind the three dots. What changes the keys goes back to them, to see it. */
    private fun pick(t: More) {
        if (t.key == null) { if (t == More.UNDO || t == More.ALL) show(home()); if (t == More.SWITCH) { host.click(Click.MODIFIER); host.otherKeyboards() } else use(t.tool!!, bar = false); return }
        val s = prefs ?: return
        s.set(t.key, !s.on(t.key)); host.click(Click.MODIFIER)
        if (t.key in Settings.LIVE) show(home())
    }
    private fun erase(step: Int) { val q = query; if (q != null) search(q.dropLast(1)) else host.delete(step) }
    private var repeating = false
    /** Holding delete: letters, soon faster, then whole words. */
    private fun repeat(t: Touch) { repeating = true; t.step++; host.click(Click.DELETE); erase(t.step); t.next(((if (t.step > WORDS) 95 else if (t.step > 6) 40 else 60) * pace).toLong()) { repeat(t) } }

    private fun hold(t: Touch) {
        val k = t.key ?: return
        t.later(held(420)) {
            if (k.grouped) { open(t, k.text.map { it.toString() }, 0, left + k.cx, k.y); return@later }
            val own = shown(k); var more = Layouts.more(own, field, lang)
            // The symbol takes the letter's own place, under the finger. Its other forms stay around it.
            if (k.hint.isNotEmpty()) more = more.ifEmpty { listOf(own) }.map { if (it == own) k.hint else it }
            if (more.isNotEmpty() && query == null) { open(t, more, more.indexOf(k.hint.ifEmpty { own }).coerceAtLeast(0), left + k.cx, k.y) }
        }
    }
    private fun open(t: Touch, items: List<String>, pick: Int, cx: Float, keyTop: Float) {
        val cell = minOf(if (t.key?.grouped == true) 58f else 36.8f, (full - 24) / items.size)
        val w = items.size * cell + 18
        val x = (cx - 9 - (pick + .5f) * cell).coerceIn(3f, maxOf(3f, full - w - 3))
        popup = Popup(items, x, keyTop - 69, cell, pick); t.mode = Mode.POPUP; t.ax = t.x; invalidate()
    }
    private fun openMenu(t: Touch) { menu = true; menuPick = -1; t.mode = Mode.MENU; t.key = null; host.resized(); invalidate() }

    private fun move(t: Touch, x: Float, y: Float) {
        val dx = x - t.x; t.x = x; t.y = y
        when (t.mode) {
            Mode.KEY, Mode.HELD -> {
                if (t.key?.kind == Kind.KANA && !t.slide) {
                    val a = x - t.sx; val b = y - t.sy
                    t.flick = if (maxOf(abs(a), abs(b)) < 13 * m.scale) 0 else if (abs(a) > abs(b)) (if (a < 0) 1 else 3) else if (b < 0) 2 else 4
                    if (t.flick >= t.key!!.text.length) t.flick = 0
                    return
                }
                val k = board.at(x - left, y); val old = t.key
                if (slide && lang.draws && !t.slide && t.mode == Mode.KEY && old?.kind == Kind.CHAR && (old.text[0].isLetter() || lang.thai) && layer == Layer.LETTERS && query == null) {
                    t.trace += floatArrayOf(x, y)
                    // Far enough from where it started to be a drawing and not a sloppy tap.
                    if (kotlin.math.hypot(x - t.sx, y - t.sy) > 30 * m.scale && (!old.grouped || k !== board.at(t.sx - left, t.sy))) { t.stop(); t.mode = Mode.DRAW; t.key = null; return }
                }
                if (k === old) return
                if (old?.kind == Kind.TOOL) { t.stop(); t.mode = Mode.DONE; return } // Slid away: does nothing.
                if (old?.kind == Kind.DELETE || old?.kind == Kind.LEFT || old?.kind == Kind.RIGHT) { t.stop(); return }
                if (t.slide || (old?.kind == Kind.CHAR && k?.kind == Kind.CHAR)) {
                    t.key = k; t.stop(); t.mode = if (k?.kind == Kind.CHAR) Mode.KEY else Mode.HELD
                    if (k?.kind == Kind.CHAR) hold(t)
                }
            }
            // Near the edge of the screen the choices are not right over their key, so a finger that trembles must not choose another.
            Mode.POPUP -> if (t.ax.isNaN() || abs(x - t.ax) > 8) popup?.let { p -> t.ax = Float.NaN; p.pick = ((x - p.x - 9) / p.cell).toInt().coerceIn(0, p.items.size - 1) }
            Mode.TRACKPAD -> {
                val sx = ((x - t.ax) / stepX).toInt(); val sy = ((y - t.ay) / (stepX * 2.8f)).toInt()
                if (sx != 0 || sy != 0) { t.ax += sx * stepX; t.ay += sy * stepX * 2.8f; host.cursor(sx, sy) }
            }
            Mode.BAR -> if (y < -20 || y > m.bar + 20) { t.stop(); t.mode = Mode.DONE }
            // The menu can open right under the finger, which never lies still.
            Mode.MENU -> if (kotlin.math.hypot(x - t.sx, y - t.sy) > 12) menuMove(x, y)
            Mode.SIZE -> sizeMove(t)
            Mode.GRID -> if (abs(x - t.sx) > 7) { t.stop(); pane.pressed = null; t.mode = Mode.SCROLL }
            Mode.SCROLL -> pane.move(-dx)
            Mode.DRAW -> t.trace += floatArrayOf(x, y)
            Mode.CLIP -> if (abs(y - t.sy) > 7) { t.mode = Mode.CLIP_SCROLL; t.ay = y }
            Mode.MORE -> if (morePane.at(x, y) != t.slot) { t.slot = -1; t.mode = Mode.DONE }
            Mode.CLIP_SCROLL -> { clipPane.move(t.ay - y); t.ay = y }
            Mode.PICK -> { val up = layer == Layer.PICKS; if (abs(if (up) y - t.sy else x - t.sx) > 7) { t.mode = Mode.PICK_SCROLL; t.ay = y } }
            Mode.PICK_SCROLL -> if (layer == Layer.PICKS) { picks.move(t.ay - y); t.ay = y } else picks.move(-dx)
            Mode.FOUND -> foundScroll = (foundScroll - dx).coerceIn(0f, maxOf(0f, found.size * 44f + 16 - full))
            Mode.DONE -> {}
        }
    }

    private fun up(t: Touch, x: Float, y: Float) {
        t.x = x; t.y = y; t.stop(); touches.remove(t.id)
        when (t.mode) {
            Mode.KEY, Mode.HELD, Mode.POPUP -> finish(t)
            Mode.BAR -> if (offer != null) { host.click(Click.MODIFIER); host.paste(offer!!) } else if (above == Head.TOOLS) Tool.BAR.getOrNull(t.slot)?.let { use(it) } else if (t.slot == 3) { host.click(Click.MODIFIER); host.pasteLast() } else if (bar.size > t.slot) { host.click(Click.MODIFIER); host.suggestion(t.slot) }
            Mode.PICK -> if (t.slot in picks.items.indices) { host.click(Click.KEY); host.suggestion(t.slot); if (layer == Layer.PICKS) show(home()) }
            Mode.PICK_SCROLL -> { speed?.computeCurrentVelocity(1000); picks.fling((if (layer == Layer.PICKS) speed?.yVelocity else speed?.xVelocity).let { it ?: 0f } / d) }
            Mode.MENU -> menuUp(x, y, kotlin.math.hypot(x - t.sx, y - t.sy) <= 12)
            Mode.SIZE -> sizeUp()
            Mode.GRID -> { pane.pressed?.let { host.click(Click.KEY); host.emoji(it.text) }; pane.pressed = null }
            Mode.SCROLL -> { speed?.computeCurrentVelocity(1000); pane.fling((speed?.xVelocity ?: 0f) / d) }
            Mode.DRAW -> {
                val keys = board.keys.filter { it.kind == Kind.CHAR && it.row < 3 && (it.text[0].isLetter() || lang.thai) }
                val places = HashMap<Char, FloatArray>()
                for (k in keys) {
                    if (!k.grouped) { floatArrayOf(k.cx + left, k.cy).let { places[k.text[0]] = it; if (lang.thai) places[lang.up(k.text)[0]] = it }; continue }
                    // Between the printed letter and the middle of the key, so that aiming at either works.
                    for (i in 0 until k.text.length / 2) {
                        val cx = k.cx + left + k.w * (if (k.text.length == 2) 0f else if (i == 0) -.13f else .13f)
                        places[k.text[i]] = floatArrayOf(cx, k.cy + .12f * k.h); places[k.text[k.text.lastIndex - i]] = floatArrayOf(cx, k.cy - .12f * k.h)
                    }
                }
                host.drawn(t.trace, places, keys[1].cx - keys[0].cx)
                if (shift == Shift.ON) shift = Shift.OFF
            }
            Mode.MORE -> if (layer == Layer.MORE && morePane.at(x, y) == t.slot) morePane.item(t.slot)?.let { pick(it) }
            Mode.CLIP -> t.clip?.let { c ->
                host.click(Click.KEY)
                when (clipPane.part(x)) { 1 -> host.pin(c); 2 -> host.dropClip(c); else -> { host.paste(c); show(home()) } }
                clipsChanged()
            }
            Mode.CLIP_SCROLL -> { speed?.computeCurrentVelocity(1000); clipPane.fling((speed?.yVelocity ?: 0f) / d) }
            Mode.FOUND -> if (abs(x - t.sx) < 8 && y > 0) found.getOrNull(((x + foundScroll - 8) / 44).toInt())?.let { host.click(Click.KEY); host.emoji(it) }
            else -> {}
        }
        if (touches.values.none { it.slide }) shiftHeld = false
    }

    private fun finish(t: Touch) {
        t.stop()
        val k = t.key
        if (t.mode == Mode.POPUP) { val p = popup; popup = null; if (p != null) { if (layer == Layer.EMOJI) host.emoji(p.items[p.pick]) else type(p.items[p.pick], t) }; return }
        if (k == null || (t.origin === k)) return
        if (k.grouped) {
            val code = 'a' + Thai24.groups.indexOf(k.text)
            return type(if (k.text.length == 4 && t.x - left > k.cx) code.uppercase() else code.toString(), t)
        }
        when (k.kind) {
            Kind.KANA -> type(k.text[t.flick].toString(), t)
            Kind.MARK -> host.text("゛")
            Kind.CHAR -> { type(shown(k), t); if (preview && keysShown && layer != Layer.PAD) { lingering = k; timer.postDelayed({ if (lingering === k) { lingering = null; invalidate() } }, 60) } }
            Kind.SPACE -> { val q = query; if (q != null) search("$q ") else host.space(); if (layer == Layer.NUMBERS || layer == Layer.SYMBOLS) show(Layer.LETTERS) }
            Kind.RETURN -> if (query != null) found.firstOrNull()?.let { host.emoji(it) } else { host.enter(); if (layer == Layer.NUMBERS || layer == Layer.SYMBOLS) show(Layer.LETTERS) }
            Kind.EMOJI -> show(Layer.EMOJI)
            Kind.MIC -> host.mic()
            Kind.HIDE -> host.hide()
            Kind.SWITCH -> host.otherKeyboards()
            Kind.TOOL -> use(k.tool!!, bar = false)
            Kind.MORE -> show(Layer.MORE)
            Kind.GLOBE -> host.language(langs[(langs.indexOf(lang) + 1) % langs.size])
            Kind.SHIFT -> { shiftHeld = false; if (shiftUsed && shift == Shift.ON) shift = Shift.OFF }
            else -> {}
        }
    }

    private fun type(s: String, t: Touch) {
        val q = query
        if (shiftHeld) shiftUsed = true
        if (shift == Shift.ON && !(shiftHeld && !t.slide)) shift = Shift.OFF
        if (q != null) search(q + s) else host.text(s)
        if (t.slide && (layer == Layer.NUMBERS || layer == Layer.SYMBOLS)) show(Layer.LETTERS)
        else if ((s == "'" || s == "’") && layer == Layer.NUMBERS && !lang.rtl) show(Layer.LETTERS)
    }

    private fun menuMove(x: Float, y: Float) {
        val i = ((y - menuY - 10) / menuRow).let { if (it < 0 || y > menuY + menuH) -1 else it.toInt().coerceAtMost(menuItems.size) }
        menuPick = if (x in 4f..234f && i in 0..menuItems.size) i else -1
    }
    private fun menuUp(x: Float, y: Float, still: Boolean) {
        val pick = menuPick
        val onGlobe = still || y > m.keysBottom && x < 90 * m.scale
        if (pick < 0 && onGlobe && !menuTouched) { menuTouched = true; return } // Let go right away: stay open for a tap.
        menu = false; menuTouched = false; menuPick = -1; host.resized()
        if (pick < 0) return
        host.click(Click.MODIFIER)
        val item = menuItems.getOrNull(pick)
        menuLangs.firstOrNull { it.title == item }?.let { return host.language(it) }
        when (item) {
            "Keyboard Settings…" -> host.settings()
            "Emoji" -> show(Layer.EMOJI)
            "Clipboard" -> show(Layer.CLIPS)
            "Resize Keyboard" -> resize()
            "Other Keyboards…" -> host.otherKeyboards()
            null -> host.hand(if (x < 82) -1 else if (x > 156) 1 else 0)
        }
    }
    private var menuTouched = false

    private fun clipDown(t: Touch) {
        clipPane.stop(); t.mode = Mode.DONE
        when (clipPane.hit(t.x, t.y)) {
            ClipPane.Hit.ABC -> { host.click(Click.MODIFIER); show(home()) }
            ClipPane.Hit.DELETE -> { host.click(Click.DELETE); host.delete(0); t.mode = Mode.HELD; t.key = board.keys.first { it.kind == Kind.DELETE }; t.later(300) { repeat(t) } }
            ClipPane.Hit.CLEAR -> { host.click(Click.MODIFIER); host.dropClip(null); clipsChanged() }
            ClipPane.Hit.LIST -> { t.clip = clipPane.at(t.y); t.mode = Mode.CLIP }
            ClipPane.Hit.NONE -> {}
        }
    }

    private fun paneDown(t: Touch) {
        pane.stop(); t.mode = Mode.DONE
        when (pane.hit(t.x, t.y)) {
            EmojiPane.Hit.SEARCH -> { host.click(Click.MODIFIER); show(Layer.LETTERS); search("") }
            EmojiPane.Hit.ABC -> { host.click(Click.MODIFIER); show(home()) }
            EmojiPane.Hit.DELETE -> { host.click(Click.DELETE); host.delete(0); t.mode = Mode.HELD; t.key = board.keys.first { it.kind == Kind.DELETE }; t.later(300) { repeat(t) } }
            EmojiPane.Hit.GROUPS -> pane.group(t.x)
            EmojiPane.Hit.GRID -> {
                t.mode = Mode.GRID
                pane.emoji(t.x, t.y)?.let { (e, cx, top) ->
                    pane.pressed = e
                    if (e.tones.isNotEmpty()) t.later(held(420)) { pane.pressed = null; open(t, listOf(e.text) + e.tones, 0, cx, top) }
                }
            }
            EmojiPane.Hit.NONE -> {}
        }
    }

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); reset() }
}
