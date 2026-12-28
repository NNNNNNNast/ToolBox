<script setup>
import { computed, ref } from 'vue'

const expression = ref('0 9 * * 1-5')
const error = ref('')

const FIELDS = [
  { name: '分钟', range: '0-59' },
  { name: '小时', range: '0-23' },
  { name: '日', range: '1-31' },
  { name: '月', range: '1-12' },
  { name: '星期', range: '0-7' }
]

const parsed = computed(() => {
  error.value = ''
  const parts = expression.value.trim().split(/\s+/)
  if (parts.length !== 5) {
    error.value = '需要 5 个字段：分 时 日 月 周'
    return null
  }
  try {
    return parts.map((part, index) => explainField(part, FIELDS[index].name))
  } catch (e) {
    error.value = e.message
    return null
  }
})

function explainField(part, name) {
  if (part === '*') return `${name}：每一${name}`
  if (part === '?') return `${name}：不指定`
  const segments = []
  for (const piece of part.split(',')) {
    const stepMatch = piece.match(/^(.+)\/(\d+)$/)
    if (stepMatch) {
      const base = stepMatch[1]
      const step = Number(stepMatch[2])
      if (!step || step < 1) throw new Error('步长必须为正整数')
      if (base === '*') segments.push(`每 ${step} ${name}`)
      else segments.push(`${base} 起，每 ${step} ${name}`)
      continue
    }
    if (piece.includes('-')) {
      const [start, end] = piece.split('-')
      segments.push(`${start} 到 ${end}`)
      continue
    }
    if (!/^\d+$/.test(piece)) throw new Error(`无法解析：${piece}`)
    segments.push(piece)
  }
  return `${name}：${segments.join('、')}`
}

const summary = computed(() => {
  if (!parsed.value) return ''
  return parsed.value.join('；') + '。'
})
</script>

<template>
  <div class="field">
    <label for="cron-input">Cron 表达式（5 段）</label>
    <input id="cron-input" v-model="expression" class="input" placeholder="分 时 日 月 周，例如 0 9 * * 1-5" />
  </div>
  <div class="btn-row">
    <button v-for="item in ['*/5 * * * *', '0 9 * * 1-5', '0 0 1 * *', '30 2 * * *']" :key="item"
      class="btn btn-secondary" @click="expression = item">{{ item }}</button>
  </div>
  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <template v-else-if="parsed">
    <h2 class="panel-title" style="margin-top: 18px">逐段解释</h2>
    <div v-for="(line, index) in parsed" :key="index" class="cron-line">
      <span class="cron-index">{{ index + 1 }}</span>
      <span>{{ line }}</span>
    </div>
    <h2 class="panel-title" style="margin-top: 18px">整体含义</h2>
    <div class="result">{{ summary }}</div>
  </template>
  <p class="hint" style="margin-top: 10px">支持 5 段标准格式：分、时、日、月、周。*/n 表示步长，a-b 表示范围，逗号表示多个值。</p>
</template>
