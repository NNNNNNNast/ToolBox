<script setup>
import { ref } from 'vue'
import { copyText } from '../utils/clipboard'

const input = ref('')
const output = ref('')

function upper() { output.value = input.value.toUpperCase() }
function lower() { output.value = input.value.toLowerCase() }
function title() { output.value = input.value.replace(/\b\w/g, (char) => char.toUpperCase()) }
function camel() {
  output.value = input.value
    .replace(/[-_\s]+(.)?/g, (_, char) => (char ? char.toUpperCase() : ''))
    .replace(/^[A-Z]/, (char) => char.toLowerCase())
}
function snake() {
  output.value = input.value
    .replace(/([a-z0-9])([A-Z])/g, '$1_$2')
    .replace(/[-\s]+/g, '_')
    .toLowerCase()
}
function copy() {
  copyText(output.value)
}
</script>

<template>
  <div class="field">
    <label for="case-input">输入文本</label>
    <textarea id="case-input" v-model="input" class="textarea" placeholder="hello world 或 userName"></textarea>
  </div>

  <div class="btn-row">
    <button class="btn" @click="upper">全大写</button>
    <button class="btn" @click="lower">全小写</button>
    <button class="btn" @click="title">首字母大写</button>
    <button class="btn" @click="camel">转驼峰</button>
    <button class="btn" @click="snake">转下划线</button>
  </div>

  <h2 class="panel-title" style="margin-top: 18px">转换结果</h2>
  <div class="result">{{ output || '—' }}</div>
  <div class="btn-row" style="margin-top: 14px">
    <button class="btn btn-secondary" @click="copy">复制结果</button>
  </div>
</template>
