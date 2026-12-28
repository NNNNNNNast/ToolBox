<script setup>
import { ref } from 'vue'

const emit = defineEmits(['update:score', 'game-over'])

const nums = ref(newPuzzle())
const expression = ref('')
const streak = ref(0)
const best = ref(0)
const message = ref('')
const feedback = ref('')

function solvable(values) {
  const eps = 1e-6
  function walk(list) {
    if (list.length === 1) return Math.abs(list[0] - 24) < eps
    for (let i = 0; i < list.length; i++) {
      for (let j = 0; j < list.length; j++) {
        if (i === j) continue
        const a = list[i]
        const b = list[j]
        const rest = list.filter((_, index) => index !== i && index !== j)
        const options = [a + b, a - b, a * b]
        if (Math.abs(b) > eps) options.push(a / b)
        for (const value of options) {
          if (walk(rest.concat([value]))) return true
        }
      }
    }
    return false
  }
  return walk(values.slice())
}

function newPuzzle() {
  for (let attempt = 0; attempt < 400; attempt++) {
    const candidate = Array.from({ length: 4 }, () => 1 + Math.floor(Math.random() * 13))
    if (solvable(candidate)) return candidate
  }
  return [3, 3, 8, 8]
}

function tokenize(text) {
  const tokens = []
  const source = text.replace(/\s+/g, '')
  let index = 0
  while (index < source.length) {
    const char = source[index]
    if (/[0-9]/.test(char)) {
      let digits = ''
      while (index < source.length && /[0-9]/.test(source[index])) {
        digits += source[index]
        index++
      }
      tokens.push({ type: 'number', value: Number(digits) })
    } else if ('+-*/()'.includes(char)) {
      tokens.push({ type: 'operator', value: char })
      index++
    } else {
      return null
    }
  }
  return tokens
}

function evaluate(tokens) {
  let position = 0
  function peek() {
    return tokens[position]
  }
  function parseExpression() {
    let value = parseTerm()
    while (peek() && (peek().value === '+' || peek().value === '-')) {
      const operator = tokens[position++].value
      const right = parseTerm()
      value = operator === '+' ? value + right : value - right
    }
    return value
  }
  function parseTerm() {
    let value = parseFactor()
    while (peek() && (peek().value === '*' || peek().value === '/')) {
      const operator = tokens[position++].value
      const right = parseFactor()
      if (operator === '/' && Math.abs(right) < 1e-9) throw new Error('除数不能为 0')
      value = operator === '*' ? value * right : value / right
    }
    return value
  }
  function parseFactor() {
    const token = peek()
    if (!token) throw new Error('表达式不完整')
    if (token.type === 'number') {
      position++
      return token.value
    }
    if (token.value === '(') {
      position++
      const value = parseExpression()
      if (!peek() || peek().value !== ')') throw new Error('括号不匹配')
      position++
      return value
    }
    if (token.value === '-') {
      position++
      return -parseFactor()
    }
    throw new Error('表达式格式有误')
  }
  const result = parseExpression()
  if (position !== tokens.length) throw new Error('表达式格式有误')
  return result
}

function submit() {
  const tokens = tokenize(expression.value)
  if (!tokens || !tokens.length) {
    message.value = '请输入一个算式'
    feedback.value = 'error'
    return
  }
  const used = tokens.filter((token) => token.type === 'number').map((token) => token.value)
  const left = used.slice().sort((a, b) => a - b)
  const right = nums.value.slice().sort((a, b) => a - b)
  if (left.length !== right.length || left.some((value, index) => value !== right[index])) {
    message.value = '四个数字要各用一次，且不能多写'
    feedback.value = 'error'
    return
  }
  let result
  try {
    result = evaluate(tokens)
  } catch (error) {
    message.value = error.message
    feedback.value = 'error'
    return
  }
  if (Math.abs(result - 24) < 1e-6) {
    streak.value++
    if (streak.value > best.value) {
      best.value = streak.value
      emit('update:score', best.value)
    }
    message.value = `正确，连对 ${streak.value} 题`
    feedback.value = 'ok'
    nums.value = newPuzzle()
    expression.value = ''
  } else {
    streak.value = 0
    message.value = `结果是 ${Number(result.toFixed(4))}，不是 24，连对已中断`
    feedback.value = 'error'
  }
}

function append(value) {
  expression.value += value
}

function backspace() {
  expression.value = expression.value.slice(0, -1)
}

function clearExpression() {
  expression.value = ''
}

function skip() {
  streak.value = 0
  nums.value = newPuzzle()
  expression.value = ''
  message.value = '已换一题，连对重新开始'
  feedback.value = ''
}

function reset() {
  streak.value = 0
  best.value = 0
  nums.value = newPuzzle()
  expression.value = ''
  message.value = ''
  feedback.value = ''
  emit('update:score', 0)
}

defineExpose({ reset })
</script>

<template>
  <div class="game24">
    <div class="game-stat-row">
      <div class="game-stat">
        <span class="game-stat-label">当前连对</span>
        <strong class="game-stat-value">{{ streak }}</strong>
      </div>
      <div class="game-stat">
        <span class="game-stat-label">本局最高</span>
        <strong class="game-stat-value">{{ best }}</strong>
      </div>
      <button class="btn btn-sm" @click="skip">换一题</button>
    </div>

    <div class="game24-numbers">
      <span v-for="(value, index) in nums" :key="index" class="game24-number">{{ value }}</span>
    </div>

    <div class="game24-keys">
      <button v-for="(value, index) in nums" :key="`n-${index}`" class="game24-key" @click="append(String(value))">{{ value }}</button>
      <button v-for="operator in ['+', '-', '*', '/', '(', ')']" :key="operator" class="game24-key op" @click="append(operator)">{{ operator }}</button>
      <button class="game24-key op" @click="backspace">⌫</button>
      <button class="game24-key op" @click="clearExpression">清空</button>
    </div>

    <div class="field">
      <label for="game24-expr">你的算式</label>
      <input
        id="game24-expr"
        v-model="expression"
        class="input"
        placeholder="例如 (3+3)*(8-3)"
        autocomplete="off"
        @keyup.enter="submit"
      />
    </div>

    <div class="btn-row">
      <button class="btn" @click="submit">验证答案</button>
      <button class="btn btn-secondary" @click="reset">重新开始</button>
    </div>
    <p v-if="message" class="game24-feedback" :class="feedback">{{ message }}</p>
    <p class="hint">每个数字用一次，结果恰好等于 24。支持 + - * / 和括号。</p>
  </div>
</template>
