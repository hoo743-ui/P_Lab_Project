import type { ReactNode } from 'react'
import { causesOf, clock, sensorLabel, type EquipmentData } from './data'

const HOURS = ['00:00', '06:00', '12:00', '18:00', '24:00']

/** 센서 7개 기록 표(Figma 07·10). 시간축, 이상 구간 띠, 센서별 선 그래프와 상태. */
export default function SensorTable({ data, group, onOpen, children }: { data: EquipmentData; group: string; onOpen?: (sensor?: string) => void; children: (sensor: string) => ReactNode }) {
  const { detail, spans } = data
  return (
    <div className="stable">
      <div className="st-row head">
        <span>센서</span>
        <span className="hours">{HOURS.map((h) => <span key={h}>{h}</span>)}</span>
        <span className="state">상태</span>
      </div>
      <div className="st-row spans">
        <span>이상 구간</span>
        <div className="spanbar">
          {spans.map((s) => (
            <div key={s.n} onClick={() => onOpen?.()} style={{ cursor: onOpen ? 'pointer' : undefined, left: `${(s.from / 1440) * 100}%`, width: `${((s.to - s.from) / 1440) * 100}%` }} title={`${clock(s.interval.start_time)}~${clock(s.interval.end_time)}`}>
              <i />
              <b>구간 {s.n}</b>
            </div>
          ))}
        </div>
        <span className="state">{spans.length}개</span>
      </div>
      <div className="group"><b>{group}</b> 선 그래프, 빨간 선은 원인으로 꼽힌 구간</div>
      {detail.sensor_results.map((s) => {
        const label = sensorLabel(s.sensor_name)
        const cause = s.ai_status.toUpperCase() === 'ANOMALY'
        const labels = causesOf(spans, s.sensor_name)
        return (
          <div className={`st-row${onOpen ? ' click' : ''}`} key={s.sensor_name} onClick={() => onOpen?.(s.sensor_name)} role={onOpen ? 'link' : undefined}>
            <div>
              <b>{label.name}</b>
              <small>{s.sensor_name}{label.unit && ` · ${label.unit}`}</small>
            </div>
            {children(s.sensor_name)}
            <div className="state">
              <span className={`rchip ${cause ? 'red' : 'blue'}`}><i />{cause ? '원인' : '평소 범위'}</span>
              {cause && labels.length > 0 && <small>구간 {labels.map((l) => l.span.n).join('·')}</small>}
            </div>
          </div>
        )
      })}
    </div>
  )
}
