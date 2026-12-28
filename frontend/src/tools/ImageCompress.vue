<script setup>
import { computed, ref } from 'vue'

const imageFile = ref(null)
const quality = ref(0.8)
const maxWidth = ref(1600)
const preview = ref('')
const info = ref('')
const error = ref('')
const busy = ref(false)
const isLossy = ref(false)
const fellBack = ref(false)
const outputExt = ref('png')
const qualityText = computed(() => Math.round(quality.value * 100))

let previewUrl = ''

function setPreview(blob) {
  if (previewUrl) URL.revokeObjectURL(previewUrl)
  previewUrl = URL.createObjectURL(blob)
  preview.value = previewUrl
}

function formatOf(file) {
  const mime = (file.type || '').toLowerCase()
  if (mime === 'image/jpeg') return { mime: 'image/jpeg', ext: 'jpg', lossy: true }
  if (mime === 'image/webp') return { mime: 'image/webp', ext: 'webp', lossy: true }
  return { mime: 'image/png', ext: 'png', lossy: false }
}

function extOf(file, format) {
  const matched = (file.name || '').toLowerCase().match(/\.([a-z0-9]+)$/)
  if (!matched) return format.ext
  return matched[1] === 'jpeg' ? 'jpg' : matched[1]
}

function onFileChange(event) {
  const file = event.target.files[0]
  if (!file) return
  const format = formatOf(file)
  imageFile.value = file
  isLossy.value = format.lossy
  outputExt.value = extOf(file, format)
  fellBack.value = false
  setPreview(file)
  info.value = `原图 ${(file.size / 1024).toFixed(1)} KB`
  error.value = ''
}

async function compress() {
  if (!imageFile.value) return
  const widthLimit = Number(maxWidth.value)
  if (!Number.isFinite(widthLimit) || widthLimit <= 0) {
    error.value = '最大宽度需为正数'
    return
  }
  busy.value = true
  error.value = ''
  try {
    const image = new Image()
    image.src = URL.createObjectURL(imageFile.value)
    await new Promise((resolve, reject) => {
      image.onload = resolve
      image.onerror = () => reject(new Error('图片加载失败'))
    })
    URL.revokeObjectURL(image.src)

    const scale = Math.min(1, widthLimit / image.width)
    const width = Math.round(image.width * scale)
    const height = Math.round(image.height * scale)
    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = height
    canvas.getContext('2d').drawImage(image, 0, 0, width, height)

    const format = formatOf(imageFile.value)
    let blob = await new Promise((resolve) =>
      canvas.toBlob(resolve, format.mime, format.lossy ? quality.value : undefined)
    )
    if (!blob) throw new Error('浏览器不支持导出该格式')

    const originalSize = imageFile.value.size
    fellBack.value = blob.size >= originalSize
    if (fellBack.value) {
      blob = imageFile.value
      outputExt.value = extOf(imageFile.value, format)
    } else {
      outputExt.value = format.ext
    }

    setPreview(blob)
    const label = fellBack.value ? '输出更大，已保留原图：' : ''
    info.value = `${label}${(originalSize / 1024).toFixed(1)} KB → ${(blob.size / 1024).toFixed(1)} KB（${width}×${height}）`
  } catch (e) {
    error.value = e.message
  } finally {
    busy.value = false
  }
}

function download() {
  if (!preview.value) return
  const link = document.createElement('a')
  link.href = preview.value
  link.download = `compressed.${outputExt.value}`
  link.click()
}
</script>

<template>
  <div class="field">
    <label for="compress-file">选择图片</label>
    <input id="compress-file" type="file" accept="image/*" @change="onFileChange" />
  </div>

  <div class="field" v-if="isLossy">
    <label for="compress-quality">压缩质量：{{ qualityText }}%</label>
    <input id="compress-quality" v-model.number="quality" type="range" min="0.1" max="1" step="0.05" />
  </div>
  <p v-else-if="imageFile" class="hint" style="margin: -8px 0 15px">PNG 为无损格式，通过缩小尺寸减小体积。</p>

  <div class="field">
    <label for="compress-width">最大宽度（像素）</label>
    <input id="compress-width" v-model.number="maxWidth" class="input" type="number" min="100" max="8000" />
  </div>

  <div class="btn-row">
    <button class="btn" :disabled="busy" @click="compress">{{ busy ? '处理中…' : '开始压缩' }}</button>
    <button class="btn btn-secondary" :disabled="!preview" @click="download">下载结果</button>
  </div>

  <div v-if="error" class="error" style="margin-top: 14px">{{ error }}</div>
  <div v-if="preview" style="margin-top: 18px">
    <h2 class="panel-title">预览</h2>
    <img :src="preview" alt="压缩预览" style="max-width: 100%; border-radius: 8px" />
    <p class="hint" style="margin-top: 8px">{{ info }}</p>
  </div>
</template>
