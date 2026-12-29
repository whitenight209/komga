<template>
  <div v-if="duration" class="text-caption text-center mt-1">
    {{ $t('browse_book.total_reading_time', {duration}) }}
  </div>
</template>

<script lang="ts">
import Vue from 'vue'
import urls from '@/functions/urls'

export default Vue.extend({
  props: {bookId: {type: String, required: true}},
  data: () => ({seconds: null as number | null}),
  computed: {
    duration(): string {
      if (this.seconds === null) return ''
      const minutes = Math.floor(this.seconds / 60)
      const hours = Math.floor(minutes / 60)
      const unit = (value: number, name: string) =>
        new Intl.NumberFormat(this.$i18n.locale, {style: 'unit', unit: name, unitDisplay: 'short'}).format(value)
      if (hours) return new Intl.ListFormat(this.$i18n.locale, {type: 'unit'}).format([unit(hours, 'hour'), unit(minutes % 60, 'minute')])
      if (minutes) return unit(minutes, 'minute')
      return unit(this.seconds, 'second')
    },
  },
  watch: {
    bookId: {
      handler() {
        this.seconds = null
        void this.loadReadingTime()
      },
      immediate: true,
    },
  },
  mounted() {
    window.addEventListener('focus', this.loadReadingTime)
  },
  beforeDestroy() {
    window.removeEventListener('focus', this.loadReadingTime)
  },
  methods: {
    async loadReadingTime() {
      const bookId = this.bookId
      try {
        const response = await fetch(`${urls.origin}api/v1/books/${encodeURIComponent(bookId)}/reading-time`, {credentials: 'include'})
        if (!response.ok) return
        const data = await response.json()
        if (this.bookId === bookId) this.seconds = data.seconds
      } catch (_) {
        // A temporary network failure leaves the last confirmed total visible.
      }
    },
  },
})
</script>
