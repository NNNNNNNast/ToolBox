/**
 * 斗地主牌型判定与比较 —— 后端 DoudizhuRules.java 的镜像实现。
 *
 * 牌编码：0..51 普通牌（suit = id / 13，点数值 = id % 13 + 3），52 小王、53 大王。
 * 点数值 3..15 对应 3..K、A、2，16 小王、17 大王。
 *
 * 与 Java 侧保持同一套判定结果，改动任何一侧都必须同步另一侧。
 */

export const INVALID = 0
export const SINGLE = 1
export const PAIR = 2
export const TRIPLE = 3
export const TRIPLE_ONE = 4
export const TRIPLE_PAIR = 5
export const STRAIGHT = 6
export const PAIR_STRAIGHT = 7
export const PLANE = 8
export const FOUR_TWO = 9
export const BOMB = 10
export const ROCKET = 11
export const PLANE_ONE = 12
export const PLANE_PAIR = 13
export const FOUR_TWO_PAIR = 14

const MAX_CHAIN_VALUE = 14
export const SUITS = ['♠', '♥', '♣', '♦']

export const TYPE_NAMES = {
  [SINGLE]: '单张',
  [PAIR]: '对子',
  [TRIPLE]: '三张',
  [TRIPLE_ONE]: '三带一',
  [TRIPLE_PAIR]: '三带二',
  [STRAIGHT]: '顺子',
  [PAIR_STRAIGHT]: '连对',
  [PLANE]: '飞机',
  [FOUR_TWO]: '四带二',
  [FOUR_TWO_PAIR]: '四带两对',
  [BOMB]: '炸弹',
  [ROCKET]: '王炸',
  [PLANE_ONE]: '飞机带单',
  [PLANE_PAIR]: '飞机带对'
}

export function cardValue(card) {
  if (card === 52) return 16
  if (card === 53) return 17
  return (card % 13) + 3
}

export function cardSuit(card) {
  return card >= 52 ? 4 : Math.floor(card / 13)
}

/** 牌面文字：3..10、J、Q、K、A、2、小王、大王 */
export function cardLabel(card) {
  if (card === 52) return '小王'
  if (card === 53) return '大王'
  const value = cardValue(card)
  if (value <= 10) return String(value)
  return { 11: 'J', 12: 'Q', 13: 'K', 14: 'A', 15: '2' }[value]
}

/** 完整牌面：点数 + 花色，王牌没有花色 */
export function cardFace(card) {
  return card < 52 ? cardLabel(card) + SUITS[cardSuit(card)] : cardLabel(card)
}

export function isRed(card) {
  const suit = cardSuit(card)
  return suit === 1 || suit === 3 || card === 53
}

/** 手牌按点数从大到小排，UI 与服务端发牌共用 */
export function sortHand(cards) {
  return cards.slice().sort((a, b) => cardValue(b) - cardValue(a) || cardSuit(a) - cardSuit(b))
}

/** 识别一手牌，非法返回 null */
export function parseCombo(cards) {
  if (!cards || !cards.length) return null
  const n = cards.length
  const count = new Array(18).fill(0)
  for (const card of cards) {
    if (!Number.isInteger(card) || card < 0 || card >= 54) return null
    count[cardValue(card)]++
  }

  if (n === 2 && count[16] === 1 && count[17] === 1) {
    return { type: ROCKET, main: 17, chain: 1 }
  }

  const singles = []
  const pairs = []
  const triples = []
  const quads = []
  for (let v = 3; v <= 17; v++) {
    if (count[v] === 1) singles.push(v)
    else if (count[v] === 2) pairs.push(v)
    else if (count[v] === 3) triples.push(v)
    else if (count[v] === 4) quads.push(v)
  }

  if (n === 1) return { type: SINGLE, main: singles[0], chain: 1 }
  if (n === 2 && pairs.length === 1) return { type: PAIR, main: pairs[0], chain: 1 }
  if (n === 3 && triples.length === 1) return { type: TRIPLE, main: triples[0], chain: 1 }
  if (n === 4 && quads.length === 1) return { type: BOMB, main: quads[0], chain: 1 }
  if (n === 4 && triples.length === 1 && singles.length === 1) {
    return { type: TRIPLE_ONE, main: triples[0], chain: 1 }
  }
  if (n === 5 && triples.length === 1 && pairs.length === 1) {
    return { type: TRIPLE_PAIR, main: triples[0], chain: 1 }
  }
  if (n === 6 && quads.length === 1 && singles.length === 2) {
    return { type: FOUR_TWO, main: quads[0], chain: 1 }
  }
  if (n === 8 && quads.length === 1 && pairs.length === 2 && singles.length === 0) {
    return { type: FOUR_TWO_PAIR, main: quads[0], chain: 1 }
  }

  // 飞机带翅膀：k 组连续三张 + k 张单牌（PLANE_ONE）或 k 对（PLANE_PAIR）
  for (let k = Math.min(5, Math.floor(n / 4)); k >= 2; k--) {
    for (let start = 0; start + k <= triples.length; start++) {
      const window = triples.slice(start, start + k)
      if (!isChain(window) || maxOf(window) > MAX_CHAIN_VALUE) continue
      const used = new Set(window)
      const restCounts = new Array(18).fill(0)
      for (let v = 3; v <= 17; v++) {
        if (!used.has(v)) restCounts[v] = count[v]
      }
      const rest = []
      for (let v = 3; v <= 17; v++) {
        if (restCounts[v]) rest.push(v)
      }
      const wingCount = n - 3 * k
      if (wingCount === k && rest.length === k && rest.every((v) => restCounts[v] <= 2)) {
        return { type: PLANE_ONE, main: maxOf(window), chain: k }
      }
      if (wingCount === 2 * k && rest.length === k && rest.every((v) => restCounts[v] === 2)) {
        return { type: PLANE_PAIR, main: maxOf(window), chain: k }
      }
    }
  }

  if (n >= 5 && singles.length === n && isChain(singles) && maxOf(singles) <= MAX_CHAIN_VALUE) {
    return { type: STRAIGHT, main: maxOf(singles), chain: n }
  }
  if (n >= 6 && n % 2 === 0 && pairs.length === n / 2 && isChain(pairs) && maxOf(pairs) <= MAX_CHAIN_VALUE) {
    return { type: PAIR_STRAIGHT, main: maxOf(pairs), chain: n / 2 }
  }
  if (n >= 6 && n % 3 === 0 && triples.length === n / 3 && isChain(triples) && maxOf(triples) <= MAX_CHAIN_VALUE) {
    return { type: PLANE, main: maxOf(triples), chain: n / 3 }
  }
  return null
}

export function beats(prev, next) {
  if (!next) return false
  if (!prev) return true
  if (prev.type === ROCKET) return false
  if (next.type === ROCKET) return true
  if (next.type === BOMB) return prev.type !== BOMB || next.main > prev.main
  if (prev.type === BOMB) return false
  return next.type === prev.type && next.chain === prev.chain && next.main > prev.main
}

function isChain(values) {
  for (let i = 1; i < values.length; i++) {
    if (values[i] !== values[i - 1] + 1) return false
  }
  return true
}

function maxOf(values) {
  return values[values.length - 1]
}

/** 是否为炸弹类（用于倍数计算） */
export function isBombLike(combo) {
  return combo && (combo.type === BOMB || combo.type === ROCKET)
}

/**
 * 出牌提示：给出一手能压过 lastCards 的候选牌（按「同型最小优先、炸弹/王炸兜底」排序）。
 * 返回候选列表，每项为 card 编码数组；没有能压过的牌时返回 []。
 * lastCards 为空（自己领出）时只给最小单张建议。
 */
export function suggestPlays(hand, lastCards = []) {
  if (!hand || !hand.length) return []
  const target = parseCombo(lastCards)
  const byValue = Array.from({ length: 18 }, () => [])
  for (const card of hand) {
    byValue[cardValue(card)].push(card)
  }
  for (let v = 3; v <= 17; v++) {
    byValue[v].sort((a, b) => cardSuit(a) - cardSuit(b))
  }

  const take = (v, n) => (byValue[v].length >= n ? byValue[v].slice(0, n) : null)
  const wings = (exclude, count, pair = false) => {
    const picked = []
    const need = pair ? 2 : 1
    for (let v = 3; v <= 17 && picked.length < count * need; v++) {
      if (exclude.has(v) || byValue[v].length < need) continue
      picked.push(...byValue[v].slice(0, need))
    }
    return picked.length === count * need ? picked : null
  }

  if (!target) {
    for (let v = 3; v <= 17; v++) {
      if (byValue[v].length) return [[byValue[v][0]]]
    }
    return []
  }
  if (target.type === ROCKET) return []

  const seen = new Set()
  const candidates = []
  const push = (cards) => {
    if (!cards) return
    const key = sortHand(cards).join(',')
    if (seen.has(key)) return
    const combo = parseCombo(cards)
    if (combo && beats(target, combo)) {
      seen.add(key)
      candidates.push(cards)
    }
  }

  const { type, chain, main: targetMain } = target
  const maxMain = chain > 1 ? MAX_CHAIN_VALUE : 17
  for (let main = targetMain + 1; main <= maxMain; main++) {
    let cards = null
    switch (type) {
      case SINGLE: cards = take(main, 1); break
      case PAIR: cards = take(main, 2); break
      case TRIPLE: cards = take(main, 3); break
      case BOMB: cards = take(main, 4); break
      case TRIPLE_ONE: {
        const body = take(main, 3)
        if (body) cards = [...body, ...(wings(new Set([main]), 1) || [])]
        break
      }
      case TRIPLE_PAIR: {
        const body = take(main, 3)
        if (body) cards = [...body, ...(wings(new Set([main]), 1, true) || [])]
        break
      }
      case FOUR_TWO: {
        const body = take(main, 4)
        if (body) cards = [...body, ...(wings(new Set([main]), 2) || [])]
        break
      }
      case FOUR_TWO_PAIR: {
        const body = take(main, 4)
        if (body) cards = [...body, ...(wings(new Set([main]), 2, true) || [])]
        break
      }
      case STRAIGHT:
      case PAIR_STRAIGHT:
      case PLANE: {
        const need = type === STRAIGHT ? 1 : type === PAIR_STRAIGHT ? 2 : 3
        const start = main - chain + 1
        if (start < 3) break
        const body = []
        for (let v = start; v <= main; v++) {
          const part = take(v, need)
          if (!part) { body.length = 0; break }
          body.push(...part)
        }
        cards = body.length === chain * need ? body : null
        break
      }
      case PLANE_ONE:
      case PLANE_PAIR: {
        const start = main - chain + 1
        if (start < 3) break
        const exclude = new Set()
        const body = []
        for (let v = start; v <= main; v++) {
          const part = take(v, 3)
          if (!part) { body.length = 0; break }
          exclude.add(v)
          body.push(...part)
        }
        if (body.length === chain * 3) {
          const tail = wings(exclude, chain, type === PLANE_PAIR)
          if (tail) cards = [...body, ...tail]
        }
        break
      }
    }
    push(cards)
  }

  for (let v = 3; v <= 17; v++) {
    push(take(v, 4))
  }
  if (byValue[16].length && byValue[17].length) push([52, 53])
  return candidates
}
