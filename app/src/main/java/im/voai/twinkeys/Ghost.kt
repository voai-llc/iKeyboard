package im.voai.twinkeys

import android.graphics.Paint
import android.os.Build
import android.view.inputmethod.CursorAnchorInfo
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The grey rest of a word, shown after the cursor. It is only drawn over the app, never put into its text,
 * so nothing can be sent that was not typed or accepted. Places are in points from the top left of the keyboard view.
 */
class Ghost(val text: String, val x: Float, val base: Float, val size: Float, val rtl: Boolean) {
    companion object {
        private const val LINKS_RIGHT_ONLY = "اأإآدذرزوؤةىء"

        /** Null when it cannot be shown well: the cursor is out of reach, or there is no room beside it. */
        fun place(info: CursorAnchorInfo, cursor: Int, typed: String, rest: String, viewX: Int, viewY: Int, width: Int, panelTop: Int, d: Float, gauge: Gauge? = null, fontScale: Float = 1f): Ghost? {
            if (info.selectionStart != cursor || info.selectionEnd != cursor) return null // News of an earlier letter.
            if (info.insertionMarkerFlags and CursorAnchorInfo.FLAG_HAS_VISIBLE_REGION == 0) return null
            val p = floatArrayOf(info.insertionMarkerHorizontal, info.insertionMarkerTop, info.insertionMarkerHorizontal, info.insertionMarkerBaseline, info.insertionMarkerHorizontal, info.insertionMarkerBottom)
            if (p.any { it.isNaN() }) return null
            info.matrix.mapPoints(p)
            for (i in p.indices) p[i] -= if (i % 2 == 0) viewX else viewY
            if (p[1] < 0 || p[5] > panelTop + 2 * d) return null
            val told = if (Build.VERSION.SDK_INT >= 34) info.textAppearanceInfo?.textSize ?: 0f else 0f
            val zoom = FloatArray(2).let { it[1] = 1f; info.matrix.mapVectors(it); hypot(it[0], it[1]) }
            val high = p[5] - p[1]
            // Compose and Chrome give the bottom of the cursor as the baseline. The real one has to be worked out.
            val noBase = p[5] - p[3] < high * .1f
            // A line of Roboto is 1.172 times its text size, .928 of that above the baseline. Lines can have more room than that.
            val size = if (told > 0) told * zoom else if (!noBase) minOf(high / 1.172f, (p[3] - p[1]) / .928f)
                else gauge?.size(info, typed)?.times(zoom)?.takeIf { it in high / 1.9f..high / 1.05f } ?: (16 * d * fontScale).coerceIn(high / 1.6f, high / 1.172f)
            val base = if (noBase) p[1] + (high - 1.172f * size) / 2 + .928f * size else p[3]
            if (size < 8 * d || size > 60 * d) return null
            val rtl = typed.last() in '\u0600'..'\u06ff'
            // Keeps Arabic letters joined to the ones already typed.
            val text = if (rtl && typed.last() !in LINKS_RIGHT_ONLY) "\u200d$rest" else rest
            val long = Paint().apply { textSize = size }.measureText(text)
            var from = 0f; var to = width * .84f // Chat apps often have a button at the end of the box.
            if (Build.VERSION.SDK_INT >= 33) info.editorBoundsInfo?.editorBounds?.let { b -> val r = android.graphics.RectF(b); info.matrix.mapRect(r); if (r.width() > 0) { from = r.left - viewX; to = r.right - viewX } }
            if (if (rtl) p[0] - long < from else p[0] + long > to) return null
            return Ghost(text, p[0] / d, base / d, size / d, rtl)
        }
    }
}

/** Works out the size of an app's text from how far the cursor moved while a word was typed. For apps that do not tell it. */
class Gauge {
    private val seen = java.util.TreeMap<Int, FloatArray>()
    private val paint = Paint().apply { textSize = 100f }

    fun clear() = seen.clear()
    fun add(info: CursorAnchorInfo) {
        val at = info.selectionStart
        if (at < 0 || at != info.selectionEnd || info.insertionMarkerHorizontal.isNaN()) return clear()
        // What came after this place has been deleted or changed.
        seen.tailMap(at, true).clear()
        seen[at] = floatArrayOf(info.insertionMarkerHorizontal, info.insertionMarkerTop)
        while (seen.size > 40) seen.pollFirstEntry()
    }
    /** Null until enough of [typed], the word that ends at the cursor, was seen being typed on one line. */
    fun size(info: CursorAnchorInfo, typed: String): Float? {
        val at = info.selectionStart; val here = seen[at] ?: return null
        val (from, was) = seen.subMap(at - typed.length, true, at, false).entries.firstOrNull { abs(it.value[1] - here[1]) < 1f } ?: return null
        val wide = (paint.measureText(typed) - paint.measureText(typed.dropLast(at - from))) / 100
        return if (wide < .4f) null else abs(here[0] - was[0]) / wide
    }
}
