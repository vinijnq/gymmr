export const ink = '#171318',
  red = '#f04b18',
  milk = '#fff6df',
  gold = '#ffc534'
export const pen = {
  stroke: ink,
  strokeWidth: 4,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
} as const
export const clamp = (x: number) => Math.min(1, Math.max(x, 0))
export const ramp = (x: number, a: number, b: number) => clamp((x - a) / (b - a))
export const ease = (x: number) => 1 - Math.pow(1 - clamp(x), 3)
export const wave = (t: number) => Math.sin(t * 2 * Math.PI)
export const star = 'M0 -33 Q3 -4 22 0 Q3 4 0 33 Q-3 4 -22 0 Q-3 -4 0 -33'
