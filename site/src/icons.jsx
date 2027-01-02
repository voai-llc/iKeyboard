// The app's own icons (Look.kt), drawn around 0,0.
const Svg = ({ children, w = 1.7, s = 32 }) => (
  <svg viewBox="-16 -16 32 32" width={s} height={s} className="ico" style={{ strokeWidth: w }} aria-hidden="true">{children}</svg>
)
const dots = (y) => [0, 1, 2, 3].map((i) => <circle key={i + '' + y} className="fill" cx={-7.8 + i * 5.2} cy={y} r="1.15" />)
export const ICONS = {
  shift: (on) => <Svg><path className={on ? 'both' : ''} d="M0-7.3 9 1.7H4.4V8.6H-4.4V1.7H-9Z" /></Svg>,
  delete: () => <Svg><path d="M-2.9-7H6.4Q9-7 9-4.4V6.2Q9 8.8 6.4 8.8H-2.9Q-4.2 8.8-5 7.9L-10 2.2Q-11.2.9-10-.4L-5-6.1Q-4.2-7-2.9-7Z" /><path d="M-1.4-2.1 4.4 3.9M4.4-2.1-1.4 3.9" /></Svg>,
  enter: () => <Svg><path d="M1.9-8.2H6.2Q9-8.2 9-5.4V-1Q9 1.8 6.2 1.8H-8.8M-3-4-8.8 1.8-3 7.4" /></Svg>,
  send: () => <Svg w={2.2}><path d="M0 8V-8M-6.6-1.6 0-8.2 6.6-1.6" /></Svg>,
  emoji: () => <Svg><circle r="12.6" /><ellipse className="fill" cx="-3.95" cy="-2.95" rx="1.75" ry="1.95" /><ellipse className="fill" cx="3.95" cy="-2.95" rx="1.75" ry="1.95" /><path className="fill" fillRule="evenodd" d="M-8.5.9Q0 4.1 8.5.9C8.2 6 4.4 9.1 0 9.1S-8.2 6-8.5.9ZM-7.2 2.3Q0 4.5 7.2 2.3 7 3.5 6.2 4.4 0 6-6.2 4.4-7 3.5-7.2 2.3Z" /></Svg>,
  globe: () => <Svg w={1.5}><circle r="12.7" /><ellipse rx="6" ry="12.7" /><path d="M0-12.7V12.7M-12.7 0H12.7M-10.3-7.4Q0-4.2 10.3-7.4M-10.3 7.4Q0 4.2 10.3 7.4" /></Svg>,
  mic: () => <Svg><rect x="-4.2" y="-13.6" width="8.4" height="18.2" rx="4.2" /><path d="M-8.7-1.6V.6C-8.7 5.8-5 9 0 9S8.7 5.8 8.7.6V-1.6M0 9V13.4M-5.6 13.4H5.6" /></Svg>,
  hide: () => <Svg><rect x="-13.4" y="-11.6" width="26.8" height="16.2" rx="3.4" /><path d="M-4.4 9 0 12.8 4.4 9M-4.6.4H4.6" />{dots(-7.2)}{dots(-3.4)}</Svg>,
  more: () => <Svg>{[-7.6, 0, 7.6].map((x) => <circle key={x} className="fill" cx={x} r="2.35" />)}</Svg>,
  search: () => <Svg w={2.6}><circle cx="-2" cy="-2" r="6.6" /><path d="M3 3 9 9" /></Svg>,
  undo: () => <Svg><path d="M-4.4-8.6-9-4-4.4.6M-9-4H3.4C11-4 11 7.6 3.4 7.6H-2.6" /></Svg>,
  speaker: () => <Svg><path d="M-11-3.4H-6.6L-.8-8.4V8.4L-6.6 3.4H-11ZM3.4-4Q6.4 0 3.4 4M7-7Q12.4 0 7 7" /></Svg>,
  shaking: () => <Svg><rect x="-4.6" y="-9.5" width="9.2" height="19" rx="2.6" /><path d="M-8.6-4.6V4.6M8.6-4.6V4.6M-12.2-2.2V2.2M12.2-2.2V2.2" /></Svg>,
  words: () => <Svg><rect x="-11.6" y="-6.6" width="23.2" height="13.2" rx="3.4" /><path d="M-7 0H-3.6M-1.7 0H1.7M3.6 0H7" /></Svg>,
  hand: () => <Svg><rect x="-12.6" y="-8" width="25.2" height="16" rx="3.4" /><path d="M-5-8V8M-1 3.6H8M8.8-3.4H1M4-.8 1-3.4 4-6" transform="translate(0 .6) scale(.96)" /></Svg>,
  gear: () => <Svg><path d="M-10-5H2M8-5H10M-10 5H-8M-2 5H10" /><circle cx="5" cy="-5" r="2.8" /><circle cx="-5" cy="5" r="2.8" /></Svg>,
  star: () => <svg viewBox="0 0 16 16" width="15" height="15" aria-hidden="true"><path fill="#f5a623" d="M8 .9l2.2 4.5 4.9.7-3.6 3.5.9 4.9L8 12.2l-4.4 2.3.9-4.9L.9 6.1l4.9-.7z" /></svg>,
  github: () => <svg viewBox="0 0 16 16" width="20" height="20" aria-hidden="true"><path fill="currentColor" d="M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27s1.36.09 2 .27c1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95.29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.01 8.01 0 0 0 16 8c0-4.42-3.58-8-8-8Z" /></svg>,
}
