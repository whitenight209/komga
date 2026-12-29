<template>
  <div>
    <div v-if="selection && !readonly" class="bookmark-selection">
      <v-btn color="primary" :loading="saving" @mousedown.prevent @click="save">
        {{ $t('sentence_bookmarks.add') }}
      </v-btn>
    </div>
    <v-navigation-drawer :value="value" @input="$emit('input', $event)" right fixed temporary class="bookmark-drawer">
      <v-toolbar flat dense>
        <v-toolbar-title>{{ $t('sentence_bookmarks.title') }}</v-toolbar-title>
        <v-spacer/>
        <v-btn icon :aria-label="$t('sentence_bookmarks.close')" @click="$emit('input', false)"><v-icon>mdi-close</v-icon></v-btn>
      </v-toolbar>
      <v-progress-linear v-if="loading" indeterminate />
      <p v-else-if="!items.length" class="mx-4">{{ $t('sentence_bookmarks.empty') }}</p>
      <ul v-else class="bookmark-list">
        <li v-for="item in items" :key="item.id">
          <button class="bookmark-entry" @click="open(item)">
            <span>{{ item.quote }}</span>
            <small v-if="item.locator.type === 'PDF'">{{ $t('sentence_bookmarks.page', {page: item.locator.page}) }}</small>
            <small v-else-if="item.locator.title && item.locator.title !== item.locator.href">{{ item.locator.title }}</small>
          </button>
          <v-btn v-if="!readonly" icon :disabled="busy" :aria-label="$t('sentence_bookmarks.remove')" @click="remove(item.id)">
            <v-icon>mdi-delete-outline</v-icon>
          </v-btn>
        </li>
      </ul>
    </v-navigation-drawer>
    <v-snackbar v-model="feedbackVisible" :timeout="4000">{{ feedback }}</v-snackbar>
  </div>
</template>

<script lang="ts">
import Vue, {PropType} from 'vue'
import {BookBookmark, BookmarkSelection, deleteBookBookmark, getBookBookmarks, newBookmarkId, saveBookBookmark} from '@/functions/bookmarks'

export default Vue.extend({
  props: {
    value: Boolean,
    bookId: {type: String, required: true},
    selection: {type: Object as PropType<BookmarkSelection | null>, default: null},
    readonly: Boolean,
  },
  data: () => ({
    items: [] as BookBookmark[],
    revision: '',
    loading: false,
    saving: false,
    busy: false,
    draft: null as BookmarkSelection | null,
    draftId: '',
    feedback: '',
    feedbackVisible: false,
  }),
  watch: {
    value(open: boolean) {
      if (open) this.load().catch(() => this.notify('error'))
    },
  },
  mounted() {
    this.load().catch(() => this.notify('error'))
  },
  methods: {
    notify(key: string) {
      this.feedback = String(this.$t(`sentence_bookmarks.${key}`))
      this.feedbackVisible = true
    },
    async load() {
      this.loading = true
      try {
        const result = await getBookBookmarks(this.bookId)
        this.items = result.items
        this.revision = result.mediaRevision
      } finally {
        this.loading = false
      }
    },
    async save() {
      if (this.readonly || !this.selection || this.saving) return
      this.saving = true
      const selection = this.selection
      try {
        if (selection !== this.draft) {
          this.draft = selection
          this.draftId = newBookmarkId()
        }
        if (!this.revision) await this.load()
        await saveBookBookmark(this.bookId, this.draftId, selection, this.revision)
        this.$emit('saved', selection)
        this.notify('saved')
        await this.load()
      } catch (_) {
        this.notify('error')
      } finally {
        this.saving = false
      }
    },
    open(item: BookBookmark) {
      this.$emit('input', false)
      this.$emit('open', item, this.revision)
    },
    async remove(id: string) {
      this.busy = true
      try {
        await deleteBookBookmark(this.bookId, id)
        this.items = this.items.filter(item => item.id !== id)
        this.notify('removed')
      } catch (_) {
        this.notify('error')
      } finally {
        this.busy = false
      }
    },
  },
})
</script>

<style scoped>
.bookmark-selection { position: fixed; z-index: 15; bottom: 72px; inset-inline-end: 16px; }
.bookmark-drawer { z-index: 16; width: min(420px, 100vw) !important; }
.bookmark-list { list-style: none; padding: 0; }
.bookmark-list li { display: flex; align-items: start; gap: 4px; padding: 12px; border-bottom: 1px solid rgba(128, 128, 128, .25); }
.bookmark-entry { flex: 1; min-width: 0; text-align: start; white-space: pre-wrap; overflow-wrap: anywhere; }
.bookmark-entry small { display: block; margin-top: 4px; opacity: .8; }
@media (max-width: 599px) {
  .bookmark-drawer { top: auto !important; bottom: 0; width: 100vw !important; height: min(65vh, 560px) !important; }
}
</style>
