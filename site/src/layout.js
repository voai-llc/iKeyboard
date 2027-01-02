// Where the keys are. The same numbers as in the app (Layouts.kt), in points of a 393 pt wide phone.
import LANGS from './langs.json'

export { LANGS }
export const byId = Object.fromEntries(LANGS.map((l) => [l.id, l]))
export const STYLES = ['iPhone', 'Gboard', 'Samsung', 'SwiftKey']
export const ORDERS = {
  QWERTY: ['qwertyuiop', 'asdfghjkl', 'zxcvbnm'],
  AZERTY: ['azertyuiop', 'qsdfghjklm', "wxcvbn'"],
  QWERTZ: ['qwertzuiop', 'asdfghjkl', 'yxcvbnm'],
  Dvorak: ["',.pyfgcrl", 'aoeuidhtns', 'qjkxbmwvz'],
  Colemak: ['qwfpgjluy;', 'arstdhneio', 'zxcvbkm'],
}

const WIDTH = 393, SIDE = 6.2, GAP_X = 6.15, GAP_Y = 11, KEY_H = 43.3, BAR = 52, STRIP = 78, ICON_Y = 38.3
const DIGIT_H = KEY_H * 0.84
const MODES = ['123', '?123', '!#1', '123']
const HINTS = [
  ['1234567890', '@#$_&-+()', '*"\':;!?'],
  ['1234567890', '@#$_&-+()', '*"\':;!?'],
  ['1234567890', '!@#$%^&*(', '-\'":;,?'],
  ['1234567890', '@#&*-+=()', '_$"\':;/'],
]
const MORE_HINTS = ['%\\|=[]<>{}', '%\\|=[]<>{}', '+×÷=/_<>[]', '~`|\\<>{}[]']
const PAGES = [
  { numbers: ['1234567890', '-/:;()$&@"', ".,?!'"], symbols: ['[]{}#%^*+=', '_\\|~<>€£¥•', ".,?!'"] },
  { numbers: ['1234567890', '@#$_&-+()/', '*"\':;!?'], symbols: ['~`|•√π÷×§∆', '£¢€¥^°={}\\', '%©®™✓[]'] },
  { numbers: ['1234567890', '!@#$%^&*()', '-\'":;,?'], symbols: ['+×÷=/_<>[]', '`~\\|{}€£¥₩', '°•○●□■¤'] },
  { numbers: ['1234567890', '@#$&_-()=%', '"*\':/!?+'], symbols: ['~`|\\<>{}[]', '•√π÷×§©®^°', '€£¥¢¡¿;™'] },
]
const SWITCH = ['#+=', '=\\<', '1/2', '{&=']

function rowsOf(lang, order) {
  if (lang.id !== 'EN' || order === 'QWERTY') return lang
  const rows = ORDERS[order]
  const cols = Math.max(10, rows[0].length, rows[1].length, rows[2].length + 2)
  return { ...lang, rows, cols, start: rows.map((r) => (cols - r.length) / 2) }
}

/** Every key with its place, and the height of it all. */
export function build({ style = 0, digits = false, order = 'QWERTY', lang = byId.EN, hints, layer = 'letters', globe = true, hand = false }) {
  const keys = []
  const used = new Set()
  const width = hand ? WIDTH * 0.84 : WIDTH
  const left = WIDTH - width
  const letters = layer === 'letters'
  const l = rowsOf(lang, order)
  const withTop = digits || (letters && l.top)
  const top = BAR + (withTop ? DIGIT_H + GAP_Y : 0)
  const pitch = KEY_H + GAP_Y
  const unit = (n) => (width - 2 * SIDE + GAP_X) / n

  const put = (kind, text, row, from, units, u, extra = {}) => {
    // A letter keeps its name in every layout, so that it travels to its new place.
    let id = kind === 'char' ? 'c' + text : kind
    if (used.has(id)) id += '-' + row + '-' + from
    used.add(id)
    keys.push({
      id, kind, text, row, x: left + SIDE + from * u, y: row < 0 ? BAR : top + row * pitch,
      w: units * u - GAP_X, h: row < 0 ? DIGIT_H : KEY_H, ...extra,
    })
  }
  const small = hints && letters ? [withTop ? MORE_HINTS[style] : HINTS[style][0], HINTS[style][1], HINTS[style][2]] : null
  const line = (chars, row, from, u) => [...chars].forEach((c, i) => put('char', c, row, from + i, 1, u, { hint: row >= 0 && small ? small[row]?.[i] : '' }))

  const u = unit(10)
  if (letters && l.top) line(l.top, -1, (l.cols - [...l.top].length) / 2, unit(l.cols))
  else if (digits) line('1234567890', -1, 0, u)

  if (letters && l.kana) {
    const k = unit(5)
    ;['あ', 'か', 'さ', 'た', 'な', 'は', 'ま', 'や', 'ら'].forEach((c, i) => put('char', c, Math.floor(i / 3), 1 + (i % 3), 1, k))
    put('char', '小', 3, 1, 1, k); put('char', 'わ', 3, 2, 1, k); put('char', '、', 3, 3, 1, k)
    put('char', '→', 0, 0, 1, k); put('char', '←', 1, 0, 1, k); put('emoji', '', 2, 0, 1, k); put('mode', '123', 3, 0, 1, k, { to: 'numbers' })
    put('delete', '', 0, 4, 1, k); put('space', '', 1, 4, 1, k); put('return', '', 2, 4, 1, k)
    keys[keys.length - 1].h = pitch + KEY_H
  } else {
    if (letters) {
      const v = unit(l.cols)
      if (l.shift) {
        const side = l.start[2], wide = side >= 1.5 ? side - 0.2 : side
        line(l.rows[0], 0, l.start[0], v); line(l.rows[1], 1, l.start[1], v)
        put('shift', '', 2, 0, wide, v); line(l.rows[2], 2, side, v); put('delete', '', 2, l.cols - wide, wide, v)
      } else {
        const n = [...l.rows[2]].length
        l.rows.forEach((r, i) => line(r, i, l.start[i], v)); put('delete', '', 2, n, l.cols - n, v)
      }
    } else {
      const set = PAGES[style][layer], num = layer === 'numbers'
      line(num && digits ? PAGES[style].symbols[0] : set[0], 0, 0, u); line(set[1], 1, 0, u)
      const to = num ? 'symbols' : 'numbers', name = num ? SWITCH[style] : MODES[style]
      if (style === 0) {
        put('page', name, 2, 0, 1.3, u, { to }); [...set[2]].forEach((c, i) => put('char', c, 2, 1.5 + i * 1.4, 1.4, u)); put('delete', '', 2, 8.7, 1.3, u)
      } else {
        const end = (10 - set[2].length) / 2
        put('page', name, 2, 0, end, u, { to }); line(set[2], 2, end, u); put('delete', '', 2, 10 - end, end, u)
      }
    }
    const mode = { to: letters ? 'numbers' : 'letters' }
    const name = letters ? MODES[style] : 'ABC'
    if (style === 0) {
      put('mode', name, 3, 0, 1.2, u, mode); put('emoji', '', 3, 1.2, 1.2, u)
      put('space', '', 3, 2.4, 5, u); put('return', '', 3, 7.4, 2.6, u)
    } else {
      let x = 1.5
      const next = (kind, text = '') => { put(kind, text, 3, x, 1, u); x++ }
      put('mode', name, 3, 0, 1.5, u, mode)
      if (style === 2) next('globe')
      if (style === 3) next('emoji')
      next('char', ',')
      if (style === 1) next('emoji')
      put('space', '', 3, x, 7.5 - x, u); put('char', '.', 3, 7.5, 1, u); put('return', '', 3, 8.5, 1.5, u)
    }
  }

  const bottom = top + 4 * pitch - GAP_Y
  const icon = (kind, x) => keys.push({ id: 'under-' + kind, kind, text: '', row: 4, strip: true, x: x - 17, y: bottom + ICON_Y - 17, w: 34, h: 34 })
  icon(style === 2 ? 'emoji' : 'globe', 41.8); icon('more', 95.8); icon('hide', WIDTH - 96.5); icon('mic', WIDTH - 42.5)
  // In a steady order, or the browser would move the elements and lose their way to the new place.
  keys.sort((a, b) => (a.id < b.id ? -1 : 1))
  return { keys, height: bottom + STRIP, bar: BAR }
}
