<script setup>
import { computed, ref } from 'vue'

const salary = ref(10000)
const insurance = ref(1500)
const deduction = ref(0)

const BRACKETS = [
  [3000, 0.03, 0],
  [12000, 0.1, 210],
  [25000, 0.2, 1410],
  [35000, 0.25, 2660],
  [55000, 0.3, 4410],
  [80000, 0.35, 7160],
  [Infinity, 0.45, 15160]
]

const result = computed(() => {
  const taxable = Number(salary.value) - 5000 - Number(insurance.value) - Number(deduction.value)
  if (Number.isNaN(taxable)) return null
  if (taxable <= 0) {
    return { taxable: 0, rate: 0, quick: 0, tax: 0, net: Number(salary.value) - Number(insurance.value) }
  }
  const bracket = BRACKETS.find((item) => taxable <= item[0])
  const tax = taxable * bracket[1] - bracket[2]
  return {
    taxable,
    rate: bracket[1] * 100,
    quick: bracket[2],
    tax,
    net: Number(salary.value) - Number(insurance.value) - tax
  }
})
</script>

<template>
  <div class="calc-grid">
    <div class="field">
      <label for="tax-salary">月薪（元）</label>
      <input id="tax-salary" v-model.number="salary" class="input" type="number" min="0" step="100" />
    </div>
    <div class="field">
      <label for="tax-insurance">五险一金个人部分（元）</label>
      <input id="tax-insurance" v-model.number="insurance" class="input" type="number" min="0" step="100" />
    </div>
    <div class="field">
      <label for="tax-deduction">专项附加扣除（元/月）</label>
      <input id="tax-deduction" v-model.number="deduction" class="input" type="number" min="0" step="100" />
    </div>
  </div>
  <template v-if="result">
    <h2 class="panel-title" style="margin-top: 18px">计算结果</h2>
    <div class="kv-row"><span>应纳税所得额</span><strong>¥ {{ result.taxable.toFixed(2) }}</strong></div>
    <div class="kv-row"><span>适用税率 / 速算扣除数</span><strong>{{ result.rate }}% / {{ result.quick }}</strong></div>
    <div class="kv-row"><span>应缴个税</span><strong>¥ {{ result.tax.toFixed(2) }}</strong></div>
    <div class="kv-row"><span>税后到手</span><strong>¥ {{ result.net.toFixed(2) }}</strong></div>
  </template>
  <p class="hint" style="margin-top: 10px">按月度税率表估算，起征点 5000 元；年度累计预扣法的结果会与此处略有差异。</p>
</template>
