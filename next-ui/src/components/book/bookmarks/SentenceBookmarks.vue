<template>
  <section :aria-label="title">
    <h1 class="text-headline-small mb-1">{{ title }}</h1>
    <p class="text-body-medium mb-4">{{ bookTitle }}</p>
    <v-progress-linear
      v-if="loading"
      indeterminate
    />
    <v-alert
      v-if="error"
      type="error"
      class="mb-4"
    >
      {{
        $formatMessage({
          description: 'Sentence bookmarks: request failed',
          defaultMessage: 'Could not update sentence bookmarks. Try again.',
          id: 'w/KO7V',
        })
      }}
      <v-btn
        variant="text"
        @click="load()"
      >
        {{
          $formatMessage({
            description: 'Sentence bookmarks: retry request',
            defaultMessage: 'Retry',
            id: 'UgzWjm',
          })
        }}
      </v-btn>
    </v-alert>
    <p v-if="!loading && !error && !items.length">
      {{
        $formatMessage({
          description: 'Sentence bookmarks: empty book list',
          defaultMessage: 'No saved sentences yet.',
          id: '13WBcB',
        })
      }}
    </p>
    <ol
      v-if="items.length"
      class="bookmarks"
    >
      <li
        v-for="item in items"
        :key="item.id"
        class="py-4"
      >
        <blockquote class="text-body-large">{{ item.quote }}</blockquote>
        <div class="d-flex align-center flex-wrap ga-2 mt-2">
          <span class="text-body-small me-auto">
            {{
              item.locator.type === 'PDF'
                ? $formatMessage(
                    {
                      description: 'Sentence bookmarks: PDF page',
                      defaultMessage: 'Page {page}',
                      id: 'SwSjjT',
                    },
                    { page: item.locator.page },
                  )
                : item.locator.title === item.locator.href
                  ? ''
                  : item.locator.title
            }}
          </span>
          <v-btn
            v-if="canRead"
            :href="sourceUrl(item)"
            variant="text"
            color="primary"
          >
            {{
              $formatMessage({
                description: 'Sentence bookmarks: open source in reader',
                defaultMessage: 'Open original',
                id: 'pDTORJ',
              })
            }}
          </v-btn>
          <v-btn
            icon="i-mdi:delete-outline"
            :aria-label="removeLabel"
            :disabled="deleting"
            variant="text"
            size="small"
            @click="remove(item.id)"
          />
        </div>
      </li>
    </ol>
  </section>
</template>

<script setup lang="ts">
import { ApiBaseUrl } from '@/api/base'
import { bookReaderUrl } from '@/api/links'
import { computed, ref, watch } from 'vue'
import { useIntl } from 'vue-intl'

interface Bookmark {
  id: string
  quote: string
  locator: { type: 'EPUB'; href: string; title?: string } | { type: 'PDF'; page: number }
}

const props = defineProps<{ bookId: string; bookTitle: string; canRead: boolean }>()
const intl = useIntl()
const title = computed(() =>
  intl.formatMessage({
    description: 'Sentence bookmarks: title',
    defaultMessage: 'Sentence bookmarks',
    id: '7ZAb/v',
  }),
)
const removeLabel = computed(() =>
  intl.formatMessage({
    description: 'Sentence bookmarks: delete entry',
    defaultMessage: 'Delete bookmark',
    id: 'WaIb06',
  }),
)
const items = ref<Bookmark[]>([])
const loading = ref(false)
const error = ref(false)
const deleting = ref(false)
const endpoint = computed(
  () => `${ApiBaseUrl.noSlash}/api/v1/books/${encodeURIComponent(props.bookId)}/bookmarks`,
)
let requestSequence = 0

async function load() {
  const sequence = ++requestSequence
  loading.value = true
  error.value = false
  try {
    const response = await fetch(endpoint.value, { credentials: 'include' })
    if (!response.ok) throw new Error(`Bookmark list failed (${response.status})`)
    const list = (await response.json()) as { items: Bookmark[] }
    if (sequence === requestSequence) items.value = list.items
  } catch {
    if (sequence === requestSequence) error.value = true
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

async function remove(id: string) {
  if (deleting.value) return
  const bookId = props.bookId
  deleting.value = true
  error.value = false
  try {
    const response = await fetch(`${endpoint.value}/${encodeURIComponent(id)}`, {
      method: 'DELETE',
      credentials: 'include',
    })
    if (!response.ok) throw new Error(`Bookmark deletion failed (${response.status})`)
    if (props.bookId === bookId) await load()
  } catch {
    if (props.bookId === bookId) error.value = true
  } finally {
    deleting.value = false
  }
}

function sourceUrl(item: Bookmark) {
  return bookReaderUrl(props.bookId, item.locator.type === 'EPUB', false, undefined, item.id)
}

watch(
  () => props.bookId,
  () => {
    items.value = []
    void load()
  },
  { immediate: true },
)
</script>

<style scoped>
.bookmarks {
  list-style: none;
  padding: 0;
}

.bookmarks li {
  border-top: 1px solid rgba(var(--v-border-color), var(--v-border-opacity));
}

.bookmarks blockquote {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}
</style>
