<script setup>
import { computed, ref } from 'vue'

const text = ref('')

const stats = computed(() => {
  const value = text.value
  return {
    chars: value.length,
    noSpace: value.replace(/\s/g, '').length,
    chinese: (value.match(/[\u4e00-\u9fa5]/g) || []).length,
    words: (value.match(/[A-Za-z0-9]+/g) || []).length,
    lines: value ? value.split(/\r?\n/).length : 0,
    paragraphs: value.split(/\n\s*\n/).filter((part) => part.trim()).length
  }
})
</script>

<template>
  <div class="field">
    <label for="wc-input">输入文本</label>
    <textarea id="wc-input" v-model="text" class="textarea" placeholder="在此粘贴或输入文本…"></textarea>
  </div>

  <h2 class="panel-title">统计结果</h2>
  <div class="metrics">
    <div class="metric"><div class="metric-value">{{ stats.chars }}</div><div class="metric-label">字符数</div></div>
    <div class="metric"><div class="metric-value">{{ stats.noSpace }}</div><div class="metric-label">不含空格</div></div>
    <div class="metric"><div class="metric-value">{{ stats.chinese }}</div><div class="metric-label">中文字符</div></div>
    <div class="metric"><div class="metric-value">{{ stats.words }}</div><div class="metric-label">英文/数字词</div></div>
    <div class="metric"><div class="metric-value">{{ stats.lines }}</div><div class="metric-label">行数</div></div>
    <div class="metric"><div class="metric-value">{{ stats.paragraphs }}</div><div class="metric-label">段落数</div></div>
  </div>
</template>
