<script setup>
import { computed, ref } from 'vue'

const ua = ref('')

function useCurrent() {
  ua.value = window.navigator.userAgent
}

const parsed = computed(() => {
  const value = ua.value.trim()
  if (!value) return null
  return {
    browser: detectBrowser(value),
    os: detectOs(value),
    device: detectDevice(value),
    engine: detectEngine(value)
  }
})

function match(pattern, value) {
  const found = value.match(pattern)
  return found ? found[1] : ''
}

function detectBrowser(value) {
  if (/MicroMessenger\/([\d.]+)/i.test(value)) return `微信 ${match(/MicroMessenger\/([\d.]+)/i, value)}`
  if (/QQ\/([\d.]+)/i.test(value)) return `QQ ${match(/QQ\/([\d.]+)/i, value)}`
  if (/Edg\/([\d.]+)/i.test(value)) return `Edge ${match(/Edg\/([\d.]+)/i, value)}`
  if (/OPR\/([\d.]+)/i.test(value)) return `Opera ${match(/OPR\/([\d.]+)/i, value)}`
  if (/Firefox\/([\d.]+)/i.test(value)) return `Firefox ${match(/Firefox\/([\d.]+)/i, value)}`
  if (/Chrome\/([\d.]+)/i.test(value)) return `Chrome ${match(/Chrome\/([\d.]+)/i, value)}`
  if (/Version\/([\d.]+).*Safari/i.test(value)) return `Safari ${match(/Version\/([\d.]+)/i, value)}`
  if (/MSIE ([\d.]+)/i.test(value)) return `IE ${match(/MSIE ([\d.]+)/i, value)}`
  return '未知浏览器'
}

function detectOs(value) {
  if (/Windows NT 10\.0/i.test(value)) return 'Windows 10 / 11'
  if (/Windows NT 6\.3/i.test(value)) return 'Windows 8.1'
  if (/Windows NT 6\.1/i.test(value)) return 'Windows 7'
  if (/Windows/i.test(value)) return 'Windows'
  if (/iPhone OS (\d+[._]\d+)/i.test(value)) return `iOS ${match(/iPhone OS (\d+[._]\d+)/i, value).replace(/_/g, '.')}`
  if (/iPad.*OS (\d+[._]\d+)/i.test(value)) return `iPadOS ${match(/OS (\d+[._]\d+)/i, value).replace(/_/g, '.')}`
  if (/Android (\d+)/i.test(value)) return `Android ${match(/Android (\d+)/i, value)}`
  if (/Mac OS X (\d+[._]\d+)/i.test(value)) return `macOS ${match(/Mac OS X (\d+[._]\d+)/i, value).replace(/_/g, '.')}`
  if (/Linux/i.test(value)) return 'Linux'
  return '未知系统'
}

function detectDevice(value) {
  if (/iPhone/i.test(value)) return '手机（iPhone）'
  if (/iPad/i.test(value)) return '平板（iPad）'
  if (/Android/i.test(value)) return /Mobile/i.test(value) ? '手机（Android）' : '平板或其他设备'
  if (/Mobile/i.test(value)) return '手机'
  return '桌面设备'
}

function detectEngine(value) {
  if (/Edg\//i.test(value)) return 'Blink（Chromium）'
  if (/Chrome\//i.test(value)) return 'Blink'
  if (/Firefox\//i.test(value)) return 'Gecko'
  if (/Safari\//i.test(value)) return 'WebKit'
  if (/MSIE|Trident/i.test(value)) return 'Trident'
  return '未知内核'
}
</script>

<template>
  <div class="field">
    <label for="ua-input">User-Agent</label>
    <textarea id="ua-input" v-model="ua" class="textarea" placeholder="粘贴 User-Agent 字符串…"></textarea>
  </div>
  <div class="btn-row">
    <button class="btn btn-secondary" @click="useCurrent">使用当前浏览器</button>
    <button v-if="ua" class="btn btn-secondary" @click="ua = ''">清空</button>
  </div>
  <template v-if="parsed">
    <h2 class="panel-title" style="margin-top: 18px">解析结果</h2>
    <div class="kv-row"><span>浏览器</span><strong>{{ parsed.browser }}</strong></div>
    <div class="kv-row"><span>操作系统</span><strong>{{ parsed.os }}</strong></div>
    <div class="kv-row"><span>设备类型</span><strong>{{ parsed.device }}</strong></div>
    <div class="kv-row"><span>渲染引擎</span><strong>{{ parsed.engine }}</strong></div>
  </template>
  <p class="hint" style="margin-top: 10px">基于特征字符串匹配，结果仅供识别参考，不能作为安全判断依据。</p>
</template>
