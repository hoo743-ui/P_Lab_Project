import { SensorChart } from './Charts'
import { causesOf, clock, mean, sensorLabel, type EquipmentData } from './data'

const fmt = (v: number | null, unit: string) => (v == null ? '-' : `${v.toFixed(2)} ${unit}`)

/** 센서 하나의 하루 그래프와 이상 구간별 AI 원인 순위·평균 표(Figma 08, 관리자 17 공용). */
export default function SensorDetail({ data, sensor, sel, onSel }: { data: EquipmentData; sensor: string; sel: number | null; onSel: (n: number) => void }) {
  const { spans, raw, pts } = data
  const label = sensorLabel(sensor)
  const causes = causesOf(spans, sensor)
  const series = raw[sensor]
  return (
    <>
      <div className="jpills">
        {spans.map((s) => {
          const c = causes.find((x) => x.span.n === s.n)
          return (
            <button key={s.n} type="button" className={s.n === sel ? 'on' : ''} onClick={() => onSel(s.n)}>
              {c && <i>{c.rank}</i>}구간 {s.n} {clock(s.interval.start_time)}~{clock(s.interval.end_time)}
            </button>
          )
        })}
      </div>
      <SensorChart pts={pts[sensor] ?? []} spans={spans} selected={sel} unit={label.unit} />
      <div className="legend"><span><i style={{ background: '#526fae' }} />측정값 ({label.unit})</span><span><i style={{ background: '#b10c2a', opacity: 0.25 }} />고른 구간</span><span><i style={{ background: '#acb2c3', opacity: 0.5 }} />다른 이상 구간</span></div>

      {series && (
        <table className="jtable">
          <thead><tr><th>이상 구간</th><th>AI 원인 순위 · 기여도</th><th>구간 평균</th></tr></thead>
          <tbody>
            {spans.map((s) => {
              const c = causes.find((x) => x.span.n === s.n)
              return (
                <tr key={s.n} className={c ? 'hit' : ''}>
                  <td>구간 {s.n} <span>{clock(s.interval.start_time)}~{clock(s.interval.end_time)}</span></td>
                  <td>{c ? <><i className="rank">{c.rank}</i>{Math.round(c.share)}%</> : <span>원인 순위 밖</span>}</td>
                  <td>{fmt(mean(series, { from: s.from, to: s.to }), label.unit)}</td>
                </tr>
              )
            })}
            <tr><td><span>평소 (이상 구간 제외)</span></td><td /><td>{fmt(mean(series, 'outside', spans), label.unit)}</td></tr>
          </tbody>
        </table>
      )}
    </>
  )
}
