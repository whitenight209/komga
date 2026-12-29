import urls from '@/functions/urls'

export interface EpubBookmarkLocator {
  type: 'EPUB'
  href: string
  title?: string
  before: string
  after: string
  start: number
  end: number
  progression?: number
}

export interface PdfRectangle {
  left: number
  bottom: number
  right: number
  top: number
}

export interface PdfBookmarkLocator {
  type: 'PDF'
  page: number
  rectangles: PdfRectangle[]
}

export interface BookmarkSelection {
  quote: string
  locator: EpubBookmarkLocator | PdfBookmarkLocator
}

export interface BookBookmark extends BookmarkSelection {
  id: string
  mediaRevision: string
  createdDate: string
}

export interface BookBookmarkList {
  mediaRevision: string
  items: BookBookmark[]
}

export function newBookmarkId(): string {
  const bytes = crypto.getRandomValues(new Uint8Array(16))
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, value => value.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

export function bookBookmarksUrl(bookId: string): string {
  const path = `/book/${encodeURIComponent(bookId)}?view=bookmarks`
  return `${urls.base}next?redirect=${encodeURIComponent(path)}`
}

async function request(bookId: string, bookmarkId?: string, init?: RequestInit): Promise<Response> {
  const base = `${urls.origin}api/v1/books/${encodeURIComponent(bookId)}/bookmarks`
  const response = await fetch(bookmarkId ? `${base}/${encodeURIComponent(bookmarkId)}` : base, {
    credentials: 'include',
    ...init,
  })
  if (!response.ok) throw new Error(`Bookmarks request failed (${response.status})`)
  return response
}

export async function getBookBookmarks(bookId: string): Promise<BookBookmarkList> {
  return (await request(bookId)).json()
}

export async function saveBookBookmark(bookId: string, id: string, selection: BookmarkSelection, mediaRevision: string): Promise<void> {
  await request(bookId, id, {
    method: 'PUT',
    headers: {'Content-Type': 'application/json'},
    body: JSON.stringify({...selection, mediaRevision}),
  })
}

export async function deleteBookBookmark(bookId: string, id: string): Promise<void> {
  await request(bookId, id, {method: 'DELETE'})
}
