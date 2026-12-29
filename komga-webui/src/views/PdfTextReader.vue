<template>
  <div class="pdf-reader">
    <v-toolbar dense class="pdf-toolbar">
      <v-btn icon :to="bookmarksReturnUrl ? undefined : imageReader" :href="bookmarksReturnUrl" :aria-label="$t('sentence_bookmarks.close')"><v-icon>mdi-arrow-left</v-icon></v-btn>
      <v-toolbar-title v-if="book">{{ book.metadata.title }}</v-toolbar-title>
      <v-spacer/>
      <v-btn icon :aria-label="$t('sentence_bookmarks.title')" @click="showBookmarks = true"><v-icon>mdi-bookmark-multiple-outline</v-icon></v-btn>
    </v-toolbar>
    <div class="pdf-controls" v-if="book">
      <v-btn icon :disabled="page <= 1" :aria-label="$t('sentence_bookmarks.previous')" @click="goTo(page - 1)"><v-icon>mdi-chevron-left</v-icon></v-btn>
      <span>{{ page }} / {{ pageCount }}</span>
      <v-btn icon :disabled="page >= pageCount" :aria-label="$t('sentence_bookmarks.next')" @click="goTo(page + 1)"><v-icon>mdi-chevron-right</v-icon></v-btn>
      <v-btn icon :disabled="zoom <= 1" :aria-label="$t('sentence_bookmarks.zoom_out')" @click="zoomBy(-0.25)"><v-icon>mdi-magnify-minus-outline</v-icon></v-btn>
      <v-btn icon :disabled="zoom >= 2.5" :aria-label="$t('sentence_bookmarks.zoom_in')" @click="zoomBy(0.25)"><v-icon>mdi-magnify-plus-outline</v-icon></v-btn>
      <v-btn icon :aria-label="$t('sentence_bookmarks.rotate')" @click="rotate"><v-icon>mdi-rotate-right</v-icon></v-btn>
    </div>
    <v-progress-linear v-if="loading" indeterminate/>
    <v-alert v-if="error" type="error" class="ma-4">{{ $t('sentence_bookmarks.pdf_error') }}</v-alert>
    <p v-else-if="!loading && !hasText && book" class="text-center pa-2">{{ $t('sentence_bookmarks.no_text') }}</p>
    <div ref="stage" class="pdf-stage" @keydown.left.self="goTo(page - 1)" @keydown.right.self="goTo(page + 1)">
      <div ref="sheet" class="pdf-sheet"/>
    </div>
    <reading-time-tracker v-if="viewport && !incognito && !previewPage" :key="bookId" :book-id="bookId"/>
    <sentence-bookmarks
      v-model="showBookmarks"
      :book-id="bookId"
      :selection="selection"
      :readonly="incognito"
      @open="openBookmark"
      @saved="clearSelection"
    />
    <v-snackbar v-model="missing" :timeout="5000">{{ $t('sentence_bookmarks.missing') }}</v-snackbar>
  </div>
</template>

<script lang="ts">
import Vue from 'vue'
import {getDocument, GlobalWorkerOptions, TextLayer, version as pdfjsVersion} from 'pdfjs-dist'
import type {PageViewport, PDFDocumentLoadingTask, PDFPageProxy} from 'pdfjs-dist'
import type {Location} from 'vue-router'
import SentenceBookmarks from '@/components/readers/SentenceBookmarks.vue'
import ReadingTimeTracker from '@/components/readers/ReadingTimeTracker.vue'
import {BookDto} from '@/types/komga-books'
import {BookBookmark, BookmarkSelection, bookBookmarksUrl, getBookBookmarks, PdfRectangle} from '@/functions/bookmarks'
import urls, {bookPageUrl} from '@/functions/urls'

GlobalWorkerOptions.workerSrc = new URL('pdfjs-dist/build/pdf.worker.min.mjs', import.meta.url).toString()

export default Vue.extend({
  name: 'PdfTextReader',
  components: {SentenceBookmarks, ReadingTimeTracker},
  props: {bookId: {type: String, required: true}},
  data: () => ({
    book: null as BookDto | null,
    page: 1,
    zoom: 1,
    rotation: 0,
    pageProxy: null as Pick<PDFPageProxy, 'getViewport' | 'getTextContent' | 'render' | 'rotate'> | null,
    task: null as Pick<PDFDocumentLoadingTask, 'destroy'> | null,
    viewport: null as PageViewport | null,
    textLayer: null as HTMLElement | null,
    input: null as AbortController | null,
    resizeObserver: null as ResizeObserver | null,
    width: 0,
    generation: 0,
    loading: true,
    error: false,
    hasText: false,
    missing: false,
    showBookmarks: false,
    selection: null as BookmarkSelection | null,
    previewPage: false,
    highlight: [] as PdfRectangle[],
    highlightTimeout: 0,
  }),
  computed: {
    incognito(): boolean { return this.$route.query.incognito === 'true' },
    pageCount(): number { return this.book?.media.pagesCount || 0 },
    bookmarksReturnUrl(): string | undefined {
      return typeof this.$route.query.bookmark === 'string' ? bookBookmarksUrl(this.bookId) : undefined
    },
    imageReader(): Location {
      return {name: 'read-book', params: {bookId: this.bookId}, query: {page: String(this.previewPage ? this.book?.readProgress?.page || 1 : this.page), incognito: String(this.incognito)}}
    },
  },
  async mounted() {
    document.addEventListener('selectionchange', this.captureSelection)
    this.resizeObserver = new ResizeObserver(entries => {
      const width = Math.floor(entries[0].contentRect.width)
      if (width > 0 && width !== this.width) {
        this.width = width
        if (this.pageProxy) void this.renderPage()
      }
    })
    this.resizeObserver.observe(this.$refs.stage as Element)
    try {
      const book = await this.$komgaBooks.getBook(this.bookId)
      this.book = book
      if (book.media.mediaProfile.toUpperCase() !== 'PDF' || !this.pageCount) throw new Error('PDF is unavailable')
      const requested = Number(this.$route.query.page)
      this.page = Number.isInteger(requested) && requested >= 1 && requested <= this.pageCount ? requested : book.readProgress?.page || 1
      const bookmarkId = this.$route.query.bookmark
      if (typeof bookmarkId === 'string') {
        const result = await getBookBookmarks(this.bookId)
        const bookmark = result.items.find(item => item.id === bookmarkId)
        if (bookmark) { await this.openBookmark(bookmark, result.mediaRevision); return }
        this.missing = true
      }
      await this.loadPage()
    } catch (_) {
      this.loading = false
      this.error = true
    }
  },
  beforeDestroy() {
    this.generation++
    this.resizeObserver?.disconnect()
    document.removeEventListener('selectionchange', this.captureSelection)
    window.clearTimeout(this.highlightTimeout)
    this.input?.abort()
    void this.task?.destroy()
  },
  methods: {
    async goTo(page: number) {
      if (page < 1 || page > this.pageCount || page === this.page) return
      this.page = page
      this.previewPage = false
      this.highlight = []
      if (!this.incognito) void this.$komgaBooks.updateReadProgress(this.bookId, {page}).catch(() => {})
      await this.loadPage()
    },
    async loadPage(): Promise<boolean> {
      const generation = ++this.generation
      this.loading = true
      this.error = false
      this.selection = null
      this.pageProxy = null
      this.textLayer = null
      this.viewport = null
      this.input?.abort()
      const previous = this.task
      this.task = null
      const input = new AbortController()
      this.input = input
      const sheet = this.$refs.sheet as HTMLElement
      sheet.replaceChildren()
      try {
        await previous?.destroy()
        const response = await fetch(`${bookPageUrl(this.bookId, this.page)}/raw`, {credentials: 'include', signal: input.signal})
        if (!response.ok) throw new Error(`PDF page request failed (${response.status})`)
        const data = await response.arrayBuffer()
        if (generation !== this.generation) return false
        const task = getDocument({
          data,
          cMapUrl: `${urls.base}js/pdfjs/${pdfjsVersion}/cmaps/`,
          standardFontDataUrl: `${urls.base}js/pdfjs/${pdfjsVersion}/standard_fonts/`,
          wasmUrl: `${urls.base}js/pdfjs/${pdfjsVersion}/wasm/`,
        })
        this.task = task
        const pdf = await task.promise
        const page = await pdf.getPage(1)
        if (generation !== this.generation) return false
        this.pageProxy = page
        return await this.renderPage()
      } catch (_) {
        if (generation === this.generation) { this.error = true; this.loading = false }
        return false
      }
    },
    async renderPage(): Promise<boolean> {
      const page = this.pageProxy
      if (!page) return false
      const generation = ++this.generation
      this.selection = null
      this.loading = true
      try {
        const rotation = (page.rotate + this.rotation) % 360
        const intrinsic = page.getViewport({scale: 1, rotation})
        const fit = Math.min(1.5, (this.width || 800) / intrinsic.width)
        const viewport = page.getViewport({scale: fit * this.zoom, rotation})
        const canvas = document.createElement('canvas')
        const pixelRatio = Math.min(window.devicePixelRatio || 1, Math.sqrt(16000000 / (viewport.width * viewport.height)))
        canvas.width = Math.max(1, Math.floor(viewport.width * pixelRatio))
        canvas.height = Math.max(1, Math.floor(viewport.height * pixelRatio))
        canvas.style.width = `${viewport.width}px`
        canvas.style.height = `${viewport.height}px`
        const container = document.createElement('div')
        container.className = 'textLayer'
        container.style.setProperty('--total-scale-factor', String(viewport.scale * viewport.userUnit))
        const content = await page.getTextContent()
        if (generation !== this.generation) return false
        const layer = new TextLayer({textContentSource: content, container, viewport})
        await Promise.all([page.render({canvas, viewport, transform: [pixelRatio, 0, 0, pixelRatio, 0, 0]}).promise, layer.render()])
        if (generation !== this.generation) return false
        const sheet = this.$refs.sheet as HTMLElement
        sheet.replaceChildren(canvas, container)
        sheet.style.width = `${viewport.width}px`
        sheet.style.height = `${viewport.height}px`
        this.viewport = viewport
        this.textLayer = container
        this.hasText = layer.textContentItemsStr.some(text => text.trim().length > 0)
        this.paintHighlight()
        return true
      } catch (_) {
        if (generation === this.generation) this.error = true
        return false
      } finally {
        if (generation === this.generation) this.loading = false
      }
    },
    captureSelection() {
      if (this.incognito || this.loading || !this.textLayer || !this.viewport) return
      const selection = document.getSelection()
      const range = selection?.rangeCount ? selection.getRangeAt(0) : null
      const quote = selection?.toString().trim()
      if (!range || !quote || !this.textLayer.contains(range.commonAncestorContainer)) {
        this.selection = null
        return
      }
      const rectangles = this.rangeRectangles(range)
      this.selection = rectangles.length ? {quote, locator: {type: 'PDF', page: this.page, rectangles}} : null
    },
    rangeRectangles(range: Range): PdfRectangle[] {
      const viewport = this.viewport!
      const bounds = (this.$refs.sheet as HTMLElement).getBoundingClientRect()
      return Array.from(range.getClientRects()).filter(rect => rect.width > 0 && rect.height > 0).map(rect => {
        const [x1, y1] = viewport.convertToPdfPoint(rect.left - bounds.left, rect.top - bounds.top)
        const [x2, y2] = viewport.convertToPdfPoint(rect.right - bounds.left, rect.bottom - bounds.top)
        return {left: Math.min(x1, x2), right: Math.max(x1, x2), bottom: Math.min(y1, y2), top: Math.max(y1, y2)}
      })
    },
    clearSelection(selection: BookmarkSelection) {
      if (this.selection !== selection) return
      this.selection = null
      document.getSelection()?.removeAllRanges()
    },
    async openBookmark(item: BookBookmark, revision: string) {
      const locator = item.locator
      if (locator.type !== 'PDF' || locator.page < 1 || locator.page > this.pageCount) { this.missing = true; return }
      this.previewPage = true
      this.highlight = []
      if (locator.page !== this.page || !this.textLayer || this.loading) {
        this.page = locator.page
        if (!await this.loadPage()) return
      }
      this.highlight = item.mediaRevision === revision ? locator.rectangles : this.findQuote(item.quote)
      if (!this.highlight.length) { this.missing = true; return }
      this.paintHighlight(true)
      window.clearTimeout(this.highlightTimeout)
      this.highlightTimeout = window.setTimeout(() => { this.highlight = []; this.paintHighlight() }, 3000)
    },
    findQuote(quote: string): PdfRectangle[] {
      const layer = this.textLayer!
      const text = layer.textContent || ''
      const needle = quote.replace(/\s+/g, ' ').trim()
      // Text layer line breaks may be represented by a BR rather than a text node.
      const start = text.indexOf(needle)
      if (start < 0 || start !== text.lastIndexOf(needle)) return []
      const range = document.createRange()
      const walker = document.createTreeWalker(layer, NodeFilter.SHOW_TEXT)
      let offset = 0
      let started = false
      while (walker.nextNode()) {
        const node = walker.currentNode
        const length = node.textContent?.length || 0
        if (!started && start < offset + length) { range.setStart(node, start - offset); started = true }
        if (started && start + needle.length <= offset + length) {
          range.setEnd(node, start + needle.length - offset)
          return this.rangeRectangles(range)
        }
        offset += length
      }
      return []
    },
    paintHighlight(scroll = false) {
      const sheet = this.$refs.sheet as HTMLElement
      sheet.querySelectorAll('.pdf-bookmark-highlight').forEach(mark => mark.remove())
      const viewport = this.viewport
      if (!viewport) return
      for (const rect of this.highlight) {
        const [x1, y1, x2, y2] = viewport.convertToViewportRectangle([rect.left, rect.bottom, rect.right, rect.top])
        const mark = document.createElement('span')
        mark.className = 'pdf-bookmark-highlight'
        mark.style.cssText = `left:${Math.min(x1, x2)}px;top:${Math.min(y1, y2)}px;width:${Math.abs(x2 - x1)}px;height:${Math.abs(y2 - y1)}px`
        sheet.append(mark)
      }
      if (scroll) sheet.querySelector('.pdf-bookmark-highlight')?.scrollIntoView({block: 'center', inline: 'nearest'})
    },
    zoomBy(delta: number) { this.zoom += delta; void this.renderPage() },
    rotate() { this.rotation = (this.rotation + 90) % 360; void this.renderPage() },
  },
})
</script>

<style src="pdfjs-dist/web/pdf_viewer.css"/>
<style>
.pdf-reader .pdf-toolbar { position: sticky; top: 0; z-index: 2; }
.pdf-reader .pdf-controls { display: flex; align-items: center; justify-content: center; flex-wrap: wrap; }
.pdf-reader .pdf-stage { overflow: auto; }
.pdf-reader .pdf-sheet { --scale-round-x: 1px; --scale-round-y: 1px; position: relative; margin-inline: auto; }
.pdf-reader .pdf-bookmark-highlight { position: absolute; z-index: 1; background: #ffcd48; opacity: .55; pointer-events: none; }
</style>
