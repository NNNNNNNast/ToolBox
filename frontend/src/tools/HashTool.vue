<script setup>
import { ref } from 'vue'
import { copyText } from '../utils/clipboard'

const text = ref('')
const algorithm = ref('SHA-256')
const result = ref('')
const busy = ref(false)
const error = ref('')

async function compute() {
  busy.value = true
  error.value = ''
  result.value = ''
  try {
    const bytes = new TextEncoder().encode(text.value)
    const digest = await crypto.subtle.digest(algorithm.value, bytes)
    result.value = Array.from(new Uint8Array(digest))
      .map((b) => b.toString(16).padStart(2, '0')).join('')
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="field">
    <label for="hash-input">输入文本</label>
    <textarea id="hash-input" v-model="text" class="textarea" style="min-height: 120px"></textarea>
  </div>
  <div class="btn-row">
    <select v-model="algorithm" class="select" style="width: auto">
      <option>SHA-1</option>
      <option>SHA-256</option>
      <option>SHA-384</option>
      <option>SHA-512</option>
    </select>
    <button class="btn" :disabled="busy" @click="compute">{{ busy ? '计算中…' : '计算摘要' }}</button>
    <button v-if="result" class="btn btn-secondary" @click="copyText(result)">复制</button>
  </div>
  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <div v-else-if="result" class="result" style="margin-top: 14px">{{ result }}</div>
  <p class="hint" style="margin-top: 10px">使用浏览器 Web Crypto API 计算，SHA-1 仅用于兼容性校验，不用于安全场景。</p>
</template>
