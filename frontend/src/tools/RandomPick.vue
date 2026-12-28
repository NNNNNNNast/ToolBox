<script setup>
import { computed, ref } from 'vue'
import { copyText } from '../utils/clipboard'

const names = ref('')
const count = ref(1)
const allowRepeat = ref(false)
const picked = ref([])
const error = ref('')

const list = computed(() => names.value.split(/\r?\n/).map((line) => line.trim()).filter(Boolean))

function draw() {
  error.value = ''
  if (list.value.length === 0) {
    error.value = '请先在文本框中每行输入一个名字'
    return
  }
  const n = Math.min(Math.max(1, Number(count.value) || 1), allowRepeat.value ? 100 : list.value.length)
  const pool = allowRepeat.value ? list.value : [...list.value]
  const result = []
  for (let i = 0; i < n; i++) {
    if (!allowRepeat.value && pool.length === 0) break
    const index = Math.floor(Math.random() * pool.length)
    result.push(allowRepeat.value ? pool[index] : pool.splice(index, 1)[0])
  }
  picked.value = result
}

function shuffle() {
  error.value = ''
  if (list.value.length === 0) {
    error.value = '请先输入名单'
    return
  }
  const pool = [...list.value]
  for (let i = pool.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[pool[i], pool[j]] = [pool[j], pool[i]]
  }
  picked.value = pool
}
</script>

<template>
  <div class="field">
    <label for="pick-names">名单（每行一个）</label>
    <textarea id="pick-names" v-model="names" class="textarea" style="min-height: 160px"
      placeholder="张三&#10;李四&#10;王五"></textarea>
  </div>
  <div class="btn-row">
    <div class="field" style="flex: 0 0 130px">
      <label for="pick-count">抽取数量</label>
      <input id="pick-count" v-model.number="count" class="input" type="number" min="1" step="1" />
    </div>
    <label class="checkbox-label"><input v-model="allowRepeat" type="checkbox" /> 允许重复</label>
  </div>
  <div class="btn-row">
    <button class="btn" @click="draw">随机抽取</button>
    <button class="btn btn-secondary" @click="shuffle">打乱顺序</button>
    <button v-if="picked.length" class="btn btn-secondary"
      @click="copyText(picked.join('\n'))">复制结果</button>
  </div>
  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <template v-else-if="picked.length">
    <h2 class="panel-title" style="margin-top: 18px">抽取结果</h2>
    <div class="pick-list">
      <span v-for="(name, index) in picked" :key="index" class="pick-chip">{{ index + 1 }}. {{ name }}</span>
    </div>
  </template>
  <p class="hint" style="margin-top: 10px">名单共 {{ list.length }} 人。使用浏览器随机数，不保存任何记录。</p>
</template>
