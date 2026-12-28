<script setup>
import { computed, onUnmounted, ref } from 'vue'
import { useOnlineRoom } from '../composables/useOnlineRoom'
import {
  BLACK, CELLS, COLS, PIECE_LABELS, RED, ROWS, TYPE_NAMES,
  colOf, colorOf, findKing, hasLegalMove, inCheck, initialBoard,
  legalTargetsOf, rowOf, typeOf
} from './xiangqiRules'

const emit = defineEmits(['update:score', 'game-over'])

/* ==================== 棋子贴图 ==================== */

const FILES = import.meta.glob('../assets/xiangqi/*.png', { eager: true, query: '?url', import: 'default' })

function assetUrl(name) {
  const key = Object.keys(FILES).find((path) => path.endsWith(`/${name}.png`))
  return key ? FILES[key] : ''
}

const WOOD_URL = assetUrl('bg')
const PIECE_SRC = {}
for (const color of [RED, BLACK]) {
  for (const [type, name] of Object.entries(TYPE_NAMES)) {
    PIECE_SRC[color * 10 + Number(type)] = assetUrl(`${color === RED ? 'red' : 'black'}_${name}`)
  }
}

/* ==================== 棋盘几何 ==================== */
// 单位 = 相邻两条线之间的距离；margin 是外框到第一条线的留白
const MARGIN = 0.95
const W = COLS - 1 + MARGIN * 2
const H = ROWS - 1 + MARGIN * 2
const VIEW_BOX = `0 0 ${W} ${H}`
const POINT = 0.98

const H_LINES = Array.from({ length: ROWS }, (_, row) => MARGIN + row)

const V_LINES = []
for (let col = 0; col < COLS; col++) {
  const x = MARGIN + col
  if (col === 0 || col === COLS - 1) {
    V_LINES.push({ x, y1: MARGIN, y2: MARGIN + 9 })
  } else {
    // 中间七条线在河界处断开
    V_LINES.push({ x, y1: MARGIN, y2: MARGIN + 4 })
    V_LINES.push({ x, y1: MARGIN + 5, y2: MARGIN + 9 })
  }
}

const PALACE_LINES = [
  { x1: MARGIN + 3, y1: MARGIN, x2: MARGIN + 5, y2: MARGIN + 2 },
  { x1: MARGIN + 5, y1: MARGIN, x2: MARGIN + 3, y2: MARGIN + 2 },
  { x1: MARGIN + 3, y1: MARGIN + 7, x2: MARGIN + 5, y2: MARGIN + 9 },
  { x1: MARGIN + 5, y1: MARGIN + 7, x2: MARGIN + 3, y2: MARGIN + 9 }
]

/** 炮位与兵位的定位角标，边线上的点不画朝外那一侧 */
const MARKERS = []
for (const [col, row] of [[1, 2], [7, 2], [1, 7], [7, 7],
  [0, 3], [2, 3], [4, 3], [6, 3], [8, 3],
  [0, 6], [2, 6], [4, 6], [6, 6], [8, 6]]) {
  const cx = MARGIN + col
  const cy = MARGIN + row
  const gap = 0.13
  const len = 0.15
  const parts = []
  for (const sx of [-1, 1]) {
    if ((col === 0 && sx < 0) || (col === COLS - 1 && sx > 0)) continue
    for (const sy of [-1, 1]) {
      parts.push(`M${cx + sx * gap} ${cy + sy * gap}v${sy * len}`)
      parts.push(`M${cx + sx * gap} ${cy + sy * gap}h${sx * len}`)
    }
  }
  MARKERS.push(parts.join(' '))
}

/* ==================== 本地双人 ==================== */
const mode = ref('local')
const board = ref(initialBoard())
const turn = ref(RED)
const winner = ref(0)
const lastFrom = ref(-1)
const lastTo = ref(-1)
const moveCount = ref(0)
const capturedRed = ref(0)
const capturedBlack = ref(0)
const localNotice = ref('')
const bestSurvivors = ref(0)

const sideName = (color) => (color === RED ? '红方' : '黑方')

/** 胜方存活子数：16 减去被对方吃掉的子，必然 ≥ 1，可直接当排行榜分数 */
function finishLocal() {
  const survivors = 16 - (winner.value === RED ? capturedBlack.value : capturedRed.value)
  if (survivors > bestSurvivors.value) {
    bestSurvivors.value = survivors
    emit('update:score', survivors)
  }
  emit('game-over', bestSurvivors.value)
}

function applyLocal(from, to) {
  const next = board.value.slice()
  const piece = next[from]
  const mover = colorOf(piece)
  const captured = next[to]
  next[to] = piece
  next[from] = 0

  // 先在普通数组上算终局，再交给响应式，避免 computed 里读写同一个代理
  const opponent = 3 - mover
  const finished = !hasLegalMove(next, opponent)
  const checked = inCheck(next, opponent)

  board.value = next
  if (captured) {
    if (mover === RED) capturedRed.value++
    else capturedBlack.value++
  }
  lastFrom.value = from
  lastTo.value = to
  moveCount.value++

  if (finished) {
    winner.value = mover
    localNotice.value = checked
      ? `${sideName(mover)}绝杀，本局结束`
      : `${sideName(opponent)}无子可动（困毙），本局结束`
    finishLocal()
    return
  }
  turn.value = opponent
  localNotice.value = checked ? `${sideName(opponent)}被将军` : ''
}

function resetLocal() {
  board.value = initialBoard()
  turn.value = RED
  winner.value = 0
  lastFrom.value = -1
  lastTo.value = -1
  moveCount.value = 0
  capturedRed.value = 0
  capturedBlack.value = 0
  localNotice.value = ''
  selection.value = -1
}

function clearAll() {
  resetLocal()
  bestSurvivors.value = 0
  emit('update:score', 0)
}

/* ==================== 联机 ==================== */
const room = useOnlineRoom({ path: '/xiangqi', clientIdKey: 'xiangqi-client' })
const onlineState = computed(() => room.state.value)
const onlineBoard = computed(() => onlineState.value.board || initialBoard())
const busy = ref(false)
const selection = ref(-1)

/** 服务端只下发「轮到走的一方」的全部合法走法，这里按起点分组 */
const onlineLegal = computed(() => {
  const map = new Map()
  for (const pair of onlineState.value.legal || []) {
    const from = pair[0]
    const to = pair[1]
    if (!map.has(from)) map.set(from, [])
    map.get(from).push(to)
  }
  return map
})

const activeBoard = computed(() => (mode.value === 'online' ? onlineBoard.value : board.value))
const activeTurn = computed(() => (mode.value === 'online' ? onlineState.value.turn || RED : turn.value))
const activeWinner = computed(() => (mode.value === 'online' ? onlineState.value.winner || 0 : winner.value))
const activeLastFrom = computed(() => (mode.value === 'online' ? onlineState.value.lastFrom : lastFrom.value))
const activeLastTo = computed(() => (mode.value === 'online' ? onlineState.value.lastTo : lastTo.value))
const activeCapturedRed = computed(() => (mode.value === 'online' ? onlineState.value.capturedRed || 0 : capturedRed.value))
const activeCapturedBlack = computed(() => (mode.value === 'online' ? onlineState.value.capturedBlack || 0 : capturedBlack.value))

/** 黑方视角把棋盘转 180°，让自己的子永远在下方 */
const flipped = computed(() => mode.value === 'online' && room.seat.value === BLACK)

const displayCells = computed(() =>
  Array.from({ length: CELLS }, (_, index) => ({
    index,
    row: flipped.value ? ROWS - 1 - rowOf(index) : rowOf(index),
    col: flipped.value ? COLS - 1 - colOf(index) : colOf(index)
  }))
)

const canPlay = computed(() => {
  if (activeWinner.value !== 0) return false
  if (mode.value === 'local') return true
  if (room.seat.value === 0) return false
  if (onlineState.value.waiting) return false
  return onlineState.value.turn === room.seat.value
})

const targets = computed(() => {
  const from = selection.value
  if (from < 0) return []
  if (mode.value === 'online') return onlineLegal.value.get(from) || []
  return legalTargetsOf(activeBoard.value.slice(), from)
})

const sideToMove = computed(() => (mode.value === 'online' ? room.seat.value : turn.value))

/** 被将军的一方：终局后轮走方仍记在胜方，要用 winner 反推，否则高亮会落到胜方帅上 */
const checkedKing = computed(() => {
  let side = 0
  if (mode.value === 'online') {
    if (!onlineState.value.check) return -1
    side = onlineState.value.winner ? 3 - onlineState.value.winner : (onlineState.value.turn || RED)
  } else {
    const snapshot = board.value.slice()
    side = winner.value ? 3 - winner.value : turn.value
    if (!inCheck(snapshot, side)) return -1
  }
  return findKing(activeBoard.value.slice(), side)
})

function clickPoint(index) {
  if (!canPlay.value) return
  const piece = activeBoard.value[index]
  const mover = sideToMove.value

  if (selection.value >= 0) {
    if (index === selection.value) {
      selection.value = -1
      return
    }
    if (targets.value.includes(index)) {
      play(selection.value, index)
      return
    }
    if (piece && colorOf(piece) === mover) {
      selection.value = index
      return
    }
    selection.value = -1
    return
  }

  if (piece && colorOf(piece) === mover) {
    selection.value = index
  }
}

function play(from, to) {
  if (mode.value === 'online') {
    playOnline(from, to)
    return
  }
  applyLocal(from, to)
  selection.value = -1
}

async function playOnline(from, to) {
  if (busy.value) return
  busy.value = true
  const moved = await room.move({ from: String(from), to: String(to) })
  busy.value = false
  if (moved) selection.value = -1
}

function switchMode(next) {
  if (mode.value === next) return
  selection.value = -1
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
  selection.value = -1
  await room.restart()
}

function reset() {
  requestRestart()
}

/* ==================== 展示 ==================== */
const seatText = computed(() => {
  if (room.seat.value === RED) return '红方'
  if (room.seat.value === BLACK) return '黑方'
  return '旁观'
})

const seatClass = computed(() => (room.seat.value === RED ? 'xq-red-text' : (room.seat.value === BLACK ? 'xq-black-text' : '')))

const opponentText = computed(() => {
  if (room.seat.value === RED) return onlineState.value.black || '等待中'
  if (room.seat.value === BLACK) return onlineState.value.red || '等待中'
  return `${onlineState.value.red || '空'} / ${onlineState.value.black || '空'}`
})

const statusText = computed(() => {
  if (!room.online.value) return '连接中'
  if (room.seat.value === 0) return '满员旁观'
  if (onlineState.value.waiting) return '等对手'
  if (onlineState.value.winner !== 0) return '已结束'
  return onlineState.value.turn === room.seat.value ? '你的回合' : '对手思考'
})

const turnText = computed(() => (activeWinner.value !== 0 ? '本局结束' : sideName(activeTurn.value)))

const turnClass = computed(() => (activeTurn.value === RED ? 'xq-red-text' : 'xq-black-text'))

const resultText = computed(() => {
  const who = activeWinner.value
  if (who === 0) return ''
  const survivors = 16 - (who === RED ? activeCapturedBlack.value : activeCapturedRed.value)
  const base = `${sideName(who)}获胜，存活 ${survivors} 子`
  if (mode.value === 'online' && room.seat.value !== 0) {
    return `${base} — ${who === room.seat.value ? '你赢了' : '你输了'}`
  }
  return base
})

const noticeText = computed(() => (mode.value === 'online' ? onlineState.value.notice : localNotice.value))

function isHint(index) {
  return selection.value >= 0 && targets.value.includes(index)
}

function pointClass(cell) {
  const classes = ['xq-point']
  const piece = activeBoard.value[cell.index]
  if (piece) classes.push('has-piece')
  if (cell.index === selection.value) classes.push('is-selected')
  if (cell.index === activeLastFrom.value || cell.index === activeLastTo.value) classes.push('is-last')
  if (cell.index === checkedKing.value) classes.push('is-checked')
  if (isHint(cell.index)) classes.push(piece ? 'is-target-capture' : 'is-target')
  return classes
}

function pointStyle(cell) {
  return {
    left: `${((MARGIN + cell.col) / W) * 100}%`,
    top: `${((MARGIN + cell.row) / H) * 100}%`,
    width: `${(POINT / W) * 100}%`
  }
}

function ariaLabel(index) {
  const piece = activeBoard.value[index]
  const position = `第${rowOf(index) + 1}行第${colOf(index) + 1}列`
  if (!piece) return `空位 ${position}`
  const label = PIECE_LABELS[colorOf(piece)][typeOf(piece)]
  return `${colorOf(piece) === RED ? '红' : '黑'}${label} ${position}`
}

onUnmounted(() => {
  room.stopPolling()
})

defineExpose({ reset })
</script>

<template>
  <div class="xiangqi">
    <div class="gomoku-modes">
      <button class="gomoku-mode" :class="{ on: mode === 'local' }" @click="switchMode('local')">本地双人</button>
      <button class="gomoku-mode" :class="{ on: mode === 'online' }" @click="switchMode('online')">联机对战</button>
    </div>

    <div v-if="mode === 'local'" class="game-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">当前走棋</span>
        <strong class="game-stat-value" :class="turnClass">{{ turnText }}</strong>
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
        <strong class="game-stat-value" :class="seatClass">{{ seatText }}</strong>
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

    <div class="xq-stage">
      <div class="xq-board" :style="{ backgroundImage: `url(${WOOD_URL})` }" data-egg-ignore>
        <svg class="xq-grid" :viewBox="VIEW_BOX" preserveAspectRatio="none" aria-hidden="true">
          <rect
            class="xq-border"
            :x="0.2" :y="0.2" :width="W - 0.4" :height="H - 0.4" rx="0.05"
          />
          <line
            v-for="(y, i) in H_LINES" :key="`h${i}`" class="xq-line"
            :x1="MARGIN" :y1="y" :x2="MARGIN + 8" :y2="y"
          />
          <line
            v-for="(line, i) in V_LINES" :key="`v${i}`" class="xq-line"
            :x1="line.x" :y1="line.y1" :x2="line.x" :y2="line.y2"
          />
          <line
            v-for="(line, i) in PALACE_LINES" :key="`p${i}`" class="xq-line"
            :x1="line.x1" :y1="line.y1" :x2="line.x2" :y2="line.y2"
          />
          <path v-for="(d, i) in MARKERS" :key="`m${i}`" class="xq-mark" :d="d" />
          <text class="xq-river" :x="MARGIN + 2" :y="MARGIN + 4.52" text-anchor="middle" dominant-baseline="middle">楚 河</text>
          <text class="xq-river" :x="MARGIN + 6" :y="MARGIN + 4.52" text-anchor="middle" dominant-baseline="middle">汉 界</text>
        </svg>

        <button
          v-for="cell in displayCells"
          :key="cell.index"
          class="xq-point"
          :class="pointClass(cell)"
          :style="pointStyle(cell)"
          :aria-label="ariaLabel(cell.index)"
          @click="clickPoint(cell.index)"
        >
          <img
            v-if="activeBoard[cell.index]"
            class="xq-piece"
            :src="PIECE_SRC[activeBoard[cell.index]]"
            :alt="ariaLabel(cell.index)"
            draggable="false"
          />
          <i v-else-if="isHint(cell.index)" class="xq-hint"></i>
        </button>
      </div>
    </div>

    <div class="xq-tally">
      <span class="xq-side xq-red-text">红 吃 {{ activeCapturedRed }} 子</span>
      <span class="xq-side xq-black-text">黑 吃 {{ activeCapturedBlack }} 子</span>
    </div>

    <template v-if="mode === 'local'">
      <p v-if="winner !== 0" class="game-notice">{{ resultText }}</p>
      <p v-else-if="localNotice" class="hint">{{ localNotice }}</p>
      <p class="hint">点自己的棋子选中，再点落点走子；红先黑后，被将军必须应将</p>
    </template>

    <template v-else>
      <p v-if="room.error.value" class="game-notice gomoku-error">{{ room.error.value }}</p>
      <p v-else-if="resultText" class="game-notice">{{ resultText }}</p>
      <p v-else-if="onlineState.waiting && room.seat.value !== 0" class="game-notice">
        等人进来就能开局 — 把页面发给朋友，他打开自动坐黑位
      </p>
      <p v-else-if="room.seat.value === 0" class="game-notice">桌边满员，你正在旁观</p>
      <p v-if="noticeText" class="hint">{{ noticeText }}</p>
      <p class="hint">1 秒同步一次；先进房间执红先手，黑方视角会自动翻转棋盘</p>
    </template>
  </div>
</template>
