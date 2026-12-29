<template>
  <v-container
    fluid
    class="pa-0 pa-sm-4 h-100 h-sm-auto"
  >
    <ReadingStatisticsPanel />
    <UserAuthenticationActivityTable for-me />
  </v-container>
</template>

<script lang="ts" setup>
import ReadingStatisticsPanel from '@/components/user/ReadingStatisticsPanel.vue'
</script>
