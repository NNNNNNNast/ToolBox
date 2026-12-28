<script setup>
import { ref } from 'vue'
import { copyText } from '../utils/clipboard'

const mode = ref('encrypt')
const text = ref('')
const password = ref('')
const output = ref('')
const error = ref('')

function toBase64(bytes) {
  let binary = ''
  for (const byte of bytes) binary += String.fromCharCode(byte)
  return btoa(binary)
}

function fromBase64(base64) {
  const binary = atob(base64)
  return Uint8Array.from(binary, (char) => char.charCodeAt(0))
}

async function deriveKey(secret) {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(secret))
  return crypto.subtle.importKey('raw', digest, 'AES-GCM', false, ['encrypt', 'decrypt'])
}

async function run() {
  error.value = ''
  output.value = ''
  if (!password.value) {
    error.value = '请输入口令'
    return
  }
  if (!text.value) {
    error.value = '请输入内容'
    return
  }
  try {
    const key = await deriveKey(password.value)
    if (mode.value === 'encrypt') {
      const iv = crypto.getRandomValues(new Uint8Array(12))
      const encrypted = await crypto.subtle.encrypt(
        { name: 'AES-GCM', iv }, key, new TextEncoder().encode(text.value)
      )
      const combined = new Uint8Array(iv.length + encrypted.byteLength)
      combined.set(iv)
      combined.set(new Uint8Array(encrypted), iv.length)
      output.value = toBase64(combined)
    } else {
      const combined = fromBase64(text.value.trim())
      const iv = combined.slice(0, 12)
      const data = combined.slice(12)
      const decrypted = await crypto.subtle.decrypt({ name: 'AES-GCM', iv }, key, data)
      output.value = new TextDecoder().decode(decrypted)
    }
  } catch (e) {
    error.value = mode.value === 'decrypt'
      ? '解密失败：密文或口令不正确'
      : `加密失败：${e.message}`
  }
}
</script>

<template>
  <div class="field">
    <label>模式</label>
    <div class="btn-row">
      <button class="btn" :class="mode === 'encrypt' ? '' : 'btn-secondary'" @click="mode = 'encrypt'">加密</button>
      <button class="btn" :class="mode === 'decrypt' ? '' : 'btn-secondary'" @click="mode = 'decrypt'">解密</button>
    </div>
  </div>
  <div class="field">
    <label for="aes-input">{{ mode === 'encrypt' ? '明文' : '密文（Base64）' }}</label>
    <textarea id="aes-input" v-model="text" class="textarea" style="min-height: 120px"
      :placeholder="mode === 'encrypt' ? '输入要加密的文本…' : '粘贴密文…'"></textarea>
  </div>
  <div class="field">
    <label for="aes-password">口令</label>
    <input id="aes-password" v-model="password" class="input" type="password" placeholder="加密与解密需使用同一口令" />
  </div>
  <div class="btn-row">
    <button class="btn" @click="run">{{ mode === 'encrypt' ? '加密' : '解密' }}</button>
    <button v-if="output" class="btn btn-secondary" @click="copyText(output)">复制结果</button>
  </div>
  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <div v-else-if="output" class="result" style="margin-top: 14px">{{ output }}</div>
  <p class="hint" style="margin-top: 10px">AES-GCM，口令经 SHA-256 派生密钥，随机 IV 拼在密文前。非 HTTPS 环境下浏览器可能禁用 Web Crypto。</p>
</template>
