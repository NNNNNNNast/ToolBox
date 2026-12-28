<script setup>
import { computed, ref } from 'vue'

const left = ref('')
const right = ref('')
const mode = ref('line')

const rows = computed(() => {
  const a = left.value.split('\n')
  const b = right.value.split('\n')
  if (mode.value === 'word') {
    const wa = left.value.split(/\s+/).filter(Boolean)
    const wb = right.value.split(/\s+/).filter(Boolean)
    return wa.filter((x) => !wb.includes(x)).map((x) => ({ type: 'removed', text: x }))
      .concat(wb.filter((x) => !wa.includes(x)).map((x) => ({ type: 'added', text: x })))
  }
  const n = Math.max(a.length, b.length)
  const out = []
  for (let i = 0; i < n; i++) {
    if (a[i] === b[i]) out.push({ type: 'same', text: a[i] ?? '' })
    else {
      if (a[i] !== undefined) out.push({ type: 'removed', text: a[i] })
      if (b[i] !== undefined) out.push({ type: 'added', text: b[i] })
    }
  }
  return out
})

const stats = computed(() => ({
  added: rows.value.filter((r) => r.type === 'added').length,
  removed: rows.value.filter((r) => r.type === 'removed').length
}))
</script>

<template>
  <div class="btn-row" style="margin-bottom: 6px">
    <label><input v-model="mode" type="radio" value="line" /> 按行对比</label>
    <label><input v-model="mode" type="radio" value="word" /> 按词对比</label>
  </div>
  <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
    <div class="field"><label>原始文本</label><textarea v-model="left" class="textarea" style="min-height: 180px"></textarea></div>
    <div class="field"><label>修改后</label><textarea v-model="right" class="textarea" style="min-height: 180px"></textarea></div>
  </div>
  <div v-if="left || right" class="metrics" style="margin-bottom: 14px">
    <div class="metric"><div class="metric-value" style="color: var(--success)">+{{ stats.added }}</div><div class="metric-label">新增</div></div>
    <div class="metric"><div class="metric-value" style="color: var(--danger)">-{{ stats.removed }}</div><div class="metric-label">删除</div></div>
  </div>
  <div class="result" style="padding: 0; overflow: hidden">
    <div
      v-for="(row, i) in rows"
      :key="i"
      :style="{
        padding: '3px 14px',
        background: row.type === 'added' ? 'rgba(22,163,74,.12)' : row.type === 'removed' ? 'rgba(217,45,32,.12)' : 'transparent',
        color: row.type === 'added' ? 'var(--success)' : row.type === 'removed' ? 'var(--danger)' : 'var(--text)'
      }"
    >{{ row.type === 'added' ? '+ ' : row.type === 'removed' ? '- ' : '  ' }}{{ row.text }}</div>
  </div>
</template>
