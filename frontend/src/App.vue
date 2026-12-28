<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { fetchCategories, fetchTools } from './api'
import CommandPalette from './components/CommandPalette.vue'
import { setProfileName, useProfile } from './composables/useProfile'

const route = useRoute()
const categories = ref([])
const tools = ref([])
const dark = ref(false)
const paletteOpen = ref(false)
const profileOpen = ref(false)
const draftName = ref('')
const { name: profile } = useProfile()

function onGlobalKeydown(event) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    paletteOpen.value = !paletteOpen.value
  } else if (event.key === 'Escape') {
    paletteOpen.value = false
    profileOpen.value = false
  }
}

function applyTheme(value) {
  document.documentElement.dataset.theme = value ? 'dark' : 'light'
  localStorage.setItem('toolbox-theme', value ? 'dark' : 'light')
}

function toggleTheme() {
  dark.value = !dark.value
  applyTheme(dark.value)
}

function openProfile() {
  draftName.value = profile.value
  profileOpen.value = true
}

function saveProfile() {
  setProfileName(draftName.value)
  profileOpen.value = false
}

onMounted(async () => {
  const saved = localStorage.getItem('toolbox-theme')
  dark.value = saved ? saved === 'dark' : window.matchMedia('(prefers-color-scheme: dark)').matches
  applyTheme(dark.value)
  try {
    categories.value = await fetchCategories()
    tools.value = await fetchTools()
  } catch {
    // 目录加载失败不影响主界面
  }
  window.addEventListener('keydown', onGlobalKeydown)
})

onUnmounted(() => window.removeEventListener('keydown', onGlobalKeydown))
</script>

<template>
  <div class="app-shell">
    <header class="site-header">
      <div class="container header-inner">
        <RouterLink to="/" class="brand">
          <span class="brand-mark">工</span>
          <span class="brand-name">工具箱</span>
        </RouterLink>
        <nav class="header-nav">
          <RouterLink to="/" :class="{ active: route.path === '/' }">全部</RouterLink>
          <RouterLink
            v-for="c in categories"
            :key="c.code"
            :to="`/category/${c.code}`"
            :class="{ active: route.path === `/category/${c.code}` }"
          >{{ c.name }}</RouterLink>
          <RouterLink to="/voice" class="nav-voice" :class="{ active: route.path === '/voice' }">
            <span class="nav-voice-mark">♪</span>语音留言墙
          </RouterLink>
          <RouterLink to="/games" class="nav-games" :class="{ active: route.path.startsWith('/games') }">
            <span class="nav-games-mark">戏</span>小游戏
          </RouterLink>
          <RouterLink to="/arcade" class="nav-arcade" :class="{ active: route.path === '/arcade' }">
            <span class="nav-arcade-mark">机</span>街机厅
          </RouterLink>
        </nav>
        <div class="header-actions">
          <button class="profile-trigger" title="个人信息设置" @click="openProfile">
            <span class="profile-avatar">{{ profile ? profile.slice(0, 1) : '我' }}</span>
            <span class="profile-name">{{ profile || '设置昵称' }}</span>
          </button>
          <RouterLink to="/voice" class="icon-btn voice-entry" title="语音留言墙">♪</RouterLink>
          <RouterLink to="/games" class="icon-btn games-entry" title="小游戏">戏</RouterLink>
          <RouterLink to="/arcade" class="icon-btn arcade-entry" title="街机厅">机</RouterLink>
          <button class="search-trigger" title="搜索工具（Ctrl+K）" @click="paletteOpen = true">
            <span>⌕</span><span class="search-trigger-text">搜索</span><kbd>Ctrl K</kbd>
          </button>
          <button class="icon-btn" :title="dark ? '切换浅色' : '切换深色'" @click="toggleTheme">
            {{ dark ? '☀' : '☾' }}
          </button>
        </div>
      </div>
    </header>

    <main class="site-main container">
      <RouterView />
    </main>

    <CommandPalette
      :open="paletteOpen"
      :tools="tools"
      :categories="categories"
      :dark="dark"
      @close="paletteOpen = false"
      @toggle-theme="toggleTheme"
    />

    <div v-if="profileOpen" class="modal-mask" @click.self="profileOpen = false">
      <div class="modal-card" role="dialog" aria-modal="true" aria-label="个人信息设置">
        <div class="modal-head">
          <h2>个人信息设置</h2>
          <button class="icon-btn" title="关闭" @click="profileOpen = false">×</button>
        </div>
        <div class="field">
          <label for="profile-name-input">昵称（游戏与留言共用）</label>
          <input
            id="profile-name-input"
            v-model="draftName"
            class="input"
            maxlength="16"
            placeholder="留空则使用匿名"
            @keyup.enter="saveProfile"
          />
        </div>
        <p class="hint">保存在本机浏览器，排行榜、联机房间与语音留言墙都会使用这个名称。</p>
        <div class="btn-row">
          <button class="btn" @click="saveProfile">保存</button>
          <button class="btn btn-secondary" @click="profileOpen = false">取消</button>
        </div>
      </div>
    </div>
  </div>
</template>
