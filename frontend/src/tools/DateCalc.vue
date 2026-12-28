<script setup>
import { computed, ref } from 'vue'

const start = ref('')
const end = ref('')
const base = ref('')
const offset = ref(0)

const diffDays = computed(() => {
  if (!start.value || !end.value) return null
  const milliseconds = new Date(end.value).getTime() - new Date(start.value).getTime()
  if (Number.isNaN(milliseconds)) return null
  return Math.round(milliseconds / 86400000)
})

const shifted = computed(() => {
  if (!base.value) return '—'
  const date = new Date(base.value)
  if (Number.isNaN(date.getTime())) return '—'
  date.setDate(date.getDate() + Number(offset.value || 0))
  return date.toLocaleDateString('zh-CN')
})
</script>

<template>
  <h2 class="panel-title">日期间隔</h2>
  <div class="field">
    <label for="date-start">开始日期</label>
    <input id="date-start" v-model="start" class="input" type="date" />
  </div>
  <div class="field">
    <label for="date-end">结束日期</label>
    <input id="date-end" v-model="end" class="input" type="date" />
  </div>
  <div class="result">相差 {{ diffDays === null ? '—' : diffDays }} 天</div>

  <h2 class="panel-title" style="margin-top: 24px">日期加减</h2>
  <div class="field">
    <label for="date-base">基准日期</label>
    <input id="date-base" v-model="base" class="input" type="date" />
  </div>
  <div class="field">
    <label for="date-offset">天数（可为负数）</label>
    <input id="date-offset" v-model.number="offset" class="input" type="number" />
  </div>
  <div class="result">结果日期：{{ shifted }}</div>
</template>
