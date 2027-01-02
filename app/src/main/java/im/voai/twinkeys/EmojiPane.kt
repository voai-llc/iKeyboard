package im.voai.twinkeys

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.widget.OverScroller
import kotlin.math.abs

class Emoji(val text: String, val name: String, val tones: List<String>)
class EmojiGroup(val title: String, val items: List<Emoji>)

object EmojiData {
    @Volatile var groups: List<EmojiGroup> = emptyList(); private set

    fun load(context: Context) {
        if (groups.isNotEmpty()) return
        val paint = Paint()
        val out = ArrayList<EmojiGroup>(); var title = ""; var items = ArrayList<Emoji>()
        context.assets.open("emoji.txt").bufferedReader().useLines { lines ->
            for (l in lines) {
                if (l.startsWith("#") && !l.contains('\t')) { if (title.isNotEmpty()) out += EmojiGroup(title, items); title = l.substring(1); items = ArrayList(); continue }
                val p = l.split('\t')
                // Leave out emoji this phone's font is too old to draw.
                if (paint.hasGlyph(p[0])) items.add(Emoji(p[0], p[1], p.getOrNull(2)?.split(' ')?.filter { paint.hasGlyph(it) } ?: emptyList()))
            }
        }
        out += EmojiGroup(title, items); groups = out
    }

    fun search(text: String): List<String> {
        val words = text.lowercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return groups.flatMap { it.items }.filter { e -> val parts = e.name.lowercase().split(' ', '-', ':'); words.all { w -> parts.any { it.startsWith(w) } } }.map { it.text }.take(40)
    }
}

/** The emoji page: a grid that scrolls sideways, with the groups along the bottom. */
class EmojiPane(private val view: BoardView) {
    private class Section(val title: String, val x: Float, val items: List<Emoji>, val rows: Int) { val columns = (items.size + rows - 1) / rows }
    private var rows = 5
    private var cell = 44f
    private var sections = emptyList<Section>()
    private var total = 0f
    private var width = 0f; private var m = Metrics(393f, false)
    private val scroller = OverScroller(view.context)
    private val gray = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    private val marks = listOf("", "", "🐻", "🍔", "⚽", "🚗", "💡", "🔣", "🏳️")
    private val probe = Paint()
    var scroll = 0f
    var pressed: Emoji? = null

    private val top get() = 70f * m.scale
    private val bottom get() = m.keysBottom + (if (m.compact) 0f else minOf(14f * m.scale, m.iconY - 12).coerceAtLeast(0f))
    private val rowH get() = (bottom - top) / rows
    private val barY get() = m.keysBottom + m.iconY + 4

    fun open(width: Float, m: Metrics, recent: List<String>) {
        this.width = width; this.m = m; cell = 44f * m.scale
        rows = if (bottom - top < 190) 4 else 5
        val all = EmojiData.groups.flatMap { it.items }.associateBy { it.text }
        var x = 10f
        sections = (listOf(EmojiGroup("FREQUENTLY USED", recent.filter { probe.hasGlyph(it) }.map { all[it] ?: Emoji(it, "", emptyList()) })) + EmojiData.groups).map { g ->
            Section(g.title, x, g.items, rows).also { x += it.columns * cell + if (g.items.isEmpty()) 0f else 18f }
        }
        total = x; scroll = 0f; scroller.forceFinished(true)
    }

    private fun current() = sections.indexOfLast { it.items.isNotEmpty() && it.x - 12 <= scroll }.coerceAtLeast(0)
    private fun markX(i: Int) = 66f + (width - 132f) * i / 8f

    fun draw(c: Canvas, look: Look, text: Paint, icons: Icons) {
        // Search field
        val s = m.scale
        text.color = look.veil
        c.drawRoundRect(12f, 10 * s, width - 12, 46 * s, 18 * s, 18 * s, text)
        val hint = if (look.dark) 0xFF98989F.toInt() else 0xFF7A7A80.toInt()
        icons.search(c, 30f, 28 * s, hint, .8f)
        text.color = hint; text.textAlign = Paint.Align.LEFT; text.textSize = 17f; c.drawText("Search Emoji", 44f, 28 * s + 6, text)
        c.save(); c.clipRect(0f, 48 * s, width, bottom)
        text.textSize = 12f; text.isFakeBoldText = true
        sections.forEachIndexed { i, g ->
            if (g.items.isEmpty()) return@forEachIndexed
            val end = g.x + g.columns * cell - scroll
            if (end < 0 || g.x - scroll > width) return@forEachIndexed
            text.textAlign = Paint.Align.LEFT; text.color = hint; text.isFakeBoldText = true; text.textSize = 12f
            c.drawText(g.title, maxOf(g.x - scroll + 5, minOf(15f, end - text.measureText(g.title))), 63 * s, text)
            text.isFakeBoldText = false; text.textAlign = Paint.Align.CENTER; text.color = 0xFF000000.toInt(); text.textSize = minOf(rowH * .76f, 32f * s)
            val first = ((scroll - g.x) / cell).toInt().coerceAtLeast(0); val last = minOf(g.columns - 1, ((scroll + width - g.x) / cell).toInt())
            for (col in first..last) for (row in 0 until rows) {
                val e = g.items.getOrNull(col * rows + row) ?: break
                val x = g.x + col * cell - scroll; val y = top + row * rowH
                if (e === pressed) { text.color = look.pick; c.drawRoundRect(x + 2, y + 1, x + cell - 2, y + rowH - 1, 9f, 9f, text); text.color = 0xFF000000.toInt() }
                c.drawText(e.text, x + cell / 2, y + rowH / 2 + text.textSize * .36f, text)
            }
        }
        text.isFakeBoldText = false
        c.restore()
        text.textAlign = Paint.Align.CENTER; text.color = look.ink; text.textSize = 16f; c.drawText("ABC", 32f, barY + 5.5f, text)
        icons.delete(c, width - 32, barY, look.ink)
        val now = current()
        for (i in 0..8) {
            val x = markX(i)
            if (i == now) { text.color = look.pick; c.drawCircle(x, barY, 14f, text) }
            when (i) {
                0 -> icons.clock(c, x, barY, hint, .68f)
                1 -> icons.smile(c, x, barY, hint, .68f)
                else -> { text.color = 0xFF000000.toInt(); text.colorFilter = gray; text.alpha = 150; text.textSize = 15f; c.drawText(marks[i], x, barY + 5.4f, text); text.colorFilter = null; text.alpha = 255 }
            }
        }
    }

    enum class Hit { SEARCH, GRID, ABC, DELETE, GROUPS, NONE }
    fun hit(x: Float, y: Float): Hit = when {
        y < 48 * m.scale -> Hit.SEARCH
        y < bottom -> Hit.GRID
        x < 54 -> Hit.ABC
        x > width - 54 -> Hit.DELETE
        else -> Hit.GROUPS
    }
    /** The emoji under a finger, with the middle of its cell. */
    fun emoji(x: Float, y: Float): Triple<Emoji, Float, Float>? {
        val row = ((y - top) / rowH).toInt(); if (y < top || row >= rows) return null
        for (g in sections) {
            val col = ((x + scroll - g.x) / cell); if (col < 0 || col >= g.columns) continue
            val e = g.items.getOrNull(col.toInt() * rows + row) ?: return null
            return Triple(e, g.x + (col.toInt() + .5f) * cell - scroll, top + row * rowH)
        }
        return null
    }
    fun group(x: Float) { val i = (0..8).minByOrNull { abs(markX(it) - x) }!!; sections.getOrNull(i)?.let { scroller.forceFinished(true); move(it.x - 10 - scroll) } }
    fun move(dx: Float) { scroll = (scroll + dx).coerceIn(0f, maxOf(0f, total - width)); view.invalidate() }
    fun stop() = scroller.forceFinished(true)
    fun fling(speed: Float) { scroller.fling(scroll.toInt(), 0, -speed.toInt(), 0, 0, maxOf(0f, total - width).toInt(), 0, 0); view.postInvalidateOnAnimation() }
    fun tick() { if (scroller.computeScrollOffset()) { scroll = scroller.currX.toFloat(); view.postInvalidateOnAnimation() } }
}
