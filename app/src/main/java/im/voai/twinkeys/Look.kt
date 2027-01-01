package im.voai.twinkeys

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** Light colours are sampled from Apple's guide pictures. */
class Look(val dark: Boolean) {
    val panel = if (dark) 0xFF1C1C1E.toInt() else 0xFFE2E3E8.toInt()
    val edge = if (dark) 0x26FFFFFF else 0x66FFFFFF
    val key = if (dark) 0xFF404042.toInt() else 0xFFFFFFFF.toInt()
    val held = if (dark) 0xFF2C2C2E.toInt() else 0xFFDDDEE3.toInt()
    val ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    val soft = if (dark) 0xFFD5D5DA.toInt() else 0xFF2A2A2D.toInt()
    val faint = if (dark) 0xFF8E8E93.toInt() else 0xFFADAEB4.toInt()
    val line = if (dark) 0x33FFFFFF else 0x24000000
    val bubble = if (dark) 0xFF505053.toInt() else 0xFFFFFFFF.toInt()
    val pick = if (dark) 0xFF77777B.toInt() else 0xFFDDDDE2.toInt()
    val pill = if (dark) 0xFF404042.toInt() else 0xFFFFFFFF.toInt()
    val menu = if (dark) 0xFF2F2F32.toInt() else 0xFFFAFAFC.toInt()
    val veil = if (dark) 0x33FFFFFF else 0x1F1C1C30
    val blue = if (dark) 0xFF0091FF.toInt() else 0xFF0088FF.toInt()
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
