"""The dictionary of the Zhuyin keyboard. Usage: make_zhuyin.py <folder with the sources> <assets dir>
Sources: BPMFBase.txt, BPMFMappings.txt, phrase.occ and heterophony1/2/3.list of McBopomofo (github.com/openvanilla/McBopomofo, MIT).
The file is like zh.bin of make_cjk.py, with syllables such as ㄏㄠˇ. The first tone has no sign."""
import collections, math, re, struct, sys
src, out = sys.argv[1:3]
def lines(name): return [l.split() for l in open(f"{src}/{name}", encoding="utf8") if l.strip() and not l.startswith("#")]
SOUND = re.compile("(?=.)[ㄅ-ㄙ]?[ㄧㄨㄩ]?[ㄚ-ㄦ]?[ˊˇˋ˙]?")
count = {p[0]: float(p[1]) for p in lines("phrase.occ") if len(p) == 2 and p[1].isdigit()}
usual = [{p[0]: p[1] for p in lines(f"heterophony{i}.list") if len(p) > 1} for i in (1, 2, 3)]
# The counts come from written text, where what people say in chats is rare.
TALK = set("你好 妳好 謝謝 早安 午安 晚安 再見 掰掰 明天見 等等 好啊 好喔 好的 哈哈 哈囉 不客氣 對不起 不好意思 沒關係 沒問題 知道了 生日快樂 我愛你 在哪 吃飯 下班 上班 到家 加油 真的 可以".split())
def often(w):
    n = max(count.get(w, 0), 4000 if w in TALK else 0)
    # The list counts almost only the short form of 臺, and many people prefer the full one.
    if "臺" in w: n = max(n, .3 * count.get(w.replace("臺", "台"), 0))
    return n
d = {}
for p in lines("BPMFBase.txt"):
    w, s = p[0], p[1]
    if len(w) > 1 or w > "\uffff" or not SOUND.fullmatch(s): continue
    # Characters with several sounds: how much of their use is this one.
    share = next((x for u, x in zip(usual, (1, .25, .1)) if u.get(w) == s), .01) if w in usual[0] else 1
    d[((s,), w)] = max(d.get(((s,), w), 0), (often(w) + .5) * share)
for p in lines("BPMFMappings.txt"):
    w, s = p[0], tuple(p[1:])
    if len(w) != len(s) or max(w) > "\uffff" or not all(SOUND.fullmatch(x) for x in s): continue
    n = often(w)
    if n == 0 and len(w) > 4: continue
    d[(s, w)] = n + .5
syl = sorted({x for s, _ in d for x in s}); at = {x: i for i, x in enumerate(syl)}; total = sum(d.values())
ks = sorted(d, key=lambda k: ([at[x] for x in k[0]], -d[k], k[1]))
names = " ".join(syl).encode()
with open(f"{out}/zh-bopo.bin", "wb") as f:
    f.write(struct.pack(">iii", len(ks), sum(len(k[1]) for k in ks), len(names)) + names)
    f.write(bytes(len(k[1]) for k in ks))
    f.write(b"".join(struct.pack(">H", at[x]) for k in ks for x in k[0]))
    f.write(b"".join(struct.pack(">H", min(65535, round(-math.log(d[k] / total) * 500))) for k in ks))
    f.write("".join(k[1] for k in ks).encode("utf-16-be"))
print(len(ks), "words,", len(syl), "syllables")
