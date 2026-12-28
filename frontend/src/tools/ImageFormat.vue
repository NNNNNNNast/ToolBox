<script setup>
import { ref } from 'vue'

const imageFile = ref(null)
const target = ref('image/png')
const preview = ref('')
const info = ref('')
const error = ref('')

const formats = [
  { value: 'image/png', label: 'PNG', ext: 'png' },
  { value: 'image/jpeg', label: 'JPEG', ext: 'jpg' },
  { value: 'image/webp', label: 'WebP', ext: 'webp' }
]

function onFileChange(event) {
  const file = event.target.files[0]
  if (!file) return
  imageFile.value = file
  preview.value = URL.createObjectURL(file)
  info.value = `原图 ${(file.size / 1024).toFixed(1)} KB`
  error.value = ''
}

async function convert() {
  if (!imageFile.value) return
  error.value = ''
  try {
    const image = new Image()
    image.src = URL.createObjectURL(imageFile.value)
    await new Promise((resolve, reject) => {
      image.onload = resolve
      image.onerror = () => reject(new Error('图片加载失败'))
    })

    const canvas = document.createElement('canvas')
    canvas.width = image.width
    canvas.height = image.height
    canvas.getContext('2d').drawImage(image, 0, 0)
    preview.value = canvas.toDataURL(target.value, 0.9)
    const format = formats.find((item) => item.value === target.value)
    info.value = `已转换为 ${format.label}`
  } catch (e) {
    error.value = `转换失败：${e.message}`
  }
}

function download() {
  if (!preview.value) return
  const format = formats.find((item) => item.value === target.value)
  const link = document.createElement('a')
  link.href = preview.value
  link.download = `converted.${format.ext}`
  link.click()
}
</script>

<template>
  <div class="field">
    <label for="format-file">选择图片</label>
    <input id="format-file" type="file" accept="image/*" @change="onFileChange" />
  </div>

  <div class="field">
    <label for="format-target">目标格式</label>
    <select id="format-target" v-model="target" class="select">
      <option v-for="format in formats" :key="format.value" :value="format.value">{{ format.label }}</option>
    </select>
  </div>

  <div class="btn-row">
    <button class="btn" @click="convert">转换</button>
    <button class="btn btn-secondary" :disabled="!info.startsWith('已转换')" @click="download">下载结果</button>
  </div>

  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <div v-if="preview" style="margin-top: 18px">
    <h2 class="panel-title">预览</h2>
    <img :src="preview" alt="格式转换预览" style="max-width: 100%; border-radius: 8px" />
    <p class="hint" style="margin-top: 8px">{{ info }}</p>
  </div>
</template>
