import {EpubBookmarkLocator} from '@/functions/bookmarks'
import urls from '@/functions/urls'

export function epubResourceUrl(bookId: string): string {
  return `${urls.origin}api/v1/books/${encodeURIComponent(bookId)}/resource/`
}

export function epubResourceHref(doc: Document, bookId: string): string | undefined {
  const prefix = epubResourceUrl(bookId)
  const url = doc.baseURI.split('#')[0].split('?')[0]
  if (url.startsWith(prefix)) return url.slice(prefix.length)
}

export function captureEpubSelection(doc: Document, href: string, title?: string, progression?: number) {
  const selection = doc.getSelection()
  if (!selection || selection.isCollapsed || !selection.rangeCount) return null
  const range = selection.getRangeAt(0)
  const body = doc.body
  if (!body?.contains(range.commonAncestorContainer)) return null
  const raw = range.toString()
  const quote = raw.trim()
  if (!quote) return null
  const prefix = doc.createRange()
  prefix.selectNodeContents(body)
  prefix.setEnd(range.startContainer, range.startOffset)
  const start = prefix.toString().length + raw.length - raw.trimStart().length
  const end = start + quote.length
  const text = body.textContent || ''
  const locator: EpubBookmarkLocator = {
    type: 'EPUB', href, title, progression, start, end,
    before: text.slice(Math.max(0, start - 64), start),
    after: text.slice(end, end + 64),
  }
  return {quote, locator}
}

export function restoreEpubRange(doc: Document, locator: EpubBookmarkLocator, quote: string, sameRevision: boolean): Range | null {
  const body = doc.body
  if (!body) return null
  const text = body.textContent || ''
  let start = locator.start
  if (!sameRevision || text.slice(start, locator.end) !== quote) {
    start = -1
    for (let match = text.indexOf(quote); match !== -1; match = text.indexOf(quote, match + 1)) {
      const before = text.slice(Math.max(0, match - locator.before.length), match)
      const end = match + quote.length
      if (before !== locator.before || text.slice(end, end + locator.after.length) !== locator.after) continue
      if (start !== -1) return null
      start = match
    }
    if (start === -1) return null
  }
  const end = start + quote.length
  const walker = doc.createTreeWalker(body, NodeFilter.SHOW_TEXT)
  const range = doc.createRange()
  let offset = 0
  let started = false
  while (walker.nextNode()) {
    const node = walker.currentNode
    const length = node.textContent?.length || 0
    if (!started && start < offset + length) {
      range.setStart(node, start - offset)
      started = true
    }
    if (started && end <= offset + length) {
      range.setEnd(node, end - offset)
      return range
    }
    offset += length
  }
  return null
}

export function highlightEpubRange(range: Range) {
  const element = range.startContainer.parentElement
  const doc = element?.ownerDocument
  if (!doc || !element) return
  const view = doc.defaultView
  const highlightApi = view as (Window & {Highlight?: new (...ranges: Range[]) => unknown; CSS?: {highlights?: Map<string, unknown>}}) | null
  const registry = highlightApi?.CSS?.highlights
  const Highlight = highlightApi?.Highlight
  element.scrollIntoView({block: 'center', inline: 'nearest'})
  if (Highlight && registry) {
    const name = 'komga-sentence-bookmark'
    const highlight = new Highlight(range)
    const style = doc.createElement('style')
    style.textContent = `::highlight(${name}) { background-color: #ffd65c; color: #241b00; }`
    doc.head.append(style)
    registry.set(name, highlight)
    window.setTimeout(() => {
      if (registry.get(name) === highlight) registry.delete(name)
      style.remove()
    }, 3000)
    return
  }
  const selection = doc.getSelection()
  selection?.removeAllRanges()
  selection?.addRange(range)
  window.setTimeout(() => {
    if (selection?.rangeCount && selection.getRangeAt(0) === range) selection.removeAllRanges()
  }, 3000)
}
