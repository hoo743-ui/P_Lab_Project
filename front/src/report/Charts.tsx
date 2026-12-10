import type { Pt, Span } from './data'

const pts2 = (pts: Pt[], y: (v: number) => number, x: (m: number) => number) => pts.map((p) => `${x(p.m).toFixed(1)},${y(p.v).toFixed(1)}`).join(' ')

/** 표 안의 작은 선 그래프(Figma 07·10). 이상 구간은 분홍 띠, 원인 구간은 빨간 선으로 그린다. */
export function Sparkline({ pts, spans, cause }: { pts: Pt[]; spans: Span[]; cause: Span[] }) {
  const H = 42
  const vs = pts.map((p) => p.v)
  const lo = Math.min(...vs)
  const hi = Math.max(...vs)
  const y = (v: number) => (hi === lo ? H / 2 : H - 3 - ((v - lo) / (hi - lo)) * (H - 6))
  return (
    <svg className="spark" viewBox={`0 0 1440 ${H}`} preserveAspectRatio="none" aria-hidden>
      {spans.map((s) => <rect key={s.n} x={s.from} y={0} width={s.to - s.from} height={H} fill="#b10c2a" opacity={0.1} />)}
      {pts.length > 0 && <polyline points={pts2(pts, y, (m) => m)} fill="none" stroke="#30303a" strokeWidth={1} vectorEffect="non-scaling-stroke" />}
      {cause.map((s) => <polyline key={s.n} points={pts2(pts.filter((p) => p.m >= s.from && p.m <= s.to), y, (m) => m)} fill="none" stroke="#b10c2a" strokeWidth={2} vectorEffect="non-scaling-stroke" />)}
    </svg>
  )
}

const niceTicks = (lo: number, hi: number) => {
  const raw = (hi - lo || 1) / 4
  const pow = 10 ** Math.floor(Math.log10(raw))
  const step = ([1, 2, 5, 10].find((k) => k * pow >= raw) ?? 10) * pow
  const out: number[] = []
  for (let t = Math.ceil(lo / step) * step; t <= hi + 1e-9; t += step) out.push(+t.toFixed(6))
  return out
}

/** 센서 하루 그래프(Figma 08). selected 구간은 분홍, 나머지 이상 구간은 회색 띠로 보인다. */
export function SensorChart({ pts, spans, selected, unit }: { pts: Pt[]; spans: Span[]; selected: number | null; unit: string }) {
  const W = 1092, H = 375, L = 60, R = 20, T = 20, B = 34
  const vs = pts.map((p) => p.v)
  const ticks = pts.length ? niceTicks(Math.min(...vs), Math.max(...vs)) : []
  const lo = ticks.length ? Math.min(ticks[0], Math.min(...vs)) : 0
  const hi = ticks.length ? Math.max(ticks[ticks.length - 1], Math.max(...vs)) : 1
  const x = (m: number) => L + (m / 1440) * (W - L - R)
  const y = (v: number) => T + (1 - (v - lo) / (hi - lo || 1)) * (H - T - B)
  return (
    <svg className="chart" viewBox={`0 0 ${W} ${H}`} role="img" aria-label={`하루 ${unit} 측정값 그래프`}>
      {spans.map((s) => (
        <g key={s.n}>
          <rect x={x(s.from)} y={T} width={x(s.to) - x(s.from)} height={H - T - B} fill={s.n === selected ? '#b10c2a' : '#acb2c3'} opacity={s.n === selected ? 0.12 : 0.35} />
          {s.n !== selected && <text x={x(s.from) + 4} y={T + 14} fontSize={13} fill="#676061">구간 {s.n}</text>}
        </g>
      ))}
      {ticks.map((t) => (
        <g key={t}>
          <line x1={L} x2={W - R} y1={y(t)} y2={y(t)} stroke="#e1e3e9" />
          <text x={L - 8} y={y(t) + 4} fontSize={13} textAnchor="end" fill="#676061">{t}</text>
        </g>
      ))}
      {[0, 360, 720, 1080, 1440].map((m) => <text key={m} x={x(m)} y={H - 10} fontSize={13} textAnchor={m === 0 ? 'start' : m === 1440 ? 'end' : 'middle'} fill="#676061">{String(m / 60).padStart(2, '0')}:00</text>)}
      <polyline points={pts2(pts, y, x)} fill="none" stroke="#526fae" strokeWidth={1.5} />
      {spans.filter((s) => s.n === selected).map((s) => (
        <polyline key={s.n} points={pts2(pts.filter((p) => p.m >= s.from && p.m <= s.to), y, x)} fill="none" stroke="#b10c2a" strokeWidth={2} />
      ))}
    </svg>
  )
}
