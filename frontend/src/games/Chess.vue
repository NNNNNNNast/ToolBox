<script setup>
import { computed, onUnmounted, ref } from 'vue'
import { useOnlineRoom } from '../composables/useOnlineRoom'
import {
  initialState, colorOf, typeOf, fileOf, rankOf, squareName,
  legalMoves, advanceState, findKing, inCheck, PIECE_NAMES
} from './chessRules'

import wP from '../assets/chess/wP.svg'
import wN from '../assets/chess/wN.svg'
import wB from '../assets/chess/wB.svg'
import wR from '../assets/chess/wR.svg'
import wQ from '../assets/chess/wQ.svg'
import wK from '../assets/chess/wK.svg'
import bP from '../assets/chess/bP.svg'
import bN from '../assets/chess/bN.svg'
import bB from '../assets/chess/bB.svg'
import bR from '../assets/chess/bR.svg'
import bQ from '../assets/chess/bQ.svg'
import bK from '../assets/chess/bK.svg'

const emit = defineEmits(['update:score', 'game-over'])

const PIECES = {
  1: wP, 2: wN, 3: wB, 4: wR, 5: wQ, 6: wK,
  9: bP, 10: bN, 11: bB, 12: bR, 13: bQ, 14: bK
}
const PROMOTIONS = [
  { type: 5, label: '后' },
  { type: 4, label: '车' },
  { type: 3, label: '象' },
  { type: 2, label: '马' }
]

const mode = ref('local')
const localState = ref(initialState())
const localFlipped = ref(false)
const selected = ref(-1)
const pendingPromotion = ref(null)
const busy = ref(false)
const bestScore = ref(0)

const room = useOnlineRoom({ path: '/chess', clientIdKey: 'chess-client' })
const onlineState = computed(() => room.state.value)

const activeBoard = computed(() => {
  if (mode.value === 'online') return onlineState.value.board || Array(64).fill(0)
  return localState.value.board
})
const activeTurn = computed(() => (
  mode.value === 'online' ? onlineState.value.turn || 1 : localState.value.turn
))
const activeWinner = computed(() => (
  mode.value === 'online' ? onlineState.value.winner || 0 : localState.value.winner
))
const activeLastMove = computed(() => (
  mode.value === 'online' ? onlineState.value.lastMove : lastLocalMove.value
))
const lastLocalMove = ref(null)

const flipped = computed(() => (
  mode.value === 'online' ? room.seat.value === 2 : localFlipped.value
))

const canPlay = computed(() => {
  if (mode.value !== 'online') return true
  return room.seat.value !== 0
    && !onlineState.value.waiting
    && onlineState.value.winner === 0
    && onlineState.value.turn === room.seat.value
})

const activeLegal = computed(() => {
  if (mode.value === 'online') return onlineState.value.legal || []
  return legalMoves(localState.value)
})
const visibleLegal = computed(() => (canPlay.value ? activeLegal.value : []))

const targets = computed(() => {
  if (selected.value < 0) return []
  return visibleLegal.value
    .filter((move) => move[0] === selected.value)
    .map((move) => ({ to: move[1], promo: move[2] }))
})

/** 翻转只改渲染顺序，不改棋盘 index */
const displayCells = computed(() => {
  const cells = []
  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      const row = flipped.value ? 7 - r : r
      const col = flipped.value ? 7 - c : c
      cells.push({ index: row * 8 + col, row, col, showFile: r === 7, showRank: c === 0 })
    }
  }
  return cells
})

const checkedKing = computed(() => {
  if (activeWinner.value !== 0) return -1
  if (mode.value === 'online') {
    if (!onlineState.value.check) return -1
    return findKing(activeBoard.value.slice(), activeTurn.value)
  }
  const snapshot = localState.value
  return inCheck(snapshot, snapshot.turn) ? findKing(snapshot.board, snapshot.turn) : -1
})

function pieceSrc(piece) {
  return PIECES[piece] || ''
}

function pieceName(piece) {
  if (!piece) return ''
  const color = colorOf(piece) === 1 ? '白' : '黑'
  return color + PIECE_NAMES[piece]
}

function squareClass(index) {
  const classes = []
  const cell = displayCells.value.find((item) => item.index === index)
  if (cell && (cell.row + cell.col) % 2 === 1) classes.push('dark')
  if (index === selected.value) classes.push('selected')
  if (targets.value.some((item) => item.to === index)) classes.push('target')
  if (activeBoard.value[index] && targets.value.some((item) => item.to === index)) classes.push('capture')
  if (activeLastMove.value && (index === activeLastMove.value[0] || index === activeLastMove.value[1])) {
    classes.push('last')
  }
  if (index === checkedKing.value) classes.push('checked')
  return classes
}

function handleClick(index) {
  const target = targets.value.find((item) => item.to === index)
  if (target) {
    if (target.promo !== 0) {
      pendingPromotion.value = { from: selected.value, to: index }
      return
    }
    commitMove(selected.value, index, 0)
    return
  }
  const piece = activeBoard.value[index]
  if (piece && colorOf(piece) === activeTurn.value && canPlay.value) {
    selected.value = index
  } else {
    selected.value = -1
  }
}

async function commitMove(from, to, promo) {
  selected.value = -1
  if (mode.value === 'online') {
    if (busy.value) return
    busy.value = true
    await room.send('move', { from: String(from), to: String(to), promo: String(promo) })
    busy.value = false
    return
  }
  const next = advanceState(localState.value, [from, to, promo])
  lastLocalMove.value = [from, to, promo]
  localState.value = next
  if (next.winner !== 0 && next.winner !== 3) {
    const survivors = next.board.filter((piece) => colorOf(piece) === next.winner).length
    if (survivors > bestScore.value) {
      bestScore.value = survivors
      emit('update:score', survivors)
    }
    emit('game-over', bestScore.value)
  }
}

function choosePromotion(type) {
  const move = pendingPromotion.value
  pendingPromotion.value = null
  if (move) commitMove(move.from, move.to, type)
}

function resetLocal() {
  localState.value = initialState()
  lastLocalMove.value = null
  selected.value = -1
  pendingPromotion.value = null
}

function clearAll() {
  resetLocal()
  bestScore.value = 0
  emit('update:score', 0)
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

function switchMode(next) {
  if (mode.value === next) return
  if (mode.value === 'online') room.leave()
  selected.value = -1
  pendingPromotion.value = null
  mode.value = next
  if (next === 'online') room.enter()
}

const seatText = computed(() => {
  if (room.seat.value === 1) return '白方'
  if (room.seat.value === 2) return '黑方'
  return '旁观'
})

const opponentText = computed(() => {
  if (room.seat.value === 1) return onlineState.value.black || '等待中'
  if (room.seat.value === 2) return onlineState.value.white || '等待中'
  return `${onlineState.value.white || '空'} / ${onlineState.value.black || '空'}`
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
  if (who === 3) return '本局和棋'
  const base = `${who === 1 ? '白方' : '黑方'}获胜`
  if (mode.value === 'local' || room.seat.value === 0) return base
  return base + (who === room.seat.value ? ' — 你赢了' : ' — 你输了')
})

const turnText = computed(() => (activeTurn.value === 1 ? '白方' : '黑方'))
const moveNumber = computed(() => (
  mode.value === 'online' ? onlineState.value.fullmove || 1 : localState.value.fullmove
))
const localNotice = computed(() => {
  if (mode.value !== 'local' || activeWinner.value !== 0) return ''
  return inCheck(localState.value, localState.value.turn) ? '将军！必须应将' : ''
})

onUnmounted(() => {
  room.stopPolling()
})

defineExpose({ reset })
</script>

<template>
  <div class="chess" data-egg-ignore>
    <div class="gomoku-modes">
      <button class="gomoku-mode" :class="{ on: mode === 'local' }" @click="switchMode('local')">本地双人</button>
      <button class="gomoku-mode" :class="{ on: mode === 'online' }" @click="switchMode('online')">联机对战</button>
    </div>

    <div v-if="mode === 'local'" class="game-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">当前走子</span>
        <strong class="game-stat-value">{{ turnText }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">回合</span>
        <strong class="game-stat-value">{{ moveNumber }}</strong>
      </div>
      <div class="btn-row">
        <button class="btn btn-sm" @click="localFlipped = !localFlipped">翻盘</button>
        <button class="btn btn-sm" @click="resetLocal">重开一局</button>
        <button class="btn btn-sm btn-secondary" @click="clearAll">清空记录</button>
      </div>
    </div>

    <div v-else class="game-stat-row gomoku-online-bar">
      <div class="game-stat">
        <span class="game-stat-label">你的位置</span>
        <strong class="game-stat-value">{{ seatText }}</strong>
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

    <div class="chess-wrap">
      <div class="chess-board" :class="{ 'is-locked': !canPlay || selected < 0 }">
        <div
          v-for="cell in displayCells"
          :key="cell.index"
          class="chess-square"
          :class="squareClass(cell.index)"
          @click="handleClick(cell.index)"
        >
          <span v-if="cell.showRank" class="chess-coord rank">{{ rankOf(cell.index) }}</span>
          <span v-if="cell.showFile" class="chess-coord file">{{ fileOf(cell.index) }}</span>
          <img
            v-if="activeBoard[cell.index]"
            class="chess-piece"
            :src="pieceSrc(activeBoard[cell.index])"
            :alt="pieceName(activeBoard[cell.index])"
            draggable="false"
          >
        </div>
      </div>

      <div v-if="pendingPromotion" class="chess-promotion">
        <p class="hint">选择升变的棋子</p>
        <div class="chess-promotion-row">
          <button
            v-for="item in PROMOTIONS"
            :key="item.type"
            class="chess-promotion-btn"
            :title="item.label"
            @click="choosePromotion(item.type)"
          >
            <img :src="activeTurn === 1 ? PIECES[item.type] : PIECES[item.type | 8]" :alt="item.label">
            <span>{{ item.label }}</span>
          </button>
        </div>
      </div>
    </div>

    <div v-if="resultText" class="game-notice">{{ resultText }}</div>
    <p v-if="localNotice" class="game-notice">{{ localNotice }}</p>
    <p v-if="mode === 'online' && room.error.value" class="game-notice gomoku-error">{{ room.error.value }}</p>
    <p v-if="mode === 'online' && onlineState.notice" class="hint">{{ onlineState.notice }}</p>

    <p class="hint">
      {{ mode === 'local'
        ? '点自己的棋子选中，再点亮起的格子走子；白先黑后，兵到底线可选升变'
        : '两人到齐即可开局，座位 1 执白；1 秒同步一次，掉线本局作废' }}
    </p>
    <p class="hint">棋子素材：Kadagaden/chess-pieces（Kaneo 套件，CC BY 4.0）</p>
  </div>
</template>
