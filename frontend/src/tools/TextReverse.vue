<script setup>
import { computed, ref } from 'vue'

const text = ref('')
const mode = ref('char')

const result = computed(() => {
  const lines = text.value.split('\n')
  if (mode.value === 'line') return lines.reverse().join('\n')
  if (mode.value === 'word') return lines.map((line) => line.split(/(\s+)/).reverse().join('')).join('\n')
  return text.value.split('').reverse().join('')
})
</script>

<template>
  <div class="field">
    <label for="rev-input">输入文本</label>
    <textarea id="rev-input" v-model="text" class="textarea" placeholder="在此粘贴或输入文本…"></textarea>
  </div>
  <div class="btn-row" style="margin-bottom: 14px">
    <label><input v-model="mode" type="radio" value="char" /> 按字符</label>
    <label><input v-model="mode" type="radio" value="word" /> 按单词</label>
    <label><input v-model="mode" type="radio" value="line" /> 按行</label>
  </div>
  <h2 class="panel-title">结果</h2>
  <div class="result">{{ result }}</div>
</template>
