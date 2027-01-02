package im.voai.twinkeys

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/** A page for one [Choice]: a card for each answer, with a picture of the keyboard as it would be. */
class PickActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var choice: Choice
    private lateinit var sounds: Sounds
    private val cards = LinkedHashMap<Int, Card>()
    private var dark = false
    private val d get() = resources.displayMetrics.density
    private fun Int.dp() = (this * d).toInt()
    private val ink get() = if (dark) Color.WHITE else Color.BLACK
    private val gray get() = if (dark) 0xFF98989F.toInt() else 0xFF6D6D72.toInt()
    private val blue get() = if (dark) 0xFF0091FF.toInt() else 0xFF0A7AEB.toInt()
    private val paper get() = if (dark) 0xFF1C1C1E.toInt() else Color.WHITE
    private val bold get() = android.graphics.Typeface.create(resources.getFont(R.font.inter_tight), 700, false)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        settings = Settings(this); sounds = Sounds(this, settings).also { it.refresh() }
        choice = Settings.CHOICES.firstOrNull { it.key == intent.getStringExtra("choice") } ?: return finish()
        dark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16.dp(), 8.dp(), 16.dp(), 24.dp()) }
        val scroll = ScrollView(this).apply { setBackgroundColor(if (this@PickActivity.dark) Color.BLACK else 0xFFF2F2F7.toInt()); isFillViewport = true; addView(page) }
        window.setDecorFitsSystemWindows(false)
        scroll.setOnApplyWindowInsetsListener { _, i ->
            val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
            scroll.setPadding(b.left, b.top, b.right, b.bottom); WindowInsets.CONSUMED
        }
        setContentView(scroll)
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (dark) 0 else light, light)

        page.addView(TextView(this).apply { text = "‹  Back"; textSize = 17f; setTextColor(blue); gravity = Gravity.CENTER_VERTICAL; minHeight = 48.dp(); setPadding(4.dp(), 0, 24.dp(), 0); contentDescription = "Back"; setOnClickListener { finish() } }, LinearLayout.LayoutParams(-2, -2))
        page.addView(TextView(this).apply { text = choice.title; textSize = 34f; setTextColor(ink); typeface = bold; setPadding(4.dp(), 4.dp(), 4.dp(), 12.dp()) })
        page.addView(EditText(this).apply {
            hint = "Type here to try it"; textSize = 17f; setTextColor(ink); setHintTextColor(gray); setPadding(16.dp(), 13.dp(), 16.dp(), 13.dp()); background = round(paper, 22f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 6.dp() })

        if (choice === Settings.STYLE) page.addView(TextView(this).apply {
            text = "One tap sets the keys like the keyboard you know: the bottom row, the symbols, and the shape of the keys. Your size, colors and languages stay."
            textSize = 15f; setTextColor(gray); setPadding(4.dp(), 6.dp(), 4.dp(), 2.dp())
        })
        if (choice === Settings.ORDER) page.addView(TextView(this).apply {
            text = "Where the letters are when you type in English. Other languages keep their own layout."
            textSize = 15f; setTextColor(gray); setPadding(4.dp(), 6.dp(), 4.dp(), 2.dp())
        })
        // Older Android has no colors from the wallpaper.
        val some = choice.names.indices.filter { choice !== Settings.COLOR || it != 1 || Look.wallpaper(this) != null }
        val columns = if (choice === Settings.SYMBOLS || choice === Settings.BAR || choice === Settings.STYLE || choice === Settings.ORDER) 1 else 2
        val picture = Picture(this, choice, dark)
        val screen = resources.displayMetrics.widthPixels; val wide = (minOf(screen, 560.dp()) - 32.dp() - (columns - 1) * 12.dp()) / columns
        for (line in some.chunked(columns)) {
            val row = LinearLayout(this); page.addView(row, LinearLayout.LayoutParams(-2, -2).apply { topMargin = 12.dp() })
            line.forEachIndexed { n, i ->
                val card = Card(i, picture.of(i, wide)); cards[i] = card
                row.addView(card, LinearLayout.LayoutParams(wide, -2).apply { if (n > 0) marginStart = 12.dp() })
            }
        }
        if (choice === Settings.STYLE) page.addView(TextView(this).apply {
            text = "Customize the Keys  ›"; textSize = 17f; setTextColor(blue); gravity = Gravity.CENTER; minHeight = 52.dp(); background = round(paper, 22f); isFocusable = true
            setOnClickListener { startActivity(android.content.Intent(context, SetupActivity::class.java).putExtra(SetupActivity.PAGE, "keys")) }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 16.dp() })
        mark()
    }
    override fun onDestroy() { super.onDestroy(); sounds.close() }

    private fun round(color: Int, r: Float) = GradientDrawable().apply { cornerRadius = r * d; setColor(color) }
    private fun mark() { val at = settings.at(choice); cards.forEach { (i, c) -> c.mark(i == at) } }

    private inner class Card(i: Int, picture: Bitmap) : LinearLayout(this) {
        private val tick = Tick(context)
        init {
            orientation = VERTICAL; clipToOutline = true; background = round(paper, 22f)
            addView(ImageView(context).apply { setImageBitmap(picture); scaleType = ImageView.ScaleType.FIT_XY }, LayoutParams(-1, picture.height))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; minimumHeight = 48.dp(); setPadding(14.dp(), 4.dp(), 12.dp(), 4.dp())
                addView(TextView(context).apply { text = choice.names[i]; textSize = 16f; setTextColor(ink) }, LayoutParams(0, -2, 1f)); addView(tick, LayoutParams(24.dp(), 24.dp()))
            })
            contentDescription = choice.names[i]; isFocusable = true
            setOnClickListener {
                settings.choose(choice, i); mark()
                if (choice === Settings.VOLUME) sounds.play(Click.KEY); if (choice === Settings.BUZZ) sounds.feel()
            }
        }
        fun mark(on: Boolean) { tick.on = on; isSelected = on; foreground = if (on) GradientDrawable().apply { cornerRadius = 22 * d; setStroke((2.5f * d).toInt(), blue) } else null }
    }

    /** The round mark at the end of a card. */
    private inner class Tick(c: Context) : View(c) {
        var on = false; set(v) { field = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(c: Canvas) {
            val s = width / 24f; c.scale(s, s); p.strokeWidth = 1.6f
            p.style = if (on) Paint.Style.FILL else Paint.Style.STROKE; p.color = if (on) blue else gray; c.drawCircle(12f, 12f, 10.5f, p)
            if (on) { p.color = Color.WHITE; p.strokeWidth = 2.2f; c.drawLine(7.4f, 12.6f, 10.7f, 15.8f, p); c.drawLine(10.7f, 15.8f, 16.6f, 8.8f, p) }
        }
    }

    /** Draws the real keyboard, small, with one answer tried on and the rest as the user has it. Always in English, like the app. */
    private class Picture(private val c: Context, private val choice: Choice, private val night: Boolean) {
        private val board = BoardView(c, SetupActivity.Nobody).apply { free = true }
        private val d = c.resources.displayMetrics.density
        private val learned = Learned(File(c.cacheDir, "none"))

        fun of(i: Int, width: Int): Bitmap = when (choice) {
            Settings.VOLUME, Settings.BUZZ, Settings.HOLD, Settings.ERASE, Settings.GLIDE, Settings.KEEP -> bars(i, width)
            Settings.SYMBOLS -> join(keyboard(i, (width - (10 * d).toInt()) / 2, Layer.NUMBERS), keyboard(i, (width - (10 * d).toInt()) / 2, Layer.SYMBOLS), width)
            else -> keyboard(i, width, Layer.LETTERS)
        }

        private fun keyboard(i: Int, width: Int, layer: Layer): Bitmap {
            val s = Settings(c, choice to i); val m = c.resources.displayMetrics; val full = minOf(m.widthPixels, m.heightPixels)
            board.canPaste = s.on(Settings.PASTE); board.langs = s.langs; board.dress(s, night)
            board.setup(Lang.EN, Field.TEXT, board.langs.size > 1, Enter.SEND, 0); board.unlockShift(); if (layer != Layer.LETTERS) board.turn(layer)
            board.demo = if (choice === Settings.POPUP) "d" else null
            board.bar = Suggest.bar(null, learned, Lang.EN, "", "", false, false, emptySet())
            board.measure(View.MeasureSpec.makeMeasureSpec(full, View.MeasureSpec.EXACTLY), 0); board.layout(0, 0, board.measuredWidth, board.measuredHeight)
            val scale = width.toFloat() / full; val tall = board.height - board.panelTopPx
            // For the height, every card shows the same piece of the screen, so that they can be compared.
            val room = if (choice === Settings.HEIGHT || choice === Settings.CHIN) maxOf((maxOf(m.widthPixels, m.heightPixels) * .56f).toInt(), tall) else tall + (10 * d).toInt()
            // Corners and letters are looked at from closer by: only the upper left of the keyboard.
            val zoom = if (choice === Settings.CORNERS || choice === Settings.LETTERS || choice === Settings.POPUP) 1.9f else 1f
            val b = Bitmap.createBitmap(width, maxOf(1, (room * scale).toInt()), Bitmap.Config.ARGB_8888)
            Canvas(b).apply { drawColor(if (board.look.dark) 0xFF0B0B0D.toInt() else 0xFFF7F7FA.toInt()); scale(scale * zoom, scale * zoom); translate(0f, (room - board.height).toFloat()); board.draw(this) }
            return b
        }
        private fun join(a: Bitmap, b: Bitmap, width: Int) = Bitmap.createBitmap(width, a.height, Bitmap.Config.ARGB_8888).also { o -> Canvas(o).apply { drawBitmap(a, 0f, 0f, null); drawBitmap(b, (width - b.width).toFloat(), 0f, null) } }
        /** Three bars, as many of them filled as the answer is strong. */
        private fun bars(i: Int, width: Int) = Bitmap.createBitmap(width, (96 * d).toInt(), Bitmap.Config.ARGB_8888).also { b ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val g = Canvas(b); val look = Look.of(c, Settings(c), night); g.scale(d, d); val mid = width / d / 2
            for (n in 0..2) { val h = 22f + n * 15; p.color = if (n <= i) look.blue else if (night) 0xFF39393D.toInt() else 0xFFDCDCE0.toInt(); g.drawRoundRect(mid - 31 + n * 24, 76 - h, mid - 17 + n * 24, 76f, 7f, 7f, p) }
        }
    }
}
