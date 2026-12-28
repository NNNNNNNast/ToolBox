<script setup>
import { ref } from 'vue'
import { copyText } from '../utils/clipboard'

const file = ref(null)
const result = ref('')
const error = ref('')

function load(event) {
  const picked = event.target.files?.[0]
  if (!picked) return
  file.value = picked
  error.value = ''
  const reader = new FileReader()
  reader.onload = () => { result.value = reader.result }
  reader.onerror = () => { error.value = '读取失败'; result.value = '' }
  reader.readAsDataURL(picked)
}

function download() {
  if (!result.value) return
  const a = document.createElement('a')
  a.href = result.value
  a.download = `${file.value?.name || 'image'}.txt`
  a.click()
}
</script>

<template>
  <div class="field">
    <label>选择图片</label>
    <input type="file" accept="image/*" @change="load" />
  </div>
  <div v-if="error" class="error">{{ error }}</div>
  <template v-if="result">
    <div class="btn-row" style="margin-bottom: 12px">
      <button class="btn btn-secondary btn-sm" @click="copyText(result)">复制 Data URL</button>
      <button class="btn btn-secondary btn-sm" @click="download">下载为文本</button>
    </div>
    <div class="result">{{ result }}</div>
    <p class="hint" style="margin-top: 10px">{{ file.name }} · {{ (result.length / 1024).toFixed(1) }} KB（Base64 后）</p>
  </template>
  <p v-else class="hint">图片读取完全在浏览器本地完成，不会上传服务器。</p>
</template>
