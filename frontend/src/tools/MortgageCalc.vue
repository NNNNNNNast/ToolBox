<script setup>
import { computed, ref } from 'vue'

const amount = ref(100)
const years = ref(30)
const rate = ref(3.5)
const method = ref('equal-installment')

const result = computed(() => {
  const principal = Number(amount.value) * 10000
  const months = Number(years.value) * 12
  const monthlyRate = Number(rate.value) / 100 / 12
  if (!(principal > 0) || !(months > 0) || monthlyRate < 0) return null

  if (method.value === 'equal-principal') {
    const principalPart = principal / months
    const first = principalPart + principal * monthlyRate
    const last = principalPart + principalPart * monthlyRate
    const totalInterest = (principal * monthlyRate * (months + 1)) / 2
    return {
      monthly: `${first.toFixed(2)} → ${last.toFixed(2)}`,
      monthlyLabel: '首月 → 末月',
      total: (principal + totalInterest).toFixed(2),
      interest: totalInterest.toFixed(2)
    }
  }

  const factor = Math.pow(1 + monthlyRate, months)
  const monthly = monthlyRate === 0
    ? principal / months
    : (principal * monthlyRate * factor) / (factor - 1)
  const total = monthly * months
  return {
    monthly: monthly.toFixed(2),
    monthlyLabel: '每月月供',
    total: total.toFixed(2),
    interest: (total - principal).toFixed(2)
  }
})
</script>

<template>
  <div class="field">
    <label>还款方式</label>
    <div class="btn-row">
      <button class="btn" :class="method === 'equal-installment' ? '' : 'btn-secondary'"
        @click="method = 'equal-installment'">等额本息</button>
      <button class="btn" :class="method === 'equal-principal' ? '' : 'btn-secondary'"
        @click="method = 'equal-principal'">等额本金</button>
    </div>
  </div>
  <div class="calc-grid">
    <div class="field">
      <label for="mortgage-amount">贷款金额（万元）</label>
      <input id="mortgage-amount" v-model.number="amount" class="input" type="number" min="1" step="1" />
    </div>
    <div class="field">
      <label for="mortgage-years">贷款年限（年）</label>
      <input id="mortgage-years" v-model.number="years" class="input" type="number" min="1" max="50" step="1" />
    </div>
    <div class="field">
      <label for="mortgage-rate">年利率（%）</label>
      <input id="mortgage-rate" v-model.number="rate" class="input" type="number" min="0" step="0.01" />
    </div>
  </div>
  <template v-if="result">
    <h2 class="panel-title" style="margin-top: 18px">计算结果</h2>
    <div class="kv-row"><span>{{ result.monthlyLabel }}</span><strong>¥ {{ result.monthly }}</strong></div>
    <div class="kv-row"><span>支付利息</span><strong>¥ {{ result.interest }}</strong></div>
    <div class="kv-row"><span>本息合计</span><strong>¥ {{ result.total }}</strong></div>
  </template>
  <p class="hint" style="margin-top: 10px">按贷款全额计算，未含手续费与提前还款；结果保留两位小数，仅供估算。</p>
</template>
