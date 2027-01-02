package im.voai.twinkeys

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import java.io.File

/** The home page: turning the keyboard on, and the way to each page of settings. The pages are the same screen with another [PAGE]. */
class SetupActivity : Page() {
    private val imm get() = getSystemService(InputMethodManager::class.java)
    private var typed = ""
    private val page get() = intent.getStringExtra(PAGE) ?: ""
    private val watch = { _: Lang -> build(true) }

    override fun onStart() { super.onStart(); Packs.watchers += watch }
    override fun onStop() { super.onStop(); Packs.watchers -= watch }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) build() } // Also after the keyboard picker closes.
    override fun onResume() { super.onResume(); build() }

    /** Opens the keyboard with its edges ready to drag. */
    private fun drag() {
        if (!enabled() || !chosen()) return Toast.makeText(this, "Choose iKeyboard as your keyboard first", Toast.LENGTH_SHORT).show()
        if (query.isNotBlank()) search("") // The field to try it in is on the home page itself.
        val e = list.findViewWithTag<EditText>("try") ?: return
        settings.askSize(); e.requestFocus(); imm.showSoftInput(e, 0)
    }
    private fun enabled() = imm.enabledInputMethodList.any { it.packageName == packageName }
    private fun chosen() = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith("$packageName/") == true
    private var built = ""

    private fun build(force: Boolean = false) {
        val on = enabled(); val mine = chosen(); val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val own = Click.entries.map { Sounds.name(this, settings, it) }; val missing = settings.langs.filter { Packs.state(this, it) in listOf(Packs.State.GET, Packs.State.LOADING, Packs.State.FAILED) }
        val now = "$on $mine $mic $own ${settings.langs} $missing ${Settings.CHOICES.map { settings.at(it) }} ${settings.under} ${listOf(Settings.HINTS, Settings.COMMA, Settings.DOTS).map { settings.on(it) }}"
        if (now == built && !force) return // Rebuilding would close the keyboard while you try it.
        built = now
        if (page.isEmpty() && query.isNotBlank() && ::found.isInitialized) { index = null; fill(); return } // Stay in the search.
        if (force && page.isEmpty() && list.findViewWithTag<View>("search")?.hasFocus() == true) { built = ""; return }
        val writing = list.findViewWithTag<View>("try")?.hasFocus() == true
        if (force && writing && page.isEmpty() && missing.none { Packs.state(this, it) == Packs.State.FAILED }) { built = ""; return }
        list.removeAllViews()
        if (page.isNotEmpty()) back()
        if (page.isEmpty()) home(on, mine, mic, missing) else show(page, own)
        list.addView(View(this), LinearLayout.LayoutParams(1, 32.dp()))
    }
    private fun show(page: String, own: List<String?>) {
        when (page) {
            "look" -> look(); "size" -> size(); "keys" -> keys(); "under" -> under(); "advanced" -> advanced(); "typing" -> typing(); "sounds" -> sounds(own); "clipboard" -> clipboard(); "privacy" -> privacy(); "tips" -> tips()
        }
    }

    // ---- Searching ----

    private var query = ""
    private class Entry(val page: String, val title: String, val about: String, val row: LinearLayout)
    /** Every row of every page, made by the pages themselves, so that nothing is left out. They work right where they are found. */
    private var index: List<Entry>? = null
    private lateinit var rest: LinearLayout; private lateinit var found: LinearLayout
    private fun inside(l: LinearLayout, block: () -> Unit) { val was = list; list = l; try { block() } finally { list = was } }
    private fun search(s: String) { list.findViewWithTag<EditText>("search")?.setText(s) }
    private fun entries(): List<Entry> = index ?: ArrayList<Entry>().also { all ->
        val own = Click.entries.map { Sounds.name(this, settings, it) }
        fun collect(name: String, block: () -> Unit) {
            seen = { t, a, r -> if (all.none { it.title == t && (it.about == a.orEmpty() || t == "Icons Below Space") }) all += Entry(name, t, a.orEmpty(), r) }
            try { inside(LinearLayout(this), block) } finally { seen = null }
        }
        collect("Pages") { pages() }
        for ((p, name) in listOf("look" to "Look", "size" to "Size", "keys" to "Keys", "under" to "Icons Below Space", "typing" to "Typing", "sounds" to "Sounds and Vibration", "clipboard" to "Clipboard", "advanced" to "Advanced", "tips" to "Tips", "privacy" to "Privacy")) collect(name) { show(p, own) }
        index = all
    }
    private fun fill() {
        val on = query.isNotBlank(); rest.visibility = if (on) View.GONE else View.VISIBLE; found.visibility = if (on) View.VISIBLE else View.GONE
        found.removeAllViews(); back(on); if (!on) { index = null; return }
        val hits = entries().mapNotNull { e -> score(query, e.title, e.about + " " + e.page + " " + (WORDS[e.title] ?: "") + " " + (Settings.CHOICES.firstOrNull { it.title == e.title }?.names?.joinToString(" ") ?: ""))?.let { it to e } }
        // The page with the best answer comes first, and on each page the best answer.
        for ((name, some) in hits.groupBy { it.second.page }.entries.sortedBy { (_, l) -> l.minOf { it.first } }) group(name.uppercase(), null, found) {
            for ((_, e) in some.sortedBy { it.first }) { (e.row.parent as? android.view.ViewGroup)?.removeView(e.row); line(16); addView(e.row) }
        }
        val langs = if (query.trim().length < 3) emptyList() else LanguagesActivity.find(query).filter { l -> query.trim().let { l.english.startsWith(it, true) || l.title.startsWith(it, true) } }.take(3)
        if (langs.isNotEmpty()) group("LANGUAGES", null, found) { for (l in langs) row(l.english, if (l in settings.langs) "On  ›" else "Add  ›", false) { startActivity(Intent(context, LanguagesActivity::class.java).putExtra("search", l.english)) } }
        if (hits.isEmpty() && langs.isEmpty()) found.addView(text("Nothing called “${query.trim()}”", 17f, gray).apply { gravity = Gravity.CENTER; setPadding(32.dp(), 40.dp(), 32.dp(), 0) })
    }
    /** Going back leaves the search first. */
    private var leave: Any? = null
    private fun back(on: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < 33) return
        val l = leave as? android.window.OnBackInvokedCallback
        if (on && l == null) leave = android.window.OnBackInvokedCallback { search("") }.also { onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, it) }
        else if (!on && l != null) { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(l); leave = null }
    }
    @Deprecated("For phones before Android 13") @Suppress("DEPRECATION", "GestureBackNavigation")
    override fun onBackPressed() { if (page.isEmpty() && query.isNotBlank()) search("") else super.onBackPressed() }

    private fun home(on: Boolean, mine: Boolean, mic: Boolean, missing: List<Lang>) {
        list.addView(View(this), LinearLayout.LayoutParams(1, 20.dp()))
        val ready = on && mine
        title("iKeyboard", if (ready) "On and ready to type" else "The iPhone keyboard for Android. Two steps and you can type.")
        list.isFocusableInTouchMode = true // The keyboard should wait for a tap.
        list.addView(searchField("Search settings", query) { query = it; fill() }, LinearLayout.LayoutParams(-1, -2).apply { marginStart = 16.dp(); marginEnd = 16.dp(); topMargin = 8.dp() })
        rest = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; found = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; list.addView(rest); list.addView(found)
        inside(rest) { start(on, mine, ready, missing); pages() }; fill()
    }
    private fun start(on: Boolean, mine: Boolean, ready: Boolean, missing: List<Lang>) {
        if (!ready) group("GET STARTED", if (!on) "Android warns that a keyboard can collect what you type. It says this about every keyboard. iKeyboard never sends your typing anywhere." else "One step left. Android shows a list: choose iKeyboard in it.") {
            step(1, "Turn on iKeyboard", "In the list that opens, switch on iKeyboard", on, !on, "Open") { startActivity(Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)) }
            step(2, "Choose iKeyboard", "So that it opens when you type", mine, on && !mine, "Choose") { if (on) imm.showInputMethodPicker() else Toast.makeText(this@SetupActivity, "Turn it on first", Toast.LENGTH_SHORT).show() }
        }
        if (missing.isNotEmpty()) group("WORD SUGGESTIONS", null) { for (l in missing) LanguagesActivity.status(this@SetupActivity, l).let { s -> item(l.english, s, if (Packs.state(context, l) == Packs.State.LOADING) null else pill("Get", true) { Packs.get(context, l) }, tap = null) } }
        tryIt()
    }
    private fun pages() {
        val langs = settings.langs
        group("MAKE IT YOURS", null) {
            open("Keyboard Style", if (settings.at(Settings.STYLE) == 0) "Make the keys like Gboard, Samsung or SwiftKey" else "Keys like ${Settings.STYLE.names[settings.at(Settings.STYLE)]}. Tap to change.", Tile(context, 0xFF1C7C7D.toInt()) { swap(it, 0f, 0f, Color.WHITE) }) { style() }
            open("Languages", langs.take(3).joinToString { it.english } + (if (langs.size > 3) " and ${langs.size - 3} more" else "") + ". Add any of ${Lang.entries.size}.", Tile(context, 0xFF0A84FF.toInt()) { globe(it, 0f, 0f, Color.WHITE) }) { startActivity(Intent(context, LanguagesActivity::class.java)) }
            open("Look", "Colors, dark mode, glass, key corners, letters", Tile(context, 0xFFAF52DE.toInt(), "Aa"), "look")
            open("Size", "Drag it bigger or smaller, less space at the bottom", Tile(context, 0xFFFF9500.toInt()) { board(it, 0f, 0f, Color.WHITE, 0) }, "size")
            open("Keys", "Number row, symbols on letters, comma, buttons", Tile(context, 0xFF8E8E93.toInt(), "123"), "keys")
            open("Icons Below Space", settings.under.let { u -> if (u.isEmpty()) "Copy, paste, undo, arrows and more in the empty space" else u.joinToString { it.title } }, Tile(context, 0xFF007A5A.toInt()) { tool(it, Tool.COPY, 0f, 0f, Color.WHITE, 0) }, "under")
            open("Typing", "Corrections, suggestions, slide to type, dictation", Tile(context, 0xFF34C759.toInt()) { check(it, 0f, 0f, Color.WHITE) }, "typing")
            open("Sounds and Vibration", "Key clicks, volume, your own sounds", Tile(context, 0xFFFF2D55.toInt(), "♪"), "sounds")
            open("Clipboard", "Paste what you copied earlier", Tile(context, 0xFF5E5CE6.toInt()) { clipboard(it, 0f, 0f, Color.WHITE) }, "clipboard")
        }
        group("MORE", null) {
            open("Advanced", "Hold time, delete and cursor speed, language button, reset", Tile(context, 0xFF48484A.toInt()) { tool(it, Tool.SETTINGS, 0f, 0f, Color.WHITE, 0) }, "advanced")
            open("Tips", "What you can do by holding and sliding", Tile(context, 0xFFFFB800.toInt(), "?"), "tips")
            open("Privacy", "What stays on this phone, and licenses", Tile(context, 0xFF30B0C7.toInt()) { lock(it, 0f, 0f, Color.WHITE) }, "privacy")
        }
    }
    private fun LinearLayout.open(title: String, about: String, icon: View, to: String) = open(title, about, icon) { startActivity(Intent(context, SetupActivity::class.java).putExtra(PAGE, to)) }
    private fun LinearLayout.open(title: String, about: String, icon: View, tap: () -> Unit) { item(title, about, text("›", 22f, gray), icon, tap = tap) }
    private fun LinearLayout.step(n: Int, title: String, about: String, done: Boolean, next: Boolean, button: String, tap: () -> Unit) {
        val icon = if (done) Tile(context, 0xFF34C759.toInt()) { check(it, 0f, 0f, Color.WHITE) } else Tile(context, if (next) blue else 0xFF8E8E93.toInt(), "$n")
        item(title, if (done) "Done" else about, if (next) pill(button, true, tap) else null, icon, tap = tap)
    }

    private fun tryIt() = if (seen != null) Unit else group("TRY IT", null) {
        addView(EditText(context).apply {
            tag = "try"; hint = "Tap here and type"; setText(typed); setTextColor(ink); setHintTextColor(gray); textSize = 17f; background = null; setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp()); gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(e: android.text.Editable) { typed = e.toString() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {} })
        })
    }
    private fun picture() = if (seen != null) Unit else group(null, null) { addView(Sample(this@SetupActivity, settings, dark)) }

    private fun look() {
        title("Look"); picture()
        group("COLORS", "“Match Wallpaper” takes the color your phone made from your wallpaper. With Liquid Glass on, the app behind the keyboard shines through a little.") {
            choice(Settings.COLOR, "The whole keyboard"); choice(Settings.ACCENT, "The return key and other highlights"); choice(Settings.APPEARANCE, "Light, dark, or like your phone")
            if (android.os.Build.VERSION.SDK_INT >= 33) { switch("Liquid Glass", Settings.GLASS); switch("Live Blur", Settings.BLUR, "Blurs the app behind the keyboard. Turn it off if the keyboard feels slow. Older phones start without it.") }
        }
        group("LETTERS AND KEYS", null) { choice(Settings.CORNERS); choice(Settings.FUNCTION); choice(Settings.LETTERS); switch("Bold Letters", Settings.BOLD); choice(Settings.POPUP, "The bubble that shows the letter you press") }
        group(null, null) { row("Reset Look and Size", "", true) { settings.plain(); build(true) } }
    }
    private fun size() {
        title("Size"); picture()
        group("SIZE", "You can also hold the ${settings.menuKey} and choose Resize Keyboard. Then drag the top or the sides.") {
            row("Resize by Dragging…", "", true) { drag() }; choice(Settings.HEIGHT); choice(Settings.CHIN, "Less space here puts the keys lower")
            row("Back to Standard Size", "", true) { settings.unsize(); settings.choose(Settings.CHIN, Settings.CHIN.start); build(true) }
        }
        tryIt()
    }
    private fun keys() {
        title("Keys"); picture()
        group(null, "Sets everything below like that keyboard. Then change what you like.") { choice(Settings.STYLE) }
        group("LETTERS", null) { choice(Settings.ORDER, "QWERTY, AZERTY, QWERTZ, Dvorak or Colemak"); switch("Symbols on Letters", Settings.HINTS, "Hold a letter to type the small symbol on it") }
        group("EXTRA KEYS", null) { switch("Number Row", Settings.DIGITS, "1 to 0 above the letters, when the phone is upright"); switch("Comma and Period Keys", Settings.DOTS, "On both sides of the space bar")
            switch("Comma Instead of Emoji", Settings.COMMA, if (settings.langs.size > 1 && settings.on(Settings.GLOBE)) "For emoji, hold the globe" else "Emoji stay below the keys"); choice(Settings.SYMBOLS, "Where symbols are on the 123 page"); choice(Settings.FUNCTION, "Shift, delete, 123 and return") }
        group("BUTTONS UNDER THE KEYS", "What you turn off is hidden, and its place stays empty.") {
            language(); switch("Emoji Button", Settings.FACE, "Shown when you have one language, or a comma in place of the emoji key"); switch("Options Button", Settings.MORE, "Three dots that open resize, number row, sound and more")
            switch("Switch Keyboard Button", Settings.SWITCH, "Goes to another keyboard app"); switch("Close Button", Settings.CLOSE, "Puts the keyboard away"); switch("Microphone Button", Settings.MIC, "Speak instead of typing")
            row("Icons Below Space", (if (settings.under.isEmpty()) "None" else "${settings.under.size}") + "  ›", false, "Copy, paste, undo, arrows and more") { startActivity(Intent(context, SetupActivity::class.java).putExtra(PAGE, "under")) }
        }
        group("ABOVE THE KEYS", null) { switch("Paste Button", Settings.PASTE, "Beside the suggestions, when you have copied something") }
    }
    private fun under() {
        title("Icons Below Space", "Fill the empty space under the space bar. Choose up to ${Tool.MOST}."); picture()
        group(null, "They stand in the order you turn them on. If the space is too narrow for all, the last ones are left out.") {
            for (t in listOf(Tool.COPY, Tool.PASTE, Tool.CUT, Tool.ALL, Tool.CLIPBOARD, Tool.UNDO, Tool.REDO, Tool.LEFT, Tool.RIGHT, Tool.EMOJI, Tool.HAND, Tool.SIZE, Tool.SETTINGS))
                switch(t.title, t in settings.under, t.about, Tile(context, 0xFF8E8E93.toInt()) { tool(it, t, 0f, 0f, Color.WHITE, 0) }) { on ->
                    val now = settings.under - t
                    if (on && now.size >= Tool.MOST) { Toast.makeText(context, "Turn one off first. ${Tool.MOST} is the most.", Toast.LENGTH_SHORT).show(); false }
                    else { settings.under = if (on) now + t else now; sample?.refresh(); true }
                }
        }
        group(null, null) { row("Remove All", "", true) { settings.under = emptyList(); build(true) } }
    }
    private fun LinearLayout.language() = switch("Language Button", Settings.GLOBE, "The globe, shown when you have two or more languages. When it is off, hold the emoji key or the three dots to change language.")
    private fun advanced() {
        title("Advanced"); picture()
        group("LANGUAGE", null) { language(); switch("Language on Space Bar", Settings.LABEL, "EN, or the name in the Samsung style") }
        group("SPEED", "Hold Time is for everything that opens when you hold a key: accents, symbols, the menu and the cursor.") { choice(Settings.HOLD); choice(Settings.ERASE, "While you hold delete"); choice(Settings.GLIDE, "While you slide on the space bar") }
        group("SPACE BAR", null) { switch("Move the Cursor", Settings.TRACK, "Hold the space bar, then slide") }
        tryIt()
        group("RESET", "Your languages, learned words, clipboard, clipboard settings and your own sound files stay.") {
            row("Reset All Settings", "", true) {
                AlertDialog.Builder(this@SetupActivity).setTitle("Reset all settings?").setMessage("The look, size, style, keys, typing, sound and vibration options go back to how they were at first.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Reset") { _, _ -> settings.fresh(); build(true) }.show()
            }
        }
    }
    private fun typing() {
        title("Typing")
        group("SUGGESTIONS", null) {
            switch("Predictive Text", Settings.PREDICT, "Three words above the keys"); choice(Settings.BAR, "What is there when Predictive Text is off"); switch("Show Predictions Inline", Settings.INLINE, "The rest of the word in gray. Space takes it.")
        }
        group("CORRECTIONS", "Auto-Correction fixes whole words in English. In other languages it only adds missing accents.") {
            switch("Auto-Correction", Settings.CORRECT); switch("Auto-Capitalization", Settings.CAPS); switch("“.” Shortcut", Settings.PERIOD, "Tap space twice for a period"); switch("Smart Punctuation", Settings.SMART, "Curly quotes and long dashes")
        }
        group("OTHER WAYS TO TYPE", "Sliding is for languages with an alphabet, so not for Korean, Japanese, Chinese, Vietnamese or the languages of India.") {
            switch("Slide to Type", Settings.SLIDE, "Draw a line through the letters of a word")
            val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            row("Dictation", if (mic) "Allowed" else "Allow", !mic, "Needs the microphone") { if (!mic) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1) }
        }
    }
    private fun sounds(own: List<String?>) {
        title("Sounds and Vibration")
        group("SOUND", null) { switch("Sound", Settings.SOUND); choice(Settings.VOLUME) }
        group("VIBRATION", null) { switch("Haptic", Settings.HAPTIC, "A small tap with every key"); choice(Settings.BUZZ) }
        group("SOUND OF EACH KEY", "Tap a key to hear its sound or change it. WAV, MP3, M4A, OGG and CAF files work.") {
            for (k in Click.entries) row(k.title, own[k.ordinal]?.let { if (it.length > 16) it.take(15) + "…" else it } ?: "Built-in", false) { sound(k) }
            row("Add Sound Files…", "", true) { chooseFile(2, true) }
            if (own.any { it != null }) row("Use Built-in Sounds for All", "", true) { Sounds.reset(this@SetupActivity, settings); build() }
        }
    }
    private fun clipboard() {
        title("Clipboard")
        group(null, "Copied text is kept for ${Settings.KEEP.names[settings.at(Settings.KEEP)].lowercase().replace("1 ", "one ")}, or as long as it is pinned. It stays on this phone. Passwords from password managers are skipped.\n\nTo open it, hold the paste button above the keys, or hold the ${settings.menuKey} and choose Clipboard.") { switch("Clipboard History", Settings.CLIPS, "Keeps what you copied, to paste again later"); choice(Settings.KEEP) }
    }
    private fun tips() {
        title("Tips")
        group("HOLD", null) {
            tip(if (settings.menuKey == "globe") "The globe" else "The emoji key", "Change language, resize, move the keyboard to one side, open the clipboard"); tip("The space bar", "Then slide to move the cursor"); tip("A letter", "Accents and other forms of it. With Symbols on Letters, also its symbol")
            tip("Delete", "Deletes faster and faster, soon whole words"); tip("The paste button", "Everything you copied. Tap the pin to keep something on top")
        }
        group("TAP", null) { if (settings.on(Settings.MORE)) tip("The three dots", "Resize, number row, sound, vibration and more, without leaving the keyboard"); if (settings.menuKey == "globe") tip("The globe", "Goes to your next language"); tip("Shift, twice", "Only capitals, until you tap it again"); tip("Space, twice", "A period and a space"); tip("Delete, right after a correction", "Brings back what you typed") }
        group("SLIDE", null) { tip("Through the letters of a word", "Types it without lifting your finger"); tip("From 123 to a symbol", "Types it and goes back to the letters") }
    }
    private fun LinearLayout.tip(title: String, about: String) { item(title, about, null, tap = null) }
    private fun privacy() {
        title("Privacy")
        group("YOUR TYPING", "When you dictate, your phone's speech service (usually Google's) hears you, and may use the internet.") {
            tip("Stays on this phone", "What you type, the words iKeyboard learned from you, and what you copied")
            tip("Internet only for languages", "This app goes online only when you tap Add or Get, to download word suggestions from GitHub. The keyboard itself never does.")
        }
        group(null, if (android.os.Build.VERSION.SDK_INT < 33) null else if (windowManager.isCrossWindowBlurEnabled) "Live blur: available on this phone." else "Live blur: turned off by this phone right now. Battery saver turns it off, and some makers never allow it. The keyboard is see-through without blur instead.") {
            row("Reset Learned Words", "", true) {
                AlertDialog.Builder(this@SetupActivity).setTitle("Reset learned words?").setMessage("Words and habits iKeyboard learned from you are deleted.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Reset") { _, _ -> filesDir.listFiles { f -> f.name.startsWith("learned") }?.forEach { it.delete() }; settings.store.edit().putInt("forget", settings.store.getInt("forget", 0) + 1).apply() }.show()
            }
            row("Licenses", "", false) {
                AlertDialog.Builder(this@SetupActivity).setTitle("Licenses").setMessage(LICENSES + "\n\n" + assets.open("inter_license.txt").bufferedReader().readText() + "\n\n" + assets.open("mozc_license.txt").bufferedReader().readText() + "\n\n" + assets.open("mcbopomofo_license.txt").bufferedReader().readText()).setPositiveButton("OK", null).show()
            }
        }
    }

    private fun LinearLayout.switch(title: String, key: String, about: String? = null) = switch(title, settings.on(key), about) { settings.set(key, it); sample?.refresh(); true }
    private fun style() = startActivity(Intent(this, PickActivity::class.java).putExtra("choice", Settings.STYLE.key))
    private val sample get() = list.findViewWithTag<Sample>("sample")
    private fun LinearLayout.choice(c: Choice, about: String? = null) = row(c.title, c.names[settings.at(c)] + "  ›", false, about) { startActivity(Intent(context, PickActivity::class.java).putExtra("choice", c.key)) }

    /** The keyboard as it will look, to see and not to type on. */
    @android.annotation.SuppressLint("ViewConstructor")
    private class Sample(c: Context, private val settings: Settings, private val night: Boolean) : android.widget.FrameLayout(c) {
        private val board = BoardView(c, Nobody)
        init {
            board.free = true; tag = "sample"; importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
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
        override fun edit(what: Tool) {}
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
        override fun size(share: Float, left: Float, right: Float) {}
        override fun standardSize() {}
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
        const val PAGE = "page"
        /** Other words people may look for. */
        private val WORDS = mapOf("Haptic" to "vibration vibrate buzz", "Haptic Strength" to "vibration vibrate", "Sound" to "click mute silent noise", "Volume" to "loud sound", "Appearance" to "theme night mode", "Color" to "background theme", "Language Button" to "globe",
            "Predictive Text" to "suggestions predictions autocomplete", "Auto-Correction" to "spelling fix", "Auto-Capitalization" to "capitals uppercase caps", "Microphone Button" to "mic voice dictation", "Dictation" to "voice speech mic", "Slide to Type" to "swipe glide gesture",
            "Height" to "size bigger smaller", "Resize by Dragging…" to "bigger smaller height width", "Options Button" to "menu more 3 dots", "Number Row" to "digits numbers", "Key Popups" to "preview bubble", "Liquid Glass" to "blur transparent", "Letter Size" to "font text", "Bold Letters" to "font text",
            "English Letters" to "layout keyboard order qwerty azerty qwertz dvorak colemak", "Hold Time" to "long press delay", "Close Button" to "hide", "Reset Learned Words" to "delete clear history dictionary", "“.” Shortcut" to "double space full stop", "Clipboard History" to "copy paste", "Key Corners" to "round shape", "Smart Punctuation" to "quotes", "Keyboard Style" to "theme layout", "Space Below Keys" to "bottom gap")
        private val dust = Regex("[^\\p{L}\\p{N}]+")
        /** How well a setting answers, 0 the best, or nothing if it does not. Every word has to start one of its words. */
        internal fun score(query: String, title: String, more: String): Int? {
            fun words(s: String) = s.lowercase().split(dust).filter { it.isNotEmpty() }
            val q = words(query); if (q.isEmpty()) return null
            val t = words(title); val all = t + words(more); val whole = q.joinToString(""); val name = t.joinToString("")
            return if (name.startsWith(whole)) 0 else if (q.all { w -> t.any { it.startsWith(w) } } || whole.length > 3 && whole in name) 1 else if (q.all { w -> all.any { it.startsWith(w) } }) 2 else null
        }
        const val LICENSES = "English, Spanish, Portuguese, French, German, Italian, Dutch, Polish, Turkish, Russian, Croatian, Czech, Danish, Finnish, Greek, Hebrew, Latvian, Lithuanian, Norwegian, Romanian, Serbian, Slovenian and Swedish word lists: Android Open Source Project, Apache License 2.0, changed.\n\nAll other word lists, except Japanese and Chinese: FrequencyWords by Hermit Dave (github.com/hermitdave/FrequencyWords), from OpenSubtitles, CC BY-SA 4.0, changed. The changed lists are under the same license.\n\nJapanese dictionary: Mozc by Google Inc. and others (github.com/google/mozc), changed. Its licenses are below.\n\nZhuyin dictionary: McBopomofo by Mengjuei Hsieh and others (github.com/openvanilla/McBopomofo), changed. MIT License, below.\n\nChinese Pinyin dictionaries: Android Open Source Project (PinyinIME), Apache License 2.0, changed. Traditional Chinese made with OpenCC by BYVoid (github.com/BYVoid/OpenCC), Apache License 2.0.\n\nEmoji names: Unicode, Inc., Unicode License v3 (unicode.org/license.txt).\n\nLiquid glass effect: Backdrop by Kyant (github.com/Kyant0/AndroidLiquidGlass), Apache License 2.0. Jetpack Compose: Android Open Source Project, Apache License 2.0.\n\niKeyboard is not made by or connected with Apple.\n\nInter Tight font:"
    }
}
