import Game2048 from './Game2048.vue'
import WhackAMole from './WhackAMole.vue'
import Game24 from './Game24.vue'
import Gomoku from './Gomoku.vue'
import Fighter from './Fighter.vue'
import Othello from './Othello.vue'
import Xiangqi from './Xiangqi.vue'
import DouDizhu from './DouDizhu.vue'
import Chess from './Chess.vue'

export const GAMES = [
  {
    code: '2048',
    name: '2048',
    category: '经典街机',
    icon: '贰',
    description: '滑动合并相同数字，凑出 2048。支持方向键、WASD 和触屏滑动。',
    scoreLabel: '最高分',
    unit: '分',
    component: Game2048,
    tips: ['每次移动后随机出现一个 2 或 4', '相同数字相撞会合并并计分', '格子填满且无法合并时游戏结束']
  },
  {
    code: 'whack',
    name: '打地鼠',
    category: '反应记忆',
    icon: '击',
    description: '60 秒内尽可能多地击中冒头的地鼠，节奏会越来越快。',
    scoreLabel: '击中数',
    unit: '次',
    component: WhackAMole,
    tips: ['点击出现的小鼹鼠得分', '随着时间推移，地鼠出现得更快', '点到空位不扣分']
  },
  {
    code: 'game24',
    name: '24 点',
    category: '益智解谜',
    icon: '算',
    description: '用加减乘除和括号把四个数字算成 24，考验心算与组合。',
    scoreLabel: '连对题数',
    unit: '题',
    component: Game24,
    tips: ['四个数字每个都要用且只用一次', '支持 + - * / 与括号', '答错会中断连对，但不扣历史最高分']
  },
  {
    code: 'gomoku',
    name: '五子棋',
    category: '双人对弈',
    icon: '弈',
    description: '本地双人或联机对弈，黑白轮流落子，先连成五子者胜。',
    scoreLabel: '最高连胜',
    unit: '局',
    component: Gomoku,
    tips: [
      '两人共用一块屏幕轮流点击落子',
      '横、竖、斜任意方向连成五子获胜',
      '连胜指同一方连续赢下的局数',
      '联机模式先进房间执黑、第二人执白，两人到齐即可开局'
    ]
  },
  {
    code: 'fighter',
    name: '小小格斗',
    category: '双人对战',
    icon: '斗',
    description: '本地双人实时格斗，移动、跳跃、防御和轻重拳，三局两胜。',
    scoreLabel: '最高连胜',
    unit: '场',
    component: Fighter,
    tips: ['玩家一用 A/D 移动、W 跳、S 防御、J 轻拳、K 重拳', '玩家二用方向键移动跳跃防御、N 轻拳、M 重拳', '三局两胜，玩家一连赢整场记一次连胜']
  },
  {
    code: 'othello',
    name: '黑白棋',
    category: '双人对弈',
    icon: '翻',
    description: '本地双人或联机对弈，夹住对方棋子就能整排翻转归己，终局子多者胜。',
    scoreLabel: '最高子数差',
    unit: '子',
    component: Othello,
    tips: [
      '落子必须在某个方向夹住对方棋子，可一次翻多行',
      '无处可落会自动跳过一手，双方都无子可落时终局',
      '终局按子数多少判定，子数差记为本局成绩',
      '联机模式先进房间执黑、第二人执白，两人到齐即可开局'
    ]
  },
  {
    code: 'xiangqi',
    name: '中国象棋',
    category: '双人对弈',
    icon: '帅',
    description: '本地双人或联机对弈，九路十行全棋子走法，含蹩马腿、塞象眼、炮翻山与将帅照面。',
    scoreLabel: '胜方存活子',
    unit: '子',
    component: Xiangqi,
    tips: [
      '点自己的棋子选中，再点落点走子，红先黑后',
      '马走日有蹩腿、象走田有塞眼、炮吃子要翻过一个子',
      '将帅不能照面，被将军时必须应将，无法应将即被绝杀',
      '联机模式先进房间执红先手，黑方视角自动翻转棋盘'
    ]
  },
  {
    code: 'doudizhu',
    name: '斗地主',
    category: '三人牌局',
    icon: '牌',
    description: '本地三人轮流操作或联机三人对局，叫地主、出牌、炸弹翻倍。',
    scoreLabel: '最高倍数',
    unit: '倍',
    component: DouDizhu,
    tips: [
      '第一个叫地主的人当地主，三人不叫则重新发牌',
      '顺子、连对与飞机不含 2 和王，飞机可带单牌或对子',
      '炸弹和王炸各翻一倍，春天或反春再翻一倍',
      '联机需三人到齐才发牌，本地模式只显示当前玩家手牌'
    ]
  },
  {
    code: 'chess',
    name: '国际象棋',
    category: '双人对弈',
    icon: '王',
    description: '本地双人或联机对弈，完整走法含王车易位、吃过路兵、兵升变与将死判定。',
    scoreLabel: '胜方存活子',
    unit: '子',
    component: Chess,
    tips: [
      '点自己的棋子选中，再点亮起的格子走子，白方先手',
      '王与车未移动过且中间无子时，王可走两格完成易位',
      '兵双步后对方兵可斜走吃过路兵，兵到底线可升变为后车象马',
      '联机先进房间执白，第二人执黑，黑方视角自动翻转棋盘'
    ]
  }
]

export function gameByCode(code) {
  return GAMES.find((game) => game.code === code) || null
}

export function bestOf(code) {
  try {
    return Number(localStorage.getItem(`game-best-${code}`)) || 0
  } catch {
    return 0
  }
}

export function rememberBest(code, score) {
  try {
    const previous = bestOf(code)
    if (score > previous) {
      localStorage.setItem(`game-best-${code}`, String(score))
    }
  } catch {
    // 隐私模式下 localStorage 不可用，忽略即可
  }
}
