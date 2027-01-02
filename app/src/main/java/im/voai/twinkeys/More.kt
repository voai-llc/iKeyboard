package im.voai.twinkeys

import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint

/** A tile on the page behind the three dots. With a [key] it turns that setting on and off, otherwise it does what [tool] does. */
enum class More(val title: String, val tool: Tool? = null, val key: String? = null) {
    SIZE("Resize", Tool.SIZE), HAND("One-Handed", Tool.HAND), CLIPS("Clipboard", Tool.CLIPBOARD), ALL("Select All", Tool.ALL),
    DIGITS("Number Row", key = Settings.DIGITS), HINTS("Symbols", key = Settings.HINTS), WORDS("Predictions", key = Settings.PREDICT), SOUND("Sound", key = Settings.SOUND),
    HAPTIC("Vibration", key = Settings.HAPTIC), UNDO("Undo", Tool.UNDO), SWITCH("Keyboards"), SETTINGS("All Settings", Tool.SETTINGS)
}

/** The page behind the three dots. */
class MorePane(private val view: BoardView) {
    private var width = 0f; private var m = Metrics(393f, false); private var items: List<More> = emptyList()
    private val top = 44f
    private val barY get() = m.keysBottom + m.iconY + 2
    private val across get() = if (m.compact) 6 else 4
    private val cellW get() = (width - 16) / across
    private val cellH get() = (m.keysBottom - top) / ((items.size + across - 1) / across).coerceAtLeast(1)

    fun open(width: Float, m: Metrics, items: List<More>) { this.width = width; this.m = m; this.items = items }
    fun middle(t: More): Pair<Float, Float> { val i = items.indexOf(t); return 8 + (i % across + .5f) * cellW to top + (i / across + .5f) * cellH }
    fun at(x: Float, y: Float): Int {
        if (y < top || y >= m.keysBottom || x < 8 || x >= width - 8) return -1
        return (((y - top) / cellH).toInt() * across + ((x - 8) / cellW).toInt()).takeIf { it in items.indices } ?: -1
    }
    fun item(i: Int) = items.getOrNull(i)
    fun back(x: Float, y: Float) = y >= m.keysBottom && x < 70

    fun draw(c: Canvas, look: Look, text: TextPaint, icons: Icons, pressed: Int, hand: Int, on: (String) -> Boolean) {
        text.textAlign = Paint.Align.LEFT; text.color = look.ink; text.textSize = 17f; text.isFakeBoldText = true; text.letterSpacing = .02f
        c.drawText("Options", 20f, 30f, text); text.isFakeBoldText = false
        for ((i, t) in items.withIndex()) {
            val (x, mid) = middle(t); val h = minOf(46f, cellH - 20); val w = minOf(64f, cellW - 12); val y = mid - 8
            val lit = t.key?.let(on) ?: (t == More.HAND && hand != 0); val ink = if (lit) 0xFFFFFFFF.toInt() else look.ink
            text.color = if (lit) look.blue else look.key; if (view.glass && !lit) text.alpha = if (look.dark) 150 else 215
            c.drawRoundRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, 14f, 14f, text)
            if (i == pressed) { text.color = look.held; c.drawRoundRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, 14f, 14f, text) }
            c.save(); val s = minOf(1f, h / 36); c.scale(s, s, x, y)
            text.textAlign = Paint.Align.CENTER; text.color = ink; text.textSize = 17f
            when (t) {
                More.DIGITS -> c.drawText("123", x, y + 6, text); More.HINTS -> c.drawText("#+=", x, y + 6, text)
                More.WORDS -> icons.words(c, x, y, ink); More.SOUND -> icons.speaker(c, x, y, ink); More.HAPTIC -> icons.shaking(c, x, y, ink)
                More.SWITCH -> icons.swap(c, x, y - 1, ink); else -> icons.tool(c, t.tool!!, x, y, ink, hand)
            }
            c.restore()
            text.color = look.ink; text.textSize = 12f; val long = text.measureText(t.title); if (long > cellW - 4) text.textSize = 12f * (cellW - 4) / long
            c.drawText(t.title, x, y + h / 2 + 14, text)
        }
        text.letterSpacing = 0f; text.textAlign = Paint.Align.CENTER; text.color = look.ink; text.textSize = 16f; c.drawText("ABC", 32f, barY + 5.5f, text)
    }
}
