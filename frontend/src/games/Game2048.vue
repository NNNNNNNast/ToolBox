<script setup>
import { onMounted, onUnmounted, ref } from 'vue'

const emit = defineEmits(['update:score', 'game-over'])

const grid = ref(withTiles())
const score = ref(0)
const over = ref(false)

function emptyGrid() {
  return Array(16).fill(0)
}

function withTiles(source) {
  const next = source ? source.slice() : emptyGrid()
  for (let round = 0; round < 2; round++) {
    const empty = []
    for (let i = 0; i < next.length; i++) {
      if (next[i] === 0) empty.push(i)
    }
    if (!empty.length) break
    next[empty[Math.floor(Math.random() * empty.length)]] = Math.random() < 0.9 ? 2 : 4
  }
  return next
}

function slideLine(values) {
  const nums = values.filter((value) => value > 0)
  const result = []
  let gained = 0
  for (let i = 0; i < nums.length; i++) {
    if (i + 1 < nums.length && nums[i] === nums[i + 1]) {
      const merged = nums[i] * 2
      result.push(merged)
      gained += merged
      i++
    } else {
      result.push(nums[i])
    }
  }
  while (result.length < 4) result.push(0)
  return { values: result, gained }
}

function canMove() {
  const current = grid.value
  for (let i = 0; i < 16; i++) {
    if (current[i] === 0) return true
    const row = Math.floor(i / 4)
    const col = i % 4
    if (col < 3 && current[i] === current[i + 1]) return true
    if (row < 3 && current[i] === current[i + 4]) return true
  }
  return false
}

function move(direction) {
  if (over.value) return
  const before = grid.value.slice()
  const next = before.slice()
  const reversed = direction === 'right' || direction === 'down'
  let gained = 0
  let changed = false

  for (let line = 0; line < 4; line++) {
    const indexes = []
    for (let k = 0; k < 4; k++) {
      if (direction === 'left' || direction === 'right') indexes.push(line * 4 + k)
      else indexes.push(k * 4 + line)
    }
    let values = indexes.map((index) => before[index])
    if (reversed) values = values.slice().reverse()
    const slided = slideLine(values)
    let result = slided.values
    if (reversed) result = result.slice().reverse()
    result.forEach((value, k) => {
      if (before[indexes[k]] !== value) changed = true
      next[indexes[k]] = value
    })
    gained += slided.gained
  }

  if (!changed) return
  grid.value = withTiles(next)
  score.value += gained
  emit('update:score', score.value)
  if (!canMove()) {
    over.value = true
    emit('game-over', score.value)
  }
}

function reset() {
  grid.value = withTiles()
  score.value = 0
  over.value = false
  emit('update:score', 0)
}

function cellClass(value) {
  if (!value) return 'empty'
  return value <= 2048 ? `v${value}` : 'vmax'
}

function onKeydown(event) {
  const target = event.target
  if (target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return
  const keys = {
    ArrowUp: 'up', ArrowDown: 'down', ArrowLeft: 'left', ArrowRight: 'right',
    w: 'up', s: 'down', a: 'left', d: 'right',
    W: 'up', S: 'down', A: 'left', D: 'right'
  }
  const direction = keys[event.key]
  if (!direction) return
  event.preventDefault()
  move(direction)
}

let touchX = 0
let touchY = 0
function onTouchStart(event) {
  const touch = event.changedTouches[0]
  touchX = touch.clientX
  touchY = touch.clientY
}
function onTouchEnd(event) {
  const touch = event.changedTouches[0]
  const dx = touch.clientX - touchX
  const dy = touch.clientY - touchY
  if (Math.max(Math.abs(dx), Math.abs(dy)) < 24) return
  if (Math.abs(dx) > Math.abs(dy)) move(dx > 0 ? 'right' : 'left')
  else move(dy > 0 ? 'down' : 'up')
}

onMounted(() => window.addEventListener('keydown', onKeydown))
onUnmounted(() => window.removeEventListener('keydown', onKeydown))
defineExpose({ reset })
</script>

<template>
  <div class="g2048">
    <div class="game-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">本局分数</span>
        <strong class="game-stat-value">{{ score }}</strong>
      </div>
      <button class="btn btn-sm" @click="reset">新一局</button>
    </div>

    <div class="g2048-board" @touchstart.prevent="onTouchStart" @touchend.prevent="onTouchEnd">
      <div
        v-for="(value, index) in grid"
        :key="index"
        class="g2048-cell"
        :class="cellClass(value)"
      >{{ value || '' }}</div>
    </div>

    <p v-if="over" class="game-notice">格子已满且无法合并，本局结束</p>
    <p class="hint">方向键 / WASD / 触屏滑动来移动方块</p>
  </div>
</template>
