<template>
  <section class="pa-4">
    <h2 class="text-h6 mb-3">
      {{
        $formatMessage({
          description: 'Reading statistics label for reading statistics',
          defaultMessage: 'Reading statistics',
          id: 'h6X6Ic',
        })
      }}
    </h2>
    <v-progress-linear
      v-if="isPending"
      indeterminate
    />
    <EmptyStateNetworkError v-else-if="error" />
    <template v-else-if="data">
      <v-table
        v-if="data.statistics.length"
        density="compact"
      >
        <thead>
          <tr>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for device',
                  defaultMessage: 'Device',
                  id: 'skaQSo',
                })
              }}
            </th>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for times opened',
                  defaultMessage: 'Times opened',
                  id: '8R2Kgy',
                })
              }}
            </th>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for reading minutes',
                  defaultMessage: 'Reading minutes',
                  id: '/S9b2m',
                })
              }}
            </th>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for first opened',
                  defaultMessage: 'First opened',
                  id: 'IWTIOP',
                })
              }}
            </th>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for last opened',
                  defaultMessage: 'Last opened',
                  id: 'wUtu1p',
                })
              }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="row in data.statistics"
            :key="row.deviceId ?? 'total'"
          >
            <td :title="row.userAgent ?? undefined">
              {{
                row.deviceId?.slice(0, 8) ??
                $formatMessage({
                  description: 'Reading statistics label for all devices',
                  defaultMessage: 'All devices',
                  id: '0LnyKe',
                })
              }}
            </td>
            <td>{{ intl.formatNumber(row.openCount) }}</td>
            <td>{{ intl.formatNumber(row.readingMinutes) }}</td>
            <td>{{ formatDate(row.firstOpened) }}</td>
            <td>{{ formatDate(row.lastOpened) }}</td>
          </tr>
        </tbody>
      </v-table>
      <h3 class="text-subtitle-1 mt-4 mb-2">
        {{
          $formatMessage({
            description: 'Reading statistics label for reading history',
            defaultMessage: 'Reading history',
            id: 'UwxdI8',
          })
        }}
      </h3>
      <v-table
        v-if="data.history.length"
        density="compact"
      >
        <thead>
          <tr>
            <th v-if="!bookId">
              {{
                $formatMessage({
                  description: 'Reading statistics label for book',
                  defaultMessage: 'Book',
                  id: 'lC4Gem',
                })
              }}
            </th>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for opened at',
                  defaultMessage: 'Opened at',
                  id: '27cgmF',
                })
              }}
            </th>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for device',
                  defaultMessage: 'Device',
                  id: 'skaQSo',
                })
              }}
            </th>
            <th>
              {{
                $formatMessage({
                  description: 'Reading statistics label for reading minutes',
                  defaultMessage: 'Reading minutes',
                  id: '/S9b2m',
                })
              }}
            </th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="entry in data.history.slice(0, pageSize)"
            :key="entry.sessionId"
          >
            <td v-if="!bookId">{{ entry.bookTitle }}</td>
            <td>{{ formatDate(entry.openedAt) }}</td>
            <td :title="entry.userAgent">{{ entry.deviceId.slice(0, 8) }}</td>
            <td>{{ intl.formatNumber(entry.readingMinutes) }}</td>
          </tr>
        </tbody>
      </v-table>
      <p v-else>
        {{
          $formatMessage({
            description: 'Reading statistics label for no reading history yet',
            defaultMessage: 'No reading history yet.',
            id: '35VBOD',
          })
        }}
      </p>
      <div
        v-if="page > 0 || data.history.length > pageSize"
        class="d-flex ga-2 mt-3"
      >
        <v-btn
          variant="text"
          :disabled="page === 0"
          @click="page--"
        >
          {{
            $formatMessage({
              description: 'Reading statistics label for previous',
              defaultMessage: 'Previous',
              id: 'y1lMIz',
            })
          }}
        </v-btn>
        <v-btn
          variant="text"
          :disabled="data.history.length <= pageSize"
          @click="page++"
        >
          {{
            $formatMessage({
              description: 'Reading statistics label for next',
              defaultMessage: 'Next',
              id: 'ShXoOA',
            })
          }}
        </v-btn>
      </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import { useQuery } from '@pinia/colada'
import { useIntl } from 'vue-intl'
import { readingStatisticsQuery } from '@/colada/reading-statistics'
import { useCurrentUser } from '@/colada/users'
import EmptyStateNetworkError from '@/components/EmptyStateNetworkError.vue'

const props = defineProps<{ bookId?: string }>()
const intl = useIntl()
const { data: currentUser } = useCurrentUser()
const page = ref(0)
const pageSize = 25

watch(
  () => props.bookId,
  () => {
    page.value = 0
  },
)

const { data, error, isPending } = useQuery(() =>
  readingStatisticsQuery(currentUser.value?.id, props.bookId, page.value),
)

function formatDate(value: string) {
  return intl.formatDate(new Date(value), { dateStyle: 'short', timeStyle: 'short' })
}
</script>
