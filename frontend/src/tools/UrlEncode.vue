<script setup>
import { computed, ref } from 'vue'

const input = ref('')
const mode = ref('encode')

const output = computed(() => {
  try {
    return mode.value === 'encode'
      ? encodeURIComponent(input.value)
      : decodeURIComponent(input.value.trim())
  } catch (e) {
    return `解码失败：${e.message}`
  }
})
</script>

<template>
  <div class="field">
    <label for="url-input">{{ mode === 'encode' ? '原始字符串' : '编码后的字符串' }}</label>
    <textarea id="url-input" v-model="input" class="textarea" placeholder="https://example.com/a b?x=中文"></textarea>
  </div>

  <div class="btn-row">
    <button class="btn" :class="{ 'btn-secondary': mode !== 'encode' }" @click="mode = 'encode'">编码</button>
    <button class="btn" :class="{ 'btn-secondary': mode !== 'decode' }" @click="mode = 'decode'">解码</button>
  </div>

  <h2 class="panel-title" style="margin-top: 18px">转换结果</h2>
  <div class="result">{{ output }}</div>
  <p class="hint" style="margin-top: 10px">编码使用 encodeURIComponent，适用于查询参数值。</p>
</template>
