<script setup>
import { computed, ref } from 'vue'

const input = ref('')
const mode = ref('encode')

const output = computed(() => {
  try {
    if (mode.value === 'encode') {
      const bytes = new TextEncoder().encode(input.value)
      let binary = ''
      bytes.forEach((byte) => { binary += String.fromCharCode(byte) })
      return btoa(binary)
    }
    const binary = atob(input.value.trim())
    const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0))
    return new TextDecoder().decode(bytes)
  } catch (e) {
    return `转换失败：${e.message}`
  }
})
</script>

<template>
  <div class="field">
    <label for="base64-input">{{ mode === 'encode' ? '原始文本' : 'Base64 字符串' }}</label>
    <textarea id="base64-input" v-model="input" class="textarea" placeholder="输入内容…"></textarea>
  </div>

  <div class="btn-row">
    <button class="btn" :class="{ 'btn-secondary': mode !== 'encode' }" @click="mode = 'encode'">编码</button>
    <button class="btn" :class="{ 'btn-secondary': mode !== 'decode' }" @click="mode = 'decode'">解码</button>
  </div>

  <h2 class="panel-title" style="margin-top: 18px">转换结果</h2>
  <div class="result">{{ output }}</div>
</template>
