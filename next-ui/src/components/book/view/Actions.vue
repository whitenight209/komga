<template>
  <div class="d-flex flex-wrap ga-2">
    <v-btn
      v-if="readAction"
      :prepend-icon="readAction.icon"
      :text="readAction.title"
      :disabled="readAction.disabled"
      @click="readAction.onClick?.()"
    />

    <v-icon-btn
      v-for="action in prominentActions"
      :key="action.action"
      v-ktooltip:bottom="action.title"
      v-bind="action"
    />

    <v-icon-btn
      v-if="bookmarksLink"
      v-ktooltip:bottom="bookmarksTitle"
      :aria-label="bookmarksTitle"
      icon="i-mdi:bookmark-multiple-outline"
      @click="router.push(bookmarksLink)"
    />

    <v-icon-btn
      v-if="hasExtra"
      :id="id"
      v-ktooltip:bottom="$formatMessage(commonMessages.buttonMore)"
      icon="i-mdi:dots-horizontal"
      @click="bottomSheet = true"
    />
  </div>
  <BookMenuSheet
    v-model="bottomSheet"
    :book="book"
    :activator="`#${id}`"
    :exclude-actions="exclude"
  />
</template>

<script setup lang="ts">
import { useBookActions } from '@/composables/book/useBookActions'
import { createOrderCompareFn } from '@/functions/sort'
import { commonMessages } from '@/utils/i18n/common-messages'
import { ActionName } from '@/types/action/action'
import type { BookDto } from '@/generated/openapi'
import { useIntl } from 'vue-intl'
import type { RouteLocationRaw } from 'vue-router'

const props = defineProps<{
  book: BookDto
  bookmarksLink?: RouteLocationRaw
}>()

const intl = useIntl()
const router = useRouter()
const bookmarksTitle = computed(() =>
  intl.formatMessage({
    description: 'Sentence bookmarks: title',
    defaultMessage: 'Sentence bookmarks',
    id: '7ZAb/v',
  }),
)

const id = useId()
const { actions } = useBookActions(() => props.book)

const bottomSheet = ref(false)

const prominent = [
  ActionName.OpenReaderIncognito,
  ActionName.MarkRead,
  ActionName.MarkUnread,
  ActionName.EditEntity,
] as ActionName[]
const exclude = [...prominent, ActionName.OpenReader]

const readAction = computed(() => actions.value.find((it) => it.action === ActionName.OpenReader))
const prominentActions = computed(() =>
  actions.value
    .filter((it) => prominent.includes(it.action))
    .toSorted(createOrderCompareFn(prominent, (it) => it.action.toString())),
)
const hasExtra = computed(() => actions.value.some((it) => !exclude.includes(it.action)))
</script>
