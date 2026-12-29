import KomgaBooksService from '@/services/komga-books.service'

const DEVICE_KEY = 'komga.reading.deviceId'
const SIGNAL_INTERVAL = 30_000

function uuid(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join('')
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join('-')
}

function getDeviceId(): string {
  const stored = localStorage.getItem(DEVICE_KEY)
  if (stored) return stored

  const id = uuid()
  localStorage.setItem(DEVICE_KEY, id)
  return id
}

export default class ReadingSession {
  private generation = 0
  private cleanup?: () => void

  prepare(books: KomgaBooksService, bookId: string): () => void {
    this.stop()
    const generation = this.generation
    return () => {
      if (generation === this.generation) this.start(books, bookId)
    }
  }

  stop() {
    this.generation++
    this.cleanup?.()
    this.cleanup = undefined
  }

  private start(books: KomgaBooksService, bookId: string) {
    let deviceId: string
    let sessionId: string
    try {
      deviceId = getDeviceId()
      sessionId = uuid()
    } catch {
      return
    }

    let timer: number | undefined
    let stopped = false
    let inFlight = false
    let opened = false
    let continuous = false
    let visibilityVersion = 0
    let sequence = 0

    const schedule = () => {
      window.clearTimeout(timer)
      if (!stopped && document.visibilityState === 'visible') {
        timer = window.setTimeout(() => void send(), SIGNAL_INTERVAL)
      }
    }

    const send = async () => {
      if (stopped || inFlight) return
      inFlight = true
      const version = visibilityVersion

      try {
        if (!opened) {
          await books.openReadingSession(sessionId, bookId, deviceId)
          opened = true
        } else {
          await books.sendReadingSignal(sessionId, ++sequence, continuous)
        }
        continuous = version === visibilityVersion && document.visibilityState === 'visible'
      } catch {
        continuous = false
      } finally {
        inFlight = false
        schedule()
      }
    }

    const visibilityChanged = () => {
      visibilityVersion++
      continuous = false
      window.clearTimeout(timer)
      if (document.visibilityState === 'visible') void send()
    }

    document.addEventListener('visibilitychange', visibilityChanged)
    this.cleanup = () => {
      stopped = true
      window.clearTimeout(timer)
      document.removeEventListener('visibilitychange', visibilityChanged)
    }
    void send()
  }
}
