<script setup>
import { ref, computed } from 'vue'

const token = ref('')
const error = ref('')

const decoded = computed(() => {
  error.value = ''
  const raw = token.value.trim()
  if (!raw) return null
  try {
    const parts = raw.split('.')
    if (parts.length !== 3) throw new Error('不是合法的 JWT：应包含三段，以点分隔')
    return {
      header: parsePart(parts[0]),
      payload: parsePart(parts[1]),
      signature: parts[2]
    }
  } catch (e) {
    error.value = `解析失败：${e.message}`
    return null
  }
})

function parsePart(part) {
  const normalized = part.replace(/-/g, '+').replace(/_/g, '/')
  const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=')
  const binary = atob(padded)
  const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0))
  return JSON.parse(new TextDecoder().decode(bytes))
}

function pretty(value) {
  return JSON.stringify(value, null, 2)
}

function timeOf(value) {
  if (typeof value !== 'number') return ''
  const date = new Date(value * 1000)
  return Number.isNaN(date.getTime()) ? '' : date.toLocaleString('zh-CN')
}
</script>

<template>
  <div class="field">
    <label for="jwt-input">JWT</label>
    <textarea id="jwt-input" v-model="token" class="textarea" placeholder="粘贴 token…"></textarea>
  </div>

  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <template v-else-if="decoded">
    <h2 class="panel-title" style="margin-top: 18px">Header</h2>
    <pre class="result" style="white-space: pre-wrap">{{ pretty(decoded.header) }}</pre>
    <h2 class="panel-title" style="margin-top: 18px">Payload</h2>
    <pre class="result" style="white-space: pre-wrap">{{ pretty(decoded.payload) }}</pre>
    <div v-if="timeOf(decoded.payload.exp) || timeOf(decoded.payload.iat)" class="hint" style="margin-top: 8px">
      <span v-if="timeOf(decoded.payload.iat)">签发：{{ timeOf(decoded.payload.iat) }}</span>
      <span v-if="timeOf(decoded.payload.exp)">　过期：{{ timeOf(decoded.payload.exp) }}</span>
    </div>
    <h2 class="panel-title" style="margin-top: 18px">Signature</h2>
    <div class="result">{{ decoded.signature }}</div>
  </template>

  <p class="hint" style="margin-top: 10px">仅解码展示，不校验签名真实性。Exp 按秒级时间戳转换。</p>
</template>
