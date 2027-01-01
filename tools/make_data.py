"""Word lists and emoji list. Usage: make_data.py <folder with en.gz, ar.txt, emoji-test.txt> <assets dir>"""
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
