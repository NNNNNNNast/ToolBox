/**
 * 国际象棋规则内核（纯函数，无 Vue 依赖）。
 *
 * 棋盘：int[64]，index = row * 8 + col；row 0 是黑方底线（FEN 第 8 横线），col 0 是 a 列。
 * 棋子：0 空；1..6 白兵/马/象/车/后/王；9..14 黑兵/马/象/车/后/王（低 3 位是类型，第 4 位是颜色）。
 * 颜色：1 白、2 黑；走子方 1 先。
 * 走法：[from, to, promo]，promo 为升变后的类型（2/3/4/5 = 马/象/车/后），0 表示不升变。
 *
 * 与后端 ChessRules.java 严格镜像，用 perft 与手工残局对拍保证一致。
 */

export const WHITE = 1
export const BLACK = 2

export const PAWN = 1
export const KNIGHT = 2
export const BISHOP = 3
export const ROOK = 4
export const QUEEN = 5
export const KING = 6

/** 易位权限位：白短、白长、黑短、黑长 */
export const CASTLE_WK = 1
export const CASTLE_WQ = 2
export const CASTLE_BK = 4
export const CASTLE_BQ = 8

const KNIGHT_STEPS = [
  [-2, -1], [-2, 1], [-1, -2], [-1, 2],
  [1, -2], [1, 2], [2, -1], [2, 1]
]
const KING_STEPS = [
  [-1, -1], [-1, 0], [-1, 1], [0, -1], [0, 1], [1, -1], [1, 0], [1, 1]
]
const DIAGONALS = [[-1, -1], [-1, 1], [1, -1], [1, 1]]
const ORTHOGONALS = [[-1, 0], [1, 0], [0, -1], [0, 1]]

const PIECE_CHARS = { 1: 'P', 2: 'N', 3: 'B', 4: 'R', 5: 'Q', 6: 'K' }
const CHAR_PIECES = { P: 1, N: 2, B: 3, R: 4, Q: 5, K: 6 }

export const PIECE_NAMES = {
  1: '兵', 2: '马', 3: '象', 4: '车', 5: '后', 6: '王',
  9: '兵', 10: '马', 11: '象', 12: '车', 13: '后', 14: '王'
}

export function colorOf(piece) {
  if (!piece) return 0
  return piece >= 9 ? BLACK : WHITE
}

export function typeOf(piece) {
  return piece & 7
}

export function rankOf(index) {
  return 8 - Math.floor(index / 8)
}

export function fileOf(index) {
  return 'abcdefgh'[index % 8]
}

export function squareName(index) {
  return fileOf(index) + rankOf(index)
}

export function cloneState(state) {
  return {
    board: state.board.slice(),
    turn: state.turn,
    castling: state.castling,
    ep: state.ep,
    halfmove: state.halfmove,
    fullmove: state.fullmove,
    winner: state.winner
  }
}

export function initialState() {
  return {
    board: parseFen('rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1').board,
    turn: WHITE,
    castling: CASTLE_WK | CASTLE_WQ | CASTLE_BK | CASTLE_BQ,
    ep: -1,
    halfmove: 0,
    fullmove: 1,
    winner: 0
  }
}

/** FEN -> state；测试残局与将来支持自定义局面都依赖它 */
export function parseFen(fen) {
  const parts = fen.trim().split(/\s+/)
  const board = Array(64).fill(0)
  const rows = parts[0].split('/')
  for (let r = 0; r < 8; r++) {
    let c = 0
    for (const ch of rows[r]) {
      if (ch >= '1' && ch <= '8') {
        c += Number(ch)
        continue
      }
      const type = CHAR_PIECES[ch.toUpperCase()]
      board[r * 8 + c] = ch === ch.toLowerCase() ? type | 8 : type
      c++
    }
  }
  let castling = 0
  const rights = parts[2] || '-'
  if (rights.includes('K')) castling |= CASTLE_WK
  if (rights.includes('Q')) castling |= CASTLE_WQ
  if (rights.includes('k')) castling |= CASTLE_BK
  if (rights.includes('q')) castling |= CASTLE_BQ
  let ep = -1
  if (parts[3] && parts[3] !== '-') {
    const file = 'abcdefgh'.indexOf(parts[3][0])
    const rank = Number(parts[3][1])
    ep = (8 - rank) * 8 + file
  }
  return {
    board,
    turn: parts[1] === 'b' ? BLACK : WHITE,
    castling,
    ep,
    halfmove: parts[4] ? Number(parts[4]) : 0,
    fullmove: parts[5] ? Number(parts[5]) : 1,
    winner: 0
  }
}

export function toFen(state) {
  const rows = []
  for (let r = 0; r < 8; r++) {
    let row = ''
    let empty = 0
    for (let c = 0; c < 8; c++) {
      const piece = state.board[r * 8 + c]
      if (!piece) {
        empty++
        continue
      }
      if (empty) {
        row += empty
        empty = 0
      }
      const ch = PIECE_CHARS[typeOf(piece)]
      row += piece >= 9 ? ch.toLowerCase() : ch
    }
    if (empty) row += empty
    rows.push(row)
  }
  let rights = ''
  if (state.castling & CASTLE_WK) rights += 'K'
  if (state.castling & CASTLE_WQ) rights += 'Q'
  if (state.castling & CASTLE_BK) rights += 'k'
  if (state.castling & CASTLE_BQ) rights += 'q'
  return [
    rows.join('/'),
    state.turn === WHITE ? 'w' : 'b',
    rights || '-',
    state.ep >= 0 ? squareName(state.ep) : '-',
    state.halfmove,
    state.fullmove
  ].join(' ')
}

function inside(r, c) {
  return r >= 0 && r < 8 && c >= 0 && c < 8
}

/**
 * square 是否被 byColor 攻击。
 * 兵的攻击方向要反推：白兵向上（row-1）走，所以能攻击 square 的白兵在 square 的下一排。
 */
export function isAttacked(board, square, byColor) {
  if (square < 0 || square >= 64) return false
  const row = Math.floor(square / 8)
  const col = square % 8

  // 兵
  const pawnRow = byColor === WHITE ? row + 1 : row - 1
  if (pawnRow >= 0 && pawnRow < 8) {
    const pawn = byColor === WHITE ? PAWN : PAWN | 8
    if (col > 0 && board[pawnRow * 8 + col - 1] === pawn) return true
    if (col < 7 && board[pawnRow * 8 + col + 1] === pawn) return true
  }

  // 马
  const knight = byColor === WHITE ? KNIGHT : KNIGHT | 8
  for (const [dr, dc] of KNIGHT_STEPS) {
    if (inside(row + dr, col + dc) && board[(row + dr) * 8 + col + dc] === knight) return true
  }

  // 王
  const king = byColor === WHITE ? KING : KING | 8
  for (const [dr, dc] of KING_STEPS) {
    if (inside(row + dr, col + dc) && board[(row + dr) * 8 + col + dc] === king) return true
  }

  // 车/后（直线）与象/后（斜线）
  const rook = byColor === WHITE ? ROOK : ROOK | 8
  const bishop = byColor === WHITE ? BISHOP : BISHOP | 8
  const queen = byColor === WHITE ? QUEEN : QUEEN | 8
  for (const [dr, dc] of ORTHOGONALS) {
    let r = row + dr
    let c = col + dc
    while (inside(r, c)) {
      const piece = board[r * 8 + c]
      if (piece) {
        if (piece === rook || piece === queen) return true
        break
      }
      r += dr
      c += dc
    }
  }
  for (const [dr, dc] of DIAGONALS) {
    let r = row + dr
    let c = col + dc
    while (inside(r, c)) {
      const piece = board[r * 8 + c]
      if (piece) {
        if (piece === bishop || piece === queen) return true
        break
      }
      r += dr
      c += dc
    }
  }
  return false
}

export function findKing(board, color) {
  const king = color === WHITE ? KING : KING | 8
  return board.indexOf(king)
}

export function inCheck(state, color) {
  const king = findKing(state.board, color)
  return king >= 0 && isAttacked(state.board, king, color === WHITE ? BLACK : WHITE)
}

function pushMove(out, from, to, promo = 0) {
  out.push([from, to, promo])
}

function addPawnMoves(out, state, from, color) {
  const board = state.board
  const row = Math.floor(from / 8)
  const col = from % 8
  const dir = color === WHITE ? -1 : 1
  const startRow = color === WHITE ? 6 : 1
  const lastRow = color === WHITE ? 0 : 7
  const promotions = color === WHITE ? [QUEEN, ROOK, BISHOP, KNIGHT] : [QUEEN | 8, ROOK | 8, BISHOP | 8, KNIGHT | 8]

  const one = (row + dir) * 8 + col
  if (one >= 0 && one < 64 && board[one] === 0) {
    if (row + dir === lastRow) {
      for (const promo of promotions) pushMove(out, from, one, promo)
    } else {
      pushMove(out, from, one)
      const two = (row + 2 * dir) * 8 + col
      if (row === startRow && board[two] === 0) pushMove(out, from, two)
    }
  }

  for (const dc of [-1, 1]) {
    if (!inside(row + dir, col + dc)) continue
    const to = (row + dir) * 8 + col + dc
    const target = board[to]
    const isCapture = target !== 0 && colorOf(target) !== color
    const isEnPassant = to === state.ep && target === 0
    if (!isCapture && !isEnPassant) continue
    if (row + dir === lastRow) {
      for (const promo of promotions) pushMove(out, from, to, promo)
    } else {
      pushMove(out, from, to)
    }
  }
}

function addCastling(out, state, color) {
  const board = state.board
  const king = color === WHITE ? KING : KING | 8
  const rook = color === WHITE ? ROOK : ROOK | 8
  const enemy = color === WHITE ? BLACK : WHITE
  const home = color === WHITE ? 7 : 0
  const kingFrom = home * 8 + 4
  if (board[kingFrom] !== king) return
  if (isAttacked(board, kingFrom, enemy)) return

  const shortRight = color === WHITE ? CASTLE_WK : CASTLE_BK
  const longRight = color === WHITE ? CASTLE_WQ : CASTLE_BQ
  const rookShort = home * 8 + 7
  const rookLong = home * 8

  if ((state.castling & shortRight) && board[rookShort] === rook
      && board[home * 8 + 5] === 0 && board[home * 8 + 6] === 0
      && !isAttacked(board, home * 8 + 5, enemy)
      && !isAttacked(board, home * 8 + 6, enemy)) {
    pushMove(out, kingFrom, home * 8 + 6)
  }
  if ((state.castling & longRight) && board[rookLong] === rook
      && board[home * 8 + 1] === 0 && board[home * 8 + 2] === 0 && board[home * 8 + 3] === 0
      && !isAttacked(board, home * 8 + 3, enemy)
      && !isAttacked(board, home * 8 + 2, enemy)) {
    pushMove(out, kingFrom, home * 8 + 2)
  }
}

/** 伪合法走法：只按棋子走法生成，不过滤自将 */
export function pseudoMoves(state) {
  const out = []
  const board = state.board
  const color = state.turn
  for (let from = 0; from < 64; from++) {
    const piece = board[from]
    if (!piece || colorOf(piece) !== color) continue
    const type = typeOf(piece)
    const row = Math.floor(from / 8)
    const col = from % 8

    if (type === PAWN) {
      addPawnMoves(out, state, from, color)
      continue
    }

    if (type === KNIGHT || type === KING) {
      const steps = type === KNIGHT ? KNIGHT_STEPS : KING_STEPS
      for (const [dr, dc] of steps) {
        if (!inside(row + dr, col + dc)) continue
        const to = (row + dr) * 8 + col + dc
        if (board[to] === 0 || colorOf(board[to]) !== color) pushMove(out, from, to)
      }
      if (type === KING) addCastling(out, state, color)
      continue
    }

    const directions = type === BISHOP ? DIAGONALS
      : type === ROOK ? ORTHOGONALS
        : DIAGONALS.concat(ORTHOGONALS)
    for (const [dr, dc] of directions) {
      let r = row + dr
      let c = col + dc
      while (inside(r, c)) {
        const to = r * 8 + c
        if (board[to] === 0) {
          pushMove(out, from, to)
        } else {
          if (colorOf(board[to]) !== color) pushMove(out, from, to)
          break
        }
        r += dr
        c += dc
      }
    }
  }
  return out
}

/** 合法走法：滤掉走后自己被将军的着法 */
export function legalMoves(state) {
  if (state.winner !== 0) return []
  const color = state.turn
  const result = []
  for (const move of pseudoMoves(state)) {
    const next = makeMove(state, move)
    if (!inCheck(next, color)) result.push(move)
  }
  return result
}

/** 执行一步，返回新 state（不修改入参） */
export function makeMove(state, move) {
  const next = cloneState(state)
  const board = next.board
  const from = move[0]
  const to = move[1]
  const promo = move[2] || 0
  const piece = board[from]
  const type = typeOf(piece)
  const color = colorOf(piece)
  const captured = board[to]

  let castling = next.castling
  if (type === KING) castling &= color === WHITE ? ~(CASTLE_WK | CASTLE_WQ) : ~(CASTLE_BK | CASTLE_BQ)
  if (from === 63) castling &= ~CASTLE_WK
  if (from === 56) castling &= ~CASTLE_WQ
  if (from === 7) castling &= ~CASTLE_BK
  if (from === 0) castling &= ~CASTLE_BQ
  if (to === 63) castling &= ~CASTLE_WK
  if (to === 56) castling &= ~CASTLE_WQ
  if (to === 7) castling &= ~CASTLE_BK
  if (to === 0) castling &= ~CASTLE_BQ
  next.castling = castling

  board[from] = 0
  board[to] = promo ? promo : piece

  // 王车易位：连车一起挪
  if (type === KING && Math.abs(to - from) === 2) {
    const home = from >= 56 ? 7 : 0
    if (to > from) {
      board[home * 8 + 5] = board[home * 8 + 7]
      board[home * 8 + 7] = 0
    } else {
      board[home * 8 + 3] = board[home * 8]
      board[home * 8] = 0
    }
  }

  // 吃过路兵：被吃的兵不在落点，而在落点后方一排
  if (type === PAWN && to === state.ep && captured === 0) {
    const victim = to + (color === WHITE ? 8 : -8)
    if (victim >= 0 && victim < 64 && colorOf(board[victim]) !== color) board[victim] = 0
  }

  // 过路兵目标格只在兵双步后出现
  next.ep = -1
  if (type === PAWN && Math.abs(to - from) === 16) next.ep = (from + to) / 2

  next.halfmove = (type === PAWN || captured !== 0) ? 0 : state.halfmove + 1
  next.turn = color === WHITE ? BLACK : WHITE
  if (next.turn === WHITE) next.fullmove++
  next.winner = 0
  return next
}

/** 终局判定：1 白胜、2 黑胜、3 和棋、0 进行中 */
export function gameResult(state) {
  if (state.winner !== 0) return state.winner
  if (state.halfmove >= 100) return 3
  const moves = legalMoves(state)
  if (moves.length > 0) return 0
  return inCheck(state, state.turn) ? (state.turn === WHITE ? BLACK : WHITE) : 3
}

/** 带终局判定的状态推进，供本地模式与房间共用 */
export function advanceState(state, move) {
  const next = makeMove(state, move)
  const result = gameResult(next)
  if (result !== 0) next.winner = result
  return next
}

export function perft(state, depth) {
  if (depth === 0) return 1
  const moves = pseudoMoves(state)
  if (depth === 1) {
    let count = 0
    for (const move of moves) {
      if (!inCheck(makeMove(state, move), state.turn)) count++
    }
    return count
  }
  let total = 0
  for (const move of moves) {
    const next = makeMove(state, move)
    if (inCheck(next, state.turn)) continue
    total += perft(next, depth - 1)
  }
  return total
}

/** 走法文本，供测试对拍与棋谱显示 */
export function moveText(move) {
  return squareName(move[0]) + squareName(move[1]) + (move[2] ? PIECE_CHARS[move[2] & 7].toLowerCase() : '')
}
