<script lang="ts">
import Vue from 'vue'
import {trackReadingTime} from '@/functions/reading-time'

export default Vue.extend({
  props: {bookId: {type: String, required: true}},
  data: () => ({stopReadingTimer: null as (() => void) | null}),
  mounted() {
    this.stopReadingTimer = trackReadingTime(this.bookId, this.$el.parentElement)
  },
  beforeDestroy() {
    this.stopReadingTimer?.()
  },
  render(createElement) {
    return createElement()
  },
})
</script>
