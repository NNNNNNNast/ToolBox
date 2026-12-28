const NAMED = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }
const REVERSE = Object.fromEntries(Object.entries(NAMED).map(([k, v]) => [v, k]))

function b64encode(text) {
  const bytes = new TextEncoder().encode(text)
  let binary = ''
  bytes.forEach((byte) => { binary += String.fromCharCode(byte) })
  return btoa(binary)
}

function b64decode(text) {
  const binary = atob(text.trim())
  const bytes = Uint8Array.from(binary, (char) => char.charCodeAt(0))
  return new TextDecoder().decode(bytes)
}

function entityDecode(text) {
  return text
    .replace(/&(amp|lt|gt|quot|#39|#x27|#x2F|#47);/gi, (m, code) => {
      const normalized = code.toLowerCase().replace('#x27', '#39').replace('#x2f', '#47')
      const key = `&${normalized};`
      return REVERSE[key] || (normalized === '#47' ? '/' : m)
    })
    .replace(/&#(\d+);/g, (_, code) => String.fromCharCode(Number(code)))
    .replace(/&#x([0-9a-f]+);/gi, (_, code) => String.fromCharCode(parseInt(code, 16)))
}

function filterLines(text, params = {}) {
  const keyword = params.keyword || ''
  if (!keyword) return text
  const mode = params.mode || 'contains'
  const sensitive = !!params.caseSensitive
  const compare = (line) => sensitive ? line : line.toLowerCase()
  const needle = sensitive ? keyword : keyword.toLowerCase()
  return text.split('\n').filter((line) => {
    const hit = mode === 'regex'
      ? (() => { try { return new RegExp(keyword, sensitive ? '' : 'i').test(line) } catch { return false } })()
      : compare(line).includes(needle)
    return mode === 'exclude' ? !hit : hit
  }).join('\n')
}

function jsonText(text, minify) {
  return JSON.stringify(JSON.parse(text), null, minify ? 0 : 2)
}

export const transforms = {
  dedupe: {
    label: '文本去重',
    run: (text) => [...new Set(text.split(/\r?\n/))].join('\n')
  },
  'case-upper': {
    label: '全大写',
    run: (text) => text.toUpperCase()
  },
  'case-lower': {
    label: '全小写',
    run: (text) => text.toLowerCase()
  },
  'case-title': {
    label: '首字母大写',
    run: (text) => text.replace(/\b\w/g, (char) => char.toUpperCase())
  },
  'case-camel': {
    label: '转驼峰',
    run: (text) => text
      .replace(/[-_\s]+(.)?/g, (_, char) => (char ? char.toUpperCase() : ''))
      .replace(/^[A-Z]/, (char) => char.toLowerCase())
  },
  'case-snake': {
    label: '转下划线',
    run: (text) => text
      .replace(/([a-z0-9])([A-Z])/g, '$1_$2')
      .replace(/[-\s]+/g, '_')
      .toLowerCase()
  },
  'b64-encode': {
    label: 'Base64 编码',
    run: b64encode
  },
  'b64-decode': {
    label: 'Base64 解码',
    run: b64decode
  },
  'url-encode': {
    label: 'URL 编码',
    run: (text) => encodeURIComponent(text)
  },
  'url-decode': {
    label: 'URL 解码',
    run: (text) => decodeURIComponent(text.trim())
  },
  'reverse-char': {
    label: '按字符反转',
    run: (text) => text.split('').reverse().join('')
  },
  'reverse-word': {
    label: '按单词反转',
    run: (text) => text.split('\n').map((line) => line.split(/(\s+)/).reverse().join('')).join('\n')
  },
  'reverse-line': {
    label: '按行反转',
    run: (text) => text.split('\n').reverse().join('\n')
  },
  'line-filter': {
    label: '按行筛选',
    params: [
      { key: 'keyword', label: '关键词 / 正则', type: 'text', default: '' },
      {
        key: 'mode', label: '方式', type: 'select', default: 'contains',
        options: [
          { value: 'contains', label: '保留包含' },
          { value: 'exclude', label: '排除包含' },
          { value: 'regex', label: '正则匹配' }
        ]
      },
      { key: 'caseSensitive', label: '区分大小写', type: 'checkbox', default: false }
    ],
    run: filterLines
  },
  'line-sort': {
    label: '按行排序',
    params: [
      {
        key: 'order', label: '顺序', type: 'select', default: 'asc',
        options: [
          { value: 'asc', label: '升序 A→Z' },
          { value: 'desc', label: '降序 Z→A' }
        ]
      },
      { key: 'unique', label: '同时去重', type: 'checkbox', default: false }
    ],
    run: (text, params = {}) => {
      let lines = text.split(/\r?\n/)
      if (params.unique) lines = [...new Set(lines)]
      lines.sort((a, b) => a.localeCompare(b, 'zh-CN'))
      if (params.order === 'desc') lines.reverse()
      return lines.join('\n')
    }
  },
  'line-clean': {
    label: '清理空行',
    params: [
      { key: 'trim', label: '同时去掉首尾空格', type: 'checkbox', default: true }
    ],
    run: (text, params = {}) => text.split(/\r?\n/)
      .map((line) => params.trim === false ? line : line.trim())
      .filter((line) => line.length > 0)
      .join('\n')
  },
  'html-encode': {
    label: 'HTML 实体转义',
    run: (text) => text.replace(/[&<>"']/g, (char) => NAMED[char])
  },
  'html-decode': {
    label: 'HTML 实体还原',
    run: entityDecode
  },
  'json-format': {
    label: 'JSON 格式化',
    run: (text) => jsonText(text, false)
  },
  'json-minify': {
    label: 'JSON 压缩',
    run: (text) => jsonText(text, true)
  },
  hash: {
    label: '哈希摘要',
    params: [
      {
        key: 'algorithm', label: '算法', type: 'select', default: 'SHA-256',
        options: [
          { value: 'SHA-1', label: 'SHA-1' },
          { value: 'SHA-256', label: 'SHA-256' },
          { value: 'SHA-384', label: 'SHA-384' },
          { value: 'SHA-512', label: 'SHA-512' }
        ]
      }
    ],
    run: async (text, params = {}) => {
      const bytes = new TextEncoder().encode(text)
      const digest = await crypto.subtle.digest(params.algorithm || 'SHA-256', bytes)
      return Array.from(new Uint8Array(digest))
        .map((byte) => byte.toString(16).padStart(2, '0'))
        .join('')
    }
  }
}
