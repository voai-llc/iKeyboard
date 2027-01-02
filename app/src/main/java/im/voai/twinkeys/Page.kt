package im.voai.twinkeys

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** What all pages of our settings share: the look of iPhone settings, with groups of rows. */
abstract class Page : Activity() {
    protected lateinit var settings: Settings
    protected lateinit var list: LinearLayout
    protected var dark = false
    protected val d get() = resources.displayMetrics.density
    protected fun Int.dp() = (this * d).toInt()
    protected val ink get() = if (dark) Color.WHITE else Color.BLACK
    protected val gray get() = if (dark) 0xFF98989F.toInt() else 0xFF6D6D72.toInt()
    protected val blue get() = if (dark) 0xFF0091FF.toInt() else 0xFF0A7AEB.toInt()
    protected val paper get() = if (dark) 0xFF1C1C1E.toInt() else Color.WHITE
    private val bold get() = Typeface.create(resources.getFont(R.font.inter_tight), 700, false)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        settings = Settings(this)
        dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { setBackgroundColor(if (dark) Color.BLACK else 0xFFF2F2F7.toInt()); addView(list); isFillViewport = true }
        window.setDecorFitsSystemWindows(false)
        scroll.setOnApplyWindowInsetsListener { _, i ->
            val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
            scroll.setPadding(b.left, b.top, b.right, b.bottom); WindowInsets.CONSUMED
        }
        setContentView(scroll)
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (dark) 0 else light, light)
    }

    protected fun round(color: Int, r: Float) = GradientDrawable().apply { cornerRadius = r * d; setColor(color) }
    protected fun text(s: String, size: Float, color: Int) = TextView(this).apply { text = s; textSize = size; setTextColor(color) }
    protected fun back() = list.addView(text("‹  Back", 17f, blue).apply { gravity = Gravity.CENTER_VERTICAL; minHeight = 48.dp(); setPadding(20.dp(), 8.dp(), 24.dp(), 0); setOnClickListener { finish() } }, LinearLayout.LayoutParams(-2, -2))
    protected fun title(s: String, about: String? = null) {
        list.addView(text(s, 34f, ink).apply { typeface = bold; setPadding(20.dp(), 4.dp(), 20.dp(), 4.dp()) })
        if (about != null) list.addView(text(about, 16f, gray).apply { setPadding(20.dp(), 0, 20.dp(), 6.dp()) })
    }

    protected fun group(title: String?, note: String?, into: LinearLayout = list, fill: LinearLayout.() -> Unit) {
        if (title != null) into.addView(text(title, 13f, gray).apply { setPadding(32.dp(), 22.dp(), 32.dp(), 7.dp()) })
        val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipToOutline = true; background = round(paper, 24f); fill() }
        into.addView(card, LinearLayout.LayoutParams(-1, -2).apply { marginStart = 16.dp(); marginEnd = 16.dp(); if (title == null) topMargin = 16.dp() })
        if (note != null) into.addView(text(note, 13f, gray).apply { setPadding(32.dp(), 8.dp(), 32.dp(), 0) })
    }
    /** Is told of every row that is made, for the search. */
    protected var seen: ((title: String, about: String?, row: LinearLayout) -> Unit)? = null
    /** A field to search in, with a cross that empties it. */
    protected fun searchField(about: String, text: String, change: (String) -> Unit): LinearLayout {
        val cross = text("✕", 17f, gray).apply { gravity = Gravity.CENTER; contentDescription = "Clear"; visibility = if (text.isEmpty()) View.GONE else View.VISIBLE }
        val field = android.widget.EditText(this).apply {
            tag = "search"; hint = about; setTextColor(ink); setHintTextColor(gray); textSize = 17f; background = null; setPadding(18.dp(), 12.dp(), 6.dp(), 12.dp())
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            setText(text)
            addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(e: android.text.Editable) { cross.visibility = if (e.isEmpty()) View.GONE else View.VISIBLE; change(e.toString()) }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {} })
        }
        cross.setOnClickListener { field.setText("") }
        return LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = round(paper, 22f); addView(field, LinearLayout.LayoutParams(0, -2, 1f)); addView(cross, LinearLayout.LayoutParams(48.dp(), 48.dp())) }
    }
    protected fun LinearLayout.line(from: Int) { if (childCount > 0) addView(View(context).apply { setBackgroundColor(if (dark) 0xFF38383A.toInt() else 0xFFE3E3E6.toInt()) }, LinearLayout.LayoutParams(-1, 1).apply { marginStart = from.dp(); marginEnd = 16.dp() }) }

    /** A row with [end] at its right. [about] says in small letters what the row is for. */
    protected fun LinearLayout.item(title: String, about: String?, end: View?, icon: View? = null, color: Int = ink, wide: LinearLayout.LayoutParams? = null, tap: (() -> Unit)?): LinearLayout {
        line(if (icon == null) 16 else 64)
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = 52.dp(); setPadding(16.dp(), 8.dp(), 16.dp(), 8.dp())
            if (tap != null) { isClickable = true; setOnClickListener { tap() }; foreground = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).let { a -> a.getDrawable(0).also { a.recycle() } } }
            if (icon != null) addView(icon, LinearLayout.LayoutParams(34.dp(), 34.dp()).apply { marginEnd = 14.dp() })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; addView(text(title, 17f, color))
                if (about != null) addView(text("\u200e" + about, 13.5f, gray).apply { tag = "about"; textDirection = View.TEXT_DIRECTION_LTR; setPadding(0, 2.dp(), 0, 0) })
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = 10.dp() })
            if (end != null) addView(end, wide ?: LinearLayout.LayoutParams(-2, -2))
        }
        addView(row); seen?.invoke(title, about, row); return row
    }
    protected fun LinearLayout.row(title: String, value: String, strong: Boolean, about: String? = null, tap: () -> Unit) =
        item(title, about, if (value.isEmpty()) null else text(value, 17f, if (strong) blue else gray), color = if (value.isEmpty() && strong) blue else ink, tap = tap)
    /** [change] says whether the switch may move. */
    protected fun LinearLayout.switch(title: String, on: Boolean, about: String? = null, icon: View? = null, change: (Boolean) -> Boolean) {
        val s = Switch(context, on, dark)
        item(title, about, s, icon, wide = LinearLayout.LayoutParams(62.dp(), 28.dp())) { if (change(!s.on)) s.on = !s.on }
    }
    /** A button as in the iPhone's app store. */
    protected fun pill(s: String, strong: Boolean, tap: () -> Unit) = text(s, 15f, if (strong) Color.WHITE else blue).apply {
        typeface = Typeface.create(Typeface.DEFAULT, 600, false); gravity = Gravity.CENTER; minWidth = 72.dp(); minHeight = 32.dp(); setPadding(14.dp(), 4.dp(), 14.dp(), 4.dp())
        background = round(if (strong) blue else if (dark) 0xFF39393D.toInt() else 0xFFEEEEF3.toInt(), 16f); setOnClickListener { tap() }
    }

    /** An iPhone-style switch. */
    protected class Switch(c: Context, on: Boolean, private val dark: Boolean) : View(c) {
        var on = on; set(v) { field = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val h = height.toFloat(); val w = width.toFloat(); val g = h * .07f; val k = w * .6f
            p.color = if (on) 0xFF34C759.toInt() else if (dark) 0xFF39393D.toInt() else 0xFFDCDCE0.toInt(); c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, p)
            p.color = Color.WHITE; val x = if (on) w - g - k else g; c.drawRoundRect(x, g, x + k, h - g, h / 2, h / 2, p)
        }
    }

    /** The colored square in front of a row: a few letters, or a drawing in a space of 34 points. */
    protected class Tile(c: Context, private val color: Int, private val letters: String? = null, private val paint: (Icons.(Canvas) -> Unit)? = null) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, 600, false) }
        private val icons = Icons()
        override fun onDraw(c: Canvas) {
            val s = width / 34f; c.scale(s, s); p.color = color; c.drawRoundRect(0f, 0f, 34f, 34f, 9f, 9f, p)
            p.color = Color.WHITE
            if (letters != null) { p.textSize = if (letters.length > 2) 13f else 17f; c.drawText(letters, 17f, 17f - (p.ascent() + p.descent()) / 2, p) }
            else { c.translate(17f, 17f); c.scale(.74f, .74f); paint?.invoke(icons, c) }
        }
    }
}
