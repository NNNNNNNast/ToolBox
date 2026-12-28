export async function request(path, options = {}) {
  const response = await fetch(`/api${path}`, {
    headers: { 'Content-Type': 'application/json' },
    ...options
  })
  if (!response.ok) {
    throw new Error(`请求失败：${response.status}`)
  }
  const result = await response.json()
  if (result.code !== 0) {
    throw new Error(result.message || '请求失败')
  }
  return result.data
}

export function fetchTools(params = {}) {
  const query = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value) query.set(key, value)
  })
  const suffix = query.toString()
  return request(`/tools${suffix ? `?${suffix}` : ''}`)
}

export const fetchCategories = () => request('/categories')
export const fetchTool = (code) => request(`/tools/${encodeURIComponent(code)}`)
export const reportUse = (code) =>
  request(`/tools/${encodeURIComponent(code)}/use`, { method: 'POST' })

export function fetchVoiceMessages(limit = 30, before = 0) {
  const query = new URLSearchParams({ limit: String(limit) })
  if (before) query.set('before', String(before))
  return request(`/voice?${query.toString()}`)
}

export async function uploadVoiceMessage({ blob, filename, nickname, durationMs, peaks }) {
  const form = new FormData()
  form.append('file', blob, filename)
  form.append('nickname', nickname)
  form.append('durationMs', String(Math.round(durationMs)))
  form.append('peaks', JSON.stringify(peaks))

  const response = await fetch('/api/voice', { method: 'POST', body: form })
  if (!response.ok) {
    throw new Error(response.status === 413 ? '录音太大了，请缩短时长' : `上传失败：${response.status}`)
  }
  const result = await response.json()
  if (result.code !== 0) {
    throw new Error(result.message || '上传失败')
  }
  return result.data
}

export function deleteVoiceMessage(id, token) {
  return request(`/voice/${id}`, {
    method: 'DELETE',
    headers: { 'X-Delete-Token': token }
  })
}

export function fetchGameScores(game, limit = 10) {
  const query = new URLSearchParams({ game, limit: String(limit) })
  return request(`/games/scores?${query.toString()}`)
}

export function submitGameScore(game, player, score) {
  const body = new URLSearchParams({ game, player, score: String(score) })
  return request('/games/scores', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body
  })
}

function postForm(path, fields) {
  return request(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams(fields)
  })
}

export function gomokuEnter(clientId, name) {
  return postForm('/gomoku/enter', { clientId, name: name || '' })
}

export function gomokuMove(clientId, index) {
  return postForm('/gomoku/move', { clientId, index: String(index) })
}

export function gomokuRestart(clientId) {
  return postForm('/gomoku/restart', { clientId })
}

export function gomokuLeave(clientId) {
  return postForm('/gomoku/leave', { clientId })
}

export function fetchGomokuState(clientId, version) {
  const query = new URLSearchParams({ clientId, v: String(version) })
  return request(`/gomoku/state?${query.toString()}`)
}

export const arcadeStatus = () => request('/arcade/status')

export function arcadeAuth(password) {
  const body = new URLSearchParams({ password })
  return request('/arcade/auth', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body
  })
}

export const arcadeLogout = () => request('/arcade/logout', { method: 'POST' })
