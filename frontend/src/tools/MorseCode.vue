<script setup>
import { ref, computed } from 'vue'
import { copyText } from '../utils/clipboard'

const mode = ref('encode')
const text = ref('')

const MORSE = {
  A: '.-', B: '-...', C: '-.-.', D: '-..', E: '.', F: '..-.', G: '--.',
  H: '....', I: '..', J: '.---', K: '-.-', L: '.-..', M: '--', N: '-.',
  O: '---', P: '.--.', Q: '--.-', R: '.-.', S: '...', T: '-', U: '..-',
  V: '...-', W: '.--', X: '-..-', Y: '-.--', Z: '--..',
  0: '-----', 1: '.----', 2: '..---', 3: '...--', 4: '....-',
  5: '.....', 6: '-....', 7: '--...', 8: '---..', 9: '----.',
  '.': '.-.-.-', ',': '--..--', '?': '..--..', '!': '-.-.--',
  '/': '-..-.', '@': '.--.-.', '-': '-....-', '(': '-.--.', ')': '-.--.-',
  ':': '---...', "'": '.----.', '"': '.-..-.', '=': '-...-', '+': '.-.-.'
}
const REVERSE = Object.fromEntries(Object.entries(MORSE).map(([char, code]) => [code, char]))

// 非 ASCII 字符（中文等）先转成固定 6 位十六进制的 Unicode 码点串 U+XXXXXX。
// U、+、0-9、A-F 都在 MORSE 表内，可直接参与后续摩斯编码；
// 固定 6 位是为了避免后面紧跟十六进制字母时被正则多吞一位。
function toMorseToken(char) {
  const cp = char.codePointAt(0)
  if (cp < 128) return char
  return 'U+' + cp.toString(16).toUpperCase().padStart(6, '0')
}

// 解码后把 U+XXXXXX 还原回原始字符
function fromMorseToken(str) {
  return str.replace(/U\+([0-9A-F]{6})/gi, (match, hex) => {
    try {
      return String.fromCodePoint(parseInt(hex, 16))
    } catch {
      return match
    }
  })
}

const output = computed(() => {
  const raw = text.value.trim()
  if (!raw) return ''
  if (mode.value === 'encode') {
    return raw.toUpperCase().split(/\s+/).map((word) =>
      Array.from(word).map((char) =>
        toMorseToken(char).split('').map((c) => MORSE[c] || '').filter(Boolean).join(' ')
      ).filter(Boolean).join(' ')
    ).filter(Boolean).join(' / ')
  }
  return fromMorseToken(raw.split('/').map((word) =>
    word.trim().split(/\s+/).map((code) => REVERSE[code] || '').join('')
  ).join(' '))
})
</script>

<template>
  <div class="field">
    <label>模式</label>
    <div class="btn-row">
      <button class="btn" :class="mode === 'encode' ? '' : 'btn-secondary'" @click="mode = 'encode'">转摩斯</button>
      <button class="btn" :class="mode === 'decode' ? '' : 'btn-secondary'" @click="mode = 'decode'">转文本</button>
    </div>
  </div>
  <div class="field">
    <label for="morse-input">{{ mode === 'encode' ? '文本' : '摩斯码' }}</label>
    <textarea id="morse-input" v-model="text" class="textarea" style="min-height: 130px"
      :placeholder="mode === 'encode' ? '输入英文、数字、标点或中文…' : '用空格分隔字母，/ 分隔单词…'"></textarea>
  </div>
  <div class="btn-row">
    <button class="btn" :disabled="!output" @click="copyText(output)">复制结果</button>
  </div>
  <h2 class="panel-title" style="margin-top: 18px">结果</h2>
  <div class="result">{{ output || '—' }}</div>
  <p class="hint" style="margin-top: 10px">英文数字按标准摩斯码；中文等字符按 Unicode 码点 U+XXXXXX 编码（解码时自动还原）。字母间用空格，单词间用 /。</p>
</template>
