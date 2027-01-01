"""Word lists and emoji list. Usage: make_data.py <folder with the sources> <assets dir>
Sources: en, es, pt, fr, de, it, nl, pl, tr, ru .gz (Android's <language>_wordlist.combined.gz; en is en_US, pt is pt_BR),
ar, id, ms, tl .txt and th.txt (th_50k.txt) from FrequencyWords, 2018, and Unicode's emoji-test.txt."""
import gzip, re, sys, collections, math
src, out = sys.argv[1:3]
fix = "don't can't won't I'm I've didn't doesn't isn't wasn't couldn't shouldn't wouldn't you're they're that's what's aren't haven't hasn't hadn't weren't there's here's you'll they'll you've we've they've he's she's it's we'll".split()
bad = {w.replace("'", "").lower() for w in fix} - {"its", "hes", "shes", "well"}
words = {}
for l in gzip.open(f"{src}/en.gz", "rt", encoding="utf8"):
    if not l.startswith(" word="): continue
    p = dict(x.split("=", 1) for x in l.strip().split(",") if "=" in x)
    w, f = p["word"], int(p["f"])
    if p.get("not_a_word") or "nonword" in p.get("flags", "") or not re.fullmatch(r"[^\W\d_]+(?:['-][^\W\d_]+)*'?", w): continue
    if p.get("possibly_offensive"): f = 0          # known, but never suggested
    k = w.lower()
    if k in bad: continue
    if k not in words or f > words[k][1] * (1.7 if words[k][0] == k else 1) or (w == k and f * 1.7 >= words[k][1]): words[k] = (w, f)
for w in fix: words[w.lower()] = (w, max(190, words.get(w.lower(), (w, 0))[1]))
words["i"] = ("I", 200)
for w in "lol ok omg lmao idk btw tbh brb ngl imo wtf fyi haha hahaha hmm gonna wanna gotta kinda yeah yep nope emoji wifi app selfie bro dude inshallah habibi yalla wallah".split(): words[w] = (w, max(105, words.get(w, (w, 0))[1]))
def down(w, lang=""): return w.replace("İ", "i").replace("I", "ı").lower() if lang == "tr" else w.lower()
def save(name, words):
    with open(f"{out}/{name}.txt", "w", encoding="utf8", newline="\n") as o:
        for k in sorted(words): o.write(f"{words[k][0]}\t{words[k][1]}\n")
    print(name, len(words))
save("en", words)
ar = {}
for l in open(f"{src}/ar.txt", encoding="utf8"):
    w, n = l.split()
    if re.fullmatch("[\u0621-\u063a\u0641-\u064a]+", w) and (len(w) > 1 or w == "و"): ar[w] = (w, int(min(255, 20 * math.log(int(n)) - 60)))
save("ar", ar)
# Thai subtitles include whole sentences and some broken encodings of Thai text.
th = {}
for l in open(f"{src}/th.txt", encoding="utf8"):
    w, n = l.split()
    if not re.fullmatch("[ก-ฮเ-ไ][ก-ฺเ-๎]{1,9}", w) or re.match("เธ(?!อ)|เน$", w): continue
    rude = re.search("เหี้ย|ควย|แม่ง|ชิบหาย|ตอแหล|^เย็ด|^ไอ้|^อีดอก|^อีตัว|^หี$", w)
    th[w] = (w, 0 if rude else int(20 * math.log(int(n))))
for w in "ไทย ภาษา ภาษาไทย ประเทศไทย กรุงเทพ กรุงเทพฯ ข้าว น้ำ บ้าน วันนี้ พรุ่งนี้ ทำงาน โรงเรียน โทรศัพท์ ข้อความ พิมพ์ แป้น แป้นพิมพ์".split():
    th[w] = (w, max(105, th.get(w, (w, 0))[1]))
save("th", th)
# These lists come from written text, so some of what people say in chats is missing.
talk = {
    "es": "hola gracias perdón adiós buenos buenas vale quiero quieres puedo puedes sabes tengo tienes estoy estás eres soy vamos vas voy también mañana ahorita jaja jajaja okey ok tq xq porfa chao chau wey tío besos abrazo cariño amor feliz cumpleaños felicidades cuéntame dime mándame",
    "pt": "oi olá obrigado obrigada desculpa tchau tá né você vocês estou tô vou vamos quero queres posso pode sei tenho tem também amanhã hoje beleza legal saudades beijo beijos abraço kkk kkkk rsrs vc tb pq blz valeu parabéns amor querida querido gostaria",
    "fr": "salut coucou bonjour bonsoir merci pardon désolé désolée oui ouais non j'ai j'aime t'es t'as c'est d'accord s'il aujourd'hui veux peux sais suis vais viens tkt mdr lol ptdr bisous bises chéri chérie demain super génial anniversaire bientôt dis-moi ça",
    "de": "hallo hi tschüss danke bitte ja nein nee genau okay ok bin bist hast habe hab kann kannst willst möchte möchtest weiß weißt gehe gehst komme kommst liebe dich mich dir mir morgen heute gerne schön süß Entschuldigung Glückwunsch Geburtstag Grüße Schatz haha vielleicht natürlich bisschen",
    "it": "ciao grazie prego scusa scusami sì no perché cosa sono sei vuoi voglio posso puoi devo so sai vado vai andiamo domani oggi stasera buongiorno buonasera buonanotte bene benissimo baci bacio abbraccio amore tesoro auguri compleanno dimmi cmq nn haha ok",
    "nl": "hallo hoi doei dankjewel dank bedankt alsjeblieft sorry ja nee oké ok ben bent heb hebt kan kun wil wilt weet ga gaat kom komt morgen vandaag vanavond lekker leuk gezellig lief liefje schat kusjes kus groetjes gefeliciteerd verjaardag misschien natuurlijk haha zo'n",
    "pl": "cześć hej siema dziękuję dzięki dzięki proszę przepraszam tak nie no dobra okej ok jestem jesteś mam masz mogę możesz chcę chcesz wiem wiesz idę idziesz robię robisz będę będziesz lubię kocham cię ciebie mnie jutro dzisiaj dziś wieczorem fajnie super świetnie buziaki kochanie życzenia urodziny haha może też już się",
    "tr": "merhaba selam teşekkürler teşekkür ederim sağol lütfen pardon evet hayır tamam ok nasılsın nasılsınız iyiyim ben sen seni seviyorum canım aşkım istiyorum istiyor musun biliyorum bilmiyorum gidiyorum geliyorum geliyor yarın bugün akşam günaydın görüşürüz hoşça güle abi abla kanka slm nbr haha tabii değil",
    "ru": "привет здравствуйте спасибо пожалуйста извини извините прости да нет ага ладно хорошо окей ок я ты тебя тебе меня мне люблю хочу хочешь могу можешь знаю знаешь иду идёшь ещё всё сейчас завтра сегодня вечером утром пока увидимся скучаю целую обнимаю поздравляю рождения блин короче щас спс ахах ахаха хаха чё"}
# The other languages that Android has lists for, with their own capitals.
for lang in "es pt fr de it nl pl tr ru".split():
    d = {}
    for l in gzip.open(f"{src}/{lang}.gz", "rt", encoding="utf8"):
        if not l.startswith(" word="): continue
        p = dict(x.split("=", 1) for x in l.strip().split(",") if "=" in x)
        w, f = p["word"].replace("’", "'"), int(p["f"])
        if p.get("not_a_word") or "nonword" in p.get("flags", "") or not re.fullmatch(r"[^\W\d_]+(?:['-][^\W\d_]+)*'?", w): continue
        if p.get("possibly_offensive"): f = 0
        k = down(w, lang)
        if k not in d or f > d[k][1]: d[k] = (w, f)
    for w in talk[lang].split():
        k = down(w, lang)
        if k not in d or d[k][1] < 155: d[k] = (w, 155)
    save(lang, dict(sorted(d.items(), key=lambda x: -x[1][1])[:100000]))
# Indonesian, Malay and Filipino come from film subtitles: no capitals, and with English names in between.
days = "Senin Selasa Jumat Sabtu Januari Februari Maret April Mei Juni Juli Agustus September Oktober November Desember Islam Kristen Ramadan Lebaran Natal Allah Alhamdulillah Insyaallah "
names = {
    "id": days + "Indonesia Jakarta Bandung Surabaya Yogyakarta Jogja Semarang Medan Makassar Palembang Denpasar Bogor Bekasi Depok Tangerang Bali Jawa Sumatra Sumatera Kalimantan Sulawesi Papua Lombok Malaysia Singapura Inggris Amerika Jepang Korea Cina Arab Eropa Belanda Australia",
    "ms": "Isnin Selasa Rabu Khamis Jumaat Sabtu Ahad Januari Februari Mac April Mei Jun Julai Ogos September Oktober November Disember Islam Allah Ramadan Malaysia Melayu Johor Selangor Melaka Sabah Sarawak Kedah Kelantan Terengganu Perak Perlis Pahang Singapura Indonesia Brunei Inggeris Cina Jepun Korea Arab Amerika Eropah Australia",
    "tl": "Lunes Martes Miyerkules Huwebes Biyernes Sabado Linggo Enero Pebrero Marso Abril Mayo Hunyo Hulyo Agosto Setyembre Oktubre Nobyembre Disyembre Pilipinas Pilipino Pinoy Pinay Tagalog Maynila Manila Cebu Davao Quezon Luzon Visayas Mindanao Diyos Hesus Pasko Amerika Hapon Espanyol"}
chat = {
    "id": "gak nggak enggak ga gue gua gw lo lu elo banget bgt aja udah udh yg dgn tdk utk krn sdh blm jgn dong sih deh kok nih tuh loh gimana gitu gini kenapa kayak kyk makasih terimakasih trims wkwk wkwkwk haha oke ok hp wa wifi mager baper kepo mantap mantul santai bareng ngomong ngapain pengen abis entar ntar tadi besok kemarin halo hai assalamualaikum waalaikumsalam bro sis mas mbak bang kak dek",
    "ms": "tak x nak dah dh je jer la lah kat kt korang diorang kitorang aku ko awak awk camne macam mcm mana mane tengok tgk boleh blh sebab sbb esok semalam jom lepak makan weh wei haha ok okey bro kak abang adik assalamualaikum waalaikumussalam terima kasih tq wifi",
    "tl": "po opo oo hindi di nga naman lang talaga kasi kase pala sige salamat ingat kumusta kamusta musta ano saan san kailan bakit paano pano sino ako ikaw ka siya kami tayo kayo sila mahal kita gusto ayaw meron wala pwede puwede dito doon diyan ngayon bukas kahapon mamaya maya umaga gabi hapon magandang maganda pogi ganda haha hahaha lol ok okay kuya ate nanay tatay wifi bes besh lodi sana all gutom tulog kain tara uwi bahay trabaho"}
rude = set("fuck fucking fucker shit bullshit bitch bitches asshole cunt dick pussy whore slut nigger nigga faggot kontol memek ngentot entot ngewe jancok jancuk bangsat bajingan keparat pepek puki pukimak pelacur lonte sundal perek pantek kimak babi sial sialan pelir zakar tetek bogel puta putang putangina tangina tang-ina gago gaga pakyu kantot tite puke pokpok tarantado ulol bobo leche punyeta hayop jakol".split())
for lang in "id ms tl".split():
    d = {}; top = None
    for l in open(f"{src}/{lang}.txt", encoding="utf8"):
        w, n = l.split(); n = int(n); top = top or n
        if n < 2 or not re.fullmatch(r"[a-zñéèê]+(?:-[a-zñéèê]+)*", w) or (len(w) < 2 and w not in "aio"): continue
        f = 20 * math.log(n) + (-60 if top > 100000 else 215 - 20 * math.log(top))
        if w in words and n * 300 < top: f -= 40
        d[w] = (w, 0 if w in rude else int(max(1, min(255, f))))
    for w in chat[lang].split(): d[w] = (w, max(125, d.get(w, (w, 0))[1]))
    for w in names[lang].split(): d[w.lower()] = (w, max(115, d.get(w.lower(), (w, 0))[1]))
    save(lang, d)
groups, cur, last = [], None, None
merge = {"People & Body": "Smileys & Emotion"}
names = {"Smileys & Emotion": "SMILEYS & PEOPLE", "Animals & Nature": "ANIMALS & NATURE", "Food & Drink": "FOOD & DRINK", "Activities": "ACTIVITY", "Travel & Places": "TRAVEL & PLACES", "Objects": "OBJECTS", "Symbols": "SYMBOLS", "Flags": "FLAGS"}
data = collections.OrderedDict((n, []) for n in names.values())
base = {}
for l in open(f"{src}/emoji-test.txt", encoding="utf8"):
    if l.startswith("# group:"): g = l[8:].strip(); cur = names.get(merge.get(g, g))
    elif "; fully-qualified" in l and cur:
        cps = [int(c, 16) for c in l.split(";")[0].split()]
        name = re.search(r"E\d+\.\d+ (.*)", l).group(1)
        e = "".join(map(chr, cps)); tones = [c for c in cps if 0x1F3FB <= c <= 0x1F3FF]
        if tones:
            b = "".join(chr(c) for c in cps if c not in tones and c != 0xFE0F)
            if b in base and len(set(tones)) == 1: base[b][2].append(e) if len(base[b][2]) < 5 else None
        else:
            item = [e, name, []]; data[cur].append(item); base[e.replace("\ufe0f", "")] = item
with open(f"{out}/emoji.txt", "w", encoding="utf8", newline="\n") as o:
    for g, items in data.items():
        o.write(f"#{g}\n")
        for e, n, t in items: o.write("\t".join([e, n, " ".join(t)]).rstrip("\t") + "\n")
print({g: len(v) for g, v in data.items()})
