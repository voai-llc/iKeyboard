"""Word lists to download. Usage: make_packs.py <folder with the sources> <folder for the .gz files> <assets dir>
Sources: bg bn bs ca et eu fa gl hu is ka mk ml sk sq th uk vi af br eo hi hy kk si ta te ur .txt (FrequencyWords, 2018: the 50k lists, or the full ones
where there is no 50k list) and cs da el fi hr iw lt lv nb ro sl sr sv pt_PT .gz (Android's <language>_wordlist.combined.gz).
Writes each list, packed, and packs.txt with the size and the SHA-256 that the app checks."""
import collections, gzip, hashlib, io, math, os, re, sys, unicodedata
src, out, assets = sys.argv[1:4]
os.makedirs(out, exist_ok=True)
here = os.path.dirname(os.path.abspath(__file__)); kt = open(f"{here}/../app/src/main/java/im/voai/twinkeys/Languages.kt", encoding="utf8").read()
LATIN = "a-zß-öø-ÿāăąćĉċčďđēėęěĝğġģĥħĩīįıĵķĺļľłńņňŋōőœŕřśŝşšţťũūŭůűųŵŷźżžșțơưạ-ỹ"
SCRIPT = {"bg": "а-яѝ", "uk": "а-щьюяєіїґ", "mk": "а-шјѓѕќљњџѐѝ", "sr": "а-шђјљњћџ", "kk": "а-яёәіңғүұқөһ", "el": "ά-ώΐ", "hy": "ա-և", "ka": "ა-ჰ", "iw": "א-ת", "fa": "ء-غف-ًٍَُِّٔپچژکگی\u200c", "ur": "ء-غف-ئًٌٍَُِّْٰٹپچڈڑژکگںھہۂۃیے",
    "hi": "ऀ-ॣॱ-ॿ", "bn": "ঁ-ৎড়-ৣ", "ta": "ஂ-்", "te": "ఀ-్", "ml": "ം-ൿ", "si": "ං-ෟ\u200d", "th": "ก-ฯะ-ฺเ-๎"}
# Words of the lists' own language that are only known and never offered are marked with 0.
# Words that are never suggested. English ones in every list, the others only where they are rude.
RUDE = {"": "fuck fucking fucked fucker motherfucker shit bullshit bitch bitches asshole cunt pussy whore slut nigger nigga faggot",
    "sv": "jävla jävlar helvete kuk fitta knulla", "da": "pik fisse kneppe", "nb": "faen fitte kuk pikk", "fi": "vittu perse vitun perkele paska", "is": "fokking",
    "hr": "kurac pička jebati jebem jebi kurva pizda sranje", "bs": "kurac pička jebati jebem jebi kurva sranje", "sr": "курац пичка јебати јебем јеби курва срање", "sl": "kurac kurba jebi pizda", "mk": "курва еби", "bg": "курва еби путка",
    "ro": "curve pula pulă muie futu pizda curva curvă", "hu": "baszd fasz picsa geci kurva kurat", "et": "kurat perse lits", "sk": "kurva piča kokot jebať", "cs": "kurva píča kokot čurák", "uk": "пізда хуй хуйло бля блядь сука курва", "kk": "сука блядь",
    "pt-pt": "puta puto merda caralho foda", "gl": "puta puto merda carallo", "ca": "puta puto merda", "eu": "puta", "fa": "کس کیر جنده", "ur": "رنڈی", "hi": "चूतिया मादरचोद बहनचोद रंडी", "vi": "địt đụ lồn cặc đĩ đéo", "th": "หี ควย เย็ด เหี้ย", "el": "μουνί πούτσα γαμώ", "he": "זונה כוס"}
def rude(lang): return set((RUDE[""] + " " + RUDE.get(lang, "")).split())
def own(l): return f"[{SCRIPT[l]}]" if l in SCRIPT else f"[{LATIN}{'·' if l == 'ca' else ''}]"
def start_ok(w): return not unicodedata.category(w[0]).startswith("M") and w[0] not in "\u200c\u200d'-"
def save(name, words):
    text = "".join(f"{words[k][0]}\t{words[k][1]}\n" for k in sorted(words)).encode("utf8")
    b = io.BytesIO()
    with gzip.GzipFile(fileobj=b, mode="wb", compresslevel=9, mtime=0, filename="") as g: g.write(text)
    data = b.getvalue(); open(f"{out}/{name}.gz", "wb").write(data); index.append(f"{name}.txt\t{len(data)}\t{hashlib.sha256(data).hexdigest()}"); print(name, len(words), len(data), " ".join(words[k][0] for k in sorted(words, key=lambda k: -words[k][1])[:12]))
index = []
# Mistakes in the sources: the Icelandic list has wrong letters for two of its own. The Georgian one is not used, since most of it is Macedonian and Bulgarian in the wrong letters.
CHILLU = {"ന്": "ൻ", "ള്": "ൾ", "ര്": "ർ", "ല്": "ൽ", "ണ്": "ൺ"}
def mend(lang, w):
    if lang == "is": w = w.replace("đ", "ð").replace("ū", "þ")
    if lang in ("fa", "ur"): w = re.sub("[\u064e-\u0652]", "", w)
    if lang == "ur": w = w.replace("ى", "ی").replace("ه", "ہ").replace("ة", "ۃ")
    if lang == "ur" and w[:1] in tuple("ءۃ"): return ""
    if lang == "ca": w = w.replace("ŀl", "l·l")
    if lang == "th" and (len(re.findall("เธ|เน", w)) > 1 or w in ("เธ", "เน") or w.startswith("เธ") and len(w) < 4 and w != "เธอ" or w[0] == "ๆ"): return ""
    if lang == "ml" and len(w) > 2: w = w[:-2] + CHILLU.get(w[-2:], w[-2:])
    if w in ("ക്ക്", "റെ", "ക്കു"): return ""
    return w
english = {l.split("\t")[0].lower() for l in open(f"{assets}/en.txt", encoding="utf8")}
for lang in "af bg bn br bs ca eo et eu fa gl hi hu hy is kk mk ml si sk sq ta te th uk ur vi".split():
    d = {}; count = collections.Counter(); ok = re.compile(f"{own(lang)}+(?:['-]{own(lang)}+)*")
    for l in open(f"{src}/{lang}.txt", encoding="utf8"):
        p = l.rsplit(" ", 1)
        if len(p) != 2: continue
        w = unicodedata.normalize("NFC", p[0].replace("’", "'")); n = int(p[1])
        if lang in ("fa", "ur"): w = w.replace("ي", "ی").replace("ك", "ک")
        w = mend(lang, w)
        if not w or n < 2 or not ok.fullmatch(w) or not start_ok(w): continue
        if len(w) < 2 and lang not in ("vi",) and w not in {"a", "e", "i", "o", "u", "y", "à", "é", "è", "ó", "á", "í", "и", "в", "с", "к", "у", "о", "а", "я", "і", "з", "й", "є", "و", "न", "व", "ও", "ა"}: continue
        count[w] += n
    top = max(count.values())
    bad = rude(lang)
    for w, n in count.items():
        f = 20 * math.log(n) + 215 - 20 * math.log(top)
        if w in english and lang in "af br bs ca eo et eu gl hu is sk sq vi".split() and n * 300 < top: f -= 40
        d[w] = (w, 0 if w in bad else int(max(1, min(255, f))))
    save(lang, d)
NAMES = {"iw": "he", "pt_PT": "pt-pt"}
for lang in "cs da el fi hr iw lt lv nb ro sl sr sv pt_PT".split():
    d = {}; ok = re.compile(f"{own(lang)}+(?:['-]{own(lang)}+)*'?", re.I)
    bad = rude(NAMES.get(lang, lang))
    for l in gzip.open(f"{src}/{lang}.gz", "rt", encoding="utf8"):
        if not l.startswith(" word="): continue
        p = dict(x.split("=", 1) for x in l.strip().split(",") if "=" in x)
        w = unicodedata.normalize("NFC", p["word"].replace("’", "'")); f = int(p["f"])
        if lang == "ro": w = w.translate(str.maketrans("şţŞŢ", "șțȘȚ"))
        if p.get("not_a_word") or "nonword" in p.get("flags", "") or not ok.fullmatch(w) or not start_ok(w): continue
        k = w.lower()
        if p.get("possibly_offensive") or k in bad: f = 0
        if k not in d or f > d[k][1]: d[k] = (w, f)
    save(NAMES.get(lang, lang), dict(sorted(d.items(), key=lambda x: -x[1][1])[:100000]))
codes = set(re.findall(r'^    [A-Z]+\("([a-z-]+)"', kt, re.M))
assert all(i.split(".")[0] in codes for i in index), index
open(f"{assets}/packs.txt", "w", encoding="utf8", newline="\n").write("\n".join(sorted(index)) + "\n")
print(len(index), "lists,", sum(int(i.split("\t")[1]) for i in index), "bytes")
