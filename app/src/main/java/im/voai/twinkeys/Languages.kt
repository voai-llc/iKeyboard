package im.voai.twinkeys

import java.text.Normalizer
import java.util.Locale

/** How a language is typed: letters that are the text, Korean blocks, sounds that are then converted, or Vietnamese, where some letters add marks to the word. */
enum class Way { WORDS, HANGUL, KANA, ROMAJI, PINYIN, TELEX, THAI24, ZHUYIN }

/** [abc] is on the key that goes back to the letters. [zero]: the script has digits of its own. [own]: they are on the keys, and not only offered when a digit is held. */
enum class Script(val abc: String, val cased: Boolean = false, val zero: Char? = null, val own: Boolean = false, val rtl: Boolean = false, val danda: Boolean = false) {
    LATIN("ABC", true), CYRILLIC("АБВ", true), GREEK("ΑΒΓ", true), ARMENIAN("ԱԲԳ", true), GEORGIAN("აბგ"), HEBREW("אבג", rtl = true),
    ARABIC("أ ب ج", zero = '٠', own = true, rtl = true), PERSIAN("ا ب پ", zero = '۰', own = true, rtl = true), URDU("ا ب پ", zero = '۰', rtl = true),
    DEVANAGARI("कखग", zero = '०', danda = true), BENGALI("কখগ", zero = '০', danda = true), GURMUKHI("ਕਖਗ", zero = '੦', danda = true), GUJARATI("કખગ", zero = '૦'),
    ODIA("କଖଗ", zero = '୦', danda = true), TAMIL("அஆஇ", zero = '௦'), TELUGU("అఆఇ", zero = '౦'), KANNADA("ಅಆಇ", zero = '೦'), MALAYALAM("അആഇ", zero = '൦'),
    SINHALA("අආඉ"), THAI("กขค", zero = '๐'), LAO("ກຂຄ", zero = '໐'), KHMER("កខគ", zero = '០'), ASIAN("ABC")
}

private const val QWERTY = "qwertyuiop asdfghjkl zxcvbnm"
private const val QWERTZ = "qwertzuiop asdfghjkl yxcvbnm"
/** Where the letters are in English, for the answers of [Settings.ORDER]. The signs in them are where they are on real keyboards of that kind. */
private val ORDERS by lazy { listOf(QWERTY, "azertyuiop qsdfghjklm wxcvbn'", QWERTZ, "',.pyfgcrl aoeuidhtns qjkxbmwvz", "qwfpgjluy; arstdhneio zxcvbkm").map { Order(it.split(' '), true) } }

/** Three rows of letters, and how far each is moved in. */
class Order(val rows: List<String>, private val shifts: Boolean, widest: Int = 0) {
    val columns = maxOf(10, maxOf(widest, rows.maxOf { it.length }), rows[2].length + if (shifts) 2 else 1)
    /** How far row [r] is moved in, in keys. Without shift, the last row starts at the edge. */
    fun start(r: Int) = if (r == 2 && !shifts) 0f else (columns - rows[r].length) / 2f
}

private const val RUSSIAN = "йцукенгшщзх фывапролджэ ячсмитьбю"
// The InScript places, which are the same for all scripts of India. Signs are on the first page, and the whole vowels behind shift.
private const val DEVA = "ौैाीूबहगदजड़ ोे्िुपरकतचटॉ ृंमनवलसय।"
private const val DEVA2 = "औऐआईऊभङघधझढञ ओएअइउफऱखथछठऑ ऋँणःॅळशष॥"

/**
 * [title] is shown in the globe menu, [mark] on the space bar. [near] letters come first when a key is held. [fixes]: whole words may be corrected, and not only accents.
 * [rows] has three rows of letters, or four, with the first one above the others. [alt] is what shift turns them into, for scripts without capitals.
 * [joined]: written without spaces between words.
 */
enum class Lang(val code: String, val english: String, val title: String, rows: String, val near: String = "", alt: String = "", val script: Script = Script.LATIN,
                val way: Way = Way.WORDS, mark: String? = null, speech: String? = null, val fixes: Boolean = false, val joined: Boolean = false) {
    // Their names are in people's settings, so they stay as they are.
    EN("en", "English", "English", QWERTY, speech = "en-US", fixes = true),
    AR("ar", "Arabic", "العربية", "ضصثقفغعهخحج شسيبلاتنمكط ذءؤرىةوزظد", script = Script.ARABIC, mark = "ع"),
    ID("id", "Indonesian", "Bahasa Indonesia", QWERTY, "é", speech = "id-ID"),
    MS("ms", "Malay", "Bahasa Melayu", QWERTY, "é", speech = "ms-MY"),
    TL("tl", "Filipino", "Filipino", QWERTY, "ñ", mark = "FIL", speech = "fil-PH"),
    ES("es", "Spanish", "Español", "qwertyuiop asdfghjklñ zxcvbnm", "áéíóúü", speech = "es-ES"),
    PT("pt", "Portuguese, Brazil", "Português", QWERTY, "ãáâàéêíõóôúç", speech = "pt-BR"),
    FR("fr", "French", "Français", "azertyuiop qsdfghjklm wxcvbn'", "éèêëàâîïôœùûüçÿ", speech = "fr-FR"),
    DE("de", "German", "Deutsch", "qwertzuiopü asdfghjklöä yxcvbnm", "ß", speech = "de-DE"),
    IT("it", "Italian", "Italiano", QWERTY, "àèéìòù", speech = "it-IT"),
    NL("nl", "Dutch", "Nederlands", QWERTY, "ëéèïóöü", speech = "nl-NL"),
    PL("pl", "Polish", "Polski", QWERTY, "ąćęłńóśżź", speech = "pl-PL"),
    TR("tr", "Turkish", "Türkçe", "qwertyuıopğü asdfghjklşi zxcvbnmöç", "âîû", speech = "tr-TR"),
    RU("ru", "Russian", "Русский", RUSSIAN, "ёъ", script = Script.CYRILLIC, speech = "ru-RU"),
    KO("ko", "Korean", "한국어", "ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔ ㅁㄴㅇㄹㅎㅗㅓㅏㅣ ㅋㅌㅊㅍㅠㅜㅡ", way = Way.HANGUL, script = Script.ASIAN, mark = "한", speech = "ko-KR"),
    JA("ja", "Japanese, Kana", "日本語かな", "あかさ たなは まやら わ、", way = Way.KANA, script = Script.ASIAN, mark = "空白", speech = "ja-JP"),
    JR("ja-latn", "Japanese, Romaji", "日本語ローマ字", "qwertyuiop asdfghjklー zxcvbnm", way = Way.ROMAJI, script = Script.ASIAN, mark = "ローマ字", speech = "ja-JP"),
    ZH("zh", "Chinese, Simplified", "简体中文", QWERTY, way = Way.PINYIN, script = Script.ASIAN, mark = "拼音", speech = "zh-CN"),
    ZT("zh-hant", "Chinese, Traditional", "繁體中文", QWERTY, way = Way.PINYIN, script = Script.ASIAN, mark = "拼音", speech = "zh-TW"),
    ZB("zh-bopo", "Chinese, Zhuyin", "注音", "ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦ ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ", way = Way.ZHUYIN, script = Script.ASIAN, mark = "注音", speech = "zh-TW"),

    AF("af", "Afrikaans", "Afrikaans", QWERTY, "êëéèïîôöûáü"),
    SQ("sq", "Albanian", "Shqip", QWERTY, "çë"),
    HY("hy", "Armenian", "Հայերեն", "էթփձջևրչճժ քոեռտըւիօպխծշ ասդֆգհյկլ զղցվբնմ", script = Script.ARMENIAN, mark = "ՀԱ"),
    AS("as", "Assamese", "অসমীয়া", "ৌৈাীূবহগদজড় োে্িুপৰকতচট ৃংমনৱলসযয়", alt = "ঔঐআঈঊভঙঘধঝঢঞ ওএঅইউফরখথছঠ ঋঁণঃৎ।শষড়", script = Script.BENGALI, mark = "অ", speech = "as-IN"),
    AZ("az", "Azerbaijani", "Azərbaycanca", "qüertyuiopöğ asdfghjklıə zxcvbnmçş", "w"),
    EU("eu", "Basque", "Euskara", "qwertyuiop asdfghjklñ zxcvbnm", "ç"),
    BE("be", "Belarusian", "Беларуская", "йцукенгшўзх' фывапролджэ ячсмітьбю", "ё", script = Script.CYRILLIC),
    BN("bn", "Bengali", "বাংলা", "ৌৈাীূবহগদজড় োে্িুপরকতচট ৃংমনলসযয়।", alt = "ঔঐআঈঊভঙঘধঝঢঞ ওএঅইউফৰখথছঠ ঋঁণঃৎশষড়॥", script = Script.BENGALI, mark = "অ", speech = "bn-BD"),
    BS("bs", "Bosnian", "Bosanski", "qwertzuiopšđ asdfghjklčćž yxcvbnm"),
    BR("br", "Breton", "Brezhoneg", QWERTY, "êñùûü"),
    BG("bg", "Bulgarian", "Български", "явертъуиопч асдфгхйклшщ зьцжбнмю", "ѝ", script = Script.CYRILLIC),
    CA("ca", "Catalan", "Català", QWERTY, "àçéèíïóòúü·"),
    CEB("ceb", "Cebuano", "Binisaya", QWERTY, "ñ"),
    HR("hr", "Croatian", "Hrvatski", "qwertzuiopšđ asdfghjklčćž yxcvbnm"),
    CS("cs", "Czech", "Čeština", QWERTZ, "áčďéěíňóřšťúůýž"),
    DA("da", "Danish", "Dansk", "qwertyuiopå asdfghjklæø zxcvbnm", "éüäö"),
    EO("eo", "Esperanto", "Esperanto", QWERTY, "ĉĝĥĵŝŭ"),
    ET("et", "Estonian", "Eesti", "qwertyuiopüõ asdfghjklöä zxcvbnm", "šž"),
    FO("fo", "Faroese", "Føroyskt", "qwertyuiopåð asdfghjklæø zxcvbnm", "áíóúý"),
    FI("fi", "Finnish", "Suomi", "qwertyuiopå asdfghjklöä zxcvbnm", "šž"),
    FY("fy", "Frisian", "Frysk", QWERTY, "âêîôûúëïöü"),
    GL("gl", "Galician", "Galego", "qwertyuiop asdfghjklñ zxcvbnm", "áéíóúüï"),
    KA("ka", "Georgian", "ქართული", "ქწერტყუიოპ ასდფგჰჯკლ ზხცვბნმ", alt = "ქჭეღთყუიოპ აშდფგჰჟკლ ძხჩვბნმ", script = Script.GEORGIAN, mark = "ქა"),
    EL("el", "Greek", "Ελληνικά", "ςερτυθιοπ ασδφγηξκλ ζχψωβνμ", "άέήίόύώϊϋΐΰ", script = Script.GREEK, mark = "ΕΛ"),
    GU("gu", "Gujarati", "ગુજરાતી", "ૌૈાીૂબહગદજડ઼ ોે્િુપરકતચટૉ ૃંમનવલસયૅ", alt = "ઔઐઆઈઊભઙઘધઝઢઞ ઓએઅઇઉફૄખથછઠઑ ઋઁણઃૐળશષઍ", script = Script.GUJARATI, mark = "ગુ", speech = "gu-IN"),
    HT("ht", "Haitian Creole", "Kreyòl Ayisyen", QWERTY, "èòà"),
    HA("ha", "Hausa", "Hausa", QWERTY, "ɓɗƙƴ"),
    HAW("haw", "Hawaiian", "ʻŌlelo Hawaiʻi", "qwertyuiop asdfghjklʻ zxcvbnm", "āēīōū"),
    HE("he", "Hebrew", "עברית", "קראטוןםפ שדגכעיחלךף זסבהנמצתץ", script = Script.HEBREW, mark = "עב", speech = "he-IL"),
    HI("hi", "Hindi", "हिन्दी", DEVA, alt = DEVA2, script = Script.DEVANAGARI, mark = "हि", speech = "hi-IN"),
    HU("hu", "Hungarian", "Magyar", "qwertzuiopőú asdfghjkléáű yxcvbnmöüó", "í"),
    IS("is", "Icelandic", "Íslenska", "qwertyuiopð asdfghjklæö zxcvbnmþ", "áéíóúý"),
    IG("ig", "Igbo", "Igbo", QWERTY, "ịọụṅẹ"),
    GA("ga", "Irish", "Gaeilge", QWERTY, "áéíóú"),
    JV("jv", "Javanese", "Basa Jawa", QWERTY, "éèâåê"),
    KN("kn", "Kannada", "ಕನ್ನಡ", "ೌೈಾೀೂಬಹಗದಜಡೃ ೋೇ್ಿುಪರಕತಚಟೊ ೆಂಮನವಲಸಯ", alt = "ಔಐಆಈಊಭಙಘಧಝಢಋ ಓಏಅಇಉಫಱಖಥಛಠಒ ಎಃಣ಼ಞಳಶಷ", script = Script.KANNADA, mark = "ಕ", speech = "kn-IN"),
    KK("kk", "Kazakh", "Қазақша", "әіңғүұқөһ $RUSSIAN", "ёъ", script = Script.CYRILLIC),
    KM("km", "Khmer", "ខ្មែរ", "១២៣៤៥៦៧៨៩០ឥឲ ឆឹេរតយុិោផៀឪ ាសដថងហ្កលើ់ឮ ឋខចវបនមំ។៊", alt = "!ៗ\"៛%៍័៏()៌៎ ឈឺែឬទួូីៅភឿឰ ាៃឌធអះញគឡើ៉ឯ ឍឃជ៖ពណមៈ៕?", script = Script.KHMER, joined = true, mark = "ខ", speech = "km-KH"),
    KU("ku", "Kurdish, Kurmanji", "Kurdî", QWERTY, "çêîşû"),
    CKB("ckb", "Kurdish, Sorani", "کوردی", "قوەرتیئحۆپ اسدفگهژکل زخجڤبنم", alt = "غؤێڕطيءعوث آشذفغھژكڵ ضخچظبنم", script = Script.ARABIC, mark = "ک"),
    KY("ky", "Kyrgyz", "Кыргызча", RUSSIAN, "ңөүёъ", script = Script.CYRILLIC),
    LO("lo", "Lao", "ລາວ", "ຢຟໂຖຸູຄຕຈຂຊໍ ົໄຳພະິີຮນຍບລ ັຫກດເ້່າສວງ ຜປແອຶືທມໃຝ", alt = "໑໒໓໔໌ຼ໕໖໗໘໙ໍ ົ໐ຳ₭+ິີຣໜຽບ” ັ;.,:໊໋!?%“ (ຯແ)ຶືໆໝໃຝ", script = Script.LAO, joined = true, mark = "ລາວ", speech = "lo-LA"),
    LA("la", "Latin", "Latina", QWERTY, "āēīōūæœ"),
    LV("lv", "Latvian", "Latviešu", QWERTY, "āčēģīķļņšūž"),
    LT("lt", "Lithuanian", "Lietuvių", QWERTY, "ąčęėįšųūž"),
    LB("lb", "Luxembourgish", "Lëtzebuergesch", QWERTZ, "äéëèêôöü"),
    MK("mk", "Macedonian", "Македонски", "љњертѕуиопшѓ асдфгхјклчќж зџцвбнм", "ѐѝ", script = Script.CYRILLIC),
    MG("mg", "Malagasy", "Malagasy", QWERTY, "àâéèêëìïîñô"),
    ML("ml", "Malayalam", "മലയാളം", "ൗൈാീൂബഹഗദജഡൃ ോേ്ിുപരകതചടൊ െംമനവലസയ", alt = "ഔഐആഈഊഭങഘധഝഢഋ ഓഏഅഇഉഫറഖഥഛഠഒ എഃണഞഴളശഷ", script = Script.MALAYALAM, mark = "മ", speech = "ml-IN"),
    MT("mt", "Maltese", "Malti", QWERTY, "ċġħżàèìòù"),
    MI("mi", "Māori", "Te Reo Māori", QWERTY, "āēīōū"),
    MR("mr", "Marathi", "मराठी", DEVA, alt = DEVA2, script = Script.DEVANAGARI, mark = "म", speech = "mr-IN"),
    MN("mn", "Mongolian", "Монгол", "фцужэнгшүзкъ йыбөахролдпе ячёсмитьвю", "щ", script = Script.CYRILLIC),
    NE("ne", "Nepali", "नेपाली", DEVA, alt = DEVA2, script = Script.DEVANAGARI, mark = "ने", speech = "ne-NP"),
    NB("nb", "Norwegian", "Norsk", "qwertyuiopå asdfghjkløæ zxcvbnm", "éèêóòôäö", mark = "NO", speech = "nb-NO"),
    OR("or", "Odia", "ଓଡ଼ିଆ", "ୌୈାୀୂବହଗଦଜଡ଼ ୋେ୍ିୁପରକତଚଟ ୃଂମନୱଲସୟଯ", alt = "ଔଐଆଈଊଭଙଘଧଝଢଞ ଓଏଅଇଉଫଃଖଥଛଠ ଋଁଣ।ଵଳଶଷଡ଼", script = Script.ODIA, mark = "ଓ"),
    PS("ps", "Pashto", "پښتو", "ټډړپښژېۍئځڅڼ ضصثقفغعهخحجچ شسیبلاتنمکګ ظطزرذدوږآء", "گ", script = Script.PERSIAN, mark = "پښ"),
    FA("fa", "Persian", "فارسی", "ضصثقفغعهخحجچ شسیبلاتنمکگ ظطژزرذدپو\u200c", "ء", script = Script.PERSIAN, mark = "فا", speech = "fa-IR"),
    PP("pt-pt", "Portuguese, Portugal", "Português (Portugal)", QWERTY, "ãáâàéêíõóôúç", mark = "PT", speech = "pt-PT"),
    PA("pa", "Punjabi", "ਪੰਜਾਬੀ", "ੌੈਾੀੂਬਹਗਦਜਡ਼ ੋੇ੍ਿੁਪਰਕਤਚਟ ੰਂਮਨਵਲਸਯੱ", alt = "ਔਐਆਈਊਭਙਘਧਝਢਞ ਓਏਅਇਉਫੜਖਥਛਠ ੳਁਣਜ਼ਗ਼ਲ਼ਸ਼ਖ਼ਫ਼", script = Script.GURMUKHI, mark = "ਪੰ", speech = "pa-IN"),
    RO("ro", "Romanian", "Română", QWERTY, "ăâîșț", speech = "ro-RO"),
    SM("sm", "Samoan", "Gagana Sāmoa", "qwertyuiop asdfghjklʻ zxcvbnm", "āēīōū"),
    GD("gd", "Scottish Gaelic", "Gàidhlig", QWERTY, "àèìòùáéó"),
    SR("sr", "Serbian", "Српски", "љњертзуиопшђ асдфгхјклчћж џцвбнм", script = Script.CYRILLIC, mark = "СР", speech = "sr-RS"),
    SI("si", "Sinhala", "සිංහල", "ුඅැරඑහමසදච ්ිාෙටයවනකත ංජඩඉබපලග", alt = "ූඋෑඍඔශඹෂධඡ ෟීෘෆඨඤඥණඛථ ඃඣඪඊභඵළඝ", script = Script.SINHALA, mark = "සිං", speech = "si-LK"),
    SK("sk", "Slovak", "Slovenčina", QWERTZ, "áäčďéíĺľňóôŕšťúýž"),
    SL("sl", "Slovenian", "Slovenščina", "qwertzuiopš asdfghjklčž yxcvbnm", "ćđ"),
    SO("so", "Somali", "Soomaali", QWERTY),
    SU("su", "Sundanese", "Basa Sunda", QWERTY, "éè"),
    SW("sw", "Swahili", "Kiswahili", QWERTY),
    SV("sv", "Swedish", "Svenska", "qwertyuiopå asdfghjklöä zxcvbnm", "éàü", speech = "sv-SE"),
    TG("tg", "Tajik", "Тоҷикӣ", RUSSIAN, "ғӣқӯҳҷёъ", script = Script.CYRILLIC),
    TA("ta", "Tamil", "தமிழ்", "ௌைாீூஹஙனணஜஞ ோே்ிுபரகதசட ெொமநவலஸயழ", alt = "ஔஐஆஈஊஃஙனணஶஞ ஓஏஅஇஉபறகதசட எஒமநவளஷயழ", script = Script.TAMIL, mark = "த", speech = "ta-IN"),
    TT("tt", "Tatar", "Татарча", "әөүҗңһ $RUSSIAN", "ёъ", script = Script.CYRILLIC),
    TE("te", "Telugu", "తెలుగు", "ౌైాీూబహగదజడృ ోే్ిుపరకతచటొ ెంమనవలసయ", alt = "ఔఐఆఈఊభఙఘధఝఢఋ ఓఏఅఇఉఫఱఖథఛఠఒ ఎఁణఃఞళశష", script = Script.TELUGU, mark = "తె", speech = "te-IN"),
    TH("th", "Thai", "ไทย", "ๅ/-ภถุึคตจขช ๆไำพะัีรนยบล ฟหกดเ้่าสวงฃ ผปแอิืทมใฝ", alt = "+๑๒๓๔ู฿๕๖๗๘๙ ๐\"ฎฑธํ๊ณฯญฐ, ฤฆฏโฌ็๋ษศซ.ฅ ()ฉฮฺ์?ฒฬฦ", script = Script.THAI, joined = true, mark = "ไทย", speech = "th-TH"),
    TH24("th-x-24", "Thai, 24 Keys", "ไทย 24 ปุ่ม", "abcdef ghijkl mnopqr stuvwx", way = Way.THAI24, script = Script.THAI, joined = true, mark = "วรรค", speech = "th-TH"),
    TK("tk", "Turkmen", "Türkmençe", QWERTY, "äçöüşžňý"),
    UK("uk", "Ukrainian", "Українська", "йцукенгшщзхї фівапролджєґ ячсмитьбю'", script = Script.CYRILLIC, speech = "uk-UA"),
    UR("ur", "Urdu", "اردو", "قوعرتےءیہپ اسدفگحجکل زشچطبنم", alt = "ْؤّڑٹۓئِۃُ آصڈًغھضخٰ ذژثظٔںَ", script = Script.URDU, mark = "اُ", speech = "ur-PK"),
    UZ("uz", "Uzbek", "Oʻzbekcha", "qwertyuiop asdfghjklʻ zxcvbnmʼ"),
    VI("vi", "Vietnamese", "Tiếng Việt", QWERTY, way = Way.TELEX, speech = "vi-VN"),
    CY("cy", "Welsh", "Cymraeg", QWERTY, "âêîôûŵŷáéíóúàèìòùäëïöüẁẃẅỳ"),
    XH("xh", "Xhosa", "isiXhosa", QWERTY),
    YO("yo", "Yoruba", "Yorùbá", "ẹọṣ\u0301\u0300 $QWERTY", "áàéèíìóòúùńǹḿ"),
    ZU("zu", "Zulu", "isiZulu", QWERTY);

    val mark = mark ?: code.uppercase(Locale.ROOT)
    val speech = speech ?: code
    private val all = rows.split(' ')
    private val shifted = alt.split(' ').joinToString("")
    private val plain = if (alt.isEmpty()) "" else all.joinToString("")
    /** The three rows of letters, and the one above them, if the script needs it. */
    val rows = all.takeLast(if (way == Way.KANA) 4 else 3)
    val top = if (way != Way.KANA && all.size == 4) all[0] else ""
    val alts = if (alt.isEmpty()) emptyList() else alt.split(' ')
    val rtl get() = script.rtl
    private val locale = Locale.forLanguageTag(code)
    /** Has capitals. */
    val cased = alt.isEmpty() && script.cased
    /** Has something behind shift. */
    val shifts = cased || alt.isNotEmpty() || script == Script.ASIAN && way != Way.ZHUYIN
    /** Words can be drawn over the letters: every letter of a word must be on the first page. */
    val draws get() = way == Way.WORDS && alts.isEmpty() || thai
    val thai get() = this == TH || this == TH24

    // Turkish has its own pairs: i and İ, ı and I.
    fun up(s: String) = if (way == Way.HANGUL) swap(s, "ㅂㅈㄷㄱㅅㅐㅔ", "ㅃㅉㄸㄲㅆㅒㅖ") else if (plain.isNotEmpty()) swap(s, plain, shifted) else if (cased || script == Script.ASIAN) s.uppercase(locale) else s
    private fun swap(s: String, from: String, to: String) = String(CharArray(s.length) { i -> from.indexOf(s[i]).let { if (it < 0) s[i] else to[it] } })
    /** What words are looked up by. Korean ones by their key presses. */
    fun down(s: String): String = if (way == Way.HANGUL) Hangul.split(s) else if (cased || script == Script.ASIAN) s.lowercase(locale)
        // The same letter can be written in two ways in the scripts of India.
        else if (Normalizer.isNormalized(s, Normalizer.Form.NFC)) s else Normalizer.normalize(s, Normalizer.Form.NFC)
    /** Typed by sound, with the ways to write it above the keys. */
    val converts get() = way == Way.KANA || way == Way.ROMAJI || chinese || way == Way.THAI24
    val chinese get() = way == Way.PINYIN || way == Way.ZHUYIN
    /** Chinese as in Taiwan. */
    val taiwan get() = this == ZT || this == ZB
    val japanese get() = way == Way.KANA || way == Way.ROMAJI
    /** On the key that goes back to the letters. */
    val back get() = when (way) { Way.HANGUL -> "가나다"; Way.KANA, Way.ROMAJI -> "あいう"; Way.PINYIN -> "拼音"; Way.ZHUYIN -> "注音"; else -> script.abc }
    /** The digits on the keys. */
    val digits get() = if (script.own) native else "1234567890"
    val native get() = script.zero?.let { z -> String(CharArray(10) { z + (it + 1) % 10 }) } ?: ""
    fun title(s: String) = if (cased) s.replaceFirstChar { it.toString().uppercase(locale) } else s
    private val usual = Order(this.rows, shifts, all.maxOf { it.length })
    /** Where the letters are. Only English has more than one answer of [Settings.ORDER]. */
    fun order(i: Int) = if (i > 0 && name == "EN") ORDERS[i] else usual
    val columns get() = usual.columns
    fun start(r: Int) = usual.start(r)
    /** The file with its words, in the app or to download. Japanese has one for both ways to type it. */
    val file get() = if (thai) "th.txt" else if (japanese) "ja.bin" else if (converts) "$code.bin" else "$code.txt"

    companion object {
        private val OLD = mapOf("in" to "id", "fil" to "tl", "iw" to "he", "no" to "nb", "nn" to "nb", "sh" to "sr", "ji" to "yi")
        /** The languages the phone itself is set to. Some have older or other names there, such as "in" for Indonesian. */
        fun of(tags: List<String>) = tags.flatMap { t ->
            val l = t.substringBefore('-').let { OLD[it] ?: it }; val parts = t.split('-').drop(1)
            val c = if (l == "zh" && parts.any { it in setOf("Hant", "TW", "HK", "MO") }) "zh-hant" else if (l == "pt" && parts.isNotEmpty() && "BR" !in parts) "pt-pt" else l
            // Almost everyone in Taiwan types by Zhuyin.
            listOfNotNull(ZB.takeIf { l == "zh" && "TW" in parts }, entries.firstOrNull { it.code == c })
        }.distinct()
    }
}
