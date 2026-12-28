<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { fetchCategories, fetchTools } from '../api'
import ToolGrid from '../components/ToolGrid.vue'

const route = useRoute()
const tools = ref([])
const categories = ref([])
const loading = ref(true)
const error = ref('')

const current = computed(() => categories.value.find((item) => item.code === route.params.code))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [toolList, categoryList] = await Promise.all([
      fetchTools({ category: route.params.code }),
      fetchCategories()
    ])
    tools.value = toolList
    categories.value = categoryList
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(() => route.params.code, load)
</script>

<template>
  <div class="crumb"><RouterLink to="/">全部工具</RouterLink> / {{ current?.name || '分类' }}</div>

  <section class="hero">
    <h1>{{ current?.name || '工具分类' }}</h1>
    <p>{{ current?.description || '按领域整理的工具集合' }}</p>
  </section>

  <div v-if="error" class="error">{{ error }}</div>
  <div v-else-if="loading" class="loading">加载中…</div>
  <ToolGrid v-else :tools="tools" />
</template>
