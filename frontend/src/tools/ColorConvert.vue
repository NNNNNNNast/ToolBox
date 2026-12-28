<script setup>
import { computed, ref, watch } from 'vue'

const hex = ref('#2563EB')
const rgb = ref({ r: 37, g: 99, b: 235 })
const error = ref('')

watch(hex, (value) => {
  const m = /^#?([0-9a-f]{6}|[0-9a-f]{3})$/i.exec(value.trim())
  if (!m) { error.value = '请输入 3 位或 6 位十六进制颜色'; return }
  error.value = ''
  let h = m[1]
  if (h.length === 3) h = h.split('').map((c) => c + c).join('')
  rgb.value = { r: parseInt(h.slice(0, 2), 16), g: parseInt(h.slice(2, 4), 16), b: parseInt(h.slice(4, 6), 16) }
})

function onRgb(key, value) {
  const n = Math.min(255, Math.max(0, Number(value) || 0))
  rgb.value = { ...rgb.value, [key]: n }
  hex.value = '#' + [rgb.value.r, rgb.value.g, rgb.value.b]
    .map((v) => Math.round(v).toString(16).padStart(2, '0')).join('').toUpperCase()
}

const hsl = computed(() => {
  const { r, g, b } = rgb.value
  const rn = r / 255, gn = g / 255, bn = b / 255
  const max = Math.max(rn, gn, bn), min = Math.min(rn, gn, bn)
  const l = (max + min) / 2
  const d = max - min
  let h = 0, s = 0
  if (d) {
    s = l > 0.5 ? d / (2 - max - min) : d / (max + min)
    if (max === rn) h = ((gn - bn) / d + (gn < bn ? 6 : 0))
    else if (max === gn) h = (bn - rn) / d + 2
    else h = (rn - gn) / d + 4
    h *= 60
  }
  return { h: Math.round(h), s: Math.round(s * 100), l: Math.round(l * 100) }
})

const preview = computed(() => `rgb(${rgb.value.r}, ${rgb.value.g}, ${rgb.value.b})`)
</script>

<template>
  <div class="field">
    <label for="cc-hex">HEX</label>
    <input id="cc-hex" v-model="hex" class="input" />
  </div>
  <div v-if="error" class="error">{{ error }}</div>

  <div class="btn-row" style="margin-bottom: 14px">
    <div class="field" style="flex: 1; margin: 0"><label>R</label><input class="input" type="number" min="0" max="255" :value="rgb.r" @input="onRgb('r', $event.target.value)" /></div>
    <div class="field" style="flex: 1; margin: 0"><label>G</label><input class="input" type="number" min="0" max="255" :value="rgb.g" @input="onRgb('g', $event.target.value)" /></div>
    <div class="field" style="flex: 1; margin: 0"><label>B</label><input class="input" type="number" min="0" max="255" :value="rgb.b" @input="onRgb('b', $event.target.value)" /></div>
  </div>

  <div :style="{ height: '72px', borderRadius: '9px', background: preview, border: '1px solid var(--border)', marginBottom: '14px' }"></div>

  <div class="metrics">
    <div class="metric"><div class="metric-value">{{ hsl.h }}°</div><div class="metric-label">H 色相</div></div>
    <div class="metric"><div class="metric-value">{{ hsl.s }}%</div><div class="metric-label">S 饱和度</div></div>
    <div class="metric"><div class="metric-value">{{ hsl.l }}%</div><div class="metric-label">L 亮度</div></div>
  </div>
  <div class="result" style="margin-top: 14px">{{ hex.toUpperCase() }} · {{ preview }} · hsl({{ hsl.h }}, {{ hsl.s }}%, {{ hsl.l }}%)</div>
</template>
