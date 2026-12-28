/**
 * 中国象棋规则内核（前端副本）。
 *
 * 与后端 XiangqiRules.java 一一对应，两边都用同一套 perft 基准校验：
 * 初始局面 depth1 = 44、depth2 = 1920、depth3 = 79666。
 * 改动这里任何一条走法，都要同步改 Java 那份，否则联机会出现「本地能走、服务端判非法」。
 *
 * 棋盘 9 列 × 10 行，index = row * 9 + col，row 0 在黑方底线，row 9 在红方底线。
 * 棋子编码 = 颜色 * 10 + 类型：红 11..17、黑 21..27，0 表示空位。
 */

export const COLS = 9
export const ROWS = 10
export const CELLS = COLS * ROWS

export const RED = 1
export const BLACK = 2

export const KING = 1
export const ADVISOR = 2
export const BISHOP = 3
export const KNIGHT = 4
export const ROOK = 5
export const CANNON = 6
export const PAWN = 7

export const TYPE_NAMES = {
  [KING]: 'king',
  [ADVISOR]: 'advisor',
  [BISHOP]: 'bishop',
  [KNIGHT]: 'knight',
  [ROOK]: 'rook',
  [CANNON]: 'cannon',
  [PAWN]: 'pawn'
}

export const PIECE_LABELS = {
  [RED]: { 1: '帅', 2: '仕', 3: '相', 4: '马', 5: '车', 6: '炮', 7: '兵' },
  [BLACK]: { 1: '将', 2: '士', 3: '象', 4: '马', 5: '车', 6: '炮', 7: '卒' }
}

const ORTHO = [[-1, 0], [1, 0], [0, -1], [0, 1]]
const DIAG = [[-1, -1], [-1, 1], [1, -1], [1, 1]]
const KNIGHT_MOVES = [[-2, -1], [-2, 1], [2, -1], [2, 1], [-1, -2], [-1, 2], [1, -2], [1, 2]]

export const colorOf = (piece) => (piece ? Math.floor(piece / 10) : 0)
export const typeOf = (piece) => (piece ? piece % 10 : 0)
export const inBoard = (row, col) => row >= 0 && row < ROWS && col >= 0 && col < COLS
export const indexOf = (row, col) => row * COLS + col
export const rowOf = (index) => Math.floor(index / COLS)
export const colOf = (index) => index % COLS

export function initialBoard() {
  const board = new Array(CELLS).fill(0)
  const back = [ROOK, KNIGHT, BISHOP, ADVISOR, KING, ADVISOR, BISHOP, KNIGHT, ROOK]
  for (let col = 0; col < COLS; col++) {
    board[indexOf(0, col)] = BLACK * 10 + back[col]
    board[indexOf(9, col)] = RED * 10 + back[col]
  }
  board[indexOf(2, 1)] = BLACK * 10 + CANNON
  board[indexOf(2, 7)] = BLACK * 10 + CANNON
  board[indexOf(7, 1)] = RED * 10 + CANNON
  board[indexOf(7, 7)] = RED * 10 + CANNON
  for (const col of [0, 2, 4, 6, 8]) {
    board[indexOf(3, col)] = BLACK * 10 + PAWN
    board[indexOf(6, col)] = RED * 10 + PAWN
  }
  return board
}

function inPalace(color, row, col) {
  if (col < 3 || col > 5) return false
  return color === RED ? row >= 7 && row <= 9 : row >= 0 && row <= 2
}

/** 除将帅照面外的所有「己方是否被攻击」判断，供走法过滤使用 */
export function inCheck(board, color) {
  const king = findKing(board, color)
  if (king < 0) return true
  const kingRow = rowOf(king)
  const kingCol = colOf(king)
  const enemy = 3 - color

  // 车、炮、将帅照面：沿四条直线找第一个子，再找第二个子
  for (const [dr, dc] of ORTHO) {
    let row = kingRow + dr
    let col = kingCol + dc
    let screened = false
    while (inBoard(row, col)) {
      const piece = board[indexOf(row, col)]
      if (piece !== 0) {
        const type = typeOf(piece)
        if (!screened) {
          if (colorOf(piece) === enemy) {
            if (type === ROOK) return true
            // 将帅照面（同列无遮挡）或贴身的将帅
            if (type === KING && (dc === 0 || Math.abs(row - kingRow) + Math.abs(col - kingCol) === 1)) return true
          }
          screened = true
        } else {
          if (colorOf(piece) === enemy && type === CANNON) return true
          break
        }
      }
      row += dr
      col += dc
    }
  }

  // 马：反向找马脚
  for (const [dr, dc] of KNIGHT_MOVES) {
    const row = kingRow + dr
    const col = kingCol + dc
    if (!inBoard(row, col)) continue
    const piece = board[indexOf(row, col)]
    if (colorOf(piece) !== enemy || typeOf(piece) !== KNIGHT) continue
    const legRow = Math.abs(dr) === 2 ? row - dr / 2 : row
    const legCol = Math.abs(dc) === 2 ? col - dc / 2 : col
    if (board[indexOf(legRow, legCol)] === 0) return true
  }

  // 兵/卒：正面一步，过河后可以横吃
  const frontRow = enemy === RED ? kingRow + 1 : kingRow - 1
  if (inBoard(frontRow, kingCol)) {
    const piece = board[indexOf(frontRow, kingCol)]
    if (colorOf(piece) === enemy && typeOf(piece) === PAWN) return true
  }
  const crossed = enemy === RED ? kingRow <= 4 : kingRow >= 5
  if (crossed) {
    for (const dc of [-1, 1]) {
      if (!inBoard(kingRow, kingCol + dc)) continue
      const piece = board[indexOf(kingRow, kingCol + dc)]
      if (colorOf(piece) === enemy && typeOf(piece) === PAWN) return true
    }
  }
  return false
}

export function findKing(board, color) {
  const target = color * 10 + KING
  for (let i = 0; i < CELLS; i++) {
    if (board[i] === target) return i
  }
  return -1
}

/** 伪合法走法：只管走子规则，不管走完之后自己会不会被将 */
export function targetsOf(board, from) {
  const piece = board[from]
  if (!piece) return []
  const color = colorOf(piece)
  const type = typeOf(piece)
  const row = rowOf(from)
  const col = colOf(from)
  const out = []

  const push = (r, c) => {
    if (!inBoard(r, c)) return false
    const target = board[indexOf(r, c)]
    if (target === 0) {
      out.push(indexOf(r, c))
      return true
    }
    if (colorOf(target) !== color) out.push(indexOf(r, c))
    return false
  }

  if (type === KING) {
    for (const [dr, dc] of ORTHO) {
      if (inPalace(color, row + dr, col + dc)) push(row + dr, col + dc)
    }
  } else if (type === ADVISOR) {
    for (const [dr, dc] of DIAG) {
      if (inPalace(color, row + dr, col + dc)) push(row + dr, col + dc)
    }
  } else if (type === BISHOP) {
    for (const [dr, dc] of DIAG) {
      const tr = row + dr * 2
      const tc = col + dc * 2
      if (!inBoard(tr, tc)) continue
      const ownSide = color === RED ? tr >= 5 : tr <= 4
      if (!ownSide) continue
      if (board[indexOf(row + dr, col + dc)] !== 0) continue // 塞象眼
      push(tr, tc)
    }
  } else if (type === KNIGHT) {
    for (const [dr, dc] of KNIGHT_MOVES) {
      const legRow = Math.abs(dr) === 2 ? row + dr / 2 : row
      const legCol = Math.abs(dc) === 2 ? col + dc / 2 : col
      if (!inBoard(legRow, legCol)) continue
      if (board[indexOf(legRow, legCol)] !== 0) continue // 蹩马腿
      push(row + dr, col + dc)
    }
  } else if (type === ROOK) {
    for (const [dr, dc] of ORTHO) {
      let r = row + dr
      let c = col + dc
      while (inBoard(r, c)) {
        const target = board[indexOf(r, c)]
        if (target === 0) {
          out.push(indexOf(r, c))
        } else {
          if (colorOf(target) !== color) out.push(indexOf(r, c))
          break
        }
        r += dr
        c += dc
      }
    }
  } else if (type === CANNON) {
    for (const [dr, dc] of ORTHO) {
      let r = row + dr
      let c = col + dc
      let screened = false
      while (inBoard(r, c)) {
        const target = board[indexOf(r, c)]
        if (!screened) {
          if (target === 0) {
            out.push(indexOf(r, c))
          } else {
            screened = true // 这个子当炮架
          }
        } else if (target !== 0) {
          if (colorOf(target) !== color) out.push(indexOf(r, c))
          break
        }
        r += dr
        c += dc
      }
    }
  } else if (type === PAWN) {
    const forward = color === RED ? -1 : 1
    push(row + forward, col)
    const crossed = color === RED ? row <= 4 : row >= 5
    if (crossed) {
      push(row, col - 1)
      push(row, col + 1)
    }
  }
  return out
}

/** 完整合法走法：[[from, to], ...]，已过滤「走完自己被将」 */
export function legalMoves(board, color) {
  const out = []
  for (let from = 0; from < CELLS; from++) {
    const piece = board[from]
    if (!piece || colorOf(piece) !== color) continue
    for (const to of targetsOf(board, from)) {
      const captured = board[to]
      board[to] = piece
      board[from] = 0
      const safe = !inCheck(board, color)
      board[from] = piece
      board[to] = captured
      if (safe) out.push([from, to])
    }
  }
  return out
}

export function legalTargetsOf(board, from) {
  const piece = board[from]
  if (!piece) return []
  const color = colorOf(piece)
  return targetsOf(board, from).filter((to) => {
    const captured = board[to]
    board[to] = piece
    board[from] = 0
    const safe = !inCheck(board, color)
    board[from] = piece
    board[to] = captured
    return safe
  })
}

export function hasLegalMove(board, color) {
  for (let from = 0; from < CELLS; from++) {
    const piece = board[from]
    if (!piece || colorOf(piece) !== color) continue
    for (const to of targetsOf(board, from)) {
      const captured = board[to]
      board[to] = piece
      board[from] = 0
      const safe = !inCheck(board, color)
      board[from] = piece
      board[to] = captured
      if (safe) return true
    }
  }
  return false
}

/** 只用于测试：节点数基准 */
export function perft(board, color, depth) {
  const moves = legalMoves(board, color)
  if (depth <= 1) return moves.length
  let total = 0
  for (const [from, to] of moves) {
    const captured = board[to]
    board[to] = board[from]
    board[from] = 0
    total += perft(board, 3 - color, depth - 1)
    board[from] = board[to]
    board[to] = captured
  }
  return total
}
