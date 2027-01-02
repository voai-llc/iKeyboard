package im.voai.twinkeys

import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.widget.OverScroller

/** The ways to write what was typed in Japanese, Chinese or Thai with 24 keys: one line above the keys that slides, and a page with all of them. */
class Picks(private val view: BoardView) {
    var items: List<String> = emptyList(); private set
    /** What the space bar puts in, or -1. */
    var mark = -1; private set
    private var placed = false; private var line = FloatArray(1); private var cells: List<FloatArray> = emptyList()
    private var width = 0f; private var m = Metrics(393f, false); private var page = false
    private var scroll = 0f; private var size = 18f
    private val scroller = OverScroller(view.context)
    private val row get() = 46f * m.scale
    private val side = 42f
    private val bottom get() = m.keysBottom + m.strip * .5f
    private val most get() = if (items.isEmpty()) 0f else if (page) maxOf(0f, (cells.lastOrNull()?.get(1) ?: 0f) + row - (bottom - m.bar)) else maxOf(0f, line.last() - (width - side))

    fun set(items: List<String>, mark: Int) {
        if (items != this.items) { this.items = items; placed = false; scroll = 0f; scroller.forceFinished(true) }
        this.mark = mark; if (mark >= 0 && placed && !page) reveal()
    }
    fun open(page: Boolean) { this.page = page; scroll = 0f; placed = false }
    private fun reveal() { val a = line.getOrNull(mark) ?: return; val b = line.getOrNull(mark + 1) ?: return; if (a < scroll) scroll = a else if (b > scroll + width - side) scroll = b - width + side; scroll = scroll.coerceIn(0f, most) }
    private fun place(width: Float, m: Metrics, text: TextPaint) {
        if (placed && width == this.width && m === this.m) return
        this.width = width; this.m = m; text.textSize = size
        val w = items.map { maxOf(44f, text.measureText(it) + 24) }
        line = FloatArray(items.size + 1); line[0] = 7f; w.forEachIndexed { i, v -> line[i + 1] = line[i] + v }
        var x = 8f; var y = 0f
        cells = w.map { v -> val one = minOf(v + 6, width - 16); if (x + one > width - 8 && x > 8) { x = 8f; y += row }; floatArrayOf(x, y, one).also { x += one } }
        placed = true; if (mark >= 0 && !page) reveal()
    }
    private fun word(c: Canvas, s: String, x: Float, y: Float, room: Float, text: TextPaint) {
        text.textSize = size; val w = text.measureText(s); if (w > room) text.textSize = size * maxOf(.5f, room / w); c.drawText(s, x, y, text)
    }

    fun drawLine(c: Canvas, width: Float, m: Metrics, look: Look, text: TextPaint, pressed: Int) {
        text.letterSpacing = 0f; place(width, m, text); val y = m.bar / 2
        c.save(); c.clipRect(0f, 0f, width - side, m.bar); text.textAlign = Paint.Align.CENTER
        for (i in items.indices) {
            val a = line[i] - scroll; val b = line[i + 1] - scroll; if (b < 0 || a > width) continue
            if (i == pressed || i == mark) { text.color = if (i == pressed) look.held else if (view.glass) look.key else look.pill; c.drawRoundRect(a + 2, y - 18, b - 2, y + 18, 18f, 18f, text) }
            text.color = if (i == mark) look.ink else look.soft; word(c, items[i], (a + b) / 2, y + 6.5f, b - a - 12, text)
        }
        c.restore()
    }
    fun drawPage(c: Canvas, width: Float, m: Metrics, look: Look, text: TextPaint, pressed: Int) {
        text.letterSpacing = 0f; place(width, m, text); text.textAlign = Paint.Align.CENTER
        c.save(); c.clipRect(0f, m.bar, width, bottom)
        cells.forEachIndexed { i, r ->
            val y = m.bar + r[1] - scroll; if (y > bottom || y + row < m.bar) return@forEachIndexed
            if (i == pressed || i == mark) { text.color = if (i == pressed) look.held else if (view.glass) look.key else look.pill; c.drawRoundRect(r[0] + 2, y + 4, r[0] + r[2] - 2, y + row - 4, 16f, 16f, text) }
            text.color = look.ink; word(c, items[i], r[0] + r[2] / 2, y + row / 2 + 6.5f, r[2] - 8, text)
        }
        c.restore()
    }
    /** The one under a finger, or -1. */
    fun at(x: Float, y: Float): Int = if (!placed) -1 else if (!page) (if (x > width - side) -1 else items.indices.firstOrNull { x + scroll < line[it + 1] } ?: -1)
        else cells.indexOfFirst { val v = y - m.bar + scroll; y in m.bar..bottom && x >= it[0] && x < it[0] + it[2] && v >= it[1] && v < it[1] + row }
    fun move(by: Float) { scroll = (scroll + by).coerceIn(0f, most); view.invalidate() }
    fun stop() = scroller.forceFinished(true)
    fun fling(speed: Float) { scroller.fling(scroll.toInt(), 0, -speed.toInt(), 0, 0, most.toInt(), 0, 0); view.postInvalidateOnAnimation() }
    fun tick() { if (scroller.computeScrollOffset()) { scroll = scroller.currX.toFloat().coerceIn(0f, most); view.postInvalidateOnAnimation() } }
}
