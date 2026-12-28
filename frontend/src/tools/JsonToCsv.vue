<script setup>
import { computed, ref } from 'vue'

const json = ref('')
const error = ref('')

function escapeCell(value) {
  const str = value == null ? '' : typeof value === 'object' ? JSON.stringify(value) : String(value)
  return /[",\n\r]/.test(str) ? `"${str.replace(/"/g, '""')}"` : str
}

const csv = computed(() => {
  error.value = ''
  if (!json.value.trim()) return ''
  try {
    const data = JSON.parse(json.value)
    const rows = Array.isArray(data) ? data : [data]
    if (!rows.length) return ''
    const headers = [...new Set(rows.flatMap((row) => row && typeof row === 'object' ? Object.keys(row) : []))]
    if (!headers.length) throw new Error('数组元素不是对象')
    const lines = [headers.map(escapeCell).join(',')]
    rows.forEach((row) => {
      lines.push(headers.map((key) => escapeCell(row?.[key])).join(','))
    })
    return lines.join('\n')
  } catch (e) {
    error.value = e.message
    return ''
  }
})
</script>

<template>
  <div class="field">
    <label for="j2c-input">JSON（对象数组）</label>
    <textarea id="j2c-input" v-model="json" class="textarea" placeholder='[{"name":"张三","age":18}]'></textarea>
  </div>
  <h2 class="panel-title">CSV</h2>
  <div v-if="error" class="error">{{ error }}</div>
  <div v-else class="result">{{ csv || '等待输入…' }}</div>
  <p class="hint" style="margin-top: 10px">字段自动取所有对象的键并集，含逗号或换行的值会用引号包裹。</p>
</template>
