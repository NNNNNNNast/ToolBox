<script setup>
import { computed, onUnmounted, ref } from 'vue'
import { useOnlineRoom } from '../composables/useOnlineRoom'

const emit = defineEmits(['update:score', 'game-over'])

const SIZE = 8
const CELLS = SIZE * SIZE
const DIRECTIONS = [
  [-1, 0], [1, 0], [0, -1], [0, 1],
  [-1, -1], [-1, 1], [1, -1], [1, 1]
]

const cells = Array.from({ length: CELLS }, (_, index) => index)

const mode = ref('local')

/* ==================== 纯函数：判定与翻转 ==================== */

function initialBoard() {
  const bd = Array(CELLS).fill(0)
  // 标准开局：d4 白、e4 黑、d5 黑、e5 白，黑先手
  bd[27] = 2
  bd[28] = 1
  bd[35] = 1
  bd[36] = 2
  return bd
}

/** 落在 index 能夹住的对方棋子，空数组表示非法落点 */
function flipsAt(bd, index, color) {
  const flips = []
  if (bd[index] !== 0) return flips
  const row = Math.floor(index / SIZE)
  const col = index % SIZE
  for (const [dr, dc] of DIRECTIONS) {
    const line = []
    let r = row + dr
    let c = col + dc
    while (r >= 0 && r < SIZE && c >= 0 && c < SIZE && bd[r * SIZE + c] === 3 - color) {
      line.push(r * SIZE + c)
      r += dr
      c += dc
    }
    if (line.length && r >= 0 && r < SIZE && c >= 0 && c < SIZE && bd[r * SIZE + c] === color) {
      flips.push(...line)
    }
  }
  return flips
}

function legalMoves(bd, color) {
  const list = []
  for (let i = 0; i < CELLS; i++) {
    if (bd[i] === 0 && flipsAt(bd, i, color).length) list.push(i)
  }
  return list
}

function countOf(bd, color) {
  return bd.reduce((total, cell) => (cell === color ? total + 1 : total), 0)
}

/* ==================== 本地双人 ==================== */
const board = ref(initialBoard())
const turn = ref(1)
const winner = ref(0)
const lastMove = ref(-1)
const flipped = ref([])
const moveCount = ref(0)
const localNotice = ref('')
const bestDiff = ref(0)

function finishLocal() {
  const black = countOf(board.value, 1)
  const white = countOf(board.value, 2)
  winner.value = black > white ? 1 : (white > black ? 2 : -1)
  localNotice.value = '双方都无处可落，本局结束'
  const diff = Math.abs(black - white)
  if (diff > bestDiff.value) {
    bestDiff.value = diff
    emit('update:score', diff)
  }
  emit('game-over', bestDiff.value)
}

function advanceLocal() {
  const other = turn.value === 1 ? 2 : 1
  if (legalMoves(board.value, other).length) {
    turn.value = other
    return
  }
  if (legalMoves(board.value, turn.value).length) {
    localNotice.value = `${other === 1 ? '黑方' : '白方'}无处可落，跳过一手`
    return
  }
  finishLocal()
}

function placeLocal(index) {
  if (winner.value !== 0 || board.value[index] !== 0) return
  const flips = flipsAt(board.value, index, turn.value)
  if (!flips.length) return
  const next = board.value.slice()
  next[index] = turn.value
  for (const cell of flips) {
    next[cell] = turn.value
  }
  board.value = next
  flipped.value = flips
  lastMove.value = index
  moveCount.value++
  localNotice.value = ''
  advanceLocal()
}

function resetLocal() {
  board.value = initialBoard()
  turn.value = 1
  winner.value = 0
  lastMove.value = -1
  flipped.value = []
  moveCount.value = 0
  localNotice.value = ''
}

function clearAll() {
  resetLocal()
  bestDiff.value = 0
  emit('update:score', 0)
}

/* ==================== 联机 ==================== */
const room = useOnlineRoom({ path: '/othello', clientIdKey: 'othello-client' })
const onlineState = computed(() => room.state.value)
const onlineBoard = computed(() => onlineState.value.board || Array(CELLS).fill(0))
const onlineLegal = computed(() => onlineState.value.legal || [])
const busy = ref(false)

const activeBoard = computed(() => (mode.value === 'online' ? onlineBoard.value : board.value))
const activeTurn = computed(() => (mode.value === 'online' ? onlineState.value.turn || 1 : turn.value))
const activeWinner = computed(() => (mode.value === 'online' ? onlineState.value.winner || 0 : winner.value))
const activeLastMove = computed(() => (mode.value === 'online' ? onlineState.value.lastMove : lastMove.value))
const activeFlips = computed(() => (mode.value === 'online' ? onlineState.value.lastFlips || [] : flipped.value))

const blackCount = computed(() => (
  mode.value === 'online' ? onlineState.value.blackCount || 0 : countOf(board.value, 1)
))
const whiteCount = computed(() => (
  mode.value === 'online' ? onlineState.value.whiteCount || 0 : countOf(board.value, 2)
))

const myLegal = computed(() => (
  mode.value === 'online' ? onlineLegal.value : legalMoves(board.value, turn.value)
))

/** 落点提示只在能动的时候显示：本地看当前回合方，联机只看自己的回合 */
const canPlay = computed(() => {
  if (mode.value !== 'online') return true
  return room.seat.value !== 0
    && !onlineState.value.waiting
    && onlineState.value.winner === 0
    && onlineState.value.turn === room.seat.value
})

const showHints = computed(() => (canPlay.value ? myLegal.value : []))

async function onlinePlace(index) {
  if (!canPlay.value || busy.value) return
  if (onlineBoard.value[index] !== 0) return
  if (!onlineLegal.value.includes(index)) return
  busy.value = true
  await room.move({ index: String(index) })
  busy.value = false
}

function handleClick(index) {
  if (mode.value === 'online') {
    onlinePlace(index)
    return
  }
  placeLocal(index)
}

function switchMode(next) {
  if (mode.value === next) return
  if (mode.value === 'online') {
    room.leave()
    mode.value = next
    return
  }
  mode.value = next
  room.enter()
}

async function requestRestart() {
  if (mode.value !== 'online') {
    resetLocal()
    return
  }
  if (room.seat.value === 0) {
    room.error.value = '旁观者不能开局'
    return
  }
  await room.restart()
}

function reset() {
  requestRestart()
}

/* ==================== 展示 ==================== */
const seatText = computed(() => {
  if (room.seat.value === 1) return '黑方'
  if (room.seat.value === 2) return '白方'
  return '旁观'
})

const seatColorClass = computed(() => {
  if (room.seat.value === 1) return 'stone-black'
  if (room.seat.value === 2) return 'stone-white'
  return ''
})

const opponentText = computed(() => {
  if (room.seat.value === 1) return onlineState.value.white || '等待中'
  if (room.seat.value === 2) return onlineState.value.black || '等待中'
  return `${onlineState.value.black || '空'} / ${onlineState.value.white || '空'}`
})

const statusText = computed(() => {
  if (!room.online.value) return '连接中'
  if (room.seat.value === 0) return '满员旁观'
  if (onlineState.value.waiting) return '等对手'
  if (onlineState.value.winner !== 0) return '已结束'
  return onlineState.value.turn === room.seat.value ? '你的回合' : '对手思考'
})

const resultText = computed(() => {
  const who = activeWinner.value
  if (who === 0) return ''
  if (mode.value === 'local') {
    if (who === -1) return `平局，黑 ${blackCount.value} : 白 ${whiteCount.value}`
    return `${who === 1 ? '黑方' : '白方'}获胜，黑 ${blackCount.value} : 白 ${whiteCount.value}`
  }
  let base = who === -1
    ? `平局，黑 ${blackCount.value} : 白 ${whiteCount.value}`
    : `${who === 1 ? '黑方' : '白方'}获胜，黑 ${blackCount.value} : 白 ${whiteCount.value}`
  if (who !== -1 && room.seat.value !== 0) {
    base += who === room.seat.value ? ' — 你赢了' : ' — 你输了'
  }
  return base
})

function cellClass(index) {
  const classes = []
  const value = activeBoard.value[index]
  if (value === 1) classes.push('black')
  if (value === 2) classes.push('white')
  if (index === activeLastMove.value) classes.push('last')
  if (activeFlips.value.includes(index)) classes.push('just-flipped')
  if (value === 0 && activeWinner.value === 0 && showHints.value.includes(index)) classes.push('can-place')
  return classes
}

onUnmounted(() => {
  room.stopPolling()
})

defineExpose({ reset })
</script>

<template>
  <div class="othello">
    <div class="gomoku-modes">
      <button class="gomoku-mode" :class="{ on: mode === 'local' }" @click="switchMode('local')">本地双人</button>
      <button class="gomoku-mode" :class="{ on: mode === 'online' }" @click="switchMode('online')">联机对战</button>
    </div>

    <div v-if="mode === 'local'" class="game-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">当前落子</span>
        <strong class="game-stat-value" :class="turn === 1 ? 'stone-black' : 'stone-white'">
          {{ turn === 1 ? '黑' : '白' }}
        </strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">回合</span>
        <strong class="game-stat-value">{{ moveCount }}</strong>
      </div>
      <div class="btn-row">
        <button class="btn btn-sm" @click="resetLocal">重开一局</button>
        <button class="btn btn-sm btn-secondary" @click="clearAll">清空记录</button>
      </div>
    </div>

    <div v-else class="game-stat-row gomoku-online-bar">
      <div class="game-stat">
        <span class="game-stat-label">你的位置</span>
        <strong class="game-stat-value" :class="seatColorClass">{{ seatText }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">对手</span>
        <strong class="game-stat-value">{{ opponentText }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">状态</span>
        <strong class="game-stat-value">{{ statusText }}</strong>
      </div>
      <div class="btn-row">
        <button class="btn btn-sm" :disabled="!room.seat.value" @click="requestRestart">再来一局</button>
        <button class="btn btn-sm btn-secondary" @click="switchMode('local')">离开房间</button>
      </div>
    </div>

    <div class="othello-score-strip">
      <span class="othello-side"><i class="othello-dot black-dot"></i>黑 {{ blackCount }}</span>
      <span class="othello-side"><i class="othello-dot white-dot"></i>白 {{ whiteCount }}</span>
    </div>

    <div class="othello-board" :class="{ 'is-locked': mode === 'online' && !canPlay }">
      <button
        v-for="index in cells"
        :key="index"
        class="othello-cell"
        :class="cellClass(index)"
        :aria-label="`第 ${index + 1} 格`"
        @click="handleClick(index)"
      ><span class="othello-disc"></span></button>
    </div>

    <template v-if="mode === 'local'">
      <p v-if="winner !== 0" class="game-notice">{{ resultText }}</p>
      <p v-if="localNotice" class="hint">{{ localNotice }}</p>
      <p class="hint">本地双人对弈，夹住对方棋子即可翻转归己，无子可下会自动跳过</p>
    </template>

    <template v-else>
      <p v-if="room.error.value" class="game-notice gomoku-error">{{ room.error.value }}</p>
      <p v-else-if="resultText" class="game-notice">{{ resultText }}</p>
      <p v-else-if="onlineState.waiting && room.seat.value !== 0" class="game-notice">
        等人进来就能开局 — 把页面发给朋友，他打开自动坐白位
      </p>
      <p v-else-if="room.seat.value === 0" class="game-notice">桌边满员，你正在旁观</p>
      <p v-if="onlineState.notice" class="hint">{{ onlineState.notice }}</p>
      <p class="hint">1 秒同步一次；双方都进房间后黑方先手，中途掉线本局作废</p>
    </template>
  </div>
</template>
