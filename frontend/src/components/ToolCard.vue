<script setup>
defineProps({
  tool: { type: Object, required: true },
  color: { type: String, default: '#2563eb' }
})
</script>

<template>
  <RouterLink :to="tool.route" class="tool-card" :style="{ '--cat-color': color }">
    <span class="tool-icon">{{ tool.icon }}</span>
    <div class="tool-body">
      <div class="tool-name">{{ tool.name }}</div>
      <div class="tool-desc">{{ tool.description }}</div>
      <div v-if="tool.tags" class="tool-tags">{{ tool.tags }}</div>
    </div>
    <span v-if="tool.useCount" class="tool-use">{{ tool.useCount }} 次</span>
  </RouterLink>
</template>
