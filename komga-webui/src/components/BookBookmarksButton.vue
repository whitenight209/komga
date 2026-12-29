<template>
  <v-btn v-if="href" icon :href="href" :aria-label="$t('sentence_bookmarks.title')" :title="$t('sentence_bookmarks.title')">
    <v-icon>mdi-bookmark-multiple-outline</v-icon>
  </v-btn>
</template>

<script lang="ts">
import Vue, {PropType} from 'vue'
import {bookBookmarksUrl} from '@/functions/bookmarks'
import type {BookDto} from '@/types/komga-books'

export default Vue.extend({
  props: {book: {type: Object as PropType<BookDto>, required: true}},
  computed: {
    href(): string | undefined {
      const media = this.book.media
      if (!this.book.deleted && (media.mediaProfile === 'PDF' || (media.mediaProfile === 'EPUB' && !media.epubDivinaCompatible))) {
        return bookBookmarksUrl(this.book.id)
      }
      return undefined
    },
  },
})
</script>
