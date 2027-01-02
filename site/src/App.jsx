import { useEffect, useMemo, useRef, useState } from 'react'
import Keyboard from './Keyboard.jsx'
import { ICONS } from './icons.jsx'
import { LANGS, ORDERS, STYLES, byId } from './layout.js'
import { REPO, calm, useRelease, useScroll, useSeen, useStars } from './hooks.js'

/** A loose key with real thickness: thin plates behind each other. */
function Cap({ c, color, size = 64, className = '', style, ...rest }) {
  return (
    <span className={'cap ' + className} style={{ '--s': size + 'px', ...(color ? { '--c': color, '--i': '#fff' } : {}), ...style }} {...rest}>
      {[0, 1, 2, 3, 4, 5].map((i) => <i key={i} style={{ '--n': i }} />)}
      <b>{c}</b>
    </span>
  )
}

const goTo = (id) => document.getElementById(id)?.scrollIntoView({ behavior: calm ? 'auto' : 'smooth' })

function Download({ release, big }) {
  return <a className={'btn main' + (big ? ' big' : '')} href={release.url}>Download for Android</a>
}

function Stars({ n }) {
  if (!n) return null
  return <span className="stars" aria-label={`${n} ${n === 1 ? 'star' : 'stars'}`}>{ICONS.star()}<span aria-hidden="true">{n < 1000 ? n : (n / 1000).toFixed(1).replace('.0', '') + 'k'}</span></span>
}

// ---------- 1. hey Android... ----------
const TITLE = ['hey', 'Android...']
const HUE = ['#2fc26b', '#27b583', '#1fa69b', '#2298c0', '#2f8cff', '#4f78ff', '#6a68ff', '#7a5cff', '#8f5cf6', '#a45cf0']
// angle in degrees around the phone, distance, depth, size, turn
const AROUND = [
  ['g', -164, 1.02, 40, 62, -16], ['@', -142, 1.12, 90, 58, 14], ['b', -118, 0.98, 130, 66, -9], ['x', -94, 1.0, 60, 60, 24], ['🔥', -66, 1.04, 120, 62, 12], ['😎', -40, 1.1, 70, 70, -12], ['❤️', -14, 1.0, 150, 56, 18],
  ['🎉', 12, 1.12, 40, 62, -20], ['j', 166, 1.14, 110, 64, 20], ['q', 142, 1.06, 210, 82, -14], ['⚽', 38, 1.02, 200, 74, 16],
]
const CYCLE = ['EN', 'ES', 'RU', 'AR']

function Hero({ set, change, release, stars }) {
  const [text, setText] = useState('')
  const [lang, setLang] = useState('EN')
  const [shown, show] = useState(true)
  const [chat, setChat] = useState([[0, 'wait, is that an iPhone?'], [1, 'nope, Android'], [0, 'no way'], [1, 'free and open source']])
  const [fly, setFly] = useState([])
  const stage = useRef(null)
  const scroll = useScroll(null, true)
  const n = useRef(0)

  useEffect(() => {
    if (calm || !matchMedia('(pointer: fine)').matches) return
    const move = (e) => { const s = stage.current; if (!s) return; s.style.setProperty('--mx', (e.clientX / innerWidth - 0.5).toFixed(3)); s.style.setProperty('--my', (e.clientY / innerHeight - 0.5).toFixed(3)) }
    addEventListener('pointermove', move, { passive: true }); return () => removeEventListener('pointermove', move)
  }, [])

  // Every key that is pressed jumps out of the phone.
  const jump = (c, k) => {
    if (calm) return
    const id = ++n.current, x = k ? ((k.x + k.w / 2) / 393 - 0.5) * 100 : 0
    setFly((f) => [...f.slice(-9), { id, c, x, dx: x * 3 + (Math.random() - 0.5) * 160, up: 300 + Math.random() * 190, r: (Math.random() - 0.5) * 300 }])
  }
  const send = (t) => { setChat((c) => [...c.slice(-5), [1, t]]); setText('') }

  return (
    <header className="hero" id="top" ref={scroll}>
      <div className="hero-words">
        <h1 aria-label="hey Android, this is iKeyboard">
          {TITLE.map((w, i) => <span key={w} className="w" aria-hidden="true">{[...w].map((c, j) => <span key={j} className="l" style={{ '--d': 0.45 + (i * 3 + j) * 0.06 + 's', color: i ? HUE[j] : undefined }}>{c}</span>)}{i ? '' : ' '}</span>)}
        </h1>
        <p className="lead">iKeyboard looks, moves and sounds like the keyboard in iOS 27. It runs on your Android phone, free and open source.</p>
        <div className="row"><Download release={release} big /><a className="btn" href={REPO}>{ICONS.github()} View on GitHub<Stars n={stars} /></a></div>
        <p className="fine">{release.version ? `Version ${release.version}, ${release.size} MB. ` : ''}Android 11 or newer.</p>
      </div>
      <div className="stage" ref={stage}>
        <div className="around" aria-hidden="true">
          {AROUND.map(([c, a, d, z, s, r], i) => (
            <span key={c} className="orbit" style={{ '--a': a + 'deg', '--ax': Math.cos((a * Math.PI) / 180) * d, '--ay': Math.sin((a * Math.PI) / 180) * d, '--z': z, '--d': 0.5 + (i % 6) * 0.05 + 's', '--t': 5 + (i % 4) + 's' }}>
              <Cap c={c} size={s} style={{ '--r': r + 'deg' }} />
            </span>
          ))}
        </div>
        <div className="phone">
          <div className="screen">
            <div className="status" aria-hidden="true"><span>9:41</span><i /><svg viewBox="0 0 24 12" width="22"><rect x=".6" y=".6" width="20" height="10.8" rx="3.2" fill="none" stroke="currentColor" opacity=".5" /><rect x="2.4" y="2.4" width="13" height="7.2" rx="1.7" fill="currentColor" /><path d="M22.4 4v4" stroke="currentColor" strokeWidth="1.4" opacity=".5" /></svg></div>
            <div className="chat" aria-live="polite">{chat.map(([me, t], i) => <p key={i + t} className={me ? 'me' : ''}>{t}</p>)}</div>
            <button className={'field' + (text ? ' has' : '')} onClick={() => show(true)} aria-label={text ? `Message: ${text}` : 'Message. Type with the keyboard below'}>
              <span>{text ? <>{text}<i className="caret" /></> : <><i className="caret" />Message</>}</span>
            </button>
            <div className={'dock' + (shown ? '' : ' gone')}>
              <Keyboard set={set} change={change} lang={byId[lang]} text={text} onText={setText} onSend={send} onHide={() => show(false)} onPress={jump}
                onGlobe={() => setLang((l) => CYCLE[(CYCLE.indexOf(l) + 1) % CYCLE.length])} onSettings={() => goTo('search')} name="iKeyboard. Type on it, or on your own keyboard" />
            </div>
          </div>
        </div>
        <div className="flying" aria-hidden="true">{fly.map((f) => <span key={f.id} className="fly" onAnimationEnd={() => setFly((a) => a.filter((q) => q.id !== f.id))} style={{ '--x': f.x + '%', '--dx': f.dx + 'px', '--up': -f.up + 'px', '--r': f.r + 'deg' }}><Cap c={f.c} size={52} /></span>)}</div>
      </div>
    </header>
  )
}

// ---------- 2. Through the cards ----------
const CARDS = [
  { t: 'Gboard', s: { style: 1 }, e: '#7a5cff', x: -44, y: -30, z: -260, r: -12 }, { t: 'Blue', s: { style: 0, tint: '#0a84ff' }, e: '#2f8cff', x: -47, y: 24, z: -40, r: 9 },
  { t: 'Samsung', s: { style: 2 }, e: '#e3b341', x: 45, y: -31, z: -120, r: 11 }, { t: 'Dark', s: { style: 0, dark: true }, e: '#e3b341', x: 24, y: 38, z: -420, r: -8 },
  { t: 'Korean', s: { style: 0 }, l: 'KO', e: '#2f8cff', x: 47, y: 26, z: -60, r: -10 }, { t: 'SwiftKey', s: { style: 3 }, e: '#ff7ab8', x: -17, y: -42, z: -520, r: 7 },
  { t: 'Russian', s: { style: 0 }, l: 'RU', e: '#7a5cff', x: 16, y: -44, z: -460, r: -6 }, { t: 'Pink', s: { style: 0, tint: '#ff4f8b' }, e: '#ff7ab8', x: -20, y: 43, z: -380, r: 11 },
]
function Search({ set, change }) {
  const [q, setQ] = useState('')
  const [on, seen] = useSeen(0.5)
  const scroll = useScroll()
  const mine = useRef(false)
  useEffect(() => {
    if (!seen) return
    const word = 'number row'; let i = 0
    if (calm) { setQ(word); return }
    const t = setInterval(() => { if (mine.current || i >= word.length) return clearInterval(t); setQ(word.slice(0, ++i)) }, 95)
    return () => clearInterval(t)
  }, [seen])
  const hints = set.hints ?? set.style > 0
  const ALL = [
    ['Number Row', '1 to 0, above the letters', 'digits numbers', set.digits, { digits: !set.digits }],
    ['Symbols on Letters', 'Hold a letter to type the small symbol on it', 'hints long press', hints, { hints: !hints }],
    ['Predictive Text', 'Words above the keys', 'suggestions autocorrect spelling', set.predict !== false, { predict: set.predict === false }],
    ['Key Sounds', 'A click for each key', 'sound volume', set.sound !== false, { sound: set.sound === false }],
    ['Dark Appearance', 'Light letters on dark glass', 'theme night mode black color', set.dark, { dark: !set.dark, black: false }],
    ['One-Handed', 'Moves the keys to one side', 'small size', set.hand, { hand: !set.hand }],
    ['Vibration', 'A short tap for each key', 'haptic buzz', set.buzz, { buzz: !set.buzz }],
  ]
  const s = q.trim().toLowerCase()
  const hits = s && (mine.current || s.length > 2) ? ALL.filter(([t, a, w]) => s.split(/\s+/).every((p) => `${t} ${a} ${w}`.toLowerCase().includes(p))).slice(0, 3) : []
  return (
    <section className="search" id="search" ref={scroll}>
      <div className="cards" aria-hidden="true">{CARDS.map((c) => (
        <div key={c.t} className="card3" style={{ '--x': c.x, '--y': c.y, '--z': c.z, '--r': c.r + 'deg', '--e': c.e, filter: c.z < -200 ? `blur(${-c.z / 110}px)` : undefined, opacity: c.z < -300 ? 0.62 : 1 }}>
          <div><Keyboard set={{ ...c.s, digits: set.digits, hints: set.hints, predict: set.predict, hand: set.hand }} lang={byId[c.l ?? 'EN']} /><p>{c.t}</p></div>
        </div>))}</div>
      <div className="search-in" ref={on}>
        <h2>Search any setting, and switch it right there</h2>
        <label className="find">{ICONS.search()}<input value={q} onChange={(e) => { mine.current = true; setQ(e.target.value) }} onFocus={() => { mine.current = true }} placeholder="Search settings" aria-label="Search settings" spellCheck="false" autoComplete="off" /></label>
        <div className="hits" aria-live="polite">
          {hits.map(([t, a, , v, ch]) => <label key={t} className="hit"><span><strong>{t}</strong>{a}</span><input type="checkbox" role="switch" checked={!!v} onChange={() => change(ch)} /></label>)}
          {s && mine.current && !hits.length ? <p className="none">Nothing called “{q.trim()}” here. The app has many more settings.</p> : null}
        </div>
        <p className="fine">These switches are real. They change every keyboard on this page.</p>
      </div>
    </section>
  )
}

// ---------- 3. What is new ----------
function News({ set, change }) {
  const [step, setStep] = useState(0)
  const [pick, setPick] = useState(1)
  const [text, setText] = useState('')
  const scroll = useScroll((q) => setStep(q < 0.34 ? 0 : q < 0.69 ? 1 : 2))
  const mine = { ...set, digits: step === 0 ? true : set.digits, style: step === 1 ? pick : set.style, hints: step === 1 ? undefined : set.hints }
  const sides = [1, 2, 3].filter((i) => i !== pick)
  return (
    <section className="news" ref={scroll} id="new">
      <div className={'pin step' + step}>
        <div className="props" aria-hidden="true">
          <img className="p1" src="./props/ball-blue.webp" alt="" /><img className="p2" src="./props/ball-green.webp" alt="" /><img className="p3" src="./props/ball-grey.webp" alt="" /><img className="p4" src="./props/cube.webp" alt="" />
          {[1, 2, 3, 4, 5].map((i) => <i key={i} className={'bub b' + i} />)}
        </div>
        <div className="board-wrap">
          {sides.map((i, j) => <button key={i} className={'fan f' + j} tabIndex={step === 1 ? 0 : -1} aria-label={`Show the ${STYLES[i]} style`} onClick={() => setPick(i)}><Keyboard set={{ ...mine, style: i, hints: undefined }} /></button>)}
          <div className="turn"><Keyboard key={step === 2 ? 'menu' : 'keys'} className="solid" set={mine} change={change} text={text} onText={setText} layer={step === 2 ? 'more' : undefined} onSettings={() => goTo('search')} name="Keyboard with the new features" /></div>
        </div>
        <div className="info" key={step}>
          {step === 0 && <><h2>Number Row</h2><p>1 to 0, above the letters</p></>}
          {step === 1 && <><h2>Keyboard Styles</h2><p>One tap, and the keys are where you know them</p><div className="seg" role="group" aria-label="Keyboard style">{[1, 2, 3].map((i) => <button key={i} aria-pressed={pick === i} onClick={() => setPick(i)}>{STYLES[i]}</button>)}</div></>}
          {step === 2 && <><h2>Three Dots</h2><p>Options, right on the keyboard. Try one</p></>}
        </div>
      </div>
    </section>
  )
}

// ---------- 4. your keys, your way ----------
const WAY = [['y', '#ff4f8b', 'Pink'], ['o', '#7a5cff', 'Purple'], ['u', '#0a84ff', 'Blue'], ['r', '#22b455', 'Green'], ['w', '#ff8a1f', 'Orange'], ['a', '#f0443e', 'Red'], ['y', '#2b2b30', 'Black']]
function Yours({ set, change }) {
  const [ref, seen] = useSeen(0.3)
  const [text, setText] = useState('')
  return (
    <section className={'yours' + (seen ? ' seen' : '')} ref={ref} id="colors">
      <h2 aria-label="Your keys, your way">
        <span className="caps" aria-hidden="true">{[...'your keys'].map((c, i) => c === ' ' ? <span key={i} className="sp" /> : <span key={i} className="drop" style={{ '--d': i * 0.05 + 's' }}><Cap c={c} style={{ '--r': ((i * 37) % 9) - 4 + 'deg' }} /></span>)}</span>
      </h2>
      <div className="caps way" role="group" aria-label="Keyboard color">{WAY.map(([c, color, name], i) => (
        <span key={i} className={'drop' + (i === 4 ? ' gap' : '')} style={{ '--d': 0.5 + i * 0.06 + 's' }}>
          <button aria-label={name} title={name} aria-pressed={i === 6 ? !!set.black : set.tint === color} onClick={() => change(i === 6 ? { black: !set.black, tint: null, dark: false } : { tint: set.tint === color ? null : color, black: false })}><Cap c={c} color={color} style={{ '--r': ((i * 53) % 9) - 4 + 'deg', '--f': 1 + i * 0.08 + 's' }} className="flip" /></button>
        </span>))}</div>
      <p className="lead">Press a colored key to paint the keyboard. English can also be AZERTY, QWERTZ, Dvorak or Colemak, and autocorrect and swipe typing follow.</p>
      <div className="seg" role="group" aria-label="English letters">{Object.keys(ORDERS).map((o) => <button key={o} aria-pressed={set.order === o} onClick={() => change({ order: o })}>{o}</button>)}</div>
      <div className="typed" aria-hidden={!text}>{text || <span>Type something</span>}</div>
      <div className="wide"><Keyboard className="solid" set={set} change={change} text={text} onText={(t) => setText(t.slice(-60))} onSettings={() => goTo('search')} name="Keyboard in your colors" /></div>
    </section>
  )
}

// ---------- 5. 104 languages ----------
function Languages({ set }) {
  const [q, setQ] = useState('')
  const [id, pick] = useState('RU')
  const s = q.trim().toLowerCase()
  const list = useMemo(() => LANGS.filter((l) => l.en.toLowerCase().includes(s) || l.name.toLowerCase().includes(s)), [s])
  const l = byId[id]
  return (
    <section className="langs" id="languages">
      <div className="langs-words">
        <h2>{LANGS.length} languages</h2>
        <p className="lead">Pick one to see its keys. In the app, 60 of them suggest words as you type. 41 of those download their words once, then work offline.</p>
        <label className="find small">{ICONS.search()}<input value={q} onChange={(e) => setQ(e.target.value)} placeholder="Search languages" aria-label="Search languages" spellCheck="false" autoComplete="off" /></label>
        <div className="pills">{list.map((a) => <button key={a.id} aria-pressed={a.id === id} onClick={() => pick(a.id)}>{a.en}</button>)}{!list.length && <p className="none">No language called “{q.trim()}”</p>}</div>
      </div>
      <div className="langs-board"><p className="big-name" dir="auto" key={id}>{l.name}</p><Keyboard className="solid" set={{ ...set, predict: false, digits: false }} lang={l} /></div>
    </section>
  )
}

// ---------- 6. What else it does ----------
const MORE = [
  ['Slide to type', 'Draw a word over the letters without lifting your finger.'], ['Trackpad', 'Hold the space bar and slide to move the cursor.'], ['Clipboard', 'Copied text waits above the keys. Pin what you use often.'],
  ['Any size', 'Drag the top or the sides, or type with one hand.'], ['Your own sounds', 'Pick a sound file for each kind of key.'], ['Liquid glass', 'On Android 13 and newer, with a live blur on phones that allow it.'],
]
function Private() {
  return (
    <section className="private">
      <h2>What you type stays on your phone</h2>
      <p className="lead">The app goes online only to download the words of a language you add. The code is public under the MIT License, so anyone can check.</p>
      <dl>{MORE.map(([t, d]) => <div key={t}><dt>{t}</dt><dd>{d}</dd></div>)}</dl>
    </section>
  )
}

// ---------- 7. The end ----------
const COLORS = ['#7a5cff', '#2f8cff', '#2fc26b', '#ff9a3d', '#ff7ab8', '#f4574f']
function End({ release }) {
  const [ref, seen] = useSeen(0.4)
  const [go, setGo] = useState(0)
  useEffect(() => { if (seen) { const t = setTimeout(() => setGo(1), 250); return () => clearTimeout(t) } }, [seen])
  return (
    <section className="end" ref={ref} id="download">
      <div className="logo-box">
        {go > 0 && !calm && <div className="burst" key={go} aria-hidden="true"><i className="wave" />{[...'qwertyuiopasdf'].map((c, i) => { const a = Math.PI * (0.95 + (1.1 * ((i * 5) % 14)) / 13), v = 300 + ((i * 37) % 5) * 50; return <span key={c} className="bit" style={{ '--bx': Math.cos(a) * v * 1.3 + 'px', '--by': Math.sin(a) * v + 'px', '--r': (i % 2 ? 1 : -1) * (200 + i * 25) + 'deg' }}><Cap c={c} size={50} color={((i * 5) % 14) % 4 === 1 ? undefined : COLORS[((i * 5) % 14) % 6]} /></span> })}</div>}
        <button className={'logo' + (go ? ' pressed' : '')} key={'l' + go} onClick={() => setGo((n) => n + 1)} aria-label="Press the logo"><img src="./logo.svg" alt="" width="132" height="132" /></button>
      </div>
      <h2 className={go ? 'named' : ''} aria-label="iKeyboard">{[...'iKeyboard'].map((c, i) => <span key={i} aria-hidden="true" className="l" style={{ '--d': 0.15 + i * 0.05 + 's' }}>{c}</span>)}</h2>
      <p className="lead">Free and open source, for Android</p>
      <div className="row"><Download release={release} big /><a className="btn" href={REPO}>github.com/voai-llc/iKeyboard</a></div>
      <div className="how">
        <div className="qr"><img src="./qr.svg" alt="QR code that opens the download page" width="116" height="116" /><p>Scan with your phone</p></div>
        <ol><li>Download the app on your phone and open the file.</li><li>Android asks the first time if your browser may install apps. Allow it.</li><li>Open iKeyboard and follow its two steps.</li></ol>
      </div>
    </section>
  )
}

export default function App() {
  const [set, setSet] = useState({ style: 0, digits: false, order: 'QWERTY', tint: null, dark: false, black: false, predict: true, sound: true, buzz: false, hand: false })
  const change = (c) => setSet((s) => ({ ...s, ...c }))
  const release = useRelease()
  const stars = useStars()
  const [past, setPast] = useState(false)
  useEffect(() => { const f = () => setPast(scrollY > innerHeight * 0.7); f(); addEventListener('scroll', f, { passive: true }); return () => removeEventListener('scroll', f) }, [])
  return (
    <>
      <nav className={past ? 'past' : ''} aria-label="Main"><a className="brand" href="#top"><img src="./logo.svg" alt="" width="30" height="30" />iKeyboard</a><span className="links"><a href="#new">New</a><a href="#colors">Colors</a><a href="#languages">Languages</a><a href={REPO}>GitHub<Stars n={stars} /></a></span><a className="btn main" href={release.url}>Download</a></nav>
      <main>
        <Hero set={set} change={change} release={release} stars={stars} />
        <Search set={set} change={change} />
        <News set={set} change={change} />
        <Yours set={set} change={change} />
        <Languages set={set} />
        <Private />
        <End release={release} />
      </main>
      <footer><p>iKeyboard is not made by, connected with or approved by Apple, Google, Samsung or Microsoft. iPhone, iOS, Android, Gboard, Samsung and SwiftKey are trademarks of their owners.</p><p><a href={REPO}>Code</a><a href={REPO + '/issues'}>Report a problem</a><a href={REPO + '/blob/main/LICENSE'}>MIT License</a></p></footer>
    </>
  )
}
