<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useOnlineRoom } from '../composables/useOnlineRoom'
import {
  BOMB, ROCKET, TYPE_NAMES, beats, cardFace, isRed, parseCombo, sortHand, suggestPlays
} from './doudizhuRules'

const emit = defineEmits(['update:score', 'game-over'])

const mode = ref('local')
const busy = ref(false)
const selected = ref([])
const hintNotice = ref('')
let hintKey = ''
let hintCursor = 0
const room = useOnlineRoom({ path: '/doudizhu', clientIdKey: 'doudizhu-client-id' })
const online = computed(() => room.state.value)
const onlineName = ref(room.nickname.value)

const BEST_KEY = 'game-best-doudizhu'
const bestMultiple = ref(loadBest())

function loadBest() {
  try {
    return Number(localStorage.getItem(BEST_KEY)) || 0
  } catch {
    return 0
  }
}

/* ==================== 本地三人 ==================== */

function shuffledDeck() {
  const deck = Array.from({ length: 54 }, (_, i) => i)
  for (let i = deck.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    const swap = deck[i]
    deck[i] = deck[j]
    deck[j] = swap
  }
  return deck
}

function newLocalGame(startSeat = 1) {
  const deck = shuffledDeck()
  selected.value = []
  return {
    hands: [
      null,
      sortHand(deck.slice(0, 17)),
      sortHand(deck.slice(17, 34)),
      sortHand(deck.slice(34, 51))
    ],
    bottom: sortHand(deck.slice(51, 54)),
    phase: 1,
    turn: startSeat,
    startSeat,
    landlord: 0,
    calling: true,
    robCount: 0,
    revealed: [false, false, false, false],
    bidCount: 0,
    lastCards: [],
    lastCombo: null,
    lastPlayer: 0,
    passCount: 0,
    multiplier: 1,
    winner: 0,
    winningSeat: 0,
    playedCount: [0, 0, 0, 0],
    notice: '发牌完成，依次叫地主'
  }
}

const local = ref(newLocalGame())

function nextSeat(seat) {
  return seat === 3 ? 1 : seat + 1
}

function localFinish(seat) {
  const state = local.value
  state.winner = seat === state.landlord ? 1 : 2
  state.winningSeat = seat
  state.phase = 3
  let spring = false
  if (state.winner === 1) {
    spring = state.playedCount[1] === 0 && state.playedCount[2] === 0
  } else if (state.playedCount[state.landlord] === 1) {
    spring = true
  }
  if (spring) state.multiplier *= 2
  state.notice = (state.winner === 1 ? '地主' : '农民') + '获胜'
    + (spring ? (state.winner === 1 ? '，春天翻倍' : '，反春翻倍') : '')
  if (state.multiplier > bestMultiple.value) {
    bestMultiple.value = state.multiplier
    try {
      localStorage.setItem(BEST_KEY, String(state.multiplier))
    } catch {
      // 隐私模式下记不住最高倍数，不影响本局
    }
    emit('update:score', state.multiplier)
  }
  emit('game-over', bestMultiple.value)
}

function localBid(want) {
  const state = local.value
  if (state.phase !== 1) return
  const seat = state.turn
  if (state.calling) {
    if (want) {
      state.landlord = seat
      state.calling = false
      state.robCount = 0
      state.turn = nextSeat(seat)
      state.notice = `玩家${seat}叫地主，其余玩家可抢地主`
      return
    }
    state.bidCount++
    if (state.bidCount >= 3) {
      const next = nextSeat(state.startSeat)
      local.value = newLocalGame(next)
      local.value.notice = '三人都不叫，重新发牌'
      return
    }
    state.notice = `玩家${seat}不叫`
    state.turn = nextSeat(seat)
    return
  }
  state.robCount++
  if (want) {
    state.landlord = seat
    state.multiplier *= 2
    state.notice = `玩家${seat}抢地主，倍数 ×2`
  } else {
    state.notice = `玩家${seat}不抢`
  }
  if (state.robCount >= 2) {
    const landlord = state.landlord
    state.hands[landlord] = sortHand([...state.hands[landlord], ...state.bottom])
    state.phase = 2
    state.turn = landlord
    state.notice = `玩家${landlord}当了地主，底牌已亮出`
      + (state.multiplier > 1 ? `，当前 ${state.multiplier} 倍` : '')
    return
  }
  state.turn = nextSeat(seat)
}

function localReveal() {
  const state = local.value
  if (state.revealed[state.turn]) return
  if (state.phase === 2 && state.playedCount.slice(1).some((count) => count > 0)) return
  state.revealed[state.turn] = true
  state.multiplier *= 2
  state.notice = `玩家${state.turn}明牌，倍数 ×2`
}

function localPlay(cards) {
  const state = local.value
  if (state.phase !== 2) return
  hintNotice.value = ''
  const combo = parseCombo(cards)
  if (!combo) {
    state.notice = '这不是合法的牌型'
    return
  }
  if (!beats(state.lastCombo, combo)) {
    state.notice = '压不过上家的牌'
    return
  }
  const picked = new Set(cards)
  state.hands[state.turn] = sortHand(state.hands[state.turn].filter((card) => !picked.has(card)))
  state.playedCount[state.turn]++
  if (combo.type === BOMB || combo.type === ROCKET) state.multiplier *= 2
  state.lastCards = sortHand(cards)
  state.lastCombo = combo
  state.lastPlayer = state.turn
  state.passCount = 0
  state.notice = ''
  selected.value = []
  if (state.hands[state.turn].length === 0) {
    localFinish(state.turn)
  } else {
    state.turn = nextSeat(state.turn)
  }
}

function localPass() {
  const state = local.value
  if (state.phase !== 2) return
  hintNotice.value = ''
  if (!state.lastCombo) {
    state.notice = '你是这一轮首发，必须出牌'
    return
  }
  const passer = state.turn
  state.passCount++
  if (state.passCount >= 2) {
    state.lastCombo = null
    state.lastCards = []
    state.passCount = 0
    state.turn = state.lastPlayer
    state.notice = `玩家${passer}不出，玩家${state.lastPlayer}重新出牌`
  } else {
    state.turn = nextSeat(state.turn)
    state.notice = `玩家${passer}不出`
  }
  selected.value = []
}

/* ==================== 联机 ==================== */

const st = computed(() => online.value || {})

const view = computed(() => {
  if (mode.value === 'local') {
    const state = local.value
    return {
      phase: state.phase,
      hand: state.hands[state.phase === 3 ? state.winningSeat : state.turn] || [],
      handCount: [state.hands[1].length, state.hands[2].length, state.hands[3].length],
      players: ['玩家1', '玩家2', '玩家3'],
      bottom: state.bottom,
      bottomRevealed: state.landlord !== 0,
      calling: state.calling,
      revealed: state.revealed,
      revealedHands: state.revealed.map((on, seat) => (on ? state.hands[seat] || [] : [])),
      playedCount: state.playedCount,
      turn: state.turn,
      landlord: state.landlord,
      lastCards: state.lastCards,
      lastPlayer: state.lastPlayer,
      passCount: state.passCount,
      multiplier: state.multiplier,
      winner: state.winner,
      winningSeat: state.winningSeat,
      notice: state.notice,
      seat: state.turn,
      waiting: false
    }
  }
  return {
    phase: st.value.phase || 0,
    hand: st.value.hand || [],
    handCount: st.value.handCount || [0, 0, 0],
    players: st.value.players || ['玩家1', '玩家2', '玩家3'],
    bottom: st.value.bottom || [],
    bottomRevealed: !!st.value.bottomRevealed,
    calling: st.value.calling !== false,
    revealed: st.value.revealed || [false, false, false, false],
    revealedHands: st.value.revealedHands || [],
    playedCount: st.value.playedCount || [0, 0, 0, 0],
    turn: st.value.turn || 0,
    landlord: st.value.landlord || 0,
    lastCards: st.value.lastCards || [],
    lastPlayer: st.value.lastPlayer || 0,
    passCount: st.value.passCount || 0,
    multiplier: st.value.multiplier || 1,
    winner: st.value.winner || 0,
    winningSeat: st.value.winningSeat || 0,
    notice: st.value.notice || '',
    seat: room.seat.value,
    waiting: !!st.value.waiting
  }
})

const canBid = computed(() => view.value.phase === 1 && view.value.turn === view.value.seat && view.value.seat !== 0)
const canAct = computed(() => view.value.phase === 2 && view.value.turn === view.value.seat
  && view.value.seat !== 0 && !busy.value)
const canReveal = computed(() => {
  const seat = view.value.seat
  if (!seat || view.value.revealed[seat]) return false
  if (view.value.playedCount.slice(1).some((count) => count > 0)) return false
  return (view.value.phase === 1 && canBid.value) || (view.value.phase === 2 && canAct.value)
})

function toggleCard(card) {
  if (!canAct.value) return
  hintNotice.value = ''
  const index = selected.value.indexOf(card)
  if (index >= 0) selected.value.splice(index, 1)
  else selected.value.push(card)
}

async function playSelected() {
  if (!canAct.value) return
  hintNotice.value = ''
  if (!selected.value.length) {
    if (mode.value === 'local') local.value.notice = '请先选牌'
    else room.error.value = '请先选牌'
    return
  }
  const cards = sortHand(selected.value)
  if (mode.value === 'local') {
    localPlay(cards)
    return
  }
  busy.value = true
  const ok = await room.send('play', { cards: cards.join(',') })
  busy.value = false
  if (ok) selected.value = []
}

function bidWant(want) {
  if (!canBid.value) return
  if (mode.value === 'local') localBid(want)
  else room.send('bid', { want: String(want) })
}

function passTurn() {
  if (!canAct.value) return
  hintNotice.value = ''
  if (mode.value === 'local') localPass()
  else room.send('pass')
}

function reveal() {
  if (!canReveal.value) return
  hintNotice.value = ''
  if (mode.value === 'local') localReveal()
  else room.send('reveal')
}

function showHint() {
  if (!canAct.value) return
  const cards = view.value.hand
  const lastCards = view.value.lastCards
  const key = `${cards.join(',')}|${lastCards.join(',')}`
  const options = suggestPlays(cards, lastCards)
  if (!options.length) {
    hintCursor = 0
    hintNotice.value = '没有能压过的牌，可以点「不出」'
    selected.value = []
    return
  }
  hintCursor = key === hintKey ? (hintCursor + 1) % options.length : 0
  hintKey = key
  hintNotice.value = options.length > 1 ? `已给出第 ${hintCursor + 1}/${options.length} 个建议，再点切换` : ''
  selected.value = options[hintCursor].slice()
}

function requestRestart() {
  hintNotice.value = ''
  if (mode.value === 'local') {
    const next = nextSeat(local.value.startSeat)
    local.value = newLocalGame(next)
    return
  }
  if (room.seat.value === 0) {
    room.error.value = '旁观者不能开局'
    return
  }
  room.restart()
}

function switchMode(next) {
  hintNotice.value = ''
  if (mode.value === next) return
  if (mode.value === 'online') room.leave()
  mode.value = next
  if (next === 'online') {
    selected.value = []
    room.enter()
  }
}

function clearAll() {
  bestMultiple.value = 0
  try {
    localStorage.removeItem(BEST_KEY)
  } catch {
    // 忽略隐私模式
  }
  emit('update:score', 0)
}

function reset() {
  requestRestart()
}

onMounted(() => {
  onlineName.value = room.nickname.value
})
watch(room.nickname, (value) => {
  onlineName.value = value
})
onUnmounted(() => {
  // 不主动 leave：刷新时会抢在重新入座之前清掉座位，交给 8 秒心跳更稳
  room.stopPolling()
})

defineExpose({ reset, clearAll })

/* ==================== 展示 ==================== */

const phaseText = computed(() => {
  if (view.value.phase === 0) return '等待开局'
  if (view.value.phase === 1) return view.value.calling ? '叫地主中' : '抢地主中'
  if (view.value.phase === 2) return '出牌中'
  return '已结束'
})

const turnText = computed(() => {
  if (!view.value.turn) return '—'
  const seat = view.value.turn
  if (mode.value === 'online' && room.seat.value === seat) return '你'
  return mode.value === 'local' ? `玩家${seat}` : (view.value.players[seat - 1] || `玩家${seat}`)
})

const seatRole = computed(() => {
  const roles = ['', '', '', '']
  for (let seat = 1; seat <= 3; seat++) {
    roles[seat] = view.value.landlord === seat ? '地主' : '农民'
  }
  return roles
})

const lastComboName = computed(() => {
  const combo = parseCombo(view.value.lastCards)
  return combo ? TYPE_NAMES[combo.type] : ''
})

const resultText = computed(() => {
  if (!view.value.winner) return ''
  const side = view.value.winner === 1 ? '地主' : '农民'
  let text = `${side}获胜 · ${view.value.multiplier} 倍`
  if (mode.value === 'online') {
    const mySide = room.seat.value === view.value.landlord ? 1 : 2
    text += mySide === view.value.winner ? ' — 你赢了' : ' — 你输了'
  } else {
    text += ` — 玩家${view.value.winningSeat}`
  }
  return text
})

const noticeText = computed(() => {
  if (hintNotice.value) return hintNotice.value
  if (mode.value === 'online' && room.error.value) return room.error.value
  return view.value.notice || ''
})

watch(
  () => [view.value.phase, view.value.turn, view.value.lastCards.join(',')].join('|'),
  () => {
    hintNotice.value = ''
    hintCursor = 0
  }
)
</script>

<template>
  <div class="dd" data-egg-ignore>
    <div class="gomoku-modes">
      <button class="gomoku-mode" :class="{ on: mode === 'local' }" @click="switchMode('local')">本地三人</button>
      <button class="gomoku-mode" :class="{ on: mode === 'online' }" @click="switchMode('online')">联机对战</button>
    </div>

    <div class="game-stat-row dd-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">阶段</span>
        <strong class="game-stat-value">{{ phaseText }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">当前操作</span>
        <strong class="game-stat-value">{{ turnText }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">倍数</span>
        <strong class="game-stat-value">{{ view.multiplier }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">最高倍数</span>
        <strong class="game-stat-value">{{ bestMultiple }}</strong>
      </div>
      <div class="btn-row">
        <button class="btn btn-sm" @click="requestRestart">重新发牌</button>
        <button class="btn btn-sm btn-secondary" @click="clearAll">清空记录</button>
      </div>
    </div>

    <div v-if="mode === 'online'" class="dd-online-bar">
      <span class="dd-online-name">
        {{ room.seat.value === 0 ? '旁观中' : `座位 ${room.seat.value} · ${view.players[room.seat.value - 1]}` }}
      </span>
      <input v-model="onlineName" class="input dd-name-input" maxlength="16" placeholder="昵称" />
      <button class="btn btn-sm btn-secondary" @click="room.setName(onlineName)">换名重进</button>
      <button class="btn btn-sm btn-secondary" @click="switchMode('local')">离开房间</button>
    </div>

    <div class="dd-seats">
      <div
        v-for="seat in 3"
        :key="seat"
        class="dd-seat"
        :class="{ 'is-turn': view.turn === seat && view.winner === 0, 'is-landlord': view.landlord === seat }"
      >
        <div class="dd-seat-head">
          <strong>{{ view.players[seat - 1] || `玩家${seat}` }}</strong>
          <span v-if="mode === 'online' && room.seat.value === seat" class="dd-tag">你</span>
          <span v-if="view.revealed[seat]" class="dd-tag">明牌</span>
        </div>
        <div class="dd-seat-meta">
          <span>{{ seatRole[seat] }}</span>
          <span>{{ view.handCount[seat - 1] }} 张</span>
        </div>
        <div v-if="view.revealedHands[seat] && view.revealedHands[seat].length" class="dd-mini-cards dd-revealed-cards">
          <span
            v-for="card in view.revealedHands[seat]"
            :key="card"
            class="dd-card dd-card-mini"
            :class="{ red: isRed(card) }"
          >{{ cardFace(card) }}</span>
        </div>
      </div>
    </div>

    <div class="dd-table">
      <div class="dd-bottom">
        <span class="dd-label">底牌</span>
        <div class="dd-mini-cards">
          <span
            v-for="card in view.bottom"
            :key="card"
            class="dd-card dd-card-mini"
            :class="{ red: isRed(card), hidden: !view.bottomRevealed }"
          >{{ view.bottomRevealed ? cardFace(card) : '◆' }}</span>
          <span v-if="!view.bottom.length" class="dd-muted">待发牌</span>
        </div>
      </div>

      <div class="dd-center">
        <template v-if="view.lastCards.length">
          <span class="dd-label">{{ view.players[view.lastPlayer - 1] || `玩家${view.lastPlayer}` }} 出牌 · {{ lastComboName }}</span>
          <div class="dd-mini-cards">
            <span
              v-for="card in view.lastCards"
              :key="card"
              class="dd-card dd-card-mini"
              :class="{ red: isRed(card) }"
            >{{ cardFace(card) }}</span>
          </div>
        </template>
        <span v-else class="dd-muted">{{ view.passCount ? '本轮已有人不出' : '等待出牌' }}</span>
      </div>

      <p v-if="resultText" class="game-notice dd-result">{{ resultText }}</p>
      <p v-if="noticeText" class="dd-notice">{{ noticeText }}</p>
      <p v-if="mode === 'online' && view.waiting && room.seat.value !== 0" class="dd-notice">
        还差人 — 把链接发给朋友，三人到齐自动发牌
      </p>
      <p v-if="mode === 'online' && room.seat.value === 0" class="dd-notice">满员旁观中，只能看热闹</p>
    </div>

    <div class="dd-hand" :class="{ 'is-locked': !canAct && view.phase === 2 }">
      <div class="dd-hand-head">
        <span class="dd-label">{{ mode === 'local' ? `玩家${view.seat}的手牌` : '我的手牌' }}</span>
        <span class="dd-muted">{{ view.hand.length }} 张</span>
      </div>
      <div class="dd-cards">
        <button
          v-for="card in view.hand"
          :key="card"
          class="dd-card"
          :class="{ red: isRed(card), selected: selected.includes(card), disabled: !canAct }"
          :disabled="!canAct"
          @click="toggleCard(card)"
        >{{ cardFace(card) }}</button>
        <span v-if="!view.hand.length" class="dd-muted">暂无手牌</span>
      </div>
    </div>

    <div class="btn-row dd-actions">
      <template v-if="view.phase === 1">
        <template v-if="view.calling">
          <button class="btn" :disabled="!canBid" @click="bidWant(1)">叫地主</button>
          <button class="btn btn-secondary" :disabled="!canBid" @click="bidWant(0)">不叫</button>
        </template>
        <template v-else>
          <button class="btn" :disabled="!canBid" @click="bidWant(1)">抢地主</button>
          <button class="btn btn-secondary" :disabled="!canBid" @click="bidWant(0)">不抢</button>
        </template>
        <button class="btn btn-ghost" :disabled="!canReveal" @click="reveal">明牌 ×2</button>
      </template>
      <template v-else-if="view.phase === 2">
        <button class="btn" :disabled="!canAct || !selected.length" @click="playSelected">
          {{ busy ? '出牌中…' : `出牌 (${selected.length})` }}
        </button>
        <button class="btn btn-secondary" :disabled="!canAct" @click="passTurn">不出</button>
        <button class="btn btn-secondary" :disabled="!canAct" @click="showHint">提示</button>
        <button class="btn btn-ghost" :disabled="!selected.length" @click="selected = []">重选</button>
        <button class="btn btn-ghost" :disabled="!canReveal" @click="reveal">明牌 ×2</button>
      </template>
      <template v-else>
        <button class="btn" @click="requestRestart">再来一局</button>
      </template>
    </div>

    <p class="hint">
      支持单张、对子、三张、三带一/二、顺子、连对、飞机（含带翅膀）、四带二/两对、炸弹、王炸。
      叫地主后其余两人可抢地主（每次 ×2），首出前可明牌（×2）；炸弹与王炸翻倍，春天再翻一倍。
      「提示」会循环给出可压过的牌，不自动出牌。本地模式轮流使用同一块屏幕，只显示当前玩家手牌。
    </p>
  </div>
</template>
