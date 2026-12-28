export const CATEGORY_COLORS = {
  text: '#4f46e5',
  encode: '#9333ea',
  image: '#e0568a',
  dev: '#0e9aa7',
  convert: '#ea7a1c',
  life: '#22a06b'
}

export const colorOf = (code) => CATEGORY_COLORS[code] || '#4f46e5'
