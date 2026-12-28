<script setup>
import { computed, ref } from 'vue'

const STATUS = [
  ['100', 'Continue', '继续，客户端应继续发送请求'],
  ['101', 'Switching Protocols', '切换协议'],
  ['200', 'OK', '请求成功'],
  ['201', 'Created', '已创建，常用于 POST 新建资源'],
  ['204', 'No Content', '成功但无响应体'],
  ['206', 'Partial Content', '部分内容，用于断点续传'],
  ['301', 'Moved Permanently', '永久重定向'],
  ['302', 'Found', '临时重定向'],
  ['304', 'Not Modified', '资源未修改，使用缓存'],
  ['307', 'Temporary Redirect', '临时重定向，保留请求方法'],
  ['308', 'Permanent Redirect', '永久重定向，保留请求方法'],
  ['400', 'Bad Request', '请求语法错误'],
  ['401', 'Unauthorized', '未认证，需要登录'],
  ['403', 'Forbidden', '已认证但无权限'],
  ['404', 'Not Found', '资源不存在'],
  ['405', 'Method Not Allowed', '请求方法不支持'],
  ['408', 'Request Timeout', '请求超时'],
  ['409', 'Conflict', '请求与当前状态冲突'],
  ['410', 'Gone', '资源已永久删除'],
  ['413', 'Payload Too Large', '请求体过大'],
  ['415', 'Unsupported Media Type', '媒体类型不支持'],
  ['418', "I'm a teapot", '彩蛋状态码'],
  ['422', 'Unprocessable Entity', '语义错误，校验失败'],
  ['429', 'Too Many Requests', '请求过于频繁'],
  ['500', 'Internal Server Error', '服务器内部错误'],
  ['501', 'Not Implemented', '功能未实现'],
  ['502', 'Bad Gateway', '网关收到无效响应'],
  ['503', 'Service Unavailable', '服务不可用'],
  ['504', 'Gateway Timeout', '网关超时']
]

const keyword = ref('')
const filtered = computed(() => {
  const q = keyword.value.trim().toLowerCase()
  if (!q) return STATUS
  return STATUS.filter((row) => row.some((cell) => cell.toLowerCase().includes(q)))
})

function classOf(code) {
  if (code.startsWith('2')) return 'status-2'
  if (code.startsWith('3')) return 'status-3'
  if (code.startsWith('4')) return 'status-4'
  return 'status-5'
}
</script>

<template>
  <div class="field">
    <label for="status-search">搜索状态码或说明</label>
    <input id="status-search" v-model="keyword" class="input" placeholder="例如 404、重定向、超时…" />
  </div>
  <div class="status-list">
    <div v-for="row in filtered" :key="row[0]" class="status-row">
      <span class="status-code" :class="classOf(row[0])">{{ row[0] }}</span>
      <span class="status-name">{{ row[1] }}</span>
      <span class="status-desc">{{ row[2] }}</span>
    </div>
    <div v-if="!filtered.length" class="hint">没有匹配的状态码</div>
  </div>
</template>
