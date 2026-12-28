<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { fetchTool, fetchTools, reportUse } from '../api'
import { toolComponents } from '../tools'

const route = useRoute()
const tool = ref(null)
const related = ref([])
const error = ref('')
const copied = ref(false)

const RECENT_KEY = 'toolbox-recent'

const activeComponent = computed(() => (tool.value ? toolComponents[tool.value.code] : null))

function remember(code) {
  try {
    const list = JSON.parse(localStorage.getItem(RECENT_KEY) || '[]').filter((item) => item !== code)
    list.unshift(code)
    localStorage.setItem(RECENT_KEY, JSON.stringify(list.slice(0, 12)))
  } catch {
    // localStorage 不可用时忽略
  }
}

async function copyLink() {
  try {
    await navigator.clipboard.writeText(window.location.href)
    copied.value = true
    setTimeout(() => { copied.value = false }, 1500)
  } catch {
    copied.value = false
  }
}

async function load() {
  error.value = ''
  tool.value = null
  try {
    const [detail, all] = await Promise.all([fetchTool(route.params.code), fetchTools()])
    tool.value = detail
    related.value = all
      .filter((item) => item.category === detail.category && item.code !== detail.code)
      .slice(0, 5)
  } catch (e) {
    error.value = e.message
  }
}

onMounted(load)
watch(() => route.params.code, load)
watch(tool, (value) => {
  if (value) {
    remember(value.code)
    reportUse(value.code).catch(() => {})
  }
})
</script>

<template>
  <div v-if="error" class="error">{{ error }}</div>
  <div v-else-if="!tool" class="loading">加载中…</div>

  <template v-else>
    <div class="crumb">
      <RouterLink to="/">全部工具</RouterLink> /
      <RouterLink :to="`/category/${tool.category}`">{{ tool.category }}</RouterLink> /
      {{ tool.name }}
    </div>

    <section class="tool-heading">
      <h1>{{ tool.name }}</h1>
      <p>{{ tool.description }}</p>
    </section>

    <div class="tool-layout">
      <div class="panel">
        <component :is="activeComponent" v-if="activeComponent" />
        <div v-else class="empty">该工具暂未实现</div>
      </div>

      <aside>
        <div class="panel">
          <h2 class="panel-title">说明与操作</h2>
          <p class="hint">所有计算都在浏览器中完成，输入内容不会发送到服务器。刷新后输入不会保留。</p>
          <div class="btn-row" style="margin-top: 14px">
            <button class="btn btn-secondary btn-sm" @click="copyLink">{{ copied ? '已复制' : '复制链接' }}</button>
          </div>
        </div>

        <div v-if="related.length" class="panel">
          <h2 class="panel-title">同类工具</h2>
          <div class="side-list">
            <RouterLink v-for="item in related" :key="item.code" :to="item.route" class="side-chip">
              {{ item.name }}
            </RouterLink>
          </div>
        </div>
      </aside>
    </div>
  </template>
</template>
