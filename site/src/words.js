// A small version of the app's suggestions, with the most used words of its English list.
let list = null, known = null
let asked = false
export function loadWords(done) {
  if (asked) return
  asked = true
  fetch('./words.txt').then((r) => (r.ok ? r.text() : '')).then((t) => {
    if (!t) return
    list = t.split(/\r?\n/); known = new Map(); list.forEach((w, i) => { const k = w.toLowerCase(); if (!known.has(k)) known.set(k, { w, i }) })
    const bare = new Map(); known.forEach((v, k) => { if (k.includes("'")) { const b = k.replace("'", ''); if (!bare.has(b)) bare.set(b, v) } })
    known.bare = bare; done()
  }).catch(() => {})
}

const ABC = 'abcdefghijklmnopqrstuvwxyz'
function near(w) {
  let best = null
  const look = (s, cost) => { const k = known.get(s); if (k && s.length > 1 && (!best || k.i * cost < best.score)) best = { ...k, score: k.i * cost } }
  for (let i = 0; i <= w.length; i++) {
    const a = w.slice(0, i), b = w.slice(i)
    if (b) look(a + b.slice(1), 2)
    if (b.length > 1) look(a + b[1] + b[0] + b.slice(2), 0.4)
    for (const c of ABC) { if (b) look(a + c + b.slice(1), 1.4); look(a + c + b, 1) }
  }
  return best?.w
}

const cased = (word, typed) => (typed.length > 1 && typed === typed.toUpperCase() ? word.toUpperCase() : /^[A-Z]/.test(typed) ? word[0].toUpperCase() + word.slice(1) : word)
export const lastWord = (text) => text.match(/[\p{L}'’]+$/u)?.[0] ?? ''

/** What the space bar puts in place of the word, if anything. */
export function fix(typed) {
  if (!known || !typed || !/^[a-z']+$/i.test(typed)) return null
  const k = typed.toLowerCase(), hit = known.get(k)
  const short = known.bare.get(k)
  if (short && (!hit || hit.i > short.i * 6)) return cased(short.w, typed)
  if (hit) return hit.w !== k && hit.w !== typed && /^[A-Z]/.test(hit.w) && typed === k ? hit.w : null
  const n = k.length > 2 ? near(k) : null
  return n ? cased(n, typed) : null
}

export function suggest(text) {
  const typed = lastWord(text)
  const start = !text.trim() || /[.!?]\s*$/.test(text)
  if (!typed || !known) return [{ t: 'I' }, { t: start ? 'The' : 'the' }, { t: "I'm" }]
  const k = typed.toLowerCase(), better = fix(typed)
  const ends = []
  for (const w of list) { if (w.length > k.length && w.toLowerCase().startsWith(k)) { ends.push(cased(w, typed)); if (ends.length > 2) break } }
  if (better) return [{ t: typed, quoted: true }, { t: better, best: true }, { t: ends.find((e) => e !== better) ?? '' }]
  return [{ t: ends[1] ?? '' }, { t: typed }, { t: ends[0] ?? '' }]
}
