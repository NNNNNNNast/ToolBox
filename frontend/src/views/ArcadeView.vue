<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { arcadeAuth, arcadeLogout, arcadeStatus } from '../api'

// 模拟器程序自托管：随项目上传到 jar 同级的 data/arcade/emulatorjs/，不再依赖外部 CDN
const EJS_DATA = '/api/arcade/emu/'

// EmulatorJS 默认键位与页面说明不符（默认是方向键+Z/X/A/S，且没投币/开始键），这里显式覆盖。
// 键位值为 keyMap 里的名称，setupKeys() 会转成 keyCode；value2 保留标准手柄按钮名。
// 索引：0=BUTTON_2(轻脚) 1=BUTTON_4(重脚) 2=SELECT(投币) 3=START 4~7=方向 8=BUTTON_1(轻拳) 9=BUTTON_3(重拳)
const DEFAULT_CONTROLS = {
  0: {
    0: { value: 'u', value2: 'BUTTON_2' },
    1: { value: 'i', value2: 'BUTTON_4' },
    2: { value: '5', value2: 'SELECT' },
    3: { value: '1', value2: 'START' },
    4: { value: 'w', value2: 'DPAD_UP' },
    5: { value: 's', value2: 'DPAD_DOWN' },
    6: { value: 'a', value2: 'DPAD_LEFT' },
    7: { value: 'd', value2: 'DPAD_RIGHT' },
    8: { value: 'j', value2: 'BUTTON_1' },
    9: { value: 'k', value2: 'BUTTON_3' }
  },
  1: {
    0: { value: 'numpad 2', value2: 'BUTTON_2' },
    1: { value: 'numpad 4', value2: 'BUTTON_4' },
    2: { value: '6', value2: 'SELECT' },
    3: { value: '2', value2: 'START' },
    4: { value: 'up arrow', value2: 'DPAD_UP' },
    5: { value: 'down arrow', value2: 'DPAD_DOWN' },
    6: { value: 'left arrow', value2: 'DPAD_LEFT' },
    7: { value: 'right arrow', value2: 'DPAD_RIGHT' },
    8: { value: 'numpad 1', value2: 'BUTTON_1' },
    9: { value: 'numpad 3', value2: 'BUTTON_3' }
  },
  // setupKeys() 固定遍历 4 个玩家槽位，缺 2/3 会抛错导致模拟器起不来
  2: {},
  3: {}
}

const status = ref({ configured: false, unlocked: false, roms: [] })
const password = ref('')
const selectedRom = ref('')
const message = ref('')
const busy = ref(false)
const started = ref(false)
const gameEl = ref(null)

let loaderScript = null

async function loadStatus() {
  try {
    status.value = await arcadeStatus()
    // 未解锁时后端不返回 roms，这里必须兜底，否则会误判成「尚未开放」
    const roms = status.value.roms || []
    if (!roms.includes(selectedRom.value)) {
      selectedRom.value = roms.find((name) => /kof|97/i.test(name)) || roms[0] || ''
    }
  } catch {
    status.value = { configured: false, unlocked: false, roms: [] }
  }
}

async function unlock() {
  if (!password.value) {
    message.value = '请输入口令'
    return
  }
  busy.value = true
  message.value = ''
  try {
    await arcadeAuth(password.value)
    password.value = ''
    await loadStatus()
  } catch (error) {
    message.value = error.message || '验证失败'
  } finally {
    busy.value = false
  }
}

function destroyEmulator() {
  if (focusTimer) {
    clearInterval(focusTimer)
    focusTimer = null
  }
  if (focusGuard) {
    clearInterval(focusGuard)
    focusGuard = null
  }
  try {
    if (window.EJS_emulator && typeof window.EJS_emulator.destroy === 'function') {
      window.EJS_emulator.destroy()
    }
  } catch {
    // 模拟器已经销毁时忽略
  }
  window.EJS_emulator = null
  if (loaderScript) {
    loaderScript.remove()
    loaderScript = null
  }
  if (gameEl.value) {
    gameEl.value.innerHTML = ''
  }
  started.value = false
}

async function lock() {
  destroyEmulator()
  try {
    await arcadeLogout()
  } catch {
    // 本地已清理即可
  }
  message.value = ''
  await loadStatus()
}

function startEmulator() {
  if (!selectedRom.value) {
    message.value = '先选择一个 ROM'
    return
  }
  destroyEmulator()
  message.value = ''

  window.EJS_player = '#arcade-game'
  window.EJS_core = 'fbneo'
  // FBNeo 的 NeoGeo BIOS 必须与主 ROM 同包，后端合并接口自动处理
  window.EJS_gameUrl = `/api/arcade/romset/${encodeURIComponent(selectedRom.value)}`
  window.EJS_pathtodata = EJS_DATA
  window.EJS_gameName = selectedRom.value.replace(/\.zip$/i, '')
  window.EJS_startOnLoaded = true
  delete window.EJS_biosUrl
  // 显式键位 + 禁用 localStorage，避免上次默认键位被缓存覆盖
  window.EJS_defaultControls = DEFAULT_CONTROLS
  window.EJS_disableLocalStorage = true

  loaderScript = document.createElement('script')
  loaderScript.src = `${EJS_DATA}loader.js`
  loaderScript.onerror = () => {
    message.value = '模拟器资源加载失败，请确认 data/arcade/emulatorjs/ 已上传到服务器'
  }
  document.body.appendChild(loaderScript)
  started.value = true
  // 模拟器启动后把焦点交给游戏容器，否则焦点留在「开始游戏」按钮上，按键收不到
  focusGame()
}

// 焦点守护：游戏运行时，一旦焦点离开容器就抢回来，保证任意时刻按键都能进游戏。
// 容器要等 loader 异步创建，所以用定时器等待；之后改为监听全局 mousedown/焦点变化。
let focusTimer = null
let focusGuard = null
function focusGame() {
  clearInterval(focusTimer)
  clearInterval(focusGuard)
  focusTimer = setInterval(() => {
    // 模拟器会把容器移出 #arcade-game，必须用实例自己的 elements.parent 引用
    const emu = window.EJS_emulator
    const el = emu && emu.elements && emu.elements.parent || gameEl.value
    if (!el || !emu) return
    el.tabIndex = -1
    clearInterval(focusTimer)
    focusTimer = null
    el.focus()
    // 焦点落到 body（点了页面空白）时抢回；不抢按钮/下拉框，避免破坏「退出」「换 ROM」操作
    focusGuard = setInterval(() => {
      if (!started.value) return clearInterval(focusGuard)
      const e = window.EJS_emulator
      const target = e && e.elements && e.elements.parent || gameEl.value
      if (target && document.activeElement === document.body) target.focus()
    }, 500)
  }, 200)
}

onMounted(loadStatus)
onUnmounted(destroyEmulator)
</script>

<template>
  <div class="arcade">
    <div class="tool-heading">
      <h1>内部街机厅</h1>
      <p>在浏览器里运行经典街机 ROM。需要口令进入，模拟器运算全在你的浏览器里完成。</p>
    </div>

    <section class="panel arcade-panel">
      <template v-if="!status.configured">
        <h2 class="panel-title">尚未开放</h2>
        <p class="hint">站长还没有设置街机口令，请设置环境变量 ARCADE_PASSWORD 后重启服务。</p>
      </template>

      <template v-else-if="!status.unlocked">
        <h2 class="panel-title">输入口令</h2>
        <div class="arcade-gate">
          <div class="field">
            <label for="arcade-password">访问口令</label>
            <input
              id="arcade-password"
              v-model="password"
              class="input"
              type="password"
              autocomplete="current-password"
              placeholder="内部口令"
              @keyup.enter="unlock"
            />
          </div>
          <button class="btn" :disabled="busy" @click="unlock">{{ busy ? '验证中…' : '进入' }}</button>
          <p v-if="message" class="arcade-message">{{ message }}</p>
          <p class="hint">连续输错五次会锁定一分钟。</p>
        </div>
      </template>

      <template v-else>
        <div class="arcade-bar">
          <h2 class="panel-title">选择游戏</h2>
          <select v-model="selectedRom" class="input arcade-select">
            <option value="" disabled>选择 ROM</option>
            <option v-for="rom in status.roms" :key="rom" :value="rom">{{ rom }}</option>
          </select>
          <button class="btn" :disabled="!selectedRom" @click="startEmulator">开始游戏</button>
          <button class="btn btn-secondary" @click="lock">退出</button>
        </div>
        <p v-if="message" class="arcade-message">{{ message }}</p>
        <p v-if="!status.roms.length" class="hint">服务器上还没有 ROM。把 zip 文件放到 jar 同级的 data/arcade/roms/ 后刷新页面。</p>
        <div class="arcade-screen-wrap">
          <div id="arcade-game" class="arcade-screen"></div>
          <div v-if="!started" class="arcade-placeholder">
            <span class="arcade-placeholder-mark">戏</span>
            <span>选好游戏后点「开始游戏」</span>
          </div>
        </div>
        <div class="arcade-steps">
          <strong>进入游戏（按顺序）</strong>
          <span>① 等 NEO-GEO 开机画面走完、出现 KOF97 标题（约 15 秒，这期间按任何键都无效）</span>
          <span>② 反复按 <b>5</b> 投币，直到右下角 CREDIT 变成 01 以上（投币成功游戏才会接受方向/拳脚键）</span>
          <span>③ 按 <b>1</b> 开始 → 教学画面按 <b>J</b>（A键）推进 → 模式选择再按 <b>J</b> 确认</span>
          <span>④ 选人画面用 <b>WASD</b> 移动光标，按 <b>J</b> 选定角色后进入对战</span>
        </div>
        <div class="arcade-keys">
          <div><strong>玩家一</strong><span>5 投币</span><span>1 开始</span><span>WASD 方向</span><span>J 轻拳/A</span><span>K 重拳/C</span><span>U 轻脚/B</span><span>I 重脚/D</span></div>
          <div><strong>玩家二</strong><span>6 投币</span><span>2 开始</span><span>方向键移动</span><span>小键盘 1 轻拳</span><span>2 重拳</span><span>3 轻脚</span><span>4 重脚</span></div>
        </div>
        <p class="hint">关键：CREDIT 为 00 时游戏不接受方向/拳脚键，必须先投币。手机用模拟器自带的虚拟摇杆和按钮。</p>
      </template>
    </section>

    <section class="panel arcade-note">
      <h2 class="panel-title">说明</h2>
      <p class="hint">模拟器程序已随本站自托管（data/arcade/emulatorjs/），不依赖外部 CDN；ROM 和 BIOS 只从本站口令保护接口读取，不会上传到任何第三方。请只使用你自己合法持有的 ROM。</p>
    </section>
  </div>
</template>
