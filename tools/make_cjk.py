"""Korean, Japanese and Chinese data. Usage: make_cjk.py <folder with the sources> <assets dir>
Sources: ko_50k.txt (FrequencyWords, 2018), dictionary00-09.txt and connection_single_column.txt (Mozc, dictionary_oss),
rawdict_utf16_65105_freq.txt as raw.txt (Android's PinyinIME), STCharacters, STPhrases and TWVariants .txt (OpenCC)."""
import collections, math, re, sys
import numpy as np
src, out = sys.argv[1:3]
def lines(n, enc="utf8"): return open(f"{src}/{n}", encoding=enc).read().splitlines()
be = lambda a, t: np.asarray(a).astype(t).tobytes()

# ---- Korean: words in the order of their key presses, such as ㅎㅏㄴ for 한. Hangul.split does the same in the app.
L = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"; V = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"; T = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"
two = dict(zip("ㅘㅙㅚㅝㅞㅟㅢㄳㄵㄶㄺㄻㄼㄽㄾㄿㅀㅄ", "ㅗㅏ ㅗㅐ ㅗㅣ ㅜㅓ ㅜㅔ ㅜㅣ ㅡㅣ ㄱㅅ ㄴㅈ ㄴㅎ ㄹㄱ ㄹㅁ ㄹㅂ ㄹㅅ ㄹㅌ ㄹㅍ ㄹㅎ ㅂㅅ".split()))
def split(w):
    o = ""
    for c in w:
        n = ord(c) - 0xAC00
        if 0 <= n < 11172: o += "".join(two.get(x, x) for x in (L[n // 588], V[n // 28 % 21], T[n % 28].strip()))
        else: o += two.get(c, c)
    return o
chat = "안녕 안녕하세요 감사합니다 고마워 고마워요 미안 미안해 죄송합니다 사랑해 사랑해요 네 넵 넹 응 아니 아니요 괜찮아 괜찮아요 좋아 좋아요 진짜 정말 오늘 내일 어제 지금 나중에 밥 먹었어 뭐해 어디야 어디 언제 왜 빨리 잠깐만 알겠습니다 알겠어 알았어 수고하세요 수고했어 잘자 생일 축하해 축하합니다 화이팅 파이팅 대박 헐 카톡 전화 회사 학교 집 친구 주말 커피 ㅋㅋ ㅋㅋㅋ ㅋㅋㅋㅋ ㅎㅎ ㅎㅎㅎ ㅠㅠ ㅜㅜ ㅇㅇ ㄴㄴ ㄱㄱ ㅇㅋ ㄱㅅ ㅊㅋ".split()
rude = re.compile("씨발|시발|씨팔|좆|병신|새끼|개자식|썅|지랄|창녀|니미|보지|섹스|엿먹|젠장|빌어먹을")
ko = {}; top = None
for l in lines("ko_50k.txt"):
    w, n = l.split(); n = int(n); top = top or n
    if re.fullmatch("[가-힣]+", w) and n >= 3: ko[w] = 0 if rude.search(w) else int(max(1, min(255, 215 - 20 * math.log(top / n))))
for w in chat: ko[w] = max(125, ko.get(w, 0))
with open(f"{out}/ko.txt", "w", encoding="utf8", newline="\n") as o:
    for w in sorted(ko, key=split): o.write(f"{w}\t{ko[w]}\n")
print("ko", len(ko))

# ---- Japanese: readings in one byte a letter, sorted; the ways to write each; and how well two kinds of words go together.
MOST = 6900
best = {}
for i in range(10):
    for l in lines(f"dictionary0{i}.txt"):
        r, a, b, c, w = l.split("\t")[:5]; c = int(c)
        if not re.fullmatch("[ぁ-ゖー]+", r) or len(r) > 16 or len(w) > 20 or max(w) > "\uffff": continue
        kana = all("ぁ" <= x <= "ヶ" or x == "ー" for x in w)
        if c > MOST + (-900 if kana and len(r) > 3 else 0) and not (len(w) == 1 and c < 11000): continue
        k = (r, int(a), int(b), w)
        if c < best.get(k, 99999): best[k] = c
code = lambda r: bytes(0x60 if x == "ー" else ord(x) - 0x3040 for x in r)
kata = lambda r: "".join(chr(ord(x) + 0x60) if "ぁ" <= x <= "ゖ" else x for x in r)
per = collections.defaultdict(list)
for (r, a, b, w), c in best.items(): per[r].append((c, a, b, w))
# The same word in several roles takes room and rarely matters: three are enough.
for r, e in per.items():
    e.sort(); n = collections.Counter(); keep = []
    for x in e:
        n[x[3]] += 1
        if n[x[3]] <= 3 or x[0] < 2500: keep.append(x)
    per[r] = keep[:250]
rs = sorted(per, key=code); es = [e for r in rs for e in per[r]]
m = np.loadtxt(f"{src}/connection_single_column.txt", dtype=np.int32); n = m[0]; m = np.minimum(m[1:].reshape(n, n) // 64, 255).astype(np.uint8)
# Word classes that behave the same are kept once.
ids = sorted({e[2] for e in es} | {0, 1851}); _, first, row = np.unique(m[ids], axis=0, return_index=True, return_inverse=True); rid = dict(zip(ids, row.ravel())); m = m[np.array(ids)[first]]
ids = sorted({e[1] for e in es} | {0, 1851}); _, first, col = np.unique(m[:, ids], axis=1, return_index=True, return_inverse=True); lid = dict(zip(ids, col.ravel())); m = m[:, np.array(ids)[first]]
text = []; size = []
for r in rs:
    k = kata(r)
    for e in per[r]:
        if e[3] == r: size.append(0)
        elif e[3] == k: size.append(255)
        else: size.append(len(e[3])); text.append(e[3])
text = "".join(text).encode("utf-16-be"); let = b"".join(map(code, rs))
with open(f"{out}/ja.bin", "wb") as o:
    o.write(be([len(rs), len(es), len(let), len(text) // 2, *m.shape, rid[0], lid[0], rid[1851], lid[1851]], ">i4"))
    o.write(be([len(r) for r in rs], "u1") + be([len(per[r]) for r in rs], "u1") + let)
    o.write(be([rid[e[2]] for e in es], ">u2") + be([lid[e[1]] for e in es], ">u2") + be([e[0] for e in es], ">u2") + be(size, "u1") + text + m.tobytes())
print("ja", len(rs), "readings", len(es), "ways", m.shape)

# ---- Chinese: words sorted by their syllables. The Traditional list is made from the Simplified one, phrase by phrase.
def table(n): return {l.split("\t")[0]: l.split("\t")[1].split() for l in lines(n) if l and l[0] != "#" and "\t" in l}
chars, phrases, taiwan = table("STCharacters.txt"), table("STPhrases.txt"), {k: v[0] for k, v in table("TWVariants.txt").items()}
def old(w):
    o = ""; i = 0
    while i < len(w):
        for j in range(len(w), i, -1):
            p = phrases.get(w[i:j])
            if p and len(p[0]) == j - i: o += p[0]; i = j; break
        else: o += chars.get(w[i], [w[i]])[0]; i += 1
    return "".join(taiwan.get(c, c) for c in o)
new = "微信:wei xin 支付宝:zhi fu bao 淘宝:tao bao 抖音:dou yin 小红书:xiao hong shu 点赞:dian zan 外卖:wai mai 快递:kuai di 直播:zhi bo 二维码:er wei ma 表情包:biao qing bao 朋友圈:peng you quan 视频:shi pin 自拍:zi pai 加班:jia ban 高铁:gao tie 地铁:di tie 打车:da che 人工智能:ren gong zhi neng 充电宝:chong dian bao 早安:zao an 晚安:wan an 么么哒:me me da 哈喽:ha lou 加油:jia you 辛苦了:xin ku le 没关系:mei guan xi 不客气:bu ke qi 不好意思:bu hao yi si 键盘:jian pan 苹果:ping guo 安卓:an zhuo 生日快乐:sheng ri kuai le 新年快乐:xin nian kuai le 好的:hao de 谢谢你:xie xie ni 你好吗:ni hao ma 早上好:zao shang hao 晚上好:wan shang hao 我爱你:wo ai ni 在吗:zai ma 好久不见:hao jiu bu jian 我想你:wo xiang ni"
zh = collections.defaultdict(float)
for l in lines("raw.txt", "utf-16"):
    p = l.split()
    if len(p) > 3 and len(p[0]) == len(p) - 3 and all(re.fullmatch("[a-z]+", x) for x in p[3:]) and max(p[0]) <= "\uffff": zh[(tuple(p[3:]), p[0], p[2] == "1")] += float(p[1])
have = {(k[0], k[1]) for k in zh}
for p in re.findall(r"(\S+?):([a-z ]+?)(?= \S+:|$)", new):
    k = (tuple(p[1].split()), p[0])
    if k not in have: zh[(*k, False)] = 4000
total = sum(zh.values()); syl = sorted({s for k in zh for s in k[0]}); at = {s: i for i, s in enumerate(syl)}
def chinese(name, ways):
    d = {}
    for (s, w, rare), f in zh.items():
        for t, share in ways(s, w, rare):
            k = (tuple(at[x] for x in s), t); d[k] = d.get(k, 0) + f * share
    ks = sorted(d, key=lambda k: (k[0], -d[k], k[1]))
    with open(f"{out}/{name}.bin", "wb") as o:
        names = " ".join(syl).encode()
        o.write(be([len(ks), sum(len(k[0]) for k in ks), len(names)], ">i4") + names + be([len(k[0]) for k in ks], "u1") + be([x for k in ks for x in k[0]], ">u2"))
        o.write(be([min(65535, max(0, int(-math.log(max(d[k], .01) / total) * 500))) for k in ks], ">u2") + "".join(k[1] for k in ks).encode("utf-16-be"))
    print(name, len(ks))
def simple(s, w, rare): return [] if rare and len(w) > 1 else [(w, .02 if rare else 1)]
def traditional(s, w, rare):
    if rare: return [(w, .02)] if len(w) == 1 else []
    if len(w) > 1: return [(old(w), 1)]
    c = [taiwan.get(x, x) for x in chars.get(w, [w])]; return [(x, 1 if i == 0 else .12) for i, x in enumerate(dict.fromkeys(c))]
chinese("zh", simple); chinese("zh-hant", traditional)
