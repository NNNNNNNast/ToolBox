<script setup>
import { onUnmounted, ref } from 'vue'

const emit = defineEmits(['update:score', 'game-over'])

const DURATION = 60
const holes = Array.from({ length: 9 }, (_, index) => index)

const state = ref('idle')
const activeIndex = ref(-1)
const score = ref(0)
const misses = ref(0)
const timeLeft = ref(DURATION)

let countdown = null
let moleTimer = null
let startedAt = 0

function clearTimers() {
  if (countdown) clearInterval(countdown)
  if (moleTimer) clearTimeout(moleTimer)
  countdown = null
  moleTimer = null
}

function scheduleMole() {
  const elapsed = DURATION - timeLeft.value
  const delay = Math.max(360, 950 - elapsed * 9)
  moleTimer = setTimeout(() => {
    if (state.value !== 'playing') return
    if (activeIndex.value >= 0) misses.value++
    activeIndex.value = Math.floor(Math.random() * holes.length)
    scheduleMole()
  }, delay)
}

function start() {
  if (state.value === 'playing') return
  clearTimers()
  state.value = 'playing'
  score.value = 0
  misses.value = 0
  timeLeft.value = DURATION
  activeIndex.value = -1
  emit('update:score', 0)
  startedAt = Date.now()
  countdown = setInterval(() => {
    timeLeft.value = Math.max(0, DURATION - Math.floor((Date.now() - startedAt) / 1000))
    if (timeLeft.value === 0) finish()
  }, 200)
  scheduleMole()
}

function finish() {
  if (state.value !== 'playing') return
  clearTimers()
  activeIndex.value = -1
  state.value = 'over'
  emit('game-over', score.value)
}

function hit(index) {
  if (state.value !== 'playing') return
  if (index === activeIndex.value) {
    score.value++
    activeIndex.value = -1
    emit('update:score', score.value)
  } else {
    misses.value++
  }
}

function reset() {
  clearTimers()
  state.value = 'idle'
  activeIndex.value = -1
  score.value = 0
  misses.value = 0
  timeLeft.value = DURATION
  emit('update:score', 0)
}

onUnmounted(clearTimers)
defineExpose({ reset })
</script>

<template>
  <div class="whack">
    <div class="game-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">击中</span>
        <strong class="game-stat-value">{{ score }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">剩余</span>
        <strong class="game-stat-value">{{ timeLeft }}s</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">落空</span>
        <strong class="game-stat-value">{{ misses }}</strong>
      </div>
    </div>

    <div class="whack-stage">
      <button
        v-for="index in holes"
        :key="index"
        class="whack-hole"
        :class="{ active: activeIndex === index }"
        :aria-label="`第 ${index + 1} 个洞`"
        @click="hit(index)"
      >
        <span class="whack-mole">鼹</span>
      </button>
    </div>

    <div class="btn-row">
      <button v-if="state !== 'playing'" class="btn" @click="start">
        {{ state === 'over' ? '再来一局' : '开始 60 秒' }}
      </button>
      <button v-else class="btn btn-secondary" @click="finish">提前结束</button>
      <span class="hint">只剩 {{ timeLeft }} 秒，节奏会逐渐加快</span>
    </div>
  </div>
</template>
