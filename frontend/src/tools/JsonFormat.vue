<script setup>
import { ref } from 'vue'

const input = ref('')
const output = ref('')
const error = ref('')

function format() {
  try {
    output.value = JSON.stringify(JSON.parse(input.value), null, 2)
    error.value = ''
  } catch (e) {
    output.value = ''
    error.value = `JSON 无效：${e.message}`
  }
}

function minify() {
  try {
    output.value = JSON.stringify(JSON.parse(input.value))
    error.value = ''
  } catch (e) {
    output.value = ''
    error.value = `JSON 无效：${e.message}`
  }
}
</script>

<template>
  <div class="field">
    <label for="json-input">JSON 文本</label>
    <textarea id="json-input" v-model="input" class="textarea" placeholder='{"name":"toolbox","count":15}'></textarea>
  </div>

  <div class="btn-row">
    <button class="btn" @click="format">格式化</button>
    <button class="btn btn-secondary" @click="minify">压缩为一行</button>
  </div>

  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <template v-else>
    <h2 class="panel-title" style="margin-top: 18px">结果</h2>
    <div class="result">{{ output || '—' }}</div>
  </template>
</template>
