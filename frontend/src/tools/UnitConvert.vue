<script setup>
import { computed, ref, watch } from 'vue'

const groups = {
  length: {
    label: '长度',
    units: [
      { key: 'm', label: '米', factor: 1 },
      { key: 'km', label: '千米', factor: 1000 },
      { key: 'cm', label: '厘米', factor: 0.01 },
      { key: 'mm', label: '毫米', factor: 0.001 },
      { key: 'ft', label: '英尺', factor: 0.3048 },
      { key: 'in', label: '英寸', factor: 0.0254 }
    ]
  },
  weight: {
    label: '重量',
    units: [
      { key: 'kg', label: '千克', factor: 1 },
      { key: 'g', label: '克', factor: 0.001 },
      { key: 't', label: '吨', factor: 1000 },
      { key: 'lb', label: '磅', factor: 0.45359237 },
      { key: 'oz', label: '盎司', factor: 0.0283495231 }
    ]
  },
  area: {
    label: '面积',
    units: [
      { key: 'm2', label: '平方米', factor: 1 },
      { key: 'km2', label: '平方千米', factor: 1000000 },
      { key: 'ha', label: '公顷', factor: 10000 },
      { key: 'ft2', label: '平方英尺', factor: 0.09290304 }
    ]
  },
  temperature: {
    label: '温度',
    units: [
      { key: 'c', label: '摄氏度' },
      { key: 'f', label: '华氏度' },
      { key: 'k', label: '开尔文' }
    ]
  }
}

const type = ref('length')
const from = ref('m')
const to = ref('ft')
const value = ref(1)

const units = computed(() => groups[type.value].units)

watch(type, () => {
  from.value = units.value[0].key
  to.value = units.value[1]?.key || units.value[0].key
})

const result = computed(() => {
  const input = Number(value.value)
  if (!Number.isFinite(input)) return '—'

  if (type.value === 'temperature') {
    let celsius = input
    if (from.value === 'f') celsius = (input - 32) * 5 / 9
    if (from.value === 'k') celsius = input - 273.15
    let output = celsius
    if (to.value === 'f') output = celsius * 9 / 5 + 32
    if (to.value === 'k') output = celsius + 273.15
    return Number(output.toFixed(4))
  }

  const source = units.value.find((unit) => unit.key === from.value)
  const target = units.value.find((unit) => unit.key === to.value)
  if (!source || !target) return '—'
  return Number((input * source.factor / target.factor).toPrecision(8))
})
</script>

<template>
  <div class="field">
    <label for="unit-type">换算类型</label>
    <select id="unit-type" v-model="type" class="select">
      <option v-for="(group, key) in groups" :key="key" :value="key">{{ group.label }}</option>
    </select>
  </div>

  <div class="field">
    <label for="unit-value">数值</label>
    <input id="unit-value" v-model.number="value" class="input" type="number" />
  </div>

  <div class="field">
    <label for="unit-from">从</label>
    <select id="unit-from" v-model="from" class="select">
      <option v-for="unit in units" :key="unit.key" :value="unit.key">{{ unit.label }}</option>
    </select>
  </div>

  <div class="field">
    <label for="unit-to">到</label>
    <select id="unit-to" v-model="to" class="select">
      <option v-for="unit in units" :key="unit.key" :value="unit.key">{{ unit.label }}</option>
    </select>
  </div>

  <h2 class="panel-title" style="margin-top: 18px">换算结果</h2>
  <div class="result">{{ result }}</div>
</template>
