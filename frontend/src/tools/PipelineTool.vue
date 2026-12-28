<script setup>
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { copyText } from '../utils/clipboard'
import { transforms } from './transforms'

const STORAGE_KEY = 'toolbox-pipelines'

function createStep(type = 'dedupe', initial = {}) {
  const definition = transforms[type]
  const params = {}
  definition.params?.forEach((param) => {
    params[param.key] = initial[param.key] ?? param.default
  })
  return {
    id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    type,
    params
  }
}

const input = ref('')
const steps = ref([createStep('dedupe'), createStep('line-clean')])
const outputs = ref([])
const result = ref('')
const error = ref('')
const recipes = ref({})
const recipeName = ref('')
const selectedRecipe = ref('')
let timer = null

function loadRecipes() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    recipes.value = raw ? JSON.parse(raw) : {}
  } catch {
    recipes.value = {}
  }
}

function persistRecipes() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(recipes.value))
}

function saveRecipe() {
  const name = recipeName.value.trim()
  if (!name) return
  recipes.value[name] = steps.value.map((step) => ({
    type: step.type,
    params: { ...step.params }
  }))
  persistRecipes()
  selectedRecipe.value = name
}

function applyRecipe() {
  const recipe = recipes.value[selectedRecipe.value]
  if (!recipe) return
  steps.value = recipe.map((step) => createStep(step.type, step.params))
}

function deleteRecipe() {
  const name = selectedRecipe.value
  if (!name) return
  delete recipes.value[name]
  persistRecipes()
  selectedRecipe.value = ''
}

function changeStep(index, type) {
  steps.value[index] = createStep(type)
}

function moveStep(index, delta) {
  const target = index + delta
  if (target < 0 || target >= steps.value.length) return
  const next = steps.value.slice()
  ;[next[index], next[target]] = [next[target], next[index]]
  steps.value = next
}

function removeStep(index) {
  steps.value = steps.value.filter((_, i) => i !== index)
}

function preview(value) {
  if (!value) return '—'
  const flat = value.replace(/\n/g, ' ↵ ')
  return flat.length > 160 ? `${flat.slice(0, 160)}…` : flat
}

async function evaluate() {
  clearTimeout(timer)
  let current = input.value
  const collected = []
  let activeStep = null
  error.value = ''
  try {
    for (const step of steps.value) {
      activeStep = step
      current = await transforms[step.type].run(current, step.params)
      collected.push(current)
    }
    outputs.value = collected
    result.value = current
  } catch (e) {
    outputs.value = collected
    result.value = ''
    error.value = `${transforms[activeStep.type].label}：${e.message}`
  }
}

function schedule() {
  clearTimeout(timer)
  timer = setTimeout(evaluate, 120)
}

function copy() {
  if (result.value) copyText(result.value)
}

watch([input, steps], schedule, { deep: true })

onMounted(() => {
  loadRecipes()
  evaluate()
})

onUnmounted(() => clearTimeout(timer))
</script>

<template>
  <div class="pipe-recipes">
    <select v-model="selectedRecipe" class="select">
      <option value="">选择已保存的配方</option>
      <option v-for="(_, name) in recipes" :key="name" :value="name">{{ name }}</option>
    </select>
    <button class="btn btn-secondary" :disabled="!selectedRecipe" @click="applyRecipe">载入</button>
    <button class="btn btn-secondary btn-danger" :disabled="!selectedRecipe" @click="deleteRecipe">删除</button>
    <input v-model="recipeName" class="input pipe-name" placeholder="新配方名称" />
    <button class="btn" :disabled="!recipeName.trim()" @click="saveRecipe">保存当前步骤</button>
  </div>

  <div class="field">
    <label for="pipe-input">输入文本</label>
    <textarea id="pipe-input" v-model="input" class="textarea" placeholder="粘贴要处理的文本，结果会实时更新…"></textarea>
  </div>

  <div class="pipe-steps">
    <div v-for="(step, index) in steps" :key="step.id" class="pipe-step">
      <div class="pipe-step-head">
        <span class="pipe-index">{{ index + 1 }}</span>
        <select class="select pipe-select" :value="step.type" @change="changeStep(index, $event.target.value)">
          <option v-for="(definition, key) in transforms" :key="key" :value="key">{{ definition.label }}</option>
        </select>
        <button class="btn btn-sm" :disabled="index === 0" title="上移" @click="moveStep(index, -1)">↑</button>
        <button class="btn btn-sm" :disabled="index === steps.length - 1" title="下移" @click="moveStep(index, 1)">↓</button>
        <button class="btn btn-sm btn-secondary" @click="removeStep(index)">删除</button>
      </div>

      <div v-if="transforms[step.type].params?.length" class="pipe-params">
        <label v-for="param in transforms[step.type].params" :key="param.key" class="pipe-param">
          <span>{{ param.label }}</span>
          <input
            v-if="param.type === 'text'"
            v-model="step.params[param.key]"
            class="input"
            type="text"
          />
          <select v-else-if="param.type === 'select'" v-model="step.params[param.key]" class="select">
            <option v-for="option in param.options" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
          <input v-else v-model="step.params[param.key]" type="checkbox" />
        </label>
      </div>

      <div class="pipe-preview">{{ preview(outputs[index]) }}</div>
    </div>
  </div>

  <div class="btn-row" style="margin: 12px 0 18px">
    <button class="btn btn-secondary" @click="steps.push(createStep())">+ 添加步骤</button>
  </div>

  <h2 class="panel-title">最终结果</h2>
  <div v-if="error" class="error">{{ error }}</div>
  <div v-else class="result">{{ result || '—' }}</div>
  <div v-if="result && !error" class="btn-row" style="margin-top: 12px">
    <button class="btn btn-secondary" @click="copy">复制结果</button>
  </div>
</template>
