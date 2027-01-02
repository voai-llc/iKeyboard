import { memo, useEffect, useMemo, useRef, useState } from 'react'
import { build, byId } from './layout.js'
import { ICONS } from './icons.jsx'
import { fix, lastWord, loadWords, suggest } from './words.js'

const EMOJI = '😀 😂 🥹 😍 😎 🤩 😭 😡 👍 🙏 👏 💪 🔥 ✨ 🎉 ❤️ 💜 💙 💚 🧡 🌙 ☀️ 🌈 ⚽ 🍕 ☕ 🎧 🚀 📱 💡 ✅ 👀'.split(' ')

// ---- Sound: the app's own three clicks ----
let ctx, files
function clickSound(kind) {
  try {
    if (!ctx) {
      ctx = new (window.AudioContext || window.webkitAudioContext)(); files = {}
      for (const n of ['click', 'delete', 'modifier']) fetch(`./key_${n}.wav`).then((r) => r.arrayBuffer()).then((b) => ctx.decodeAudioData(b)).then((b) => { files[n] = b }).catch(() => {})
    }
    const b = files[kind === 'delete' ? 'delete' : kind === 'char' ? 'click' : 'modifier']
    if (!b) return
    const s = ctx.createBufferSource(), g = ctx.createGain(); g.gain.value = 0.5; s.buffer = b; s.connect(g).connect(ctx.destination); s.start()
  } catch { /* no sound here */ }
}

// ---- The keys of a real keyboard go to the one that is most in view ----
const live = new Set()
let lastTyped = 0
function onDown(e) {
  if (e.ctrlKey || e.metaKey || e.altKey || e.isComposing || /^(INPUT|TEXTAREA|SELECT)$/.test(e.target.tagName)) return
  let best = null, far = Infinity
  for (const k of live) { const r = k.el().getBoundingClientRect(); const d = Math.abs((r.top + r.bottom) / 2 - innerHeight / 2); if (r.bottom > 80 && r.top < innerHeight - 80 && d < far) { best = k; far = d } }
  if (!best) return
  const inside = best.el().contains(e.target)
  const going = inside || Date.now() - lastTyped < 4000
  const key = e.key
  if ([...key].length === 1 && key !== ' ') { lastTyped = Date.now(); best.hit(key); return }
  // Space scrolls the page and Enter follows links, unless someone is typing.
  if (!going || (e.target.closest?.('a,button') && !inside)) return
  if (key === ' ' || key === 'Backspace' || key === 'Enter') { e.preventDefault(); lastTyped = Date.now(); best.hit(key === ' ' ? 'space' : key === 'Enter' ? 'return' : 'delete') }
}

const mix = (c, tint, much) => (tint ? `color-mix(in srgb, ${c}, ${tint} ${much * 100}%)` : c)
/** The app's colours (Look.kt). */
function paint({ tint, dark, black, style }) {
  if (black) return { '--panel': '#000', '--key': '#2a2a2c', '--fn': style && style !== 3 ? '#17171a' : '#2a2a2c', '--ink': '#fff', '--faint': '#8e8e93', '--go': '#0091ff' }
  const d = dark
  const key = d ? mix('#404042', tint, 0.32) : mix('#ffffff', tint, 0.05)
  return {
    '--panel': d ? mix('#1c1c1e', tint, 0.26) : mix('#e2e3e8', tint, 0.3), '--key': key,
    '--fn': style === 1 || style === 2 ? (d ? mix('#2d2d30', tint, 0.3) : mix('#c9cbd3', tint, 0.42)) : style === 3 ? 'transparent' : key,
    '--ink': d ? '#fff' : '#000', '--faint': d ? '#8e8e93' : '#85868d', '--go': tint ?? (d ? '#0091ff' : '#0088ff'),
  }
}

const Key = memo(function Key({ k, label, down, go, tail }) {
  const fn = k.kind !== 'char' && k.kind !== 'space'
  const cls = ['key', 'k-' + k.kind, fn || k.text === ',' || k.text === '.' ? 'fn' : '', k.strip ? 'strip' : '', down ? 'down' : '', go ? 'go' : ''].join(' ')
  return (
    <span className={cls} data-id={k.id} style={{ '--x': k.x, '--y': k.y, '--w': k.w, '--h': k.h }}>
      {k.hint ? <small>{k.hint}</small> : null}
      <b>{label}</b>
      {tail ? <em>{tail}</em> : null}
      {k.kind === 'char' && down ? <i className="bubble">{label}</i> : null}
    </span>
  )
})

/**
 * The keyboard. Without [onText] it is only a picture.
 * set: { style, digits, order, tint, dark, black, hints, predict, sound, buzz, hand }
 */
export default function Keyboard({ set, change, lang = byId.EN, text = '', onText, onSend, onGlobe, onHide, onPress, onSettings, layer: wanted, name = 'iKeyboard, try it', className = '' }) {
  // Two keys can come before the next drawing, so the text in hand is kept here.
  const now = useRef(text); const drawn = useRef(text)
  if (drawn.current !== text) { drawn.current = text; now.current = text }
  const [own, setLayer] = useState('letters')
  const [shift, drawShift] = useState(1)
  const shiftNow = useRef(1)
  const setShift = (n) => { shiftNow.current = n; drawShift(n) }
  const [down, setDown] = useState(() => new Set())
  const [note, setNote] = useState('')
  const [, woke] = useState(0)
  const box = useRef(null)
  const old = useRef([])
  const spaced = useRef(0)
  const layer = wanted ?? own
  const play = !!onText
  const hints = set.hints ?? set.style > 0
  const keysOn = layer === 'emoji' || layer === 'more' ? 'letters' : layer
  const board = useMemo(() => build({ ...set, hints, lang, layer: keysOn }), [set.style, set.digits, set.order, set.hand, hints, lang, keysOn])
  const caps = lang.shift && layer === 'letters' && play && shift > 0
  const english = lang.id === 'EN'

  useEffect(() => { if (play && english) loadWords(() => woke((n) => n + 1)) }, [play, english])
  useEffect(() => { if (!note) return; const t = setTimeout(() => setNote(''), 2200); return () => clearTimeout(t) }, [note])
  // A capital at the start and after a full stop.
  useEffect(() => { if (shiftNow.current < 2) setShift(!text || /[.!?]\s+$/.test(text) ? 1 : 0) }, [text])

  const big = (c) => (lang.shift && layer === 'letters' && shiftNow.current ? c.toLocaleUpperCase() : c)
  const put = (t) => { old.current = [...old.current.slice(-30), now.current]; now.current = t; onText(t) }
  const flash = (id) => { setDown((d) => new Set(d).add(id)); setTimeout(() => setDown((d) => { const n = new Set(d); n.delete(id); return n }), 110) }

  function act(k) {
    const text = now.current
    if (set.sound !== false) clickSound(k.kind)
    if (set.buzz) navigator.vibrate?.(8)
    const goLayer = (l) => { setLayer(l) }
    switch (k.kind) {
      case 'char': { const c = big(k.text); onPress?.(c, k); put(text + c); if (shiftNow.current === 1) setShift(0); if (layer !== 'letters' && c === "'") goLayer('letters'); break }
      case 'space': {
        if (/\S $/.test(text) && Date.now() - spaced.current < 700) { put(text.slice(0, -1) + '. '); break }
        spaced.current = Date.now()
        const w = lastWord(text), f = english && set.predict !== false ? fix(w) : null
        put((f ? text.slice(0, -w.length) + f : text) + ' '); if (layer !== 'letters') goLayer('letters'); break
      }
      case 'delete': put([...text].slice(0, -1).join('')); break
      case 'return': if (text.trim()) { onSend ? onSend(text.trim()) : put(text + '\n') } break
      case 'shift': setShift((shiftNow.current + 1) % 3); break
      case 'mode': case 'page': goLayer(k.to); break
      case 'emoji': goLayer(layer === 'emoji' ? 'letters' : 'emoji'); break
      case 'more': goLayer(layer === 'more' ? 'letters' : 'more'); break
      case 'globe': onGlobe?.(); break
      case 'hide': onHide?.(); break
      case 'mic': setNote('Dictation works in the app'); break
      default:
    }
  }

  // The real keyboard.
  const hit = useRef(null)
  hit.current = (key) => {
    const low = key.toLowerCase()
    const k = key === 'space' || key === 'return' || key === 'delete' ? board.keys.find((q) => q.kind === key) : board.keys.find((q) => q.kind === 'char' && (q.text === key || q.text === low))
    if (k) flash(k.id)
    if (k && k.kind !== 'char') return act(k)
    if (set.sound !== false) clickSound('char')
    const c = big(key); onPress?.(c, k); put(now.current + c); if (shiftNow.current === 1) setShift(0)
  }
  useEffect(() => {
    if (!play) return
    const me = { el: () => box.current, hit: (k) => hit.current(k) }
    if (!live.size) addEventListener('keydown', onDown)
    live.add(me)
    return () => { live.delete(me); if (!live.size) removeEventListener('keydown', onDown) }
  }, [play])

  // Delete goes on while it is held.
  const held = useRef(0)
  const latest = useRef(null); latest.current = act
  const pending = useRef(null)
  const stop = () => { clearTimeout(held.current); pending.current = null }
  const lift = (e) => { const p = pending.current; stop(); if (p && Math.hypot(e.clientX - p.x, e.clientY - p.y) < 24) { lifted.current = true; act(p.k) } }
  // The browser sends a click after the finger is lifted. It must not reach what has just opened there.
  const lifted = useRef(false)
  const ghost = (e) => { if (lifted.current) { lifted.current = false; e.preventDefault(); e.stopPropagation() } }
  function touch(e) {
    if (!play || e.button > 0) return
    const r = box.current.getBoundingClientRect(), s = 393 / box.current.offsetWidth
    let id = e.target.closest('[data-id]')?.dataset.id
    if (!id) {
      // Between two keys, the nearest one is meant.
      if (e.target.closest('button')) return
      const x = ((e.clientX - r.left) / r.width) * 393, y = ((e.clientY - r.top) / r.height) * (box.current.offsetHeight * s)
      if (y < 46) return
      let far = 14
      for (const k of board.keys) { const d = Math.hypot(Math.max(k.x - x, 0, x - k.x - k.w), Math.max(k.y - y, 0, y - k.y - k.h)); if (d < far) { far = d; id = k.id } }
    }
    const k = board.keys.find((q) => q.id === id)
    if (!k) return
    e.preventDefault(); box.current.focus({ preventScroll: true }); flash(k.id); lastTyped = Date.now()
    // A finger may only want to scroll the page, so its key counts when it is lifted.
    if (e.pointerType === 'touch') pending.current = { k, x: e.clientX, y: e.clientY }; else act(k)
    if (k.kind === 'delete') { const again = () => { pending.current = null; latest.current(k); flash(k.id); held.current = setTimeout(again, 70) }; clearTimeout(held.current); held.current = setTimeout(again, 420) }
  }
  useEffect(() => stop, [])

  const bar = set.predict === false ? [] : english ? (play ? suggest(text) : [{ t: 'I' }, { t: 'the' }, { t: "I'm" }]) : []
  const take = (t) => { const text = now.current; const w = lastWord(text); put((w ? text.slice(0, -w.length) : text) + t + ' ') }
  const label = (k) => {
    if (k.kind === 'char') return caps ? k.text.toLocaleUpperCase() : k.text
    if (k.kind === 'shift') return ICONS.shift(caps)
    if (k.kind === 'return') return set.style === 0 && (onSend || !play) ? ICONS.send() : ICONS.enter()
    if (k.kind === 'space') return set.style === 2 ? lang.name : ''
    return ICONS[k.kind]?.() ?? k.text
  }
  const flip = (key) => change?.({ [key]: key === 'hints' ? !hints : !(set[key] ?? (key === 'predict' || key === 'sound')) })
  const TILES = [
    ['One-Handed', 'hand', set.hand, () => flip('hand')], ['Number Row', null, set.digits, () => flip('digits')], ['Symbols', '#', hints, () => flip('hints')], ['Predictions', 'words', set.predict !== false, () => flip('predict')],
    ['Sound', 'speaker', set.sound !== false, () => flip('sound')], ['Vibration', 'shaking', set.buzz, () => flip('buzz')], ['Undo', 'undo', false, () => { if (old.current.length) { now.current = old.current.pop(); onText(now.current) } }], ['All Settings', 'gear', false, () => onSettings?.()],
  ]

  return (
    <div ref={box} className={`kb s${set.style} ${play ? 'play' : 'still'} ${className}`} style={{ ...paint(set), '--tall': board.height }}
      tabIndex={play ? 0 : undefined} role={play ? 'group' : 'img'} aria-label={play ? name : `Keyboard: ${lang.en}`} onPointerDown={touch} onPointerUp={lift} onClickCapture={ghost} onPointerDownCapture={() => { lifted.current = false }} onPointerLeave={stop} onPointerCancel={stop}>
      <div className={'keys' + (layer === 'emoji' || layer === 'more' ? ' away' : '')}>
        {note ? <div className="bar"><span className="note">{note}</span></div> : (
          <div className="bar">{bar.map((b, i) => (play ? <button key={i} tabIndex={-1} className={b.best ? 'best' : ''} onPointerDown={(e) => { e.preventDefault(); e.stopPropagation() }} onClick={() => b.t && take(b.t)}>{b.quoted ? `“${b.t}”` : b.t}</button> : <span key={i}>{b.t}</span>))}</div>
        )}
        {board.keys.map((k) => <Key key={k.id} k={k} label={label(k)} down={down.has(k.id)} go={k.kind === 'return' && (set.style === 1 || (set.style === 0 && (!play || !!onSend)))} tail={k.kind === 'space' && set.style !== 2 && play ? lang.id : ''} />)}
      </div>
      {layer === 'emoji' && (
        <div className="sheet"><div className="faces">{EMOJI.map((e) => <button key={e} tabIndex={-1} onPointerDown={(v) => { v.preventDefault(); v.stopPropagation() }} onClick={() => { onPress?.(e); if (set.sound !== false) clickSound('char'); put(now.current + e) }}>{e}</button>)}</div>
          <button className="abc" tabIndex={-1} onPointerDown={(v) => v.stopPropagation()} onClick={() => setLayer('letters')}>ABC</button></div>
      )}
      {layer === 'more' && (
        <div className="sheet"><strong>Options</strong><div className="tiles">{TILES.map(([t, icon, on, go]) => (
          <button key={t} tabIndex={play ? 0 : -1} aria-pressed={on === undefined ? undefined : !!on} className={on ? 'on' : ''} onPointerDown={(v) => v.stopPropagation()} onClick={() => { if (play) { if (set.sound !== false) clickSound('mode'); go() } }}>
            <span>{icon === null ? '123' : icon === '#' ? '#+=' : ICONS[icon]()}</span>{t}</button>))}</div>
          <button className="abc" tabIndex={play ? 0 : -1} onPointerDown={(v) => v.stopPropagation()} onClick={() => setLayer('letters')}>ABC</button></div>
      )}
    </div>
  )
}
