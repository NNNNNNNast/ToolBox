import { computed, ref, watch } from 'vue'
import { profileName, setProfileName, useProfile } from './useProfile'

/**
 * 通用联机房间：拉取式轮询 + 服务端权威状态。
 *
 * 五个游戏接口约定一致：POST {path}/enter|move|restart|leave，GET {path}/state。
 * 各游戏只需解释 snapshot 里的字段，不再重复写入座、心跳、版本比对这些骨架。
 *
 * 服务端快照约定：
 *   { version, changed, seat, notice, ...游戏自己的棋盘 }
 * changed=false 时不带棋盘，只回元数据，这里做合并而不是整体替换。
 */
export function useOnlineRoom({ path, clientIdKey, pollMs = 1000 }) {
  const clientId = loadClientId(clientIdKey)
  const nickname = ref(loadName())
  const snapshot = ref(null)
  const seat = ref(0)
  const version = ref(-1)
  const online = ref(false)
  const error = ref('')

  const state = computed(() => snapshot.value || {})
  let timer = null

  watch(useProfile().name, (value) => {
    if (value) nickname.value = value
  })

  function stopPolling() {
    if (timer) {
      clearTimeout(timer)
      timer = null
    }
  }

  function apply(data) {
    if (!data) return
    if (typeof data.seat === 'number') seat.value = data.seat
    if (typeof data.version === 'number') version.value = data.version
    if (data.changed || !snapshot.value) {
      snapshot.value = data
    } else {
      snapshot.value = { ...snapshot.value, ...data }
    }
  }

  async function postJson(action, fields = {}) {
    const body = new URLSearchParams({ clientId, ...fields })
    const response = await fetch(`/api${path}/${action}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body
    })
    const result = await response.json().catch(() => ({ code: 1, message: '服务返回异常' }))
    if (result.code !== 0) {
      throw new Error(result.message || '操作失败')
    }
    return result.data
  }

  async function poll() {
    try {
      const query = new URLSearchParams({ clientId, v: String(version.value) })
      const response = await fetch(`/api${path}/state?${query.toString()}`)
      const result = await response.json()
      if (result.code === 0) {
        apply(result.data)
        online.value = true
        error.value = ''
      }
    } catch {
      online.value = false
    }
    timer = setTimeout(poll, pollMs)
  }

  /** 进入房间；已在座会直接恢复原座位 */
  async function enter() {
    try {
      apply(await postJson('enter', { name: nickname.value.trim() }))
      online.value = true
      error.value = ''
    } catch (e) {
      online.value = false
      error.value = e.message || '进房间失败'
    }
    stopPolling()
    timer = setTimeout(poll, pollMs)
  }

  /** 发起一个动作，失败时把版本打回 -1，下次轮询强制拉全量以纠正本地乐观状态 */
  async function send(action, fields = {}) {
    try {
      apply(await postJson(action, fields))
      error.value = ''
      return true
    } catch (e) {
      error.value = e.message || '操作失败'
      version.value = -1
      return false
    }
  }

  const move = (fields) => send('move', fields)
  const restart = () => send('restart')

  async function leave() {
    stopPolling()
    try {
      await postJson('leave')
    } catch {
      // 离开失败不影响本地切回单人模式，服务端靠心跳超时清座
    }
    seat.value = 0
    snapshot.value = null
    version.value = -1
    online.value = false
  }

  async function setName(name) {
    const value = (name || '').trim()
    if (!value) return
    setProfileName(value)
    nickname.value = value
    await enter()
  }

  return { clientId, nickname, state, seat, version, online, error, enter, move, restart, leave, send, stopPolling, setName }
}

function loadClientId(key) {
  const create = () => 'g' + Math.random().toString(36).slice(2, 10) + Date.now().toString(36)
  try {
    const saved = localStorage.getItem(key)
    if (saved && saved.length >= 8 && saved.length <= 64) return saved
    const created = create()
    localStorage.setItem(key, created)
    return created
  } catch {
    return create()
  }
}

function loadName() {
  const saved = profileName()
  return saved === '匿名' ? '棋手' + Math.floor(1000 + Math.random() * 9000) : saved
}
