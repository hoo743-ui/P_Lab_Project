import Card from '../components/Card'
import { clock, hm, RISK_LABEL, type EquipmentData } from './data'

/** AI 분석 요약 카드(Figma 07, 관리자 16 공용). */
export default function AiSummary({ data }: { data: EquipmentData }) {
  const { detail, spans } = data
  const risk = detail.risk_level ? RISK_LABEL[detail.risk_level] ?? detail.risk_level : null
  return (
    <Card className="rsummary">
      <h2>AI 분석 요약</h2>
      <span className="note">{detail.explanation_status === 'SUCCESS' ? 'AI가 작성한 요약입니다. 원인은 추정이므로 현장에서 확인하세요.' : '분석 수치로 만든 요약입니다.'}</span>
      <p className="lead">
        하루 운전 데이터를 분석한 결과{risk && <>, 설비 상태는 <b>{risk}</b></>}{detail.health_index != null && <>, 건강지수는 <b>{Math.round(detail.health_index)}점</b></>}입니다.
        {' '}총 <b>{spans.length}개의 이상 구간</b>이 발견되었으며{detail.alarm_hours != null && <>, 누적 경보 시간은 <b>약 {hm(detail.alarm_hours * 60)}</b></>}입니다.
      </p>
      {spans.length > 0 && (
        <ul>
          {spans.map((s) => (
            <li key={s.n}>
              <b>구간 {s.n} · {clock(s.interval.start_time)}~{clock(s.interval.end_time)}</b>
              {' : '}{s.interval.description ?? `주요 확인 센서는 ${s.interval.top_sensors.map((t) => t.sensor).join(', ')} 순입니다.`}
            </li>
          ))}
        </ul>
      )}
      {detail.explanation_status === 'SUCCESS' && detail.ai_explanation && <p className="lead"><b>{detail.ai_explanation}</b></p>}
      {detail.explanation_status === 'PENDING' && <p className="muted">AI 설명을 작성하는 중입니다.</p>}
      {detail.explanation_status === 'FAILED' && <p className="muted">AI 설명을 만들지 못했습니다. 그래프와 이상 구간을 직접 확인해 주세요.</p>}
    </Card>
  )
}
