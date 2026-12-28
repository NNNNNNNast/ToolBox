<script setup>
import { computed, ref } from 'vue'

const text = ref('')
const mode = ref('encode')

const NAMED = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }
const REVERSE = Object.fromEntries(Object.entries(NAMED).map(([k, v]) => [v, k]))

const result = computed(() => {
  if (mode.value === 'encode') {
    return text.value.replace(/[&<>"']/g, (c) => NAMED[c])
  }
  return text.value
    .replace(/&(amp|lt|gt|quot|#39|#x27|#x2F|#47);/gi, (m, code) => {
      const normalized = code.toLowerCase().replace('#x27', '#39').replace('#x2f', '#47')
      const key = `&${normalized};`
      return REVERSE[key] || (normalized === '#47' ? '/' : m)
    })
    .replace(/&#(\d+);/g, (_, code) => String.fromCharCode(Number(code)))
    .replace(/&#x([0-9a-f]+);/gi, (_, code) => String.fromCharCode(parseInt(code, 16)))
})
</script>

<template>
  <div class="field">
    <label for="he-input">输入文本</label>
    <textarea id="he-input" v-model="text" class="textarea"></textarea>
  </div>
  <div class="btn-row" style="margin-bottom: 14px">
    <label><input v-model="mode" type="radio" value="encode" /> 转义为实体</label>
    <label><input v-model="mode" type="radio" value="decode" /> 还原实体</label>
  </div>
  <h2 class="panel-title">结果</h2>
  <div class="result">{{ result }}</div>
</template>
