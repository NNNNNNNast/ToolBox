<script setup>
import { computed, onUnmounted, ref, watch } from 'vue'
import { fetchGomokuState, gomokuEnter, gomokuLeave, gomokuMove, gomokuRestart } from '../api'
import { profileName, setProfileName, useProfile } from '../composables/useProfile'

const emit = defineEmits(['update:score', 'game-over'])

const SIZE = 15
const DIRECTIONS = [[1, 0], [0, 1], [1, 1], [1, -1]]
const POLL_MS = 1000

const cells = Array.from({ length: SIZE * SIZE }, (_, index) => index)

/* 模式：local 本地双人（保留原有连带计分）；online 联机（不计入排行榜） */
const mode = ref('local')

/* ==================== 本地双人 ==================== */
const board = ref(Array(SIZE * SIZE).fill(0))
const turn = ref(1)
const winner = ref(0)
const lastMove = ref(-1)
const moveCount = ref(0)
const streakColor = ref(0)
const streakCount = ref(0)
const bestStreak = ref(0)

function isWin(index, color) {
  const row = Math.floor(index / SIZE)
  const col = index % SIZE
  for (const [dr, dc] of DIRECTIONS) {
    let total = 1
    for (const sign of [1, -1]) {
      let r = row + dr * sign
      let c = col + dc * sign
      while (r >= 0 && r < SIZE && c >= 0 && c < SIZE && board.value[r * SIZE + c] === color) {
        total++
        r += dr * sign
        c += dc * sign
      }
    }
    if (total >= 5) return true
  }
  return false
}

function recordWin(color) {
  if (streakColor.value === color) streakCount.value++
  else {
    streakColor.value = color
    streakCount.value = 1
  }
  if (streakCount.value > bestStreak.value) {
    bestStreak.value = streakCount.value
    emit('update:score', bestStreak.value)
  }
}

function place(index) {
  if (winner.value !== 0 || board.value[index] !== 0) return
  const next = board.value.slice()
  const color = turn.value
  next[index] = color
  board.value = next
  lastMove.value = index
  moveCount.value++

  if (isWin(index, color)) {
    winner.value = color
    recordWin(color)
    emit('game-over', bestStreak.value)
    return
  }
  if (moveCount.value === SIZE * SIZE) {
    winner.value = -1
    streakColor.value = 0
    streakCount.value = 0
    emit('game-over', bestStreak.value)
    return
  }
  turn.value = color === 1 ? 2 : 1
}

function resetLocal() {
  board.value = Array(SIZE * SIZE).fill(0)
  turn.value = 1
  winner.value = 0
  lastMove.value = -1
  moveCount.value = 0
  streakColor.value = 0
  streakCount.value = 0
}

function clearAll() {
  resetLocal()
  bestStreak.value = 0
  emit('update:score', 0)
}

/* ==================== 联机房间 ==================== */

/* 身份靠浏览器本地随机串，服务端只用于认座位；不是账号体系 */
const clientId = (() => {
  const create = () => 'g' + Math.random().toString(36).slice(2, 10) + Date.now().toString(36)
  try {
    const saved = localStorage.getItem('gomoku-client')
    if (saved && saved.length >= 8 && saved.length <= 64) return saved
    const created = create()
    localStorage.setItem('gomoku-client', created)
    return created
  } catch {
    return create()
  }
})()

function savedName() {
  const saved = profileName()
  return saved === '匿名' ? '棋手' + Math.floor(1000 + Math.random() * 9000) : saved
}

const nickname = ref(savedName())
const editingName = ref(false)

watch(useProfile().name, (value) => {
  if (value) nickname.value = value
})

const room = ref({
  seat: 0,
  board: Array(SIZE * SIZE).fill(0),
  turn: 1,
  winner: 0,
  lastMove: -1,
  moves: 0,
  version: -1,
  waiting: true,
  black: null,
  white: null,
  notice: '',
  error: '',
  online: false
})

let pollTimer = null

function stopPolling() {
  if (pollTimer) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
}

function applyState(data) {
  if (!data) return
  room.value.seat = data.seat || 0
  room.value.turn = data.turn || 1
  room.value.winner = typeof data.winner === 'number' ? data.winner : 0
  room.value.lastMove = typeof data.lastMove === 'number' ? data.lastMove : -1
  room.value.moves = data.moves || 0
  room.value.waiting = Boolean(data.waiting)
  room.value.black = data.black || null
  room.value.white = data.white || null
  room.value.notice = data.notice || ''
  if (data.changed && Array.isArray(data.board) && data.board.length === SIZE * SIZE) {
    room.value.board = data.board
  }
  if (typeof data.version === 'number') room.value.version = data.version
}

async function poll() {
  if (mode.value !== 'online') return
  try {
    const data = await fetchGomokuState(clientId, room.value.version)
    applyState(data)
    room.value.online = true
    room.value.error = ''
  } catch {
    room.value.online = false
  }
  if (mode.value === 'online') {
    pollTimer = setTimeout(poll, POLL_MS)
  }
}

async function enterRoom() {
  try {
    const data = await gomokuEnter(clientId, nickname.value.trim())
    applyState(data)
    room.value.online = true
    room.value.error = ''
  } catch (error) {
    room.value.online = false
    room.value.error = error.message || '进房间失败'
  }
  stopPolling()
  pollTimer = setTimeout(poll, POLL_MS)
}

function switchMode(next) {
  if (mode.value === next) return
  if (mode.value === 'online') {
    stopPolling()
    gomokuLeave(clientId).catch(() => {})
    room.value.seat = 0
    room.value.online = false
    mode.value = next
    return
  }
  mode.value = next
  enterRoom()
}

function leaveRoom() {
  stopPolling()
  gomokuLeave(clientId).catch(() => {})
  room.value.seat = 0
  room.value.error = ''
  mode.value = 'local'
  resetLocal()
}

async function saveName() {
  // Enter 与 blur 会接连触发，第二次直接忽略，避免重复入座
  if (!editingName.value) return
  const name = nickname.value.trim()
  if (!name) return
  setProfileName(name)
  editingName.value = false
  if (mode.value === 'online') {
    await enterRoom()
  }
}

/* ==================== 棋盘交互 ==================== */
const activeBoard = computed(() => (mode.value === 'online' ? room.value.board : board.value))
const activeTurn = computed(() => (mode.value === 'online' ? room.value.turn : turn.value))
const activeWinner = computed(() => (mode.value === 'online' ? room.value.winner : winner.value))
const activeLastMove = computed(() => (mode.value === 'online' ? room.value.lastMove : lastMove.value))

const canPlay = computed(() => mode.value !== 'online' || (
  room.value.seat !== 0
  && !room.value.waiting
  && room.value.winner === 0
  && room.value.turn === room.value.seat
))

function handleClick(index) {
  if (mode.value === 'online') {
    onlinePlace(index)
    return
  }
  place(index)
}

async function onlinePlace(index) {
  if (!canPlay.value) {
    if (room.value.seat === 0) room.value.error = '房间已满，你正在旁观'
    return
  }
  if (room.value.board[index] !== 0) return

  // 先落子再等确认，避免 1 秒轮询造成的按键迟滞；服务端拒绝时下一次轮询会自动纠正
  const optimistic = room.value.board.slice()
  optimistic[index] = room.value.seat
  room.value.board = optimistic
  room.value.lastMove = index

  try {
    const data = await gomokuMove(clientId, index)
    applyState(data)
    room.value.error = ''
  } catch (error) {
    room.value.error = error.message || '落子失败'
    room.value.version = -1
  }
}

async function requestRestart() {
  if (mode.value !== 'online') {
    resetLocal()
    return
  }
  if (room.value.seat === 0) {
    room.value.error = '旁观者不能开局'
    return
  }
  try {
    const data = await gomokuRestart(clientId)
    applyState(data)
    room.value.error = ''
  } catch (error) {
    room.value.error = error.message || '重开失败'
  }
}

/* 路由上的「重新开始」按钮统一走这里，联机模式即发起新一局 */
function reset() {
  if (mode.value === 'online') {
    requestRestart()
    return
  }
  resetLocal()
}

/* ==================== 展示文案 ==================== */
const seatText = computed(() => {
  if (mode.value !== 'online') return ''
  if (room.value.seat === 1) return '黑方'
  if (room.value.seat === 2) return '白方'
  return '旁观'
})

const seatColorClass = computed(() => {
  if (room.value.seat === 1) return 'stone-black'
  if (room.value.seat === 2) return 'stone-white'
  return ''
})

const opponentText = computed(() => {
  if (mode.value !== 'online') return ''
  if (room.value.seat === 1) return room.value.white || '等待中'
  if (room.value.seat === 2) return room.value.black || '等待中'
  return `${room.value.black || '空'} / ${room.value.white || '空'}`
})

const statusText = computed(() => {
  if (mode.value !== 'online') return ''
  if (!room.value.online) return '连接中'
  if (room.value.seat === 0) return '满员旁观'
  if (room.value.waiting) return '等对手'
  if (room.value.winner !== 0) return '已结束'
  return room.value.turn === room.value.seat ? '你的回合' : '对手思考'
})

const onlineResult = computed(() => {
  if (mode.value !== 'online' || room.value.winner === 0) return ''
  const winnerName = room.value.winner === 1 ? '黑方' : '白方'
  let base = room.value.winner === -1 ? '棋盘已满，本局和棋' : `${winnerName}五子连珠，赢下本局`
  if (room.value.winner !== -1 && room.value.seat !== 0) {
    base += room.value.winner === room.value.seat ? ' — 你赢了' : ' — 你输了'
  }
  return base
})

function cellClass(index) {
  const value = activeBoard.value[index]
  const classes = []
  if (value === 1) classes.push('black')
  if (value === 2) classes.push('white')
  if (index === activeLastMove.value) classes.push('last')
  return classes
}

onUnmounted(() => {
  // 不主动离座：刷新页面时发 leave 会抢在自己重新入座之前清掉座位，
  // 交给服务端 8 秒心跳超时清理更稳妥
  stopPolling()
})

defineExpose({ reset })
</script>

<template>
  <div class="gomoku">
    <div class="gomoku-modes">
      <button
        class="gomoku-mode"
        :class="{ on: mode === 'local' }"
        @click="switchMode('local')"
      >本地双人</button>
      <button
        class="gomoku-mode"
        :class="{ on: mode === 'online' }"
        @click="switchMode('online')"
      >联机对战</button>
    </div>

    <div v-if="mode === 'local'" class="game-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">当前落子</span>
        <strong class="game-stat-value" :class="turn === 1 ? 'stone-black' : 'stone-white'">
          {{ turn === 1 ? '黑' : '白' }}
        </strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">当前连胜</span>
        <strong class="game-stat-value">{{ streakCount }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">最高连胜</span>
        <strong class="game-stat-value">{{ bestStreak }}</strong>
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
        <button class="btn btn-sm" :disabled="!room.seat" @click="requestRestart">再来一局</button>
        <button class="btn btn-sm btn-secondary" @click="leaveRoom">离开房间</button>
      </div>
    </div>

    <div class="gomoku-board" :class="{ 'is-locked': mode === 'online' && !canPlay }">
      <button
        v-for="index in cells"
        :key="index"
        class="gomoku-cell"
        :class="cellClass(index)"
        :aria-label="`第 ${index + 1} 格`"
        @click="handleClick(index)"
      ><span class="gomoku-stone"></span></button>
    </div>

    <template v-if="mode === 'local'">
      <p v-if="winner === 1" class="game-notice">黑方获胜，连胜 {{ streakCount }} 局</p>
      <p v-else-if="winner === 2" class="game-notice">白方获胜，连胜 {{ streakCount }} 局</p>
      <p v-else-if="winner === -1" class="game-notice">棋盘已满，本局和棋</p>
      <p class="hint">本地双人对弈，横竖斜任意方向先连成五子者获胜</p>
    </template>

    <template v-else>
      <div class="gomoku-name-row">
        <span class="hint">你的昵称</span>
        <input
          v-if="editingName"
          v-model="nickname"
          class="input gomoku-name-input"
          maxlength="16"
          @keyup.enter="saveName"
          @blur="saveName"
        />
        <button v-else class="gomoku-name-btn" @click="editingName = true">{{ nickname }} · 改名</button>
      </div>
      <p v-if="room.error" class="game-notice gomoku-error">{{ room.error }}</p>
      <p v-else-if="onlineResult" class="game-notice">{{ onlineResult }}</p>
      <p v-else-if="room.waiting && room.seat !== 0" class="game-notice">
        等人进来就能开局 — 把页面发给朋友，他打开自动坐白位
      </p>
      <p v-else-if="room.seat === 0" class="game-notice">桌边满员，你正在旁观</p>
      <p v-if="room.notice" class="hint">{{ room.notice }}</p>
      <p class="hint">1 秒同步一次；双方都进房间后黑方先手，中途掉线本局作废</p>
    </template>
  </div>
</template>
