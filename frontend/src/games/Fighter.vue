<script setup>
import { onMounted, onUnmounted, ref } from 'vue'

const emit = defineEmits(['update:score', 'game-over'])

const STAGE_W = 1000
const STAGE_H = 340
const MAX_HP = 100
const MOVE_V = 0.30
const JUMP_V = 0.62
const GRAVITY = 0.0022
const BODY_GAP = 84

const CONTROLS = [
  { left: 'KeyA', right: 'KeyD', jump: 'KeyW', guard: 'KeyS', light: 'KeyJ', heavy: 'KeyK' },
  { left: 'ArrowLeft', right: 'ArrowRight', jump: 'ArrowUp', guard: 'ArrowDown', light: 'KeyN', heavy: 'KeyM' }
]
const ALL_CODES = new Set([...Object.values(CONTROLS[0]), ...Object.values(CONTROLS[1])])
const ATTACKS = {
  light: { damage: 8, range: 116, duration: 240, cooldown: 300, startup: 55 },
  heavy: { damage: 16, range: 150, duration: 400, cooldown: 620, startup: 125 }
}
const TOUCH_KEYS = [
  [
    { label: '←', code: 'left' }, { label: '→', code: 'right' }, { label: '跳', code: 'jump' },
    { label: '防', code: 'guard' }, { label: '轻', code: 'light' }, { label: '重', code: 'heavy' }
  ],
  [
    { label: '←', code: 'left' }, { label: '→', code: 'right' }, { label: '跳', code: 'jump' },
    { label: '防', code: 'guard' }, { label: '轻', code: 'light' }, { label: '重', code: 'heavy' }
  ]
]

const fighters = ref([makeFighter(1), makeFighter(2)])
const phase = ref('fight')
const round = ref(1)
const roundWinner = ref(0)
const matchWinner = ref(0)
const streak = ref(0)
const bestStreak = ref(0)
const effects = ref([])

const pressed = new Set()
let raf = 0
let timer = 0
let lastTime = 0
let effectSeq = 0

function makeFighter(id) {
  return {
    id,
    x: id === 1 ? 330 : 670,
    y: 0,
    vy: 0,
    face: id === 1 ? 1 : -1,
    hp: MAX_HP,
    wins: 0,
    state: 'idle',
    attack: null,
    attackAt: 0,
    attackHit: false,
    hitUntil: 0,
    readyAt: 0,
    guard: false,
    jumpHeld: false
  }
}

function startAttack(fighter, kind) {
  const now = performance.now()
  if (phase.value !== 'fight' || fighter.hp <= 0) return
  if (now < fighter.readyAt || now < fighter.hitUntil || fighter.y > 0) return
  fighter.attack = kind
  fighter.attackAt = now
  fighter.attackHit = false
  fighter.readyAt = now + ATTACKS[kind].cooldown
  fighter.guard = false
  fighter.state = 'attack'
}

function press(code, event) {
  if (event && event.cancelable) event.preventDefault()
  pressed.add(code)
  const index = CONTROLS.findIndex((set) => Object.values(set).includes(code))
  if (index === -1) return
  const set = CONTROLS[index]
  if (code === set.light) startAttack(fighters.value[index], 'light')
  if (code === set.heavy) startAttack(fighters.value[index], 'heavy')
}

function release(code, event) {
  if (event && event.cancelable) event.preventDefault()
  pressed.delete(code)
}

function onKeyDown(event) {
  if (event.ctrlKey || event.metaKey || event.altKey) return
  const tag = event.target && event.target.tagName
  if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return
  if (!ALL_CODES.has(event.code)) return
  event.preventDefault()
  if (!event.repeat) press(event.code)
  else pressed.add(event.code)
}

function onKeyUp(event) {
  if (ALL_CODES.has(event.code)) release(event.code)
}

function updateFighter(fighter, controls, dt, now) {
  const enemy = fighters.value[fighter.id === 1 ? 1 : 0]
  fighter.face = enemy.x >= fighter.x ? 1 : -1

  if (fighter.hp > 0) {
    if (now < fighter.hitUntil) {
      fighter.state = 'hit'
      fighter.guard = false
    } else {
      const attack = fighter.attack
      const attacking = attack && now - fighter.attackAt < ATTACKS[attack].duration
      if (!attacking) fighter.attack = null
      fighter.guard = !attacking && pressed.has(controls.guard) && fighter.y === 0

      if (attacking) {
        fighter.state = 'attack'
      } else if (fighter.guard) {
        fighter.state = 'guard'
      } else {
        let direction = 0
        if (pressed.has(controls.left)) direction -= 1
        if (pressed.has(controls.right)) direction += 1
        if (direction !== 0) {
          fighter.x += direction * MOVE_V * dt
          fighter.state = 'walk'
        } else {
          fighter.state = 'idle'
        }
        if (pressed.has(controls.jump)) {
          if (!fighter.jumpHeld && fighter.y === 0) {
            fighter.vy = JUMP_V
            fighter.state = 'jump'
          }
          fighter.jumpHeld = true
        } else {
          fighter.jumpHeld = false
        }
      }
    }

    fighter.y += fighter.vy * dt
    fighter.vy -= GRAVITY * dt
    if (fighter.y <= 0) {
      fighter.y = 0
      fighter.vy = 0
      if (fighter.state === 'jump') fighter.state = 'idle'
    }
    fighter.x = Math.max(45, Math.min(STAGE_W - 45, fighter.x))
  }
}

function resolveAttack(attacker, defender, now) {
  if (!attacker.attack || attacker.attackHit || defender.hp <= 0) return
  const move = ATTACKS[attacker.attack]
  const elapsed = now - attacker.attackAt
  if (elapsed < move.startup || elapsed > move.duration) return

  const distance = (defender.x - attacker.x) * attacker.face
  if (distance < 10 || distance > move.range || Math.abs(defender.y - attacker.y) > 78) return

  const blocked = defender.guard && defender.y === 0
  const damage = blocked ? Math.max(1, Math.round(move.damage * 0.25)) : move.damage
  defender.hp = Math.max(0, defender.hp - damage)
  const knockback = blocked ? 10 : 26
  defender.x += attacker.face * knockback
  attacker.x += attacker.face * knockback * 0.65
  attacker.x = Math.max(45, Math.min(STAGE_W - 45, attacker.x))
  defender.x = Math.max(45, Math.min(STAGE_W - 45, defender.x))
  defender.attack = null
  defender.hitUntil = now + (blocked ? 160 : 260)
  defender.state = 'hit'
  attacker.attackHit = true

  const id = ++effectSeq
  effects.value = [...effects.value, {
    id,
    x: defender.x - attacker.face * 14,
    y: Math.max(attacker.y, defender.y) + 62,
    text: blocked ? '挡' : (attacker.attack === 'heavy' ? '重击' : '击中')
  }]
  window.setTimeout(() => {
    effects.value = effects.value.filter((item) => item.id !== id)
  }, 420)

  if (defender.hp === 0) finishRound(attacker.id)
}

function separateBodies() {
  const first = fighters.value[0]
  const second = fighters.value[1]
  const diff = second.x - first.x
  const distance = Math.abs(diff)
  if (distance >= BODY_GAP) return
  const push = (BODY_GAP - distance) / 2
  const direction = diff >= 0 ? 1 : -1
  first.x = Math.max(45, first.x - push * direction)
  second.x = Math.min(STAGE_W - 45, second.x + push * direction)
}

function tick(now) {
  const dt = Math.min(34, lastTime ? now - lastTime : 16)
  lastTime = now
  if (phase.value === 'fight') {
    updateFighter(fighters.value[0], CONTROLS[0], dt, now)
    updateFighter(fighters.value[1], CONTROLS[1], dt, now)
    separateBodies()
    resolveAttack(fighters.value[0], fighters.value[1], now)
    resolveAttack(fighters.value[1], fighters.value[0], now)
  }
  raf = requestAnimationFrame(tick)
}

function clearTimer() {
  if (timer) {
    window.clearTimeout(timer)
    timer = 0
  }
}

function startRound() {
  fighters.value = [makeFighter(1), makeFighter(2)]
  fighters.value[0].wins = previousWins[0]
  fighters.value[1].wins = previousWins[1]
  phase.value = 'fight'
  roundWinner.value = 0
  effects.value = []
  pressed.clear()
}

let previousWins = [0, 0]

function finishRound(winnerId) {
  if (phase.value !== 'fight') return
  phase.value = 'roundEnd'
  roundWinner.value = winnerId
  previousWins = fighters.value.map((fighter) => fighter.wins)
  previousWins[winnerId - 1] += 1
  fighters.value[winnerId - 1].wins = previousWins[winnerId - 1]
  const loser = fighters.value[winnerId === 1 ? 1 : 0]
  loser.hp = 0
  loser.state = 'ko'
  loser.attack = null
  pressed.clear()

  if (previousWins[winnerId - 1] >= 2) {
    timer = window.setTimeout(() => finishMatch(winnerId), 900)
  } else {
    timer = window.setTimeout(() => {
      round.value += 1
      startRound()
    }, 1400)
  }
}

function finishMatch(winnerId) {
  phase.value = 'matchEnd'
  matchWinner.value = winnerId
  if (winnerId === 1) {
    streak.value += 1
    if (streak.value > bestStreak.value) {
      bestStreak.value = streak.value
      emit('update:score', bestStreak.value)
    }
  } else {
    streak.value = 0
  }
  emit('game-over', bestStreak.value)
}

function reset() {
  clearTimer()
  round.value = 1
  previousWins = [0, 0]
  phase.value = 'fight'
  roundWinner.value = 0
  matchWinner.value = 0
  effects.value = []
  fighters.value = [makeFighter(1), makeFighter(2)]
  pressed.clear()
}

function clearAll() {
  reset()
  streak.value = 0
  bestStreak.value = 0
  emit('update:score', 0)
}

function fighterStyle(fighter) {
  return {
    left: `${(fighter.x / STAGE_W) * 100}%`,
    bottom: `${(fighter.y / STAGE_H) * 100}%`,
    transform: `translateX(-50%) scaleX(${fighter.face})`
  }
}

function fighterClass(fighter) {
  const classes = [`side-${fighter.id}`, `state-${fighter.state}`]
  if (fighter.attack) classes.push(`attack-${fighter.attack}`)
  return classes
}

function effectStyle(effect) {
  return {
    left: `${(effect.x / STAGE_W) * 100}%`,
    bottom: `${(effect.y / STAGE_H) * 100}%`
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeyDown)
  window.addEventListener('keyup', onKeyUp)
  window.addEventListener('blur', clearPressed)
  raf = requestAnimationFrame(tick)
})

function clearPressed() {
  pressed.clear()
}

onUnmounted(() => {
  clearTimer()
  cancelAnimationFrame(raf)
  window.removeEventListener('keydown', onKeyDown)
  window.removeEventListener('keyup', onKeyUp)
  window.removeEventListener('blur', clearPressed)
})

defineExpose({ reset, clearAll })
</script>

<template>
  <div class="fighter">
    <div class="game-stat-row fighter-stat-row">
      <div class="fighter-score">
        <span class="fighter-name side-1-text">玩家一</span>
        <strong class="game-stat-value">{{ fighters[0].hp }}</strong>
        <span class="fighter-pips">
          <i v-for="i in 2" :key="i" class="win-pip" :class="{ on: fighters[0].wins >= i }"></i>
        </span>
      </div>
      <div class="fighter-round">第 {{ round }} 回合</div>
      <div class="fighter-score fighter-score-right">
        <span class="fighter-name side-2-text">玩家二</span>
        <strong class="game-stat-value">{{ fighters[1].hp }}</strong>
        <span class="fighter-pips">
          <i v-for="i in 2" :key="i" class="win-pip" :class="{ on: fighters[1].wins >= i }"></i>
        </span>
      </div>
      <div class="btn-row fighter-actions">
        <button class="btn btn-sm" @click="reset">重开一场</button>
        <button class="btn btn-sm btn-secondary" @click="clearAll">清空连胜</button>
      </div>
    </div>

    <div class="fighter-hp-bars">
      <div class="hp-track"><span class="hp-fill side-1-fill" :style="{ width: fighters[0].hp + '%' }"></span></div>
      <span class="hp-vs">对</span>
      <div class="hp-track"><span class="hp-fill side-2-fill" :style="{ width: fighters[1].hp + '%' }"></span></div>
    </div>

    <div class="fighter-stage">
      <div class="fighter-floor"></div>
      <div
        v-for="fighter in fighters"
        :key="fighter.id"
        class="fighter-body"
        :class="fighterClass(fighter)"
        :style="fighterStyle(fighter)"
      >
        <span class="f-head"></span>
        <span class="f-torso">
          <i class="f-arm f-arm-back"></i>
          <i class="f-arm f-arm-front"></i>
        </span>
        <i class="f-leg f-leg-back"></i>
        <i class="f-leg f-leg-front"></i>
      </div>
      <span
        v-for="effect in effects"
        :key="effect.id"
        class="fighter-effect"
        :style="effectStyle(effect)"
      >{{ effect.text }}</span>
      <div v-if="phase !== 'fight'" class="fighter-overlay">
        <strong v-if="phase === 'roundEnd'">玩家{{ roundWinner }}拿下本回合</strong>
        <strong v-else>玩家{{ matchWinner }}赢得整场</strong>
        <span v-if="phase === 'roundEnd'">准备下一回合…</span>
        <button v-else class="btn" @click="reset">再来一场</button>
      </div>
    </div>

    <div class="fighter-keys">
      <div>
        <strong class="side-1-text">玩家一</strong>
        <span>A / D 移动</span><span>W 跳跃</span><span>S 防御</span><span>J 轻拳</span><span>K 重拳</span>
      </div>
      <div>
        <strong class="side-2-text">玩家二</strong>
        <span>← / → 移动</span><span>↑ 跳跃</span><span>↓ 防御</span><span>N 轻拳</span><span>M 重拳</span>
      </div>
    </div>

    <div class="fighter-touch">
      <div v-for="(set, index) in CONTROLS" :key="index" class="fighter-touch-row">
        <button
          v-for="key in TOUCH_KEYS[index]"
          :key="key.code"
          class="fighter-touch-btn"
          @pointerdown="press(set[key.code], $event)"
          @pointerup="release(set[key.code], $event)"
          @pointercancel="release(set[key.code], $event)"
          @pointerleave="release(set[key.code], $event)"
        >{{ key.label }}</button>
      </div>
    </div>

    <div class="game-stat-row fighter-streak">
      <div class="game-stat">
        <span class="game-stat-label">当前连胜</span>
        <strong class="game-stat-value">{{ streak }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">最高连胜</span>
        <strong class="game-stat-value">{{ bestStreak }}</strong>
      </div>
    </div>
    <p class="hint">三局两胜，玩家一连赢整场记一次连胜；防御可挡掉大部分伤害，跳起时无法出拳。</p>
  </div>
</template>
