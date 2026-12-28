<script setup>
import { computed, ref } from 'vue'

const height = ref(170)
const weight = ref(65)

const bmi = computed(() => {
  const meters = Number(height.value) / 100
  const kilograms = Number(weight.value)
  if (!(meters > 0) || !(kilograms > 0)) return null
  return kilograms / (meters * meters)
})

const level = computed(() => {
  const value = bmi.value
  if (value === null) return '—'
  if (value < 18.5) return '偏瘦'
  if (value < 24) return '正常'
  if (value < 28) return '偏胖'
  return '肥胖'
})
</script>

<template>
  <div class="field">
    <label for="bmi-height">身高（厘米）</label>
    <input id="bmi-height" v-model.number="height" class="input" type="number" min="50" max="250" />
  </div>

  <div class="field">
    <label for="bmi-weight">体重（千克）</label>
    <input id="bmi-weight" v-model.number="weight" class="input" type="number" min="10" max="300" step="0.1" />
  </div>

  <h2 class="panel-title" style="margin-top: 18px">计算结果</h2>
  <div class="metrics">
    <div class="metric">
      <div class="metric-value">{{ bmi === null ? '—' : bmi.toFixed(2) }}</div>
      <div class="metric-label">BMI 指数</div>
    </div>
    <div class="metric">
      <div class="metric-value">{{ level }}</div>
      <div class="metric-label">体型判断（中国标准）</div>
    </div>
  </div>
  <p class="hint" style="margin-top: 12px">参考区间：偏瘦 &lt;18.5，正常 18.5–23.9，偏胖 24–27.9，肥胖 ≥28。</p>
</template>
