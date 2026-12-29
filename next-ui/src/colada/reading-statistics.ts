import { ApiBaseUrl } from '@/api/base'

interface ReadingStatistic {
  deviceId: string | null
  userAgent: string | null
  openCount: number
  firstOpened: string
  lastOpened: string
  readingMinutes: number
}

interface ReadingHistoryEntry {
  sessionId: string
  bookTitle: string
  deviceId: string
  userAgent: string
  openedAt: string
  readingMinutes: number
}

async function getReadingData<T>(path: string, params: URLSearchParams): Promise<T> {
  const response = await fetch(`${ApiBaseUrl.noSlash}/api/v1/reading/${path}?${params}`, {
    credentials: 'include',
    headers: { 'X-Requested-With': 'XMLHttpRequest' },
    cache: 'no-store',
  })
  if (!response.ok) throw new Error(`Reading ${path} request failed (${response.status})`)
  return response.json() as Promise<T>
}

export function readingStatisticsQuery(
  userId: string | undefined,
  bookId: string | undefined,
  page: number,
) {
  return {
    key: ['reading-statistics', userId ?? '', bookId ?? '', page],
    enabled: !!userId,
    staleTime: 0,
    async query() {
      const params = new URLSearchParams({ bookId: bookId ?? '' })
      const [statistics, history] = await Promise.all([
        getReadingData<ReadingStatistic[]>('statistics', params),
        getReadingData<ReadingHistoryEntry[]>(
          'history',
          new URLSearchParams({ ...Object.fromEntries(params), page: String(page) }),
        ),
      ])
      return { statistics, history }
    },
  }
}
