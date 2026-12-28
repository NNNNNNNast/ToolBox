<script setup>
import { computed, ref } from 'vue'
import { copyText } from '../utils/clipboard'

const text = ref('')
const result = computed(() => [...new Set(text.value.split(/\r?\n/))].join('\n'))

function copy() {
  copyText(result.value)
}
</script>

<template>
  <div class="field">
    <label for="dedupe-input">原始文本（每行一条）</label>
    <textarea id="dedupe-input" v-model="text" class="textarea" placeholder="apple&#10;banana&#10;apple"></textarea>
  </div>

  <h2 class="panel-title">去重结果（保留首次出现顺序）</h2>
  <div class="result">{{ result }}</div>
  <div class="btn-row" style="margin-top: 14px">
    <button class="btn btn-secondary" @click="copy">复制结果</button>
  </div>
</template>
