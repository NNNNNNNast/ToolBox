<script setup>
import { computed, ref } from 'vue'

const length = ref(16)
const useUpper = ref(true)
const useLower = ref(true)
const useDigit = ref(true)
const useSymbol = ref(true)
const result = ref('')

const sets = computed(() => ({
  upper: 'ABCDEFGHJKLMNPQRSTUVWXYZ',
  lower: 'abcdefghijkmnopqrstuvwxyz',
  digit: '23456789',
  symbol: '!@#$%^&*()-_=+[]{}'
}))

function pick(chars) {
  const array = new Uint32Array(1)
  crypto.getRandomValues(array)
  return chars[array[0] % chars.length]
}

function generate() {
  const enabled = [
    useUpper.value && sets.value.upper,
    useLower.value && sets.value.lower,
    useDigit.value && sets.value.digit,
    useSymbol.value && sets.value.symbol
  ].filter(Boolean)
  if (!enabled.length) { result.value = '请至少选择一种字符类型'; return }
  const n = Math.min(128, Math.max(4, Number(length.value) || 16))
  const all = enabled.join('')
  const chars = enabled.map(pick)
  while (chars.length < n) chars.push(pick(all))
  for (let i = chars.length - 1; i > 0; i--) {
    const j = pick('0123456789')
    const arr = new Uint32Array(1)
    crypto.getRandomValues(arr)
    const k = arr[0] % (i + 1)
    ;[chars[i], chars[k]] = [chars[k], chars[i]]
  }
  result.value = chars.slice(0, n).join('')
}
</script>

<template>
  <div class="field">
    <label for="pw-length">长度</label>
    <input id="pw-length" v-model.number="length" class="input" type="number" min="4" max="128" />
  </div>
  <div class="btn-row" style="margin-bottom: 14px">
    <label><input v-model="useUpper" type="checkbox" /> 大写</label>
    <label><input v-model="useLower" type="checkbox" /> 小写</label>
    <label><input v-model="useDigit" type="checkbox" /> 数字</label>
    <label><input v-model="useSymbol" type="checkbox" /> 符号</label>
  </div>
  <div class="btn-row">
    <button class="btn" @click="generate">生成密码</button>
  </div>
  <div v-if="result" class="result" style="margin-top: 16px; font-size: 16px; letter-spacing: 1px">{{ result }}</div>
</template>
