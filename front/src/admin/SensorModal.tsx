import { useEffect, useState } from 'react'
import Button from '../components/Button'
import SensorDetail from '../report/SensorDetail'
import { causesOf, sensorLabel, type EquipmentData } from '../report/data'

// 센서 상세 모달(Figma 17). 센서 하나의 하루 그래프와 이상 구간별 AI 원인 순위·평균을 보여 준다.
export default function SensorModal({ data, sensor, onClose }: { data: EquipmentData; sensor: string; onClose: () => void }) {
  const label = sensorLabel(sensor)
  const [sel, setSel] = useState<number | null>(causesOf(data.spans, sensor)[0]?.span.n ?? data.spans[0]?.n ?? null)

  useEffect(() => {
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && onClose()
    document.addEventListener('keydown', esc)
    return () => document.removeEventListener('keydown', esc)
  }, [onClose])

  const { detail } = data
  return (
    <div className="modal-dim" onClick={onClose}>
      <div className="modal" role="dialog" aria-modal="true" aria-label={`${label.name} 상세`} onClick={(e) => e.stopPropagation()}>
        <div className="modal-head">
          <div>
            <h2>{detail.equipment_name} · {label.name} 상세</h2>
            <p>{sensor}{label.unit && ` · ${label.unit}`} · {detail.data_date.slice(5).replace('-', '/')}</p>
          </div>
          <Button variant="outline" onClick={onClose}>닫기</Button>
        </div>
        <div className="modal-body">
          <h3>{detail.data_date.slice(5).replace('-', '/')} 기록 <span>00:00~24:00, 10초 기록의 3분 평균</span></h3>
          <SensorDetail data={data} sensor={sensor} sel={sel} onSel={setSel} />
        </div>
      </div>
    </div>
  )
}
