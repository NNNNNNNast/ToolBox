import { ref } from 'vue'

/**
 * 全站个人信息：目前只保存昵称，沿用 game-player 键，供排行榜、联机房间与语音留言共用。
 * 同一标签页通过自定义事件同步，跨标签页通过 storage 事件同步。
 */
const STORAGE_KEY = 'game-player'
const UPDATE_EVENT = 'toolbox-profile-change'
const DEFAULT_NAME = '匿名'

function readName() {
  try {
    return (localStorage.getItem(STORAGE_KEY) || '').trim()
  } catch {
    return ''
  }
}

const name = ref(typeof window !== 'undefined' ? readName() : '')

if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    if (event.key === STORAGE_KEY) name.value = readName()
  })
  window.addEventListener(UPDATE_EVENT, () => {
    name.value = readName()
  })
}

/** 供组件直接 v-model 或读取的响应式昵称 */
export function useProfile() {
  return { name }
}

/** 未设置时的兜底名，用于提交成绩与留言 */
export function profileName() {
  return name.value || DEFAULT_NAME
}

export function setProfileName(value) {
  const trimmed = String(value || '').trim().slice(0, 16)
  try {
    if (trimmed) localStorage.setItem(STORAGE_KEY, trimmed)
    else localStorage.removeItem(STORAGE_KEY)
  } catch {
    // 隐私模式下仍能在本页生效
  }
  name.value = trimmed
  if (typeof window !== 'undefined') {
    window.dispatchEvent(new Event(UPDATE_EVENT))
  }
  return trimmed
}
