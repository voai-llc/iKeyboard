package im.voai.twinkeys

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Light colours are sampled from Apple's guide pictures. [tint] colours the whole keyboard, [accent] replaces the blue. */
class Look(val dark: Boolean, private val tint: Int? = null, accent: Int? = null, black: Boolean = false) {
    private fun mix(a: Int, much: Float): Int {
        val t = tint ?: return a
        fun part(s: Int) = ((a shr s and 255) * (1 - much) + (t shr s and 255) * much).toInt() shl s
        return (a and 0xFF000000.toInt()) or part(16) or part(8) or part(0)
    }
    val panel = if (black) 0xFF000000.toInt() else if (dark) mix(0xFF1C1C1E.toInt(), .26f) else mix(0xFFE2E3E8.toInt(), .30f)
    val edge = if (dark) 0x26FFFFFF else 0x66FFFFFF
    val key = if (black) 0xFF2A2A2C.toInt() else if (dark) mix(0xFF404042.toInt(), .32f) else mix(0xFFFFFFFF.toInt(), .05f)
    /** Shift, delete and others, for styles where they are darker than the letters. */
    val side = if (black) 0xFF17171A.toInt() else if (dark) mix(0xFF2D2D30.toInt(), .30f) else mix(0xFFC9CBD3.toInt(), .42f)
    /** The small symbols on the letters. */
    val hint = if (dark) 0xB3EBEBF5.toInt() else 0xA63C3C43.toInt()
    val held = if (black) 0xFF161618.toInt() else if (dark) mix(0xFF2C2C2E.toInt(), .28f) else mix(0xFFDDDEE3.toInt(), .36f)
    val ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    val soft = if (dark) 0xFFD5D5DA.toInt() else 0xFF2A2A2D.toInt()
    val faint = if (dark) 0xFF8E8E93.toInt() else 0xFFADAEB4.toInt()
    val line = if (dark) 0x33FFFFFF else 0x24000000
    val bubble = if (dark) mix(0xFF505053.toInt(), .32f) else mix(0xFFFFFFFF.toInt(), .05f)
    val pick = if (dark) mix(0xFF77777B.toInt(), .32f) else mix(0xFFDDDDE2.toInt(), .36f)
    val pill = key
    val menu = if (dark) mix(0xFF2F2F32.toInt(), .22f) else mix(0xFFFAFAFC.toInt(), .06f)
    val veil = if (dark) 0x33FFFFFF else 0x1F1C1C30
    val blue = accent ?: if (dark) 0xFF0091FF.toInt() else 0xFF0088FF.toInt()
    /** What the glass panel is made of. Light is darker than it should look, so that over a white app it comes out as Apple's grey. */
    fun tone(live: Boolean) = if (dark) panel else mix(if (live) 0xFFD3D4DC.toInt() else 0xFFDEDFE4.toInt(), .34f)
    /** Behind the letter that floats over its key, and behind menus. */
    val float = if (dark) mix(0xFF3A3A3E.toInt(), .28f) else mix(0xFFFFFFFF.toInt(), .05f)

    companion object {
        /** In the order of [Settings.COLOR] after Classic, Match Wallpaper and Black, and of [Settings.ACCENT] after Automatic. */
        val TINTS = listOf(0xFF0A84FF, 0xFF7A5CFF, 0xFFFF4F8B, 0xFFF0443E, 0xFFFF8A1F, 0xFF22B455).map { it.toInt() }
        /** The phone's own colour, taken from its wallpaper. */
        fun wallpaper(c: android.content.Context) = if (android.os.Build.VERSION.SDK_INT >= 31) c.getColor(android.R.color.system_accent1_500) else null
        fun of(c: android.content.Context, s: Settings, night: Boolean): Look {
            val color = s.at(Settings.COLOR); val black = color == 2
            val dark = black || when (s.theme) { "light" -> false; "dark" -> true; else -> night }
            val tint = when (color) { 0, 2 -> null; 1 -> wallpaper(c); else -> TINTS[color - 3] }
            val accent = when (val a = s.at(Settings.ACCENT)) { 0 -> tint; 1 -> null; TINTS.size + 1 -> 0xFF76767C.toInt(); else -> TINTS[a - 1] }
            return Look(dark, tint, accent, black)
        }
    }
}

/** Icons drawn by hand, in points around (0, 0). */
class Icons {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val r = RectF()

    private inline fun draw(c: Canvas, x: Float, y: Float, s: Float, color: Int, width: Float, block: () -> Unit) {
        p.color = color; p.strokeWidth = width * .95f; p.style = Paint.Style.STROKE; path.rewind()
        c.save(); c.translate(x, y); c.scale(s, s); block(); c.restore()
    }

    fun shift(c: Canvas, x: Float, y: Float, color: Int, fill: Boolean, lock: Boolean) = draw(c, x, y + if (lock) -1.5f else 0f, 1f, color, 1.6f) {
        path.moveTo(0f, -7.3f); path.lineTo(9f, 1.7f); path.lineTo(4.4f, 1.7f); path.lineTo(4.4f, 8.6f)
        path.lineTo(-4.4f, 8.6f); path.lineTo(-4.4f, 1.7f); path.lineTo(-9f, 1.7f); path.close()
        if (fill) p.style = Paint.Style.FILL_AND_STROKE
        c.drawPath(path, p)
        if (lock) c.drawLine(-4.4f, 12.2f, 4.4f, 12.2f, p.apply { strokeWidth = 2.2f })
    }

    fun delete(c: Canvas, x: Float, y: Float, color: Int, s: Float = 1f) = draw(c, x, y, s, color, 1.6f) {
        path.moveTo(-2.9f, -7f); path.lineTo(6.4f, -7f); path.quadTo(9f, -7f, 9f, -4.4f); path.lineTo(9f, 6.2f); path.quadTo(9f, 8.8f, 6.4f, 8.8f)
        path.lineTo(-2.9f, 8.8f); path.quadTo(-4.1f, 8.8f, -4.9f, 7.9f); path.lineTo(-9.2f, 2.1f); path.quadTo(-10f, .9f, -9.2f, -.3f)
        path.lineTo(-4.9f, -6.1f); path.quadTo(-4.1f, -7f, -2.9f, -7f); path.close()
        c.drawPath(path, p)
        c.drawLine(-1.4f, -2.3f, 4.6f, 4.1f, p); c.drawLine(4.6f, -2.3f, -1.4f, 4.1f, p)
    }

    fun enter(c: Canvas, x: Float, y: Float, color: Int, s: Float = 1f) = draw(c, x, y, s, color, 1.7f) {
        path.moveTo(1.9f, -8.2f); path.lineTo(6.2f, -8.2f); path.quadTo(9f, -8.2f, 9f, -5.4f); path.lineTo(9f, -1f); path.quadTo(9f, 1.8f, 6.2f, 1.8f)
        path.lineTo(-8.8f, 1.8f); path.moveTo(-3f, -4f); path.lineTo(-8.8f, 1.8f); path.lineTo(-3f, 7.4f)
        c.drawPath(path, p)
    }

    fun search(c: Canvas, x: Float, y: Float, color: Int, s: Float = 1f) = draw(c, x, y, s, color, 2f) {
        c.drawCircle(-1.6f, -1.6f, 6.2f, p); c.drawLine(3f, 3f, 8f, 8f, p)
    }

    fun arrow(c: Canvas, x: Float, y: Float, color: Int, up: Boolean) = draw(c, x, y, 1f, color, 2.2f) {
        if (up) c.rotate(-90f)
        c.drawLine(-8f, 0f, 8f, 0f, p); path.moveTo(1.6f, -6.6f); path.lineTo(8.2f, 0f); path.lineTo(1.6f, 6.6f); c.drawPath(path, p)
    }

    fun check(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 2.2f) {
        path.moveTo(-7f, .8f); path.lineTo(-2.3f, 6f); path.lineTo(7f, -6.4f); c.drawPath(path, p)
    }

    fun chevron(c: Canvas, x: Float, y: Float, color: Int, right: Boolean) = draw(c, x, y, 1f, color, 2.4f) {
        val d = if (right) 1f else -1f
        path.moveTo(-4f * d, -8f); path.lineTo(4f * d, 0f); path.lineTo(-4f * d, 8f); c.drawPath(path, p)
    }

    fun smile(c: Canvas, x: Float, y: Float, color: Int, s: Float = 1f) = draw(c, x, y, s, color, 1.75f) {
        c.drawCircle(0f, 0f, 12.6f, p)
        p.style = Paint.Style.FILL
        r.set(-5.7f, -4.9f, -2.2f, -1f); c.drawOval(r, p); r.set(2.2f, -4.9f, 5.7f, -1f); c.drawOval(r, p)
        path.fillType = Path.FillType.EVEN_ODD // The teeth are a hole in the mouth.
        path.moveTo(-8.5f, .9f); path.quadTo(0f, 4.1f, 8.5f, .9f); path.cubicTo(8.2f, 6f, 4.4f, 9.1f, 0f, 9.1f); path.cubicTo(-4.4f, 9.1f, -8.2f, 6f, -8.5f, .9f); path.close()
        path.moveTo(-7.2f, 2.3f); path.quadTo(0f, 4.5f, 7.2f, 2.3f); path.quadTo(7f, 3.5f, 6.2f, 4.4f); path.quadTo(0f, 6f, -6.2f, 4.4f); path.quadTo(-7f, 3.5f, -7.2f, 2.3f); path.close()
        c.drawPath(path, p); path.fillType = Path.FillType.WINDING
    }

    fun globe(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.6f) {
        c.drawCircle(0f, 0f, 12.7f, p); r.set(-6f, -12.7f, 6f, 12.7f); c.drawOval(r, p)
        c.drawLine(0f, -12.7f, 0f, 12.7f, p); c.drawLine(-12.7f, 0f, 12.7f, 0f, p)
        path.moveTo(-10.3f, -7.4f); path.quadTo(0f, -4.2f, 10.3f, -7.4f); path.moveTo(-10.3f, 7.4f); path.quadTo(0f, 4.2f, 10.3f, 7.4f); c.drawPath(path, p)
    }

    fun mic(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.75f) {
        r.set(-4.2f, -13.6f, 4.2f, 4.6f); c.drawRoundRect(r, 4.2f, 4.2f, p)
        path.moveTo(-8.7f, -1.6f); path.lineTo(-8.7f, .6f); path.cubicTo(-8.7f, 5.8f, -5f, 9f, 0f, 9f); path.cubicTo(5f, 9f, 8.7f, 5.8f, 8.7f, .6f); path.lineTo(8.7f, -1.6f)
        c.drawPath(path, p); c.drawLine(0f, 9f, 0f, 13.4f, p); c.drawLine(-5.6f, 13.4f, 5.6f, 13.4f, p)
    }

    /** A keyboard with an arrow under it: puts the keyboard away. */
    fun hide(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.75f) {
        r.set(-13.4f, -11.6f, 13.4f, 4.6f); c.drawRoundRect(r, 3.4f, 3.4f, p)
        path.moveTo(-4.4f, 9f); path.lineTo(0f, 12.8f); path.lineTo(4.4f, 9f); c.drawPath(path, p)
        c.drawLine(-4.6f, .4f, 4.6f, .4f, p); p.style = Paint.Style.FILL
        for (i in 0..3) { c.drawCircle(-7.8f + i * 5.2f, -7.2f, 1.15f, p) }
        for (i in 0..3) { c.drawCircle(-7.8f + i * 5.2f, -3.4f, 1.15f, p) }
    }

    /** A keyboard between two arrows: goes to another keyboard app. */
    fun swap(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.75f) {
        r.set(-13.4f, -11.6f, 13.4f, 4.6f); c.drawRoundRect(r, 3.4f, 3.4f, p)
        for (s in listOf(-1f, 1f)) { path.moveTo(5.4f * s, 7.4f); path.lineTo(9.2f * s, 10.6f); path.lineTo(5.4f * s, 13.8f) }
        c.drawPath(path, p); c.drawLine(-9f, 10.6f, 9f, 10.6f, p)
        c.drawLine(-4.6f, .4f, 4.6f, .4f, p); p.style = Paint.Style.FILL
        for (row in 0..1) for (i in 0..3) c.drawCircle(-7.8f + i * 5.2f, -7.2f + row * 3.8f, 1.15f, p)
    }

    /** Three dots: more options. */
    fun dots(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1f) { p.style = Paint.Style.FILL; for (i in -1..1) c.drawCircle(i * 7.6f, 0f, 2.35f, p) }
    /** The bar with three words. */
    fun words(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.75f) {
        r.set(-14f, -7.5f, 14f, 7.5f); c.drawRoundRect(r, 4f, 4f, p); for (i in -1..1) c.drawLine(i * 8.6f - 2f, 0f, i * 8.6f + 2f, 0f, p)
    }
    fun speaker(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.75f) {
        path.moveTo(-11f, -3.4f); path.lineTo(-6.6f, -3.4f); path.lineTo(-.8f, -8.4f); path.lineTo(-.8f, 8.4f); path.lineTo(-6.6f, 3.4f); path.lineTo(-11f, 3.4f); path.close(); c.drawPath(path, p)
        for (q in listOf(4.4f, 9f)) { r.set(-q - .4f, -q, q - .4f, q); r.offset(2f, 0f); c.drawArc(r, -42f, 84f, false, p) }
    }
    /** A phone that shakes. */
    fun shaking(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.75f) {
        r.set(-5f, -9.5f, 5f, 9.5f); c.drawRoundRect(r, 2.6f, 2.6f, p)
        for (s in listOf(-1f, 1f)) { c.drawLine(9f * s, -5f, 9f * s, 5f, p); c.drawLine(12.8f * s, -2.4f, 12.8f * s, 2.4f, p) }
    }
    fun tool(c: Canvas, t: Tool, x: Float, y: Float, color: Int, hand: Int) = when (t) {
        Tool.CLIPBOARD -> clipboard(c, x, y, color, .82f)
        Tool.HAND -> board(c, x, y, color, hand)
        Tool.LEFT, Tool.RIGHT -> draw(c, x, y, 1f, color, 1.8f) {
            val s = if (t == Tool.LEFT) -1f else 1f
            c.drawLine(-8f, 0f, 8f, 0f, p); path.moveTo(2.4f * s, -5.6f); path.lineTo(8f * s, 0f); path.lineTo(2.4f * s, 5.6f); c.drawPath(path, p)
        }
        Tool.EMOJI -> smile(c, x, y, color, .84f)
        Tool.PASTE -> draw(c, x, y, .82f, color, 2f) {
            path.moveTo(-3.8f, -9.6f); path.lineTo(-6.4f, -9.6f); path.quadTo(-9f, -9.6f, -9f, -7f); path.lineTo(-9f, 9.6f); path.quadTo(-9f, 12.2f, -6.4f, 12.2f)
            path.lineTo(6.4f, 12.2f); path.quadTo(9f, 12.2f, 9f, 9.6f); path.lineTo(9f, -7f); path.quadTo(9f, -9.6f, 6.4f, -9.6f); path.lineTo(3.8f, -9.6f)
            path.moveTo(0f, -2.6f); path.lineTo(0f, 7.2f); path.moveTo(-4f, 3.4f); path.lineTo(0f, 7.4f); path.lineTo(4f, 3.4f); c.drawPath(path, p)
            r.set(-3.9f, -12.2f, 3.9f, -7.2f); c.drawRoundRect(r, 1.8f, 1.8f, p)
        }
        // Two sheets.
        Tool.COPY -> draw(c, x, y, 1f, color, 1.7f) {
            r.set(-3.6f, -4.2f, 8.8f, 10f); c.drawRoundRect(r, 2.6f, 2.6f, p)
            path.moveTo(-6.6f, 5.6f); path.quadTo(-8.8f, 5.4f, -8.8f, 3f); path.lineTo(-8.8f, -7.4f); path.quadTo(-8.8f, -10f, -6.2f, -10f); path.lineTo(1.6f, -10f); path.quadTo(3.8f, -10f, 4.2f, -7.4f); c.drawPath(path, p)
        }
        // Scissors.
        Tool.CUT -> draw(c, x, y, 1f, color, 1.7f) {
            c.drawCircle(-5f, 6.6f, 3.1f, p); c.drawCircle(5f, 6.6f, 3.1f, p); c.drawLine(-3.5f, 3.8f, 5.2f, -10f, p); c.drawLine(3.5f, 3.8f, -5.2f, -10f, p)
        }
        Tool.UNDO, Tool.REDO -> draw(c, x, y, 1f, color, 1.8f) {
            if (t == Tool.REDO) c.scale(-1f, 1f)
            path.moveTo(-4.4f, -8.6f); path.lineTo(-9f, -4f); path.lineTo(-4.4f, .6f); path.moveTo(-9f, -4f); path.lineTo(3.4f, -4f)
            path.cubicTo(11f, -4f, 11f, 7.6f, 3.4f, 7.6f); path.lineTo(-2.6f, 7.6f); c.drawPath(path, p)
        }
        // Arrows to two corners.
        Tool.SIZE -> draw(c, x, y, 1f, color, 1.8f) {
            for (s in listOf(-1f, 1f)) { path.moveTo(1.8f * s, -1.8f * s); path.lineTo(8.4f * s, -8.4f * s); path.moveTo(2.4f * s, -8.4f * s); path.lineTo(8.4f * s, -8.4f * s); path.lineTo(8.4f * s, -2.4f * s) }
            c.drawPath(path, p)
        }
        // A corner frame around an A.
        Tool.ALL -> draw(c, x, y, 1f, color, 1.7f) {
            for (a in listOf(-1f, 1f)) for (b in listOf(-1f, 1f)) { path.moveTo(a * 10f, b * 5.6f); path.lineTo(a * 10f, b * 10f); path.lineTo(a * 5.6f, b * 10f) }
            c.drawPath(path, p); path.rewind(); path.moveTo(-4.3f, 5f); path.lineTo(0f, -5.4f); path.lineTo(4.3f, 5f); c.drawPath(path, p); c.drawLine(-2.8f, 1.6f, 2.8f, 1.6f, p)
        }
        // Two sliders, like on a mixing desk.
        Tool.SETTINGS -> draw(c, x, y, 1f, color, 1.75f) {
            c.drawLine(-10f, -4.6f, .4f, -4.6f, p); c.drawLine(7.2f, -4.6f, 10f, -4.6f, p); c.drawCircle(3.8f, -4.6f, 3.3f, p)
            c.drawLine(-10f, 4.6f, -7.2f, 4.6f, p); c.drawLine(-.4f, 4.6f, 10f, 4.6f, p); c.drawCircle(-3.8f, 4.6f, 3.3f, p)
        }
    }

    fun clipboard(c: Canvas, x: Float, y: Float, color: Int, s: Float = 1f) = draw(c, x, y, s, color, 1.65f) {
        path.moveTo(-3.8f, -9.6f); path.lineTo(-6.4f, -9.6f); path.quadTo(-9f, -9.6f, -9f, -7f); path.lineTo(-9f, 9.6f); path.quadTo(-9f, 12.2f, -6.4f, 12.2f)
        path.lineTo(6.4f, 12.2f); path.quadTo(9f, 12.2f, 9f, 9.6f); path.lineTo(9f, -7f); path.quadTo(9f, -9.6f, 6.4f, -9.6f); path.lineTo(3.8f, -9.6f); c.drawPath(path, p)
        r.set(-3.9f, -12.2f, 3.9f, -7.2f); c.drawRoundRect(r, 1.8f, 1.8f, p)
        c.drawLine(-4.6f, -1.6f, 4.6f, -1.6f, p); c.drawLine(-4.6f, 2.6f, 4.6f, 2.6f, p); c.drawLine(-4.6f, 6.8f, 1.4f, 6.8f, p)
    }

    fun pin(c: Canvas, x: Float, y: Float, color: Int, fill: Boolean) = draw(c, x, y, 1f, color, 1.5f) {
        path.moveTo(-3.8f, -8f); path.lineTo(3.8f, -8f); path.moveTo(-2.7f, -8f); path.lineTo(-2.7f, -2.2f); path.lineTo(-5.4f, 1.6f); path.lineTo(5.4f, 1.6f); path.lineTo(2.7f, -2.2f); path.lineTo(2.7f, -8f)
        if (fill) p.style = Paint.Style.FILL_AND_STROKE
        c.drawPath(path, p); c.drawLine(0f, 1.6f, 0f, 8.4f, p)
    }

    fun lock(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 2.2f) {
        path.moveTo(-5f, -2f); path.lineTo(-5f, -6f); path.cubicTo(-5f, -13f, 5f, -13f, 5f, -6f); path.lineTo(5f, -2f); c.drawPath(path, p)
        p.style = Paint.Style.FILL; r.set(-8.5f, -2f, 8.5f, 11f); c.drawRoundRect(r, 3f, 3f, p)
    }

    fun cross(c: Canvas, x: Float, y: Float, color: Int) = draw(c, x, y, 1f, color, 1.8f) { c.drawLine(-5f, -5f, 5f, 5f, p); c.drawLine(5f, -5f, -5f, 5f, p) }

    fun clock(c: Canvas, x: Float, y: Float, color: Int, s: Float) = draw(c, x, y, s, color, 2f) {
        c.drawCircle(0f, 0f, 12f, p); path.moveTo(0f, -7f); path.lineTo(0f, 1f); path.lineTo(5.5f, 3f); c.drawPath(path, p)
    }

    /** The keyboard pictures in the globe menu. [hand]: -1 left, 0 full, 1 right. */
    fun board(c: Canvas, x: Float, y: Float, color: Int, hand: Int) = draw(c, x, y, 1f, color, 1.7f) {
        r.set(-15f, -9f, 15f, 9f); c.drawRoundRect(r, 2.6f, 2.6f, p); p.style = Paint.Style.FILL
        val x0 = when (hand) { -1 -> -11f; 1 -> -4f; else -> -11f }; val n = if (hand == 0) 6 else 5; val step = if (hand == 0) 4.4f else 3.7f
        for (row in 0..1) for (i in 0 until n) c.drawCircle(x0 + i * step, -4.6f + row * 4f, 1.05f, p)
        c.drawRect(x0 + step * .6f, 3.4f, x0 + step * (n - 1.6f), 5.4f, p)
        if (hand != 0) { val d = -hand; path.moveTo(6.5f * d, 0f); path.lineTo(11.5f * d, -4.4f); path.lineTo(11.5f * d, 4.4f); path.close(); c.drawPath(path, p) }
    }
}
