<script setup>
import { computed, ref } from 'vue'

const pattern = ref('')
const flags = ref('g')
const text = ref('')

const regexError = computed(() => {
  if (!pattern.value) return ''
  try {
    new RegExp(pattern.value, flags.value)
    return ''
  } catch (e) {
    return e.message
  }
})

const matches = computed(() => {
  if (!pattern.value || regexError.value) return []
  const regex = new RegExp(pattern.value, flags.value)
  const found = []
  let match
  let guard = 0
  while ((match = regex.exec(text.value)) !== null && guard < 200) {
    found.push({ index: match.index, value: match[0], groups: match.slice(1) })
    if (!flags.value.includes('g')) break
    if (match[0] === '') regex.lastIndex += 1
    guard += 1
  }
  return found
})
</script>

<template>
  <div class="field">
    <label for="regex-pattern">正则表达式</label>
    <input id="regex-pattern" v-model="pattern" class="input" placeholder="\d{4}-\d{2}-\d{2}" />
  </div>

  <div class="field">
    <label for="regex-flags">修饰符</label>
    <input id="regex-flags" v-model="flags" class="input" placeholder="g i m s" />
  </div>

  <div class="field">
    <label for="regex-text">测试文本</label>
    <textarea id="regex-text" v-model="text" class="textarea" placeholder="日期 2026-12-02 和 2025-01-01"></textarea>
  </div>

  <div v-if="regexError" class="error">表达式错误：{{ regexError }}</div>
  <template v-else>
    <h2 class="panel-title">匹配结果（{{ matches.length }}）</h2>
    <div v-if="!matches.length" class="result">无匹配</div>
    <div v-else class="result">
      <div v-for="(item, index) in matches" :key="index" style="margin-bottom: 8px">
        <strong>#{{ index + 1 }}</strong> 位置 {{ item.index }}：{{ item.value }}
        <span v-if="item.groups.length" class="hint"> 分组 {{ item.groups.join(' | ') }}</span>
      </div>
    </div>
  </template>
</template>
