<script setup>
import { ref } from 'vue'

const input = ref('')
const digest = ref('')
const error = ref('')

async function compute() {
  error.value = ''
  try {
    const bytes = new TextEncoder().encode(input.value)
    const hash = await crypto.subtle.digest('SHA-256', bytes)
    digest.value = Array.from(new Uint8Array(hash))
      .map((byte) => byte.toString(16).padStart(2, '0'))
      .join('')
  } catch (e) {
    error.value = `计算失败：${e.message}`
    digest.value = ''
  }
}
</script>

<template>
  <div class="field">
    <label for="sha-input">输入文本</label>
    <textarea id="sha-input" v-model="input" class="textarea" placeholder="输入要计算摘要的文本…"></textarea>
  </div>

  <div class="btn-row"><button class="btn" @click="compute">计算 SHA-256</button></div>

  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <template v-else>
    <h2 class="panel-title" style="margin-top: 18px">摘要结果</h2>
    <div class="result">{{ digest || '—' }}</div>
  </template>

  <p class="hint" style="margin-top: 10px">使用浏览器 Web Crypto API；非 HTTPS 环境下部分浏览器会禁用该接口。</p>
</template>
