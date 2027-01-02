import { useEffect, useRef, useState } from 'react'

export const REPO = 'https://github.com/voai-llc/iKeyboard'
export const calm = typeof matchMedia !== 'undefined' && matchMedia('(prefers-reduced-motion: reduce)').matches

/** Writes how far the element is through the window into --p: 0 when it comes in below, 1 when it is gone above. [each] gets the number too. */
export function useScroll(each, leaving) {
  const ref = useRef(null)
  const fn = useRef(each); fn.current = each
  useEffect(() => {
    let wait = 0
    const run = () => {
      wait = 0
      const el = ref.current; if (!el) return
      const r = el.getBoundingClientRect()
      if (r.bottom < -200 || r.top > innerHeight + 200) return
      const p = Math.min(1, Math.max(0, (innerHeight - r.top) / (innerHeight + r.height)))
      const q = leaving ? Math.min(1, Math.max(0, -r.top / r.height)) : r.height > innerHeight ? Math.min(1, Math.max(0, -r.top / (r.height - innerHeight))) : p
      if (!calm) { el.style.setProperty('--p', p.toFixed(4)); el.style.setProperty('--q', q.toFixed(4)) }
      fn.current?.(q, p)
    }
    const on = () => { if (!wait) wait = requestAnimationFrame(run) }
    run(); addEventListener('scroll', on, { passive: true }); addEventListener('resize', on)
    return () => { removeEventListener('scroll', on); removeEventListener('resize', on); cancelAnimationFrame(wait) }
  }, [])
  return ref
}

/** True once the element has been seen. */
export function useSeen(part = 0.35) {
  const ref = useRef(null)
  const [seen, set] = useState(false)
  useEffect(() => {
    const o = new IntersectionObserver(([e]) => { if (e.isIntersecting) { set(true); o.disconnect() } }, { threshold: part })
    o.observe(ref.current); return () => o.disconnect()
  }, [])
  return [ref, seen]
}

/** How many stars the project has on GitHub, or null. Kept for ten minutes, as GitHub answers each visitor only 60 times an hour. */
export function useStars() {
  const [n, set] = useState(null)
  useEffect(() => {
    let old
    try { old = JSON.parse(localStorage.getItem('stars')) } catch { /* not allowed here */ }
    if (old?.n) set(old.n)
    if (old && Date.now() - old.at < 600000) return
    fetch('https://api.github.com/repos/voai-llc/iKeyboard').then((a) => (a.ok ? a.json() : null)).then((d) => {
      if (!d || typeof d.stargazers_count !== 'number') return
      set(d.stargazers_count)
      try { localStorage.setItem('stars', JSON.stringify({ n: d.stargazers_count, at: Date.now() })) } catch { /* not allowed here */ }
    }).catch(() => {})
  }, [])
  return n
}

/** The newest release on GitHub. Until it is known, or without an answer, links go to the page of releases. */
export function useRelease() {
  const [r, set] = useState({ url: REPO + '/releases/latest' })
  useEffect(() => {
    fetch('https://api.github.com/repos/voai-llc/iKeyboard/releases/latest').then((a) => (a.ok ? a.json() : null)).then((d) => {
      const a = d?.assets?.find((f) => f.name.endsWith('.apk'))
      if (a) set({ url: a.browser_download_url, version: d.tag_name.replace(/^v/, ''), size: Math.round(a.size / 1e6) })
    }).catch(() => {})
  }, [])
  return r
}
