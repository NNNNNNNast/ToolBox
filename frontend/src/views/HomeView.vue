<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { fetchCategories, fetchTools } from '../api'
import ToolGrid from '../components/ToolGrid.vue'
import { colorOf } from '../categoryColors'

const tools = ref([])
const categories = ref([])
const keyword = ref('')
const activeCategory = ref('')
const loading = ref(true)
const error = ref('')
const searchInput = ref(null)

const RECENT_KEY = 'toolbox-recent'
const recentCodes = ref([])

const recentTools = computed(() =>
  recentCodes.value
    .map((code) => tools.value.find((t) => t.code === code))
    .filter(Boolean)
    .slice(0, 6)
)

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return tools.value.filter((tool) => {
    const matchCategory = !activeCategory.value || tool.category === activeCategory.value
    const haystack = `${tool.name} ${tool.tags || ''} ${tool.description || ''}`.toLowerCase()
    return matchCategory && (!kw || haystack.includes(kw))
  })
})

function focusSearch(event) {
  if (event.key === '/' && !['INPUT', 'TEXTAREA'].includes(document.activeElement.tagName)) {
    event.preventDefault()
    searchInput.value?.focus()
  }
}

onMounted(async () => {
  try {
    const [toolList, categoryList] = await Promise.all([fetchTools(), fetchCategories()])
    tools.value = toolList
    categories.value = categoryList
    try {
      recentCodes.value = JSON.parse(localStorage.getItem(RECENT_KEY) || '[]')
    } catch {
      recentCodes.value = []
    }
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
  window.addEventListener('keydown', focusSearch)
})

onUnmounted(() => window.removeEventListener('keydown', focusSearch))
</script>

<template>
  <section class="hero">
    <h1>常用工具，随手可用</h1>
  </section>

  <div v-if="error" class="error">{{ error }}</div>

  <template v-else>
    <div class="stats">
      <div class="stat"><span class="stat-value">{{ tools.length }}</span><span class="stat-label">个工具</span></div>
      <div class="stat"><span class="stat-value">{{ categories.length }}</span><span class="stat-label">个分类</span></div>
      <div class="stat"><span class="stat-value">100%</span><span class="stat-label">本地运算</span></div>
    </div>

    <div class="search-box">
      <input ref="searchInput" v-model="keyword" type="search" placeholder="搜索工具名称或标签，例如：Base64、时间戳" />
      <span class="kbd">/</span>
    </div>

    <div class="category-tabs">
      <button class="category-tab" :class="{ active: !activeCategory }" @click="activeCategory = ''">
        全部
      </button>
      <button
        v-for="category in categories"
        :key="category.code"
        class="category-tab"
        :class="{ active: activeCategory === category.code }"
        :style="{ '--tab-color': colorOf(category.code) }"
        @click="activeCategory = category.code"
      >
        {{ category.name }}
      </button>
    </div>

    <div v-if="loading" class="loading">加载中…</div>
    <template v-else>
      <template v-if="!keyword && !activeCategory && recentTools.length">
        <h2 class="section-title">最近使用</h2>
        <ToolGrid :tools="recentTools" />
        <h2 class="section-title" style="margin-top: 28px">全部工具</h2>
      </template>
      <ToolGrid :tools="filtered" />
    </template>
  </template>
</template>
