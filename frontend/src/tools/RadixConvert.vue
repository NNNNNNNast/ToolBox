<script setup>
import { computed, ref } from 'vue'

const input = ref('255')
const from = ref(10)
const to = ref(16)
const radixes = [2, 8, 10, 16]

const result = computed(() => {
  const value = input.value.trim()
  if (!value) return '—'
  try {
    const decimal = parseInt(value, from.value)
    if (Number.isNaN(decimal)) return '输入无效，请检查源进制'
    return decimal.toString(to.value).toUpperCase()
  } catch (e) {
    return '输入无效'
  }
})
</script>

<template>
  <div class="field">
    <label for="radix-input">输入数值</label>
    <input id="radix-input" v-model="input" class="input" placeholder="255" />
  </div>

  <div class="field">
    <label for="radix-from">源进制</label>
    <select id="radix-from" v-model.number="from" class="select">
      <option v-for="radix in radixes" :key="radix" :value="radix">{{ radix }} 进制</option>
    </select>
  </div>

  <div class="field">
    <label for="radix-to">目标进制</label>
    <select id="radix-to" v-model.number="to" class="select">
      <option v-for="radix in radixes" :key="radix" :value="radix">{{ radix }} 进制</option>
    </select>
  </div>

  <h2 class="panel-title" style="margin-top: 18px">转换结果</h2>
  <div class="result">{{ result }}</div>
</template>
