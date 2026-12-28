<script setup>
import { computed, ref } from 'vue'

const text = ref('')
const keyword = ref('')
const mode = ref('contains')
const caseSensitive = ref(false)

const result = computed(() => {
  const lines = text.value.split('\n')
  const kw = keyword.value
  if (!kw) return lines.join('\n')
  const compare = (line) => caseSensitive.value ? line : line.toLowerCase()
  const needle = caseSensitive.value ? kw : kw.toLowerCase()
  return lines.filter((line) => {
    const hit = mode.value === 'regex'
      ? (() => { try { return new RegExp(keyword.value, caseSensitive.value ? '' : 'i').test(line) } catch { return false } })()
      : compare(line).includes(needle)
    return mode.value === 'exclude' ? !hit : hit
  }).join('\n')
})

const kept = computed(() => keyword.value ? result.value.split('\n').filter((l) => l).length : 0)
</script>

<template>
  <div class="field">
    <label for="lf-input">输入文本（每行一条）</label>
    <textarea id="lf-input" v-model="text" class="textarea"></textarea>
  </div>
  <div class="field">
    <label for="lf-keyword">关键词 / 正则</label>
    <input id="lf-keyword" v-model="keyword" class="input" />
  </div>
  <div class="btn-row" style="margin-bottom: 14px">
    <label><input v-model="mode" type="radio" value="contains" /> 保留包含</label>
    <label><input v-model="mode" type="radio" value="exclude" /> 排除包含</label>
    <label><input v-model="mode" type="radio" value="regex" /> 正则匹配</label>
    <label><input v-model="caseSensitive" type="checkbox" /> 区分大小写</label>
  </div>
  <h2 class="panel-title">结果<span v-if="keyword" class="hint"> （{{ kept }} 行）</span></h2>
  <div class="result">{{ result }}</div>
</template>
