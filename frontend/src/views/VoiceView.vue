<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { deleteVoiceMessage, fetchVoiceMessages, uploadVoiceMessage } from '../api'
import { setProfileName, useProfile } from '../composables/useProfile'

const MAX_MS = 60000
const PEAK_COUNT = 48
const TOKEN_KEY = 'toolbox-voice-tokens'

const secureOk =
  window.isSecureContext || ['localhost', '127.0.0.1'].includes(window.location.hostname)

// ---------- 列表 ----------
const messages = ref([])
const loading = ref(true)
const loadingMore = ref(false)
const hasMore = ref(true)
const listError = ref('')
const tokens = ref(readTokens())

function readTokens() {
  try {
    return JSON.parse(localStorage.getItem(TOKEN_KEY) || '{}')
  } catch {
    return {}
  }
}

function saveTokens() {
  try {
    localStorage.setItem(TOKEN_KEY, JSON.stringify(tokens.value))
  } catch {
    // 隐私模式下 localStorage 可能不可用
  }
}

async function load(initial = false) {
  if (initial) loading.value = true
  else loadingMore.value = true
  listError.value = ''
  try {
    const before = initial || !messages.value.length ? 0 : messages.value[messages.value.length - 1].id
    const page = await fetchVoiceMessages(30, before)
    messages.value = initial ? page : [...messages.value, ...page]
    hasMore.value = page.length === 30
  } catch (e) {
    listError.value = e.message
  } finally {
    loading.value = false
    loadingMore.value = false
  }
}

const loadMore = () => load(false)

// ---------- 录音 ----------
const state = ref('idle') // idle | recording | recorded | uploading
const elapsed = ref(0)
const livePeaks = ref(Array.from({ length: PEAK_COUNT }, () => 0.05))
const recordError = ref('')
const previewUrl = ref('')
const previewBlob = ref(null)
const previewPeaks = ref([])
const previewDuration = ref(0)
const uploadError = ref('')
const { name: profile } = useProfile()
const nickname = computed({
  get: () => profile.value,
  set: (value) => setProfileName(value)
})
const justPostedId = ref(0)

let stream = null
let recorder = null
let chunks = []
let startedAt = 0
let tickTimer = null
let meterTimer = null
let audioCtx = null
let analyser = null
let meterData = null

const stateText = computed(() => ({
  idle: '待录',
  recording: '录音中',
  recorded: '待发布',
  uploading: '上传中'
}[state.value]))

const timerText = computed(() => formatDuration(state.value === 'recorded' ? previewDuration.value : elapsed.value))

const idlePattern = Array.from({ length: PEAK_COUNT }, (_, i) => 0.14 + Math.abs(Math.sin(i * 0.42)) * 0.14)

const stagePeaks = computed(() => {
  if (state.value === 'recording') return livePeaks.value
  if (state.value === 'recorded' && previewPeaks.value.length) {
    return resample(previewPeaks.value.map((value) => value / 100), PEAK_COUNT)
  }
  if (state.value === 'uploading' && previewPeaks.value.length) {
    return resample(previewPeaks.value.map((value) => value / 100), PEAK_COUNT)
  }
  return idlePattern
})

const previewItem = computed(() => ({
  id: -1,
  url: previewUrl.value,
  durationMs: previewDuration.value,
  peaks: previewPeaks.value
}))

const playingPreview = computed(() => playingId.value === -1 && playing.value)

function pickMimeType() {
  if (typeof MediaRecorder === 'undefined') return ''
  const candidates = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4', 'audio/ogg;codecs=opus']
  return candidates.find((type) => MediaRecorder.isTypeSupported(type)) || ''
}

async function startRecording() {
  recordError.value = ''
  uploadError.value = ''
  if (!secureOk) {
    recordError.value = '当前页面不是 HTTPS，浏览器不允许使用麦克风。'
    return
  }
  if (!navigator.mediaDevices || typeof navigator.mediaDevices.getUserMedia !== 'function') {
    recordError.value = '当前浏览器不支持录音，建议使用桌面版 Chrome、Edge 或 Safari。'
    return
  }

  if (playingId.value === -1) stopAudio()
  releasePreview()
  try {
    stream = await navigator.mediaDevices.getUserMedia({
      audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true }
    })
  } catch (e) {
    recordError.value = e && e.name === 'NotAllowedError'
      ? '麦克风权限被拒绝，请在地址栏的权限设置里允许后重试。'
      : `无法访问麦克风：${e && e.message ? e.message : '未知错误'}`
    return
  }

  const mimeType = pickMimeType()
  chunks = []
  recorder = mimeType ? new MediaRecorder(stream, { mimeType, audioBitsPerSecond: 64000 }) : new MediaRecorder(stream)
  recorder.ondataavailable = (event) => {
    if (event.data && event.data.size) chunks.push(event.data)
  }
  recorder.onstop = finalizeRecording
  recorder.start(250)

  startedAt = performance.now()
  elapsed.value = 0
  livePeaks.value = Array.from({ length: PEAK_COUNT }, () => 0.05)
  state.value = 'recording'
  startMeter()
  tickTimer = setInterval(() => {
    elapsed.value = performance.now() - startedAt
    if (elapsed.value >= MAX_MS) stopRecording()
  }, 100)
}

function startMeter() {
  try {
    audioCtx = new (window.AudioContext || window.webkitAudioContext)()
    const source = audioCtx.createMediaStreamSource(stream)
    analyser = audioCtx.createAnalyser()
    analyser.fftSize = 512
    analyser.smoothingTimeConstant = 0.7
    source.connect(analyser)
    meterData = new Uint8Array(analyser.fftSize)
  } catch {
    return
  }
  meterTimer = setInterval(() => {
    if (!analyser) return
    analyser.getByteTimeDomainData(meterData)
    let sum = 0
    for (let i = 0; i < meterData.length; i++) {
      const v = (meterData[i] - 128) / 128
      sum += v * v
    }
    const rms = Math.sqrt(sum / meterData.length)
    const level = Math.min(1, rms * 3.2)
    livePeaks.value = [...livePeaks.value.slice(1), Math.max(0.05, level)]
  }, 70)
}

function stopRecording() {
  if (state.value !== 'recording') return
  elapsed.value = Math.min(performance.now() - startedAt, MAX_MS)
  if (recorder && recorder.state !== 'inactive') recorder.stop()
  clearInterval(tickTimer)
  tickTimer = null
  if (meterTimer) clearInterval(meterTimer)
  meterTimer = null
  analyser = null
  if (audioCtx) {
    audioCtx.close().catch(() => {})
    audioCtx = null
  }
  if (stream) {
    stream.getTracks().forEach((track) => track.stop())
    stream = null
  }
}

async function finalizeRecording() {
  const mime = (recorder && recorder.mimeType) || 'audio/webm'
  const blob = new Blob(chunks, { type: mime })
  chunks = []
  if (!blob.size) {
    state.value = 'idle'
    recordError.value = '没有录到声音，请检查麦克风后重试。'
    return
  }

  previewBlob.value = blob
  previewUrl.value = URL.createObjectURL(blob)
  previewDuration.value = elapsed.value
  previewPeaks.value = await computePeaks(blob)
  state.value = 'recorded'
}

async function computePeaks(blob) {
  try {
    const ctx = new (window.AudioContext || window.webkitAudioContext)()
    const buffer = await ctx.decodeAudioData(await blob.arrayBuffer())
    const channel = buffer.getChannelData(0)
    const block = Math.max(1, Math.floor(channel.length / PEAK_COUNT))
    const peaks = []
    for (let i = 0; i < PEAK_COUNT; i++) {
      let max = 0
      for (let j = 0; j < block; j++) {
        const value = Math.abs(channel[i * block + j] || 0)
        if (value > max) max = value
      }
      peaks.push(Math.round(Math.min(1, max * 1.4) * 100))
    }
    if (Number.isFinite(buffer.duration) && buffer.duration > 0) {
      previewDuration.value = Math.round(buffer.duration * 1000)
    }
    ctx.close().catch(() => {})
    return peaks
  } catch {
    return livePeaks.value.map((value) => Math.round(value * 100))
  }
}

function releasePreview() {
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = ''
  previewBlob.value = null
  previewPeaks.value = []
  previewDuration.value = 0
}

function discard() {
  if (playingId.value === -1) stopAudio()
  releasePreview()
  elapsed.value = 0
  state.value = 'idle'
}

async function publish() {
  if (!previewBlob.value) return
  state.value = 'uploading'
  uploadError.value = ''
  try {
    const ext = previewBlob.value.type.includes('mp4') ? 'm4a' : 'webm'
    const result = await uploadVoiceMessage({
      blob: previewBlob.value,
      filename: `voice-${Date.now()}.${ext}`,
      nickname: nickname.value.trim() || '匿名',
      durationMs: previewDuration.value,
      peaks: previewPeaks.value
    })
    messages.value = [result.message, ...messages.value]
    tokens.value = { ...tokens.value, [result.message.id]: result.deleteToken }
    saveTokens()
    justPostedId.value = result.message.id
    discard()
    setTimeout(() => { justPostedId.value = 0 }, 2400)
  } catch (e) {
    uploadError.value = e.message
    state.value = 'recorded'
  }
}

// ---------- 播放 ----------
const playingId = ref(0)
const playing = ref(false)
const position = ref(0)
const duration = ref(0)
let audioEl = null

function initAudio() {
  audioEl = new Audio()
  audioEl.preload = 'metadata'
  audioEl.addEventListener('timeupdate', () => {
    position.value = audioEl.currentTime * 1000
  })
  audioEl.addEventListener('loadedmetadata', () => {
    if (Number.isFinite(audioEl.duration) && audioEl.duration > 0) {
      duration.value = audioEl.duration * 1000
    }
  })
  audioEl.addEventListener('ended', () => {
    playing.value = false
    position.value = 0
  })
  audioEl.addEventListener('error', () => {
    playing.value = false
    listError.value = '这条录音暂时播不了，可能文件已被清理。'
  })
}

function stopAudio() {
  if (!audioEl) return
  audioEl.pause()
  audioEl.removeAttribute('src')
  playing.value = false
  playingId.value = 0
  position.value = 0
}

async function togglePlay(item) {
  if (!audioEl) return
  if (playingId.value === item.id) {
    if (playing.value) {
      audioEl.pause()
      playing.value = false
    } else {
      try {
        await audioEl.play()
        playing.value = true
      } catch {
        playing.value = false
      }
    }
    return
  }
  playingId.value = item.id
  position.value = 0
  duration.value = item.durationMs || 0
  audioEl.src = item.url
  try {
    await audioEl.play()
    playing.value = true
  } catch {
    playing.value = false
  }
}

function seek(item, event) {
  if (!audioEl) return
  const rect = event.currentTarget.getBoundingClientRect()
  const ratio = Math.min(1, Math.max(0, (event.clientX - rect.left) / rect.width))
  const total = duration.value || item.durationMs || 0
  if (playingId.value !== item.id) {
    playingId.value = item.id
    audioEl.src = item.url
    duration.value = item.durationMs || 0
    audioEl.currentTime = (ratio * total) / 1000
    audioEl.play().then(() => { playing.value = true }).catch(() => { playing.value = false })
    position.value = ratio * total
    return
  }
  audioEl.currentTime = (ratio * total) / 1000
  position.value = ratio * total
}

// ---------- 展示辅助 ----------
function formatDuration(ms) {
  const total = Math.max(0, Math.round((ms || 0) / 1000))
  const minutes = Math.floor(total / 60)
  const seconds = total % 60
  return `${minutes}:${String(seconds).padStart(2, '0')}`
}

function formatSize(bytes) {
  if (!bytes) return '0 KB'
  const kb = bytes / 1024
  return kb < 1024 ? `${Math.round(kb)} KB` : `${(kb / 1024).toFixed(1)} MB`
}

function timeAgo(timestamp) {
  const diff = Date.now() - Number(timestamp || 0)
  if (diff < 60000) return '刚刚'
  if (diff < 3600000) return `${Math.floor(diff / 60000)} 分钟前`
  if (diff < 86400000) return `${Math.floor(diff / 3600000)} 小时前`
  if (diff < 604800000) return `${Math.floor(diff / 86400000)} 天前`
  const date = new Date(Number(timestamp))
  return `${date.getMonth() + 1} 月 ${date.getDate()} 日`
}

function resample(values, count) {
  if (!values.length) return []
  if (values.length === count) return values
  const out = []
  for (let i = 0; i < count; i++) {
    const position = (i / Math.max(1, count - 1)) * (values.length - 1)
    const low = Math.floor(position)
    const high = Math.min(values.length - 1, low + 1)
    const weight = position - low
    out.push(values[low] * (1 - weight) + values[high] * weight)
  }
  return out
}

function barsOf(item) {
  if (item.peaks && item.peaks.length) {
    return resample(item.peaks.map((value) => Math.max(0.1, Math.min(1, value / 100))), PEAK_COUNT)
  }
  const seed = Math.abs(item.id) % 13
  return Array.from({ length: PEAK_COUNT }, (_, i) =>
    Math.max(0.12, Math.min(1, 0.28 + Math.abs(Math.sin(seed + i * 0.52)) * 0.62))
  )
}

function barHeight(value) {
  return `${Math.max(10, Math.round(value * 100))}%`
}

function progressOf(item) {
  if (playingId.value !== item.id || !duration.value) return 0
  return Math.min(1, position.value / duration.value)
}

function isPlayed(item, index) {
  const total = barsOf(item).length || 1
  return (index + 0.5) / total <= progressOf(item)
}

function isCurrent(item) {
  return playingId.value === item.id
}

async function remove(item) {
  const token = tokens.value[item.id]
  if (!token) return
  if (!window.confirm('删除这条留言？删除后无法恢复。')) return
  listError.value = ''
  try {
    await deleteVoiceMessage(item.id, token)
    messages.value = messages.value.filter((message) => message.id !== item.id)
    if (playingId.value === item.id) stopAudio()
    const next = { ...tokens.value }
    delete next[item.id]
    tokens.value = next
    saveTokens()
  } catch (e) {
    listError.value = e.message
  }
}

onMounted(() => {
  initAudio()
  load(true)
})

onBeforeUnmount(() => {
  if (state.value === 'recording') stopRecording()
  if (tickTimer) clearInterval(tickTimer)
  if (meterTimer) clearInterval(meterTimer)
  if (stream) stream.getTracks().forEach((track) => track.stop())
  releasePreview()
  if (audioEl) {
    audioEl.pause()
    audioEl.src = ''
  }
})
</script>

<template>
  <section class="hero">
    <h1>语音留言墙</h1>
    <p>对着麦克风说句话，留在这里，谁打开都能听。</p>
  </section>

  <div v-if="!secureOk" class="voice-warn">
    <strong>当前不是 HTTPS。</strong>
    浏览器只在 HTTPS（或 localhost）下允许录音，请用 https 地址打开本页，或者让站长加一张证书。
  </div>

  <div class="panel voice-rec">
    <div class="voice-rec-head">
      <h2 class="panel-title">录一条</h2>
      <span class="voice-rec-state" :class="state">{{ stateText }}</span>
    </div>

    <div class="rec-stage" :class="{ live: state === 'recording' }">
      <div class="rec-wave" aria-hidden="true">
        <i v-for="(value, index) in stagePeaks" :key="index" :style="{ height: barHeight(value) }"></i>
      </div>
      <div class="rec-timer">{{ timerText }}</div>
    </div>

    <div class="rec-controls">
      <button
        v-if="state === 'idle' || state === 'recorded'"
        class="rec-btn"
        :disabled="!secureOk || state === 'uploading'"
        @click="startRecording"
      >
        <span class="rec-dot"></span>{{ state === 'recorded' ? '重录' : '开始录音' }}
      </button>
      <button v-if="state === 'recording'" class="rec-btn recording" @click="stopRecording">
        <span class="rec-square"></span>停止
      </button>
      <span v-if="state === 'recording'" class="hint">最长 60 秒，到点自动停</span>
      <span v-else-if="state === 'recorded'" class="hint">先试听，满意再发布</span>
      <span v-else-if="state === 'uploading'" class="hint">正在上传，稍等一下…</span>
      <span v-else class="hint">麦克风只在录音时启用，声音直接从浏览器上传</span>
    </div>

    <p v-if="recordError" class="hint voice-inline-error">{{ recordError }}</p>

    <div v-if="state === 'recorded' || state === 'uploading'" class="rec-review">
      <div class="voice-body">
        <button
          class="voice-play"
          :aria-label="playingPreview ? '暂停试听' : '试听'"
          @click="togglePlay(previewItem)"
        >
          <span v-if="playingPreview" class="voice-icon-pause">❙❙</span>
          <span v-else class="voice-icon-play">▶</span>
        </button>
        <div class="wave" @click="seek(previewItem, $event)">
          <i
            v-for="(value, index) in barsOf(previewItem)"
            :key="index"
            :class="{ on: isPlayed(previewItem, index) }"
            :style="{ height: barHeight(value) }"
          ></i>
        </div>
        <span class="review-time">{{ formatDuration(playingPreview ? position : previewDuration) }}</span>
      </div>
      <div class="field" style="margin: 0">
        <label for="voice-name">署名（可留空）</label>
        <input id="voice-name" v-model="nickname" class="input" maxlength="16" placeholder="匿名" />
      </div>
      <div class="btn-row">
        <button class="btn" :disabled="state === 'uploading'" @click="publish">
          {{ state === 'uploading' ? '发布中…' : '发布到留言墙' }}
        </button>
        <button class="btn btn-secondary" :disabled="state === 'uploading'" @click="discard">放弃</button>
      </div>
      <p v-if="uploadError" class="hint voice-inline-error">{{ uploadError }}</p>
    </div>
  </div>

  <div class="voice-wall-head">
    <h2 class="section-title">大家的留言</h2>
    <span class="voice-count">{{ messages.length }} 条</span>
  </div>

  <div v-if="listError" class="error">{{ listError }}</div>
  <div v-if="loading" class="loading">加载中…</div>
  <div v-else-if="!messages.length" class="empty">还没有人留言，做第一个吧。</div>

  <div v-else class="voice-grid">
    <article
      v-for="item in messages"
      :key="item.id"
      class="voice-card"
      :class="{ current: isCurrent(item), fresh: justPostedId === item.id }"
    >
      <header class="voice-card-head">
        <span class="voice-avatar">{{ item.nickname.slice(0, 1) }}</span>
        <div class="voice-who">
          <span class="voice-name">{{ item.nickname }}</span>
          <span class="voice-meta">{{ timeAgo(item.createdAt) }} · {{ formatDuration(item.durationMs) }} · {{ formatSize(item.sizeBytes) }}</span>
        </div>
        <button v-if="tokens[item.id]" class="voice-del" title="删除我发布的这条" @click="remove(item)">删除</button>
      </header>

      <div class="voice-body">
        <button class="voice-play" :aria-label="isCurrent(item) && playing ? '暂停' : '播放'" @click="togglePlay(item)">
          <span v-if="isCurrent(item) && playing" class="voice-icon-pause">❙❙</span>
          <span v-else class="voice-icon-play">▶</span>
        </button>
        <div class="wave" @click="seek(item, $event)">
          <i
            v-for="(value, index) in barsOf(item)"
            :key="index"
            :class="{ on: isPlayed(item, index) }"
            :style="{ height: barHeight(value) }"
          ></i>
        </div>
      </div>
    </article>
  </div>

  <button
    v-if="hasMore && messages.length"
    class="btn btn-secondary voice-more"
    :disabled="loadingMore"
    @click="loadMore"
  >
    {{ loadingMore ? '加载中…' : '加载更早的留言' }}
  </button>
</template>
