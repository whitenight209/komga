import urls from '@/functions/urls'

const reportingInterval = 15000
const idleInterval = 5 * 60 * 1000
const activityEvents = ['pointerdown', 'keydown', 'wheel']

export function trackReadingTime(bookId: string, reader: Element | null): () => void {
  const endpoint = `${urls.origin}api/v1/books/${encodeURIComponent(bookId)}/reading-time`
  let observed = Date.now()
  let lastActivity = observed
  const foreground = () => document.visibilityState === 'visible' && document.hasFocus()
  let start: number | null = foreground() ? observed : null

  function send(from: number, to: number) {
    const start = Math.floor(from / 1000)
    const end = Math.floor(to / 1000)
    if (end <= start) return
    const request = () => fetch(endpoint, {
      method: 'POST',
      credentials: 'include',
      keepalive: true,
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({start, end}),
    })
    void request().catch(() => request()).catch(() => {})
  }

  function sample(stop = false) {
    const now = Date.now()
    // A suspended tab or a sleeping device can leave a gap between timer callbacks.
    const gap = now < observed || now - observed > 5000
    const end = Math.min(gap ? observed : now, lastActivity + idleInterval)
    const reading = !stop && foreground() && now < lastActivity + idleInterval
    if (start !== null && (!reading || gap || end - start >= reportingInterval)) {
      send(start, end)
      start = reading ? (gap ? now : end) : null
    } else if (start === null && reading) {
      start = now
    }
    observed = now
  }

  function activity() {
    sample()
    lastActivity = Date.now()
    sample()
  }

  const visibility = () => document.visibilityState === 'visible' ? activity() : sample(true)
  const pause = () => sample(true)
  const timer = window.setInterval(sample, 1000)
  for (const event of activityEvents) document.addEventListener(event, activity, true)
  reader?.addEventListener('komga-reader-activity', activity)
  document.addEventListener('visibilitychange', visibility)
  window.addEventListener('focus', activity)
  window.addEventListener('blur', pause)
  window.addEventListener('pagehide', pause)
  window.addEventListener('pageshow', activity)
  return () => {
    pause()
    window.clearInterval(timer)
    for (const event of activityEvents) document.removeEventListener(event, activity, true)
    reader?.removeEventListener('komga-reader-activity', activity)
    document.removeEventListener('visibilitychange', visibility)
    window.removeEventListener('focus', activity)
    window.removeEventListener('blur', pause)
    window.removeEventListener('pagehide', pause)
    window.removeEventListener('pageshow', activity)
  }
}
