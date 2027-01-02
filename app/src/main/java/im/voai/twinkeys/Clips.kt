package im.voai.twinkeys

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.widget.OverScroller
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class Clip(val text: String, val time: Long, var pinned: Boolean)

/** Text copied on this phone. Kept in the app's private storage: 25 entries, as long as [Settings.KEEP] says unless pinned. */
class ClipStore(private val context: Context, private val settings: Settings) {
    private val file = File(context.filesDir, "clips.json")
    private val board = context.getSystemService(ClipboardManager::class.java)
    private val clips = ArrayList<Clip>()
    private var seen = 0L
    private var last: Clip? = null
    /** What was copied in the last ten minutes, until it is pasted from the keyboard. */
    val fresh get() = last?.takeIf { it in clips && System.currentTimeMillis() - it.time < 10 * 60_000 }
    val any get() = board.hasPrimaryClip()
    /** The text on the phone's clipboard, or null for a picture. */
    fun now() = runCatching { board.primaryClip?.getItemAt(0)?.text?.toString() }.getOrNull()
    fun used() { last = null }
    var changed: (() -> Unit)? = null
    private val listener = ClipboardManager.OnPrimaryClipChangedListener { look(); changed?.invoke() }

    init {
        runCatching { val a = JSONArray(file.readText()); for (i in 0 until a.length()) a.getJSONObject(i).let { clips += Clip(it.getString("t"), it.getLong("d"), it.getBoolean("p")) } }
        seen = settings.store.getLong("clip", 0)
        board.addPrimaryClipChangedListener(listener)
    }
    fun close() = board.removePrimaryClipChangedListener(listener)

    fun look() {
        if (!settings.on(Settings.CLIPS)) return
        runCatching {
            val c = board.primaryClip ?: return
            if (c.description.timestamp == seen) return
            seen = c.description.timestamp; settings.store.edit().putLong("clip", seen).apply()
            last = null
            // Password managers mark what they copy. That is never kept.
            if (c.description.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true || c.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return
            val t = c.getItemAt(0)?.text?.toString()?.trim() ?: return
            if (t.isNotEmpty() && t.length <= 20_000) { add(t, seen.takeIf { it > 1_600_000_000_000 } ?: System.currentTimeMillis()); last = clips[0]; changed?.invoke() }
        }
    }
    fun add(text: String, time: Long = System.currentTimeMillis()) {
        val was = clips.firstOrNull { it.text == text }; clips.remove(was)
        clips.add(0, Clip(text, time, was?.pinned ?: false)); save()
    }
    fun list(): List<Clip> {
        val old = System.currentTimeMillis() - Settings.HOURS[settings.at(Settings.KEEP)] * 3600_000L
        if (clips.removeAll { !it.pinned && it.time < old }) save()
        return clips.sortedByDescending { it.pinned }
    }
    fun pin(c: Clip) { c.pinned = !c.pinned; save() }
    fun remove(c: Clip) { clips.remove(c); save() }
    fun clear() { clips.removeAll { !it.pinned }; save() }
    private fun save() {
        while (clips.count { !it.pinned } > 25) clips.remove(clips.last { !it.pinned })
        runCatching { file.writeText(JSONArray().apply { clips.forEach { put(JSONObject().put("t", it.text).put("d", it.time).put("p", it.pinned)) } }.toString()) }
        changed?.invoke()
    }
}

/** The clipboard page. */
class ClipPane(private val view: BoardView) {
    var clips: List<Clip> = emptyList()
    private var width = 0f; private var m = Metrics(393f, false)
    private var scroll = 0f
    private val scroller = OverScroller(view.context)
    private val row = 48f
    private val head = 28f
    private val top = 44f
    private val bottom get() = m.keysBottom + if (m.compact) 0f else 8f
    private val barY get() = m.keysBottom + m.iconY + 2
    private val most get() = maxOf(0f, tall - (bottom - top))
    /** What is in the list and where it starts: a [Clip], or the heading over some of them. */
    private var lines: List<Pair<Any, Float>> = emptyList()
    private var tall = 0f

    fun open(width: Float, m: Metrics, clips: List<Clip>) { this.width = width; this.m = m; update(clips); scroll = 0f }
    fun update(c: List<Clip>) {
        clips = c; val (pinned, recent) = c.partition { it.pinned }; val all = ArrayList<Pair<Any, Float>>(); tall = 0f
        for ((name, some) in listOf("Pinned" to pinned, "Recent" to recent)) if (some.isNotEmpty()) {
            // Without pins there is nothing to tell apart.
            if (pinned.isNotEmpty()) { all += name to tall; tall += head }
            for (x in some) { all += x to tall; tall += row }
        }
        lines = all; scroll = scroll.coerceIn(0f, most)
    }

    fun draw(c: Canvas, look: Look, text: TextPaint, icons: Icons) {
        text.textAlign = Paint.Align.LEFT; text.color = look.ink; text.textSize = 17f; text.isFakeBoldText = true; text.letterSpacing = .02f
        c.drawText("Clipboard", 20f, 30f, text); text.isFakeBoldText = false
        if (clips.any { !it.pinned }) { text.textAlign = Paint.Align.RIGHT; text.color = look.blue; c.drawText("Clear", width - 20, 30f, text) }
        if (clips.isEmpty()) { text.textAlign = Paint.Align.CENTER; text.color = look.soft; text.textSize = 15f; c.drawText("Text you copy shows up here", width / 2, (top + bottom) / 2, text) }
        c.save(); c.clipRect(0f, top, width, bottom)
        for ((clip, at) in lines) {
            val y = top + at - scroll
            if (y > bottom || y + row < top) continue
            if (clip !is Clip) { text.textAlign = Paint.Align.LEFT; text.color = look.soft; text.textSize = 13.5f; c.drawText(clip as String, 22f, y + head - 9, text); continue }
            text.color = look.key; if (view.glass) text.alpha = if (look.dark) 150 else 215
            c.drawRoundRect(10f, y + 2, width - 10, y + row - 2, 13f, 13f, text)
            text.textAlign = Paint.Align.LEFT; text.color = look.ink; text.textSize = 16f
            val line = clip.text.take(200).replace('\n', ' ')
            c.drawText(if (text.measureText(line) <= width - 135) line else line.take(text.breakText(line, true, width - 150, null)).trimEnd() + "…", 24f, y + row / 2 + 5.5f, text)
            icons.pin(c, width - 76, y + row / 2, if (clip.pinned) look.blue else look.faint, clip.pinned)
            icons.cross(c, width - 34, y + row / 2, look.faint)
        }
        c.restore(); text.letterSpacing = 0f
        text.textAlign = Paint.Align.CENTER; text.color = look.ink; text.textSize = 16f; c.drawText("ABC", 32f, barY + 5.5f, text)
        icons.delete(c, width - 32, barY, look.ink)
    }

    enum class Hit { ABC, DELETE, CLEAR, LIST, NONE }
    fun hit(x: Float, y: Float) = when {
        y < top -> if (x > width - 90) Hit.CLEAR else Hit.NONE
        y < bottom -> Hit.LIST
        x < 70 -> Hit.ABC
        x > width - 70 -> Hit.DELETE
        else -> Hit.NONE
    }
    fun at(y: Float) = (y - top + scroll).let { p -> lines.lastOrNull { it.second <= p }?.takeIf { p < tall }?.first as? Clip }
    /** 0: the text, 1: the pin, 2: the cross. */
    fun part(x: Float) = if (x > width - 55) 2 else if (x > width - 98) 1 else 0
    fun move(dy: Float) { scroll = (scroll + dy).coerceIn(0f, most); view.invalidate() }
    fun stop() = scroller.forceFinished(true)
    fun fling(speed: Float) { scroller.fling(0, scroll.toInt(), 0, -speed.toInt(), 0, 0, 0, most.toInt()); view.postInvalidateOnAnimation() }
    fun tick() { if (scroller.computeScrollOffset()) { scroll = scroller.currY.toFloat(); view.postInvalidateOnAnimation() } }
}
