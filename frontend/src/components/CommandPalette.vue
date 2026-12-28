<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'

const props = defineProps({
  open: Boolean,
  tools: { type: Array, default: () => [] },
  categories: { type: Array, default: () => [] },
  dark: Boolean
})
const emit = defineEmits(['close', 'toggle-theme'])
const router = useRouter()

const query = ref('')
const selected = ref(0)
const inputEl = ref(null)

const items = computed(() => {
  const list = []
  props.tools.forEach((tool) => {
    list.push({
      key: `tool-${tool.code}`,
      group: '工具',
      title: tool.name,
      desc: tool.description,
      keywords: `${tool.code} ${tool.keywords || ''}`,
      run: () => router.push(`/tool/${tool.code}`)
    })
  })
  props.categories.forEach((category) => {
    list.push({
      key: `cat-${category.code}`,
      group: '导航',
      title: `分类：${category.name}`,
      desc: '浏览该分类下的工具',
      keywords: category.code,
      run: () => router.push(`/category/${category.code}`)
    })
  })
  list.push(
    {
      key: 'voice',
      group: '动作',
      title: '打开语音留言墙',
      desc: '录一段话留在公共留言墙上',
      keywords: 'voice yuyin liuyan 留言 录音 语音',
      run: () => router.push('/voice')
    },
    {
      key: 'games',
      group: '动作',
      title: '打开小游戏',
      desc: '2048、打地鼠、24 点、五子棋、小小格斗',
      keywords: 'games youxi 游戏 2048 打地鼠 24点 五子棋 格斗 拳击 fighting 黑白棋 翻转棋 othello 象棋 中国象棋 xiangqi 斗地主 地主 牌 doudizhu 国际象棋 国象 chess',
      run: () => router.push('/games')
    },
    {
      key: 'arcade',
      group: '动作',
      title: '打开内部街机厅',
      desc: '口令进入，浏览器里运行经典街机 ROM',
      keywords: 'arcade jieji 街机 拳皇 kof 97 emulator 模拟器',
      run: () => router.push('/arcade')
    },
    {
      key: 'pipeline',
      group: '动作',
      title: '打开工具流水线',
      desc: '把多个工具串成一条链',
      keywords: 'pipeline liushuixian 组合 批量',
      run: () => router.push('/tool/pipeline')
    },
    {
      key: 'theme',
      group: '动作',
      title: props.dark ? '切换浅色主题' : '切换深色主题',
      desc: '记住你的选择',
      keywords: 'theme zhuti 深色 浅色 夜间',
      run: () => emit('toggle-theme')
    },
    {
      key: 'home',
      group: '动作',
      title: '回到工具广场',
      desc: '显示全部工具',
      keywords: 'home shouye 首页 广场',
      run: () => router.push('/')
    }
  )
  const keyword = query.value.trim().toLowerCase()
  if (!keyword) return list
  return list.filter((item) =>
    `${item.title} ${item.desc} ${item.keywords}`.toLowerCase().includes(keyword)
  )
})

watch(() => props.open, (open) => {
  if (open) {
    query.value = ''
    selected.value = 0
    nextTick(() => inputEl.value?.focus())
  }
})

watch(selected, () => {
  nextTick(() => {
    document.querySelector('.cmd-item.active')?.scrollIntoView({ block: 'nearest' })
  })
})

function choose(item) {
  if (!item) return
  item.run()
  emit('close')
}

function onKeydown(event) {
  const length = items.value.length
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    if (length) selected.value = (selected.value + 1) % length
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    if (length) selected.value = (selected.value - 1 + length) % length
  } else if (event.key === 'Enter') {
    event.preventDefault()
    choose(items.value[selected.value])
  } else if (event.key === 'Escape') {
    event.preventDefault()
    emit('close')
  }
}
</script>

<template>
  <div v-if="open" class="cmd-overlay" @mousedown.self="emit('close')">
    <div class="cmd-panel">
      <div class="cmd-search">
        <span class="cmd-glyph">⌕</span>
        <input
          ref="inputEl"
          v-model="query"
          class="cmd-input"
          placeholder="搜索工具或输入命令…"
          autocomplete="off"
          @keydown="onKeydown"
        />
        <kbd class="cmd-kbd">esc</kbd>
      </div>

      <div class="cmd-list">
        <template v-for="(item, index) in items" :key="item.key">
          <div v-if="index === 0 || item.group !== items[index - 1].group" class="cmd-group">
            {{ item.group }}
          </div>
          <button
            class="cmd-item"
            :class="{ active: index === selected }"
            @click="choose(item)"
            @mouseenter="selected = index"
          >
            <span class="cmd-item-title">{{ item.title }}</span>
            <span class="cmd-item-desc">{{ item.desc }}</span>
          </button>
        </template>
        <div v-if="!items.length" class="cmd-empty">没有匹配项</div>
      </div>

      <div class="cmd-foot">
        <span>↑↓ 选择</span>
        <span>↵ 执行</span>
        <span>esc 关闭</span>
      </div>
    </div>
  </div>
</template>
