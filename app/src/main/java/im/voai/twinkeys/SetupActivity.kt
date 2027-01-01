package im.voai.twinkeys

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/** Turning the keyboard on, and its settings. */
class SetupActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var list: LinearLayout
    private var dark = false
    private val d get() = resources.displayMetrics.density
    private fun Int.dp() = (this * d).toInt()
    private val ink get() = if (dark) Color.WHITE else Color.BLACK
    private val gray get() = if (dark) 0xFF98989F.toInt() else 0xFF6D6D72.toInt()
    private val blue get() = if (dark) 0xFF0091FF.toInt() else 0xFF0A7AEB.toInt()
    private val imm get() = getSystemService(InputMethodManager::class.java)
    private var typed = ""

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

    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) build() } // Also after the keyboard picker closes.
    override fun onResume() { super.onResume(); build() }

    private fun enabled() = imm.enabledInputMethodList.any { it.packageName == packageName }
    private fun chosen() = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith("$packageName/") == true
    private var built = ""

    private fun build(force: Boolean = false) {
        val on = enabled(); val mine = chosen(); val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val own = Click.entries.map { Sounds.name(this, settings, it) }
        val now = "$on $mine $mic $own ${Settings.CHOICES.map { settings.at(it) }}"
        if (now == built && !force) return // Rebuilding would close the keyboard while you try it.
        built = now
        list.removeAllViews()
        list.addView(TextView(this).apply { text = "iKeyboard"; textSize = 34f; setTextColor(ink); typeface = android.graphics.Typeface.create(resources.getFont(R.font.inter_tight), 700, false); setPadding(20.dp(), 28.dp(), 20.dp(), 4.dp()) })
        group("SET UP", when {
            !on -> "Android warns that a keyboard can collect what you type. It says this about every keyboard. iKeyboard has no internet permission, so it can't send your typing anywhere."
            !mine -> "One step left: choose iKeyboard as your keyboard."
            else -> "iKeyboard is your keyboard."
        }) {
            row("1. Turn on iKeyboard", if (on) "Done" else "Open", !on) { startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)) }
            row("2. Choose iKeyboard", if (mine) "Done" else "Choose", on && !mine) { if (on) imm.showInputMethodPicker() else Toast.makeText(this@SetupActivity, "Turn it on first", Toast.LENGTH_SHORT).show() }
            row("3. Allow microphone for dictation", if (mic) "Done" else "Allow", !mic) { if (!mic) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1) }
        }
        group("TRY IT", null) {
            addView(EditText(this@SetupActivity).apply {
                hint = "Type here"; setText(typed); setTextColor(ink); setHintTextColor(gray); textSize = 17f; background = null; setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp()); minLines = 2; gravity = Gravity.TOP
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
                addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(e: android.text.Editable) { typed = e.toString() }
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {} })
            })
        }
        group("LOOK", "“Match Wallpaper” takes the color your phone made from your wallpaper. With Liquid Glass on, the app behind the keyboard shines through a little.") {
            addView(Sample(this@SetupActivity, settings, dark))
            choice(Settings.COLOR); choice(Settings.ACCENT)
            choice(Settings.APPEARANCE)
            if (android.os.Build.VERSION.SDK_INT >= 33) switch("Liquid Glass", Settings.GLASS)
            choice(Settings.HEIGHT); choice(Settings.CORNERS); choice(Settings.LETTERS); choice(Settings.SYMBOLS)
            switch("Bold Letters", Settings.BOLD)
            row("Reset Look", "", true) { settings.plain(); build(true) }
        }
        group("BUTTONS", "The close button puts the keyboard away.") {
            switch("Close Button", Settings.CLOSE); switch("Microphone Button", Settings.MIC); switch("Paste Button", Settings.PASTE)
        }
        group("SOUNDS", "Add your own sound files and choose which keys use each one. Tap a key above to hear its sound or change it. WAV, MP3, M4A, OGG and CAF files work.") {
            switch("Sound", Settings.SOUND); choice(Settings.VOLUME); switch("Haptic", Settings.HAPTIC); choice(Settings.BUZZ)
            for (k in Click.entries) row(k.title, own[k.ordinal]?.let { if (it.length > 16) it.take(15) + "…" else it } ?: "Built-in", false) { sound(k) }
            row("Add Sound Files…", "", true) { chooseFile(2, true) }
            if (own.any { it != null }) row("Use Built-in Sounds for All", "", true) { Sounds.reset(this@SetupActivity, settings); build() }
        }
        group("LANGUAGES", "Tap the globe to go to the next language, or hold it to choose one. Words and suggestions work without internet. Sliding over the letters to type is not for Korean, Japanese and Chinese.") {
            for (l in Lang.entries) langSwitch(l)
        }
        group("TYPING", "Auto-Correction fixes whole words in English. In the other languages it only adds missing accents.") {
            switch("Auto-Capitalization", Settings.CAPS); switch("Auto-Correction", Settings.CORRECT); switch("Predictive Text", Settings.PREDICT); choice(Settings.BAR); switch("Show Predictions Inline", Settings.INLINE)
            switch("Slide to Type", Settings.SLIDE)
            switch("Character Preview", Settings.PREVIEW); switch("“.” Shortcut", Settings.PERIOD); switch("Smart Punctuation", Settings.SMART)
        }
        group("CLIPBOARD", if (android.os.Build.VERSION.SDK_INT < 33) null else if (windowManager.isCrossWindowBlurEnabled) "Live blur: available on this phone." else "Live blur: turned off by this phone right now. Battery saver turns it off, and some makers never allow it. The keyboard is see-through without blur instead.") {
            switch("Clipboard History", Settings.CLIPS)
        }
        group("PRIVACY", "Learned words and copied text stay on this phone. Copied text is kept for a day, or as long as it is pinned. Passwords from password managers are skipped. When you dictate, your phone's speech service (usually Google's) hears you, and may use the internet.") {
            row("Reset Learned Words", "", true) {
                AlertDialog.Builder(this@SetupActivity).setTitle("Reset learned words?").setMessage("Words and habits iKeyboard learned from you are deleted.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Reset") { _, _ -> filesDir.listFiles { f -> f.name.startsWith("learned") }?.forEach { it.delete() }; settings.store.edit().putInt("forget", settings.store.getInt("forget", 0) + 1).apply() }.show()
            }
            row("Licenses", "", false) {
                AlertDialog.Builder(this@SetupActivity).setTitle("Licenses").setMessage(LICENSES + "\n\n" + assets.open("inter_license.txt").bufferedReader().readText() + "\n\n" + assets.open("mozc_license.txt").bufferedReader().readText()).setPositiveButton("OK", null).show()
            }
        }
        list.addView(View(this), LinearLayout.LayoutParams(1, 32.dp()))
    }

    private fun group(title: String, note: String?, fill: LinearLayout.() -> Unit) {
        list.addView(TextView(this).apply { text = title; textSize = 13f; setTextColor(gray); setPadding(32.dp(), 22.dp(), 32.dp(), 7.dp()) })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; clipToOutline = true
            background = GradientDrawable().apply { cornerRadius = 24 * d; setColor(if (dark) 0xFF1C1C1E.toInt() else Color.WHITE) }
            fill()
        }
        list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { marginStart = 16.dp(); marginEnd = 16.dp() })
        if (note != null) list.addView(TextView(this).apply { text = note; textSize = 13f; setTextColor(gray); setPadding(32.dp(), 8.dp(), 32.dp(), 0) })
    }
    private fun LinearLayout.line() { if (childCount > 0) addView(View(context).apply { setBackgroundColor(if (dark) 0xFF38383A.toInt() else 0xFFE3E3E6.toInt()) }, LinearLayout.LayoutParams(-1, 1).apply { marginStart = 16.dp(); marginEnd = 16.dp() }) }

    private fun LinearLayout.row(title: String, value: String, strong: Boolean, tap: () -> Unit) {
        line()
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = 52.dp(); setPadding(16.dp(), 6.dp(), 16.dp(), 6.dp()); isClickable = true; setOnClickListener { tap() }
            foreground = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground)).let { a -> a.getDrawable(0).also { a.recycle() } }
            addView(TextView(context).apply { text = title; textSize = 17f; setTextColor(if (value.isEmpty() && strong) blue else ink) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(context).apply { text = value; textSize = 17f; setTextColor(if (strong) blue else gray) })
        })
    }
    private fun LinearLayout.switch(title: String, key: String) = switch(title, settings.on(key)) { settings.set(key, it); sample?.refresh(); true }
    private val sample get() = list.findViewWithTag<Sample>("sample")
    private fun LinearLayout.choice(c: Choice) = row(c.title, c.names[settings.at(c)] + "  ›", false) { startActivity(Intent(context, PickActivity::class.java).putExtra("choice", c.key)) }
    private fun LinearLayout.langSwitch(l: Lang) = switch(if (l.title == l.english) l.title else "${l.english} · ${l.title}", l in settings.langs) { on ->
        val left = settings.langs - l
        if (!on && left.isEmpty()) { Toast.makeText(context, "Keep at least one language on", Toast.LENGTH_SHORT).show(); false }
        else { settings.langs = if (on) left + l else left; sample?.refresh(); true }
    }
    /** [change] says whether the switch may move. */
    private fun LinearLayout.switch(title: String, on: Boolean, change: (Boolean) -> Boolean) {
        line()
        val s = Switch(context, on, dark)
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL; minimumHeight = 52.dp(); setPadding(16.dp(), 6.dp(), 16.dp(), 6.dp())
            setOnClickListener { if (change(!s.on)) s.on = !s.on }
            addView(TextView(context).apply { text = title; textSize = 17f; setTextColor(ink) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(s, LinearLayout.LayoutParams(62.dp(), 28.dp()))
        })
    }

    /** The keyboard as it will look, to see and not to type on. */
    @android.annotation.SuppressLint("ViewConstructor")
    private class Sample(c: Context, private val settings: Settings, private val night: Boolean) : android.widget.FrameLayout(c) {
        private val board = BoardView(c, Nobody)
        init {
            tag = "sample"; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            addView(board, LayoutParams(-1, -2).apply { topMargin = (-BoardView.HEAD * resources.displayMetrics.density).toInt() }); refresh()
        }
        fun refresh() {
            board.canPaste = settings.on(Settings.PASTE); board.langs = settings.langs; board.dress(settings, night)
            board.setup(settings.lang, Field.TEXT, board.langs.size > 1, Enter.SEND, 0); board.unlockShift()
            board.bar = Suggest.bar(null, Learned(File(context.cacheDir, "none")), settings.lang, "", "", false, false, emptySet())
        }
        override fun dispatchTouchEvent(e: android.view.MotionEvent) = false
    }
    internal object Nobody : Host {
        override fun click(kind: Click) {}
        override fun text(s: String) {}
        override fun space() {}
        override fun enter() {}
        override fun delete(step: Int) {}
        override fun suggestion(index: Int) {}
        override fun cursor(dx: Int, dy: Int) {}
        override fun emoji(s: String) {}
        override fun language(lang: Lang) {}
        override fun hand(side: Int) {}
        override fun mic() {}
        override fun hide() {}
        override fun selectAll() {}
        override fun settings() {}
        override fun otherKeyboards() {}
        override fun recentEmoji() = emptyList<String>()
        override fun deleted() {}
        override fun drawn(line: List<FloatArray>, keys: Map<Char, FloatArray>, key: Float) {}
        override fun clips() = emptyList<Clip>()
        override fun paste(c: Clip) {}
        override fun pasteLast() {}
        override fun pin(c: Clip) {}
        override fun dropClip(c: Clip?) {}
        override fun resized() {}
    }

    /** An iPhone-style switch. */
    private class Switch(c: Context, on: Boolean, private val dark: Boolean) : View(c) {
        var on = on; set(v) { field = v; invalidate() }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val h = height.toFloat(); val w = width.toFloat(); val g = h * .07f; val k = w * .6f
            p.color = if (on) 0xFF34C759.toInt() else if (dark) 0xFF39393D.toInt() else 0xFFDCDCE0.toInt(); c.drawRoundRect(0f, 0f, w, h, h / 2, h / 2, p)
            p.color = Color.WHITE; val x = if (on) w - g - k else g; c.drawRoundRect(x, g, x + k, h - g, h / 2, h / 2, p)
        }
    }

    // ---- Sounds ----

    private fun chooseFile(request: Int, many: Boolean) =
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many), request)

    /** One kind of key: hear its sound, or choose another. */
    private fun sound(k: Click) {
        val own = Sounds.own(this, k)
        val items = listOfNotNull("Play", "Choose File…", if (own != null) "Use Built-in Sound" else null)
        AlertDialog.Builder(this).setTitle(k.title).setNegativeButton("Cancel", null).setItems(items.toTypedArray()) { _, i ->
            when (i) { 0 -> play(own, k); 1 -> chooseFile(10 + k.ordinal, false); else -> { Sounds.reset(this, settings, listOf(k)); build() } }
        }.show()
    }
    private fun play(own: File?, k: Click) {
        val uri = if (own != null) Uri.fromFile(own) else Uri.parse("android.resource://$packageName/${Sounds.builtIn(k)}")
        val how = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build()
        runCatching { android.media.MediaPlayer.create(this, uri, null, how, 0)?.apply { setOnCompletionListener { it.release() }; start() } }
    }
    /** Asks for each added file which keys should use it. */
    private fun assign(files: List<Sounds.Companion.Picked>) {
        val f = files.firstOrNull() ?: return build()
        val guess = Sounds.guess(f.name); val on = BooleanArray(Click.entries.size) { Click.entries[it] in guess }
        AlertDialog.Builder(this).setTitle("Use “${f.name}” for").setCancelable(false)
            .setMultiChoiceItems(Click.entries.map { it.title }.toTypedArray(), on) { _, i, v -> on[i] = v }
            .setNegativeButton("Skip") { _, _ -> assign(files.drop(1)) }
            .setPositiveButton("Done") { _, _ -> Click.entries.filter { on[it.ordinal] }.let { if (it.isNotEmpty()) Sounds.use(this, settings, f, it) }; assign(files.drop(1)) }
            .show()
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (result != RESULT_OK || data == null) return
        val uris = ArrayList<Uri>(); data.clipData?.let { for (i in 0 until it.itemCount) uris += it.getItemAt(i).uri } ?: data.data?.let { uris += it }
        val files = uris.mapNotNull { Sounds.read(this, it) }; val bad = uris.size - files.size
        if (bad > 0) Toast.makeText(this, if (uris.size == 1) "This file can't be used as a key sound" else "$bad of ${uris.size} files can't be used as key sounds", Toast.LENGTH_LONG).show()
        val k = Click.entries.getOrNull(request - 10)
        if (request == 2) assign(files) else if (k != null) { files.firstOrNull()?.let { Sounds.use(this, settings, it, listOf(k)) }; build() }
    }
    override fun onRequestPermissionsResult(code: Int, names: Array<out String>, results: IntArray) {
        build()
        if (results.firstOrNull() == PackageManager.PERMISSION_DENIED && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO))
            startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    companion object {
        const val LICENSES = "English, Spanish, Portuguese, French, German, Italian, Dutch, Polish, Turkish and Russian word lists: Android Open Source Project, Apache License 2.0, changed.\n\nArabic, Indonesian, Malay, Filipino and Korean word lists: FrequencyWords by Hermit Dave (github.com/hermitdave/FrequencyWords), from OpenSubtitles, CC BY-SA 4.0, changed. The changed lists are under the same license.\n\nJapanese dictionary: Mozc by Google Inc. and others (github.com/google/mozc), changed. Its licenses are below.\n\nChinese dictionaries: Android Open Source Project (PinyinIME), Apache License 2.0, changed. Traditional Chinese made with OpenCC by BYVoid (github.com/BYVoid/OpenCC), Apache License 2.0.\n\nEmoji names: Unicode, Inc., Unicode License v3 (unicode.org/license.txt).\n\nLiquid glass effect: Backdrop by Kyant (github.com/Kyant0/AndroidLiquidGlass), Apache License 2.0. Jetpack Compose: Android Open Source Project, Apache License 2.0.\n\niKeyboard is not made by or connected with Apple.\n\nInter Tight font:"
    }
}
