import { useState } from 'react'
import { Link, Navigate, useNavigate, useParams } from 'react-router'
import { classify, RESULT_LABEL, type Decision, type JudgmentItem } from '../api/judgments'
import Button from '../components/Button'
import Card from '../components/Card'
import { useAuthUser } from '../components/RequireAuth'
import { SensorChart } from './Charts'
import { causesOf, clock, loadStaged, mean, saveStaged, sensorLabel, useEquipmentData, useJudgments, type EquipmentData, type Staged } from './data'
import ReportShell from './ReportShell'

const fmt = (v: number | null, unit: string) => (v == null ? '-' : `${v.toFixed(2)} ${unit}`)

type BodyProps = { data: EquipmentData; item: JudgmentItem; items: JudgmentItem[]; index: number; staged: Staged; pick: (d: Decision) => void; base: string }

function Body({ data, item, items, index, staged, pick, base }: BodyProps) {
  const navigate = useNavigate()
  const { detail, spans, raw, pts } = data
  const sensor = item.sensor
  const label = sensorLabel(sensor)
  const causes = causesOf(spans, sensor)
  const first = causes[0]?.span.n ?? spans[0]?.n ?? null
  const [sel, setSel] = useState<number | null>(first)
  const decision = staged[sensor]?.decision ?? item.judgment
  const judged = items.filter((i) => staged[i.sensor] || i.judgment).length
  const sd = detail.sensor_results.find((s) => s.sensor_name === sensor)
  const series = raw[sensor]
  const result = decision ? classify(item.ai_status, decision) : null
  const cause = item.ai_status === 'ANOMALY'
  const here = (i: number) => `${base}/sensor/${i}`

  return (
    <ReportShell>
      <div className="jhead">
        <div>
          <Link to={base} className="rback">{detail.equipment_name} · 센서 {index} / {items.length} · 아날로그</Link>
          <h1>{label.name}</h1>
          <p>{sensor}{label.unit && ` · ${label.unit}`}. {detail.data_date.slice(5).replace('-', '/')} 하루 기록을 보고 이 센서가 실제 이상인지 판정하세요.</p>
        </div>
        <div className="jprog" aria-label={`판정 진행 ${judged} / ${items.length}`}>
          {items.map((it, i) => {
            const d = staged[it.sensor]?.decision ?? it.judgment
            return <button key={it.sensor} type="button" title={sensorLabel(it.sensor).name} className={`${d === 'ACTUAL_ANOMALY' ? 'bad' : d ? 'ok' : ''} ${it.ai_status === 'ANOMALY' ? 'cause' : ''} ${i + 1 === index ? 'cur' : ''}`} onClick={() => navigate(here(i + 1))} />
          })}
        </div>
      </div>

      <div className={`jbanner ${cause ? 'red' : ''}`}>
        <span className={`rchip ${cause ? 'red' : 'blue'}`}><i />{cause ? 'AI 원인 센서' : 'AI 이상 아님'}</span>
        <p>{cause ? `AI가 이상 구간 ${causes.map((c) => c.span.n).join('·')}의 원인으로 꼽았습니다.` : 'AI가 이 센서를 이상 구간의 원인으로 꼽지 않았습니다.'}</p>
      </div>

      <Card className="jrecord">
        <h2>{detail.data_date.slice(5).replace('-', '/')} 기록 <span>00:00~24:00, 10초 기록의 3분 평균</span></h2>
        <div className="jpills">
          {spans.map((s) => {
            const c = causes.find((x) => x.span.n === s.n)
            return (
              <button key={s.n} type="button" className={s.n === sel ? 'on' : ''} onClick={() => setSel(s.n)}>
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

        <span className="note">AI 설명</span>
        {sd?.explanation_status === 'SUCCESS' && sd.ai_explanation ? <p className="lead">{sd.ai_explanation}</p>
          : sd?.explanation_status === 'PENDING' ? <p className="muted">AI 설명을 작성하는 중입니다.</p>
          : <p className="muted">이 센서의 AI 설명이 없습니다. 그래프를 보고 직접 판단해 주세요.</p>}
      </Card>

      <Card className="jdecide">
        <h3>{label.name} 판정</h3>
        <div className="jbtns">
          <button type="button" className={decision === 'ACTUAL_ANOMALY' ? 'on bad' : ''} onClick={() => pick('ACTUAL_ANOMALY')}><b>이상</b><span>이 센서 값에 이상이 있습니다</span></button>
          <button type="button" className={decision === 'NORMAL' ? 'on' : ''} onClick={() => pick('NORMAL')}><b>정상</b><span>이 센서 값은 문제가 없습니다</span></button>
        </div>
        <div className="jcompare">
          <p>AI 판단과 비교한 결과 {result ? <span className={`rchip ${result === 'TRUE_POSITIVE' || result === 'FALSE_NEGATIVE' ? 'red' : 'blue'}`}><i />{RESULT_LABEL[result]}</span> : <span className="muted">판정하면 표시됩니다</span>}</p>
          <table>
            <thead><tr><th /><th>사람: 이상</th><th>사람: 정상</th></tr></thead>
            <tbody>
              <tr><th>AI 원인 센서</th><td className={result === 'TRUE_POSITIVE' ? 'on' : ''}>정탐</td><td className={result === 'FALSE_POSITIVE' ? 'on' : ''}>오경보</td></tr>
              <tr><th>AI 이상 아님</th><td className={result === 'FALSE_NEGATIVE' ? 'on' : ''}>탐지 놓침</td><td className={result === 'TRUE_NEGATIVE' ? 'on' : ''}>정상 확인</td></tr>
            </tbody>
          </table>
        </div>
      </Card>

      <div className="jbar">
        <p><b>센서 {index} / {items.length} ·</b> 판정 {judged}개 완료</p>
        <div>
          <Button variant="outline" disabled={index <= 1} onClick={() => navigate(here(index - 1))}>이전 센서</Button>
          <Button onClick={() => navigate(index >= items.length ? `${base}/done` : here(index + 1))}>{index >= items.length ? '판정 끝내기' : '다음 센서'}</Button>
        </div>
      </div>
    </ReportShell>
  )
}

// 센서 판정(Figma 08). 판정은 설비를 완료할 때까지 브라우저에만 저장한다.
export default function SensorJudge() {
  const user = useAuthUser()
  const p = useParams()
  const analysisId = Number(p.analysisId)
  const equipmentId = Number(p.equipmentId)
  const index = Number(p.index)
  const { data, error } = useEquipmentData(analysisId, equipmentId)
  const { list, error: jerr } = useJudgments(analysisId)
  const [staged, setStaged] = useState<Staged>(() => loadStaged(analysisId, equipmentId))
  const base = `/report/${analysisId}/equipment/${equipmentId}`

  if (error || jerr) return <ReportShell><p>센서 판정 화면을 불러오지 못했습니다. {error || jerr}</p></ReportShell>
  if (!data || !list) return <ReportShell />
  // 확정된 설비와 관리자는 판정할 수 없다
  if (data.detail.reviewed || user.role === 'ADMIN') return <Navigate to={`${base}/done`} replace />

  const items = list.items.filter((i) => i.equipment_id === equipmentId && i.ai_status !== 'UNANALYZED').sort((a, b) => a.display_order - b.display_order)
  const item = items[index - 1]
  if (!item) return <ReportShell><p>판정할 센서를 찾을 수 없습니다.</p></ReportShell>

  const pick = (decision: Decision) => {
    const next = { ...staged, [item.sensor]: { decision, at: new Date().toISOString() } }
    saveStaged(analysisId, equipmentId, next)
    setStaged(next)
  }
  return <Body key={item.sensor} data={data} item={item} items={items} index={index} staged={staged} pick={pick} base={base} />
}
