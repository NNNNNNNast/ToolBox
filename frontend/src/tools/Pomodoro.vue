<script setup>
import { computed, onUnmounted, ref } from 'vue'

const workMinutes = ref(25)
const breakMinutes = ref(5)

const phase = ref('work')
const remaining = ref(25 * 60)
const running = ref(false)
const rounds = ref(0)
let timer = null

const totalSeconds = computed(() => {
  const minutes = Number(phase.value === 'work' ? workMinutes.value : breakMinutes.value)
  return (Number.isFinite(minutes) && minutes > 0 ? minutes : 1) * 60
})
const display = computed(() => {
  const seconds = Math.max(0, remaining.value)
  return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`
})
const progress = computed(() => {
  const total = totalSeconds.value || 1
  return `${((total - Math.max(0, remaining.value)) / total) * 100}%`
})

function tick() {
  if (remaining.value > 0) {
    remaining.value -= 1
    return
  }
  if (phase.value === 'work') {
    rounds.value += 1
    phase.value = 'break'
    remaining.value = breakMinutes.value * 60
  } else {
    phase.value = 'work'
    remaining.value = workMinutes.value * 60
  }
}

function toggle() {
  if (running.value) {
    clearInterval(timer)
    timer = null
    running.value = false
    return
  }
  if (remaining.value <= 0) remaining.value = totalSeconds.value
  if (remaining.value <= 0) return
  timer = setInterval(tick, 1000)
  running.value = true
}

function reset() {
  clearInterval(timer)
  timer = null
  running.value = false
  phase.value = 'work'
  remaining.value = workMinutes.value * 60
}

function setDuration() {
  clearInterval(timer)
  timer = null
  running.value = false
  remaining.value = totalSeconds.value
}

onUnmounted(() => clearInterval(timer))
</script>

<template>
  <div class="calc-grid">
    <div class="field">
      <label for="pomo-work">专注时长（分钟）</label>
      <input id="pomo-work" v-model.number="workMinutes" class="input" type="number" min="1" max="180" @change="setDuration" />
    </div>
    <div class="field">
      <label for="pomo-break">休息时长（分钟）</label>
      <input id="pomo-break" v-model.number="breakMinutes" class="input" type="number" min="1" max="60" @change="setDuration" />
    </div>
  </div>

  <div class="pomo-box">
    <div class="pomo-phase">{{ phase === 'work' ? '专注中' : '休息中' }}</div>
    <div class="pomo-time">{{ display }}</div>
    <div class="pomo-track"><div class="pomo-fill" :style="{ width: progress }"></div></div>
    <div class="pomo-rounds">已完成 {{ rounds }} 轮</div>
  </div>

  <div class="btn-row">
    <button class="btn" @click="toggle">{{ running ? '暂停' : '开始' }}</button>
    <button class="btn btn-secondary" @click="reset">重置</button>
  </div>
  <p class="hint" style="margin-top: 10px">专注与休息自动切换。计时状态仅存在于当前页面，刷新后会重置。</p>
</template>
