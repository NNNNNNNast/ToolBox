<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { fetchGameScores, submitGameScore } from '../api'
import { gameByCode, rememberBest } from '../games'
import { setProfileName, useProfile } from '../composables/useProfile'

const route = useRoute()
const code = computed(() => String(route.params.code || ''))
const game = computed(() => gameByCode(code.value))

const score = ref(0)
const { name: profile } = useProfile()
const player = computed({
  get: () => profile.value,
  set: (value) => setProfileName(value)
})
const scores = ref([])
const total = ref(0)
const message = ref('')
const submitting = ref(false)
const gameRef = ref(null)
const finished = ref(false)

async function loadScores() {
  if (!game.value) return
  try {
    const data = await fetchGameScores(game.value.code, 10)
    scores.value = data.scores || []
    total.value = data.total || 0
  } catch {
    scores.value = []
    total.value = 0
  }
}

function onScore(value) {
  score.value = value
}

function onGameOver() {
  finished.value = true
}

async function submit() {
  if (!game.value) return
  if (score.value < 1) {
    message.value = '先玩一局拿到分数再提交'
    return
  }
  submitting.value = true
  message.value = ''
  try {
    const data = await submitGameScore(game.value.code, player.value, score.value)
    setProfileName(player.value)
    rememberBest(game.value.code, score.value)
    message.value = `提交成功，当前排第 ${data.rank} 名`
    await loadScores()
  } catch (error) {
    message.value = error.message || '提交失败，请稍后重试'
  } finally {
    submitting.value = false
  }
}

function restart() {
  gameRef.value?.reset()
  finished.value = false
  message.value = ''
}

function formatTime(timestamp) {
  const date = new Date(timestamp)
  const pad = (value) => String(value).padStart(2, '0')
  return `${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

watch(code, () => {
  score.value = 0
  finished.value = false
  message.value = ''
  loadScores()
})

onMounted(loadScores)
</script>

<template>
  <div v-if="!game" class="empty">没有这个游戏，回到<a href="/games">小游戏大厅</a>看看。</div>

  <div v-else class="game-detail">
    <div class="crumb"><RouterLink to="/games">小游戏</RouterLink> / {{ game.name }}</div>

    <div class="tool-heading">
      <h1>{{ game.name }}</h1>
      <p>{{ game.description }}</p>
    </div>

    <div class="game-layout">
      <section class="panel game-main">
        <div class="game-main-head">
          <h2 class="panel-title">对局区</h2>
          <button class="btn btn-sm btn-secondary" @click="restart">重新开始</button>
        </div>
        <component
          :is="game.component"
          ref="gameRef"
          @update:score="onScore"
          @game-over="onGameOver"
        />
      </section>

      <aside class="game-side">
        <section class="panel">
          <h2 class="panel-title">提交成绩</h2>
          <div class="field">
            <label for="game-player">署名</label>
            <input
              id="game-player"
              v-model="player"
              class="input"
              maxlength="16"
              placeholder="匿名"
            />
          </div>
          <div class="game-current">
            <span>本局成绩</span>
            <strong>{{ score }} {{ game.unit }}</strong>
          </div>
          <button class="btn" :disabled="submitting || score < 1" @click="submit">
            {{ submitting ? '提交中…' : '提交到排行榜' }}
          </button>
          <p v-if="message" class="game-message">{{ message }}</p>
          <p class="hint">排行榜所有人可见，提交后不能删除。</p>
        </section>

        <section class="panel">
          <h2 class="panel-title">公共排行榜 <span class="game-total">{{ total }} 条</span></h2>
          <ol v-if="scores.length" class="rank-list">
            <li v-for="(item, index) in scores" :key="item.id" class="rank-row">
              <span class="rank-index" :class="{ top: index < 3 }">{{ index + 1 }}</span>
              <span class="rank-name">{{ item.player }}</span>
              <span class="rank-score">{{ item.score }} {{ game.unit }}</span>
              <span class="rank-time">{{ formatTime(item.createdAt) }}</span>
            </li>
          </ol>
          <p v-else class="hint">还没有人上榜，来当第一个。</p>
        </section>

        <section class="panel">
          <h2 class="panel-title">玩法要点</h2>
          <ul class="game-tips">
            <li v-for="tip in game.tips" :key="tip">{{ tip }}</li>
          </ul>
        </section>
      </aside>
    </div>
  </div>
</template>
