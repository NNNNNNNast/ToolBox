<script setup>
import ToolCard from './ToolCard.vue'
import { colorOf } from '../categoryColors'

defineProps({
  tools: { type: Array, default: () => [] }
})
</script>

<template>
  <div v-if="tools.length" class="tool-grid">
    <ToolCard
      v-for="tool in tools"
      :key="tool.code"
      :tool="tool"
      :color="colorOf(tool.category)"
    />
  </div>
  <div v-else class="empty">没有找到匹配的工具</div>
</template>
