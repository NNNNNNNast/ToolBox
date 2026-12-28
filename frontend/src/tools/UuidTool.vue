<script setup>
import { ref } from 'vue'

const count = ref(5)
const values = ref([])

function generate() {
  const n = Math.min(100, Math.max(1, Number(count.value) || 1))
  values.value = Array.from({ length: n }, () =>
    crypto.randomUUID ? crypto.randomUUID() :
      'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
        const r = Math.random() * 16 | 0
        return (c === 'x' ? r : (r & 0x3 | 0x8)).toString(16)
      })
  )
}
</script>

<template>
  <div class="btn-row">
    <div class="field" style="flex: 0 0 140px; margin: 0">
      <label for="uuid-count">生成数量</label>
      <input id="uuid-count" v-model.number="count" class="input" type="number" min="1" max="100" />
    </div>
    <button class="btn" @click="generate">生成 UUID</button>
    <button v-if="values.length" class="btn btn-secondary" @click="values = []">清空</button>
  </div>
  <div v-if="values.length" class="result" style="margin-top: 16px">{{ values.join('\n') }}</div>
  <p v-else class="hint" style="margin-top: 16px">基于浏览器加密模块生成标准 UUID v4，不上传服务器。</p>
</template>
