package im.voai.twinkeys

import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.Normalizer

/** Searching for languages, adding them and taking them away. */
class LanguagesActivity : Page() {
    private lateinit var rows: LinearLayout
    private lateinit var search: EditText
    private val watch = { l: Lang ->
        // The row may be far up the page.
        if (Packs.state(this, l) in listOf(Packs.State.READY, Packs.State.FAILED) && l in settings.langs) say(if (Packs.state(this, l) == Packs.State.READY) "${l.english} is ready and works offline" else "${l.english}: ${Packs.why(l)}")
        // Only the text while it is on its way, so that the page stays still.
        val s = Packs.state(this, l); val about = rows.findViewWithTag<View>(l)?.findViewWithTag<TextView>("about")
        if (s == Packs.State.LOADING && about != null && Packs.percent(l) > 0) about.text = status(this, l) else fill()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        back(); title("Languages")
        val box = searchField("Search ${Lang.entries.size} languages", state?.getString("search") ?: intent.getStringExtra("search") ?: "") { fill() }
        search = box.findViewWithTag("search")
        list.isFocusableInTouchMode = true // The keyboard should wait for a tap.
        list.addView(box, LinearLayout.LayoutParams(-1, -2).apply { marginStart = 16.dp(); marginEnd = 16.dp(); topMargin = 6.dp() })
        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; list.addView(rows); list.addView(View(this), LinearLayout.LayoutParams(1, 32.dp()))
    }
    override fun onStart() { super.onStart(); Packs.watchers += watch; fill() }
    override fun onStop() { super.onStop(); Packs.watchers -= watch }
    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putString("search", search.text.toString()) }

    private fun fill() {
        rows.removeAllViews()
        val q = search.text.toString(); val on = settings.langs; val found = find(q)
        val mine = on.filter { it in found }; val more = found.filter { it !in on }
        if (mine.isNotEmpty()) group("YOUR LANGUAGES", if (q.isBlank()) if (settings.on(Settings.GLOBE)) "Tap the globe on the keyboard to go to the next one." else "The language button is hidden. Hold the emoji key to change language." else null, rows) { for (l in mine) mine(l) }
        if (more.isNotEmpty()) group(if (q.isBlank()) "MORE LANGUAGES" else "FOUND", "Adding a language downloads its word suggestions once. That needs the internet. After that it all works offline, and the keys work right away.", rows) {
            for (l in more) item(l.english, listOfNotNull(l.title.takeIf { it != l.english }, about(l)).joinToString(" · "), pill("Add", false) { add(l) }, tap = null).tag = l
        }
        if (found.isEmpty()) rows.addView(text("No language called “${q.trim()}”", 17f, gray).apply { gravity = android.view.Gravity.CENTER; setPadding(32.dp(), 40.dp(), 32.dp(), 0) })
    }
    private fun LinearLayout.mine(l: Lang) {
        val s = Packs.state(context, l); val again = s == Packs.State.FAILED || s == Packs.State.GET
        val row = item(l.english, status(context, l), null, tap = null); row.tag = l
        if (again) row.addView(pill(if (s == Packs.State.GET) "Get" else "Try Again", true) { Packs.get(context, l) }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = 8.dp() })
        row.addView(pill("Remove", false) { remove(l) })
    }
    private fun about(l: Lang) = when (Packs.state(this, l)) { Packs.State.GET, Packs.State.FAILED -> amount(Packs.size(this, l)); Packs.State.NONE -> "without word suggestions"; else -> "already in the app" }
    private fun add(l: Lang) { settings.langs = settings.langs + l; Packs.get(this, l); fill(); say(if (Packs.state(this, l) == Packs.State.LOADING) "${l.english} added. Downloading word suggestions…" else "${l.english} added") }
    private var last: Toast? = null
    private fun say(s: String) { last?.cancel(); last = Toast.makeText(this, s, Toast.LENGTH_SHORT).also { it.show() } }
    private fun remove(l: Lang) {
        val left = settings.langs - l
        if (left.isEmpty()) return Toast.makeText(this, "Keep at least one language", Toast.LENGTH_SHORT).show()
        settings.langs = left; Packs.remove(this, l); fill()
    }

    companion object {
        private fun amount(bytes: Int) = if (bytes >= 1_000_000) "%.1f MB".format(java.util.Locale.ROOT, bytes / 1e6) else "${maxOf(1, bytes / 1000)} KB"
        fun status(c: Context, l: Lang) = when (Packs.state(c, l)) {
            Packs.State.BUILT_IN, Packs.State.READY -> "Ready. Works offline."
            Packs.State.NONE -> "Ready, without word suggestions. It learns the words you type."
            Packs.State.GET -> "You can type. Word suggestions: ${amount(Packs.size(c, l))}"
            Packs.State.LOADING -> if (Packs.percent(l) == 0) "Downloading word suggestions…" else "Downloading word suggestions… ${Packs.percent(l)}%"
            Packs.State.FAILED -> Packs.why(l)
        }
        /** Other names people look for. */
        private val names = mapOf(Lang.TH to "Kedmanee", Lang.TH24 to "Thai24", Lang.FA to "Farsi Iran Dari", Lang.TL to "Tagalog Philippines", Lang.ZH to "Mandarin Pinyin Zhongwen Hanyu", Lang.ZB to "Bopomofo Taiwan Traditional Mandarin Zhongwen ㄅㄆㄇㄈ", Lang.ZT to "Mandarin Taiwan Hong Kong Pinyin Zhongwen", Lang.NB to "Bokmal Nynorsk Norge", Lang.HE to "Ivrit Israel", Lang.CKB to "Kurdi Soranî", Lang.KU to "Kurmanci", Lang.GA to "Gaelic",
            Lang.BN to "Bangla Bangladesh", Lang.PA to "Gurmukhi Panjabi", Lang.EL to "Ellinika Hellenic", Lang.DE to "Deutsch Austria Switzerland", Lang.KA to "Kartuli", Lang.HY to "Hayeren", Lang.KM to "Cambodia", Lang.SI to "Sri Lanka Sinhalese", Lang.NL to "Flemish Belgium", Lang.EU to "Euskera", Lang.PS to "Pashtu Afghanistan",
            Lang.PT to "Brazilian Brasil", Lang.CEB to "Bisaya Visayan", Lang.HI to "India", Lang.VI to "Telex Tieng Viet", Lang.AR to "Arabi", Lang.JA to "Nihongo Hiragana", Lang.JR to "Nihongo Romaji", Lang.KO to "Hangul Hangugeo", Lang.RU to "Russkiy", Lang.UK to "Ukrainska", Lang.BG to "Balgarski", Lang.SR to "Srpski Cyrillic", Lang.EN to "American British", Lang.ES to "Castellano Mexico", Lang.TH to "Phasa Thai", Lang.OR to "Oriya", Lang.MI to "Maori")
        private fun bare(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).filter { it !in '\u0300'..'\u036f' && it != 'ʻ' }.replace('ı', 'i')
        private val texts by lazy { Lang.entries.associateWith { l -> bare("${l.english} ${l.title} ${names[l] ?: ""}") } }
        /** By name, in English or the language itself, and the best ones first. */
        fun find(q: String): List<Lang> {
            val all = Lang.entries.sortedBy { it.english }; val s = bare(q.trim()); if (s.isEmpty()) return all
            fun rank(l: Lang) = texts[l]!!.let { t -> if (bare(l.english).startsWith(s) || bare(l.title).startsWith(s)) 0 else if (l.code == s) 1 else if (t.split(' ', ',', '(').any { it.startsWith(s) }) 2 else if (s.length > 2 && s in t) 3 else -1 }
            return all.map { it to rank(it) }.filter { it.second >= 0 }.sortedBy { it.second }.map { it.first }
        }
    }
}
