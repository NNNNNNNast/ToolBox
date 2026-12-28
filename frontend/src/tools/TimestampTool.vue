<script setup>
import { ref } from 'vue'

const stamp = ref('')
const dateInput = ref('')
const dateResult = ref('')
const stampResult = ref('')
const error = ref('')

function toDate() {
  error.value = ''
  const value = Number(stamp.value.trim())
  if (!Number.isFinite(value)) {
    error.value = '请输入有效的数字时间戳'
    dateResult.value = ''
    return
  }
  const milliseconds = String(stamp.value.trim()).length <= 10 ? value * 1000 : value
  const date = new Date(milliseconds)
  if (Number.isNaN(date.getTime())) {
    error.value = '时间戳超出有效范围'
    dateResult.value = ''
    return
  }
  dateResult.value = date.toLocaleString('zh-CN', { hour12: false })
}

function toStamp() {
  error.value = ''
  const date = new Date(dateInput.value)
  if (Number.isNaN(date.getTime())) {
    error.value = '请选择有效日期'
    stampResult.value = ''
    return
  }
  stampResult.value = String(date.getTime())
}

function fillNow() {
  stamp.value = String(Date.now())
  toDate()
}
</script>

<template>
  <div v-if="error" class="error">{{ error }}</div>

  <h2 class="panel-title">时间戳 → 日期</h2>
  <div class="field">
    <label for="stamp-input">时间戳（10 位秒 或 13 位毫秒）</label>
    <input id="stamp-input" v-model="stamp" class="input" placeholder="1764612868" />
  </div>
  <div class="btn-row">
    <button class="btn" @click="toDate">转换</button>
    <button class="btn btn-secondary" @click="fillNow">填入当前时间</button>
  </div>
  <div class="result" style="margin-top: 14px">{{ dateResult || '—' }}</div>

  <h2 class="panel-title" style="margin-top: 24px">日期 → 时间戳</h2>
  <div class="field">
    <label for="date-input">日期时间</label>
    <input id="date-input" v-model="dateInput" class="input" type="datetime-local" />
  </div>
  <div class="btn-row"><button class="btn" @click="toStamp">转换</button></div>
  <div class="result" style="margin-top: 14px">{{ stampResult || '—' }}</div>
</template>
