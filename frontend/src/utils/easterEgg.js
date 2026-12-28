/**
 * 全站彩蛋：每天 17:00 之后任意位置点击有一定概率直接跳到原神官网
 * （概率、时段与冷却见下方常量，时段按浏览器本地时间计算）。
 *
 * 交互取舍：
 * - 用捕获阶段监听，即使业务代码 stopPropagation 也不会漏掉；
 * - 正在拖选文字（选区非空）时跳过，避免用户复制文本时被带走；
 * - 冷却窗口内不重复触发，防止连点时反复导航；
 * - 直接改 location.href，当前页状态会丢，这是选「当前页跳走」的预期效果；
 * - 带 data-egg-ignore 的区域（如象棋棋盘）不参与，否则一盘棋几乎必然被中途打断；
 *   把这些区域的属性去掉即可恢复全站生效。
 */
const TARGET = 'https://ys.mihoyo.com/'
const PROBABILITY = 0.002
const COOLDOWN_MS = 10000
const START_HOUR = 17
const END_HOUR = 24

export function installGenshinEasterEgg() {
  let lastFiredAt = 0

  document.addEventListener(
    'click',
    (event) => {
      const now = Date.now()
      if (now - lastFiredAt < COOLDOWN_MS) return
      const hour = new Date(now).getHours()
      if (hour < START_HOUR || hour >= END_HOUR) return
      const target = event.target
      if (target instanceof Element && target.closest('[data-egg-ignore]')) return
      const selection = window.getSelection()
      if (selection && String(selection).length > 0) return
      if (Math.random() >= PROBABILITY) return
      lastFiredAt = now
      window.location.href = TARGET
    },
    true
  )
}
