import { useEffect, useState } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import { getAnalysisDetail, getEquipmentDetail, type AnalysisDetail, type EquipmentDetail } from '../api/analyses'
import { createInspection } from '../api/inspections'
import { aiOf, classify, RESULT_LABEL, type Result } from '../api/judgments'
import Button from '../components/Button'
import Card from '../components/Card'
import PageTitle from '../components/PageTitle'
import { useAuthUser } from '../components/RequireAuth'
import AiSummary from '../report/AiSummary'
import { Sparkline } from '../report/Charts'
import { causesOf, clock, hm, RISK_LABEL, sensorLabel, spansOf, stamp, useEquipmentData, useJudgments } from '../report/data'
import ReportShell from '../report/ReportShell'
import SensorTable from '../report/SensorTable'
import { confirm } from './confirmed'
import InspectionModal from './InspectionModal'
import SensorModal from './SensorModal'
import './admin.css'

const red = (r: Result) => r === 'TRUE_POSITIVE' || r === 'FALSE_NEGATIVE'
const chip = (r: Result) => <span className={`rchip ${red(r) ? 'red' : 'blue'}`}><i />{RESULT_LABEL[r]}</span>

// 관리자 판정 결과(Figma 16, 센서를 누르면 17 모달). 설비 결과를 열어 보면 확인한 것으로 본다.
export default function AdminEquipmentResult() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const p = useParams()
  const analysisId = Number(p.analysisId)
  const equipmentId = Number(p.equipmentId)
  const [analysis, setAnalysis] = useState<AnalysisDetail | null>(null)
  const [details, setDetails] = useState<EquipmentDetail[]>([])
  const [open, setOpen] = useState<string | null>(null) // 모달로 연 센서
  const [inspecting, setInspecting] = useState(false) // 센서 점검 지시 팝업
  const [more, setMore] = useState<number | null>(null) // 이상 구간을 모두 펼친 설비
  const [error, setError] = useState('')
  const { data, error: eerr } = useEquipmentData(analysisId, equipmentId)
  const { list, error: jerr } = useJudgments(analysisId)

  useEffect(() => {
    getAnalysisDetail(analysisId).then(async (a) => {
      setAnalysis(a)
      setDetails(await Promise.all(a.equipments.filter((e) => e.status === 'COMPLETED').map((e) => getEquipmentDetail(analysisId, e.equipment_id))))
    }, (e: Error) => setError(e.message))
  }, [analysisId])
  useEffect(() => {
    if (data && user.role === 'ADMIN') confirm(analysisId, equipmentId)
  }, [data, analysisId, equipmentId, user.role])

  const back = `/admin/review/${analysisId}`
  if (user.role !== 'ADMIN') return <Navigate to="/dashboard" replace />
  if (error || eerr || jerr) return <ReportShell><p style={{ padding: 40 }}>분석 결과를 불러오지 못했습니다. {error || eerr || jerr}</p></ReportShell>
  if (!data || !list || !analysis) return <ReportShell />
  if (!analysis.submitted) return <Navigate to="/dashboard" replace />

  const { detail, spans } = data
  const name = detail.equipment_name
  const day = detail.data_date.slice(5).replace('-', '/')
  const sentAt = list.items.map((i) => i.judged_at).filter(Boolean).sort().pop() // 마지막 판정 시각을 전송 시각으로 본다
  const itemsOf = (id: number) => list.items.filter((i) => i.equipment_id === id && i.ai_status !== 'UNANALYZED').sort((a, b) => a.display_order - b.display_order)
  const anomalies = (id: number) => itemsOf(id).filter((i) => i.judgment === 'ACTUAL_ANOMALY').length
  const outcome = (id: number) => classify(aiOf(analysis.equipments.find((e) => e.equipment_id === id)?.ai_status), anomalies(id) ? 'ACTUAL_ANOMALY' : 'NORMAL')

  const items = itemsOf(equipmentId)
  const count = (r: Result) => items.filter((i) => i.result === r).length
  const spansBy = (d: EquipmentDetail) => spansOf(d)

  return (
    <ReportShell>
      <Button variant="light" className="rbtn" onClick={() => navigate(back)}>설비 목록으로</Button>
      <PageTitle title={`${name} 분석 결과`} description={`${day} 운행 기록.${sentAt ? ` ${stamp(sentAt)} 현장 사용자가 보냈습니다.` : ''}`} />

      <AiSummary data={data} />

      <Card className="rrecords">
        <h2>센서 {detail.sensor_results.length}개 기록 <span>누르면 자세히</span></h2>
        <SensorTable data={data} group={`아날로그 ${detail.sensor_results.length}개`} onOpen={(sensor) => sensor && setOpen(sensor)}>
          {(sensor) => <Sparkline pts={data.pts[sensor] ?? []} spans={spans} cause={causesOf(spans, sensor).map((c) => c.span)} />}
        </SensorTable>
      </Card>

      <section className="dlist">
        <h2>설비별 판정 내역 <span>센서 하나라도 이상이면 설비는 실제 이상, AI 경보 유무와 비교해 설비 결과를 냅니다</span></h2>
        <Card>
          <table className="dtable atable">
            <thead><tr><th>설비</th><th>날짜</th><th>상태</th><th>경보</th><th>센서 판정</th><th>설비 결과</th></tr></thead>
            <tbody>
              {analysis.equipments.map((e) => {
                const d = details.find((x) => x.equipment_id === e.equipment_id)
                const sp = d ? spansBy(d) : []
                const shown = more === e.equipment_id ? sp : sp.slice(0, 2)
                const its = itemsOf(e.equipment_id)
                return (
                  <tr key={e.equipment_id}>
                    <td><Button variant="light" onClick={() => navigate(`${back}/equipment/${e.equipment_id}`)}>{e.equipment_name}</Button><small>아날로그 센서 {e.total_sensor_count}개</small></td>
                    <td>{day}</td>
                    <td>{e.risk_level && <span className={`rchip ${e.risk_level === 'NORMAL' ? 'blue' : e.risk_level === 'DANGER' ? 'red' : 'warn'}`}><i />{RISK_LABEL[e.risk_level] ?? e.risk_level}</span>}</td>
                    <td className="alarm">
                      <b>{sp.length ? `${sp.length}건 · 총 ${hm((e.alarm_hours ?? 0) * 60)}` : '0건 · 경보 없음'}</b>
                      {sp.length > 0 && <div className="abar">{sp.map((s) => <i key={s.n} style={{ left: `${(s.from / 1440) * 100}%`, width: `${((s.to - s.from) / 1440) * 100}%` }} />)}</div>}
                      {shown.map((s) => <p key={s.n}><span className="rchip red">{s.interval.risk_level === 'DANGER' ? '위험' : s.interval.risk_level === 'WARNING' ? '주의' : `구간 ${s.n}`}</span>{clock(s.interval.start_time)}~{clock(s.interval.end_time)}{s.interval.alarm_minutes != null && <small>{hm(s.interval.alarm_minutes)}</small>}</p>)}
                      {sp.length > 2 && more !== e.equipment_id && <button type="button" className="more" onClick={() => setMore(e.equipment_id)}>+{sp.length - 2}건 더 보기</button>}
                    </td>
                    <td>{its.filter((i) => i.reviewed).length} / {e.total_sensor_count}<br />이상 {anomalies(e.equipment_id)}개</td>
                    <td>{its.length > 0 && chip(outcome(e.equipment_id))}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </Card>
      </section>

      <section className="dlist">
        <h2>{name} 센서별 판정 내역 <span>확정된 현장 판정입니다</span></h2>
        <div className="dstats">
          <div><span>판정한 센서</span><b>{items.filter((i) => i.judgment).length} / {items.length}</b></div>
          {(['TRUE_POSITIVE', 'FALSE_POSITIVE', 'FALSE_NEGATIVE'] as Result[]).map((r) => <div key={r}><span>{RESULT_LABEL[r]}</span><b>{count(r)}</b></div>)}
        </div>
        <p className="aline">설비 판정: <b>{anomalies(equipmentId) ? '실제 이상' : '정상'}</b> ({anomalies(equipmentId) ? `이상으로 판정한 센서 ${anomalies(equipmentId)}개` : '이상으로 판정한 센서 없음'}) → AI 경보와 비교한 설비 결과 {chip(outcome(equipmentId))} · 정상 확인 {count('TRUE_NEGATIVE')}개</p>
        <Card>
          <table className="dtable">
            <thead><tr><th>센서</th><th>종류</th><th>AI 판단</th><th>사람 판정</th><th>결과</th><th>판정한 사람</th></tr></thead>
            <tbody>
              {items.map((i) => {
                const label = sensorLabel(i.sensor)
                const c = causesOf(spans, i.sensor)
                return (
                  <tr key={i.sensor}>
                    <td><b>{label.name}</b><small>{i.sensor}</small></td>
                    <td>아날로그</td>
                    <td>{i.ai_status === 'ANOMALY' ? <><span className="rchip red"><i />원인</span>{c.length > 0 && <small> 구간 {c.map((x) => x.span.n).join('·')}</small>}</> : <span className="rchip gray"><i />이상 아님</span>}</td>
                    <td className={i.judgment === 'ACTUAL_ANOMALY' ? 'bad' : ''}>{i.judgment === 'ACTUAL_ANOMALY' ? '이상' : i.judgment === 'NORMAL' ? '정상' : '판정 전'}</td>
                    <td>{i.result && chip(i.result)}</td>
                    <td className="muted">{i.judged_by && i.judged_at ? `${i.judged_by.name} ${stamp(i.judged_at)}` : '-'}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </Card>
      </section>

      <Button className="jfab" disabled={items.some((i) => i.inspection_requested) || !items.some((i) => i.can_request_inspection)} onClick={() => setInspecting(true)}>
        {items.some((i) => i.inspection_requested) ? '센서 점검 지시 완료' : '센서 점검 지시'}
      </Button>

      {inspecting && (
        <InspectionModal name={name} items={items} spans={spans} onClose={() => setInspecting(false)}
          onSend={async (ids, memo) => { await createInspection(analysisId, ids, memo); navigate(back) }} />
      )}
      {open && <SensorModal data={data} sensor={open} onClose={() => setOpen(null)} />}
    </ReportShell>
  )
}
