import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { aiOf, classify, RESULT_LABEL, reviewSensor, saveJudgment, type Decision, type Result } from '../api/judgments'
import Button from '../components/Button'
import Card from '../components/Card'
import PageTitle from '../components/PageTitle'
import { useAuthUser } from '../components/RequireAuth'
import { causesOf, clearStaged, loadStaged, sensorLabel, stamp, useEquipmentData, useJudgments } from './data'
import ReportShell from './ReportShell'

const redResult = (r: Result) => r === 'TRUE_POSITIVE' || r === 'FALSE_NEGATIVE'

// 판정 끝 · 4분류 결과(Figma 09). 설비를 완료하면 센서 7개의 판정을 서버로 보내 확정한다.
export default function EquipmentDone() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const p = useParams()
  const analysisId = Number(p.analysisId)
  const equipmentId = Number(p.equipmentId)
  const { data, error } = useEquipmentData(analysisId, equipmentId)
  const { list, error: jerr } = useJudgments(analysisId)
  const [busy, setBusy] = useState(false)
  const [fail, setFail] = useState('')
  const base = `/report/${analysisId}/equipment/${equipmentId}`

  if (error || jerr) return <ReportShell><p>판정 결과를 불러오지 못했습니다. {error || jerr}</p></ReportShell>
  if (!data || !list) return <ReportShell />

  const { detail, spans } = data
  const name = detail.equipment_name
  const locked = detail.reviewed || user.role === 'ADMIN'
  const staged = locked ? {} : loadStaged(analysisId, equipmentId)
  const items = list.items.filter((i) => i.equipment_id === equipmentId && i.ai_status !== 'UNANALYZED').sort((a, b) => a.display_order - b.display_order)
  const rows = items.map((i) => {
    const s = staged[i.sensor]
    const decision: Decision | null = s?.decision ?? i.judgment
    const by = s ? `${user.name} ${stamp(s.at)}` : i.judged_by && i.judged_at ? `${i.judged_by.name} ${stamp(i.judged_at)}` : '-'
    return { i, decision, result: decision ? classify(i.ai_status, decision) : null, by }
  })
  const judged = rows.filter((r) => r.decision)
  const count = (r: Result) => judged.filter((x) => x.result === r).length
  const anomalies = judged.filter((r) => r.decision === 'ACTUAL_ANOMALY').length
  // 설비 결과: 센서 중 하나라도 이상으로 판정하면 사람은 "실제 이상", 설비 AI 판단과 비교한다
  const human = anomalies > 0 ? 'ACTUAL_ANOMALY' : 'NORMAL'
  const equip = judged.length ? classify(aiOf(detail.ai_status), human) : null
  const left = items.length - judged.length

  async function complete() {
    setBusy(true)
    setFail('')
    try {
      // 판정을 모두 저장한 뒤 확인을 건다. 판정을 바꾸면 확인이 초기화되기 때문이다. 실패하면 임시저장을 그대로 두어 다시 시도할 수 있다.
      for (const r of rows) if (r.decision && r.decision !== r.i.judgment) await saveJudgment(analysisId, equipmentId, r.i.sensor, r.decision)
      for (const r of rows) if (!r.i.reviewed || r.decision !== r.i.judgment) await reviewSensor(analysisId, equipmentId, r.i.sensor)
      clearStaged(analysisId, equipmentId)
      navigate(`/report/${analysisId}`)
    } catch (e) {
      setFail((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <ReportShell>
      <Link to={base} className="rback">← {name} 분석 결과</Link>
      <PageTitle title={locked ? `${name} 판정 결과` : `${name} 판정을 마쳤습니다`} description={`${name} ${detail.data_date.slice(5).replace('-', '/')} 운행 기록의 센서 ${items.length}개 판정 결과입니다. ${locked ? '확정되어 수정할 수 없습니다.' : '설비 완료를 누르면 확정되어 수정할 수 없고, 3대를 모두 완료하면 관리자에게 보낼 수 있습니다.'}`} />

      <Card className="dsum">
        <h2>판정 요약 <span>사람 판정 × AI 판단</span></h2>
        <div className="dstats">
          <div><span>판정한 센서</span><b>{judged.length} / {items.length}</b></div>
          {(['TRUE_POSITIVE', 'FALSE_POSITIVE', 'FALSE_NEGATIVE'] as Result[]).map((r) => <div key={r}><span>{RESULT_LABEL[r]}</span><b>{count(r)}</b></div>)}
        </div>
        {equip && (
          <p>설비 판정: <b>{human === 'ACTUAL_ANOMALY' ? '실제 이상' : '정상'}</b> ({human === 'ACTUAL_ANOMALY' ? `이상으로 판정한 센서 ${anomalies}개` : '이상으로 판정한 센서 없음'}) → AI 경보와 비교한 설비 결과{' '}
            <span className={`rchip ${redResult(equip) ? 'red' : 'blue'}`}><i />{RESULT_LABEL[equip]}</span> · 정상 확인 {count('TRUE_NEGATIVE')}개</p>
        )}
      </Card>

      <section className="dlist">
        <h2>센서별 판정 <span>{locked ? '확정된 판정입니다' : '설비 완료 전에는 센서 이름을 눌러 다시 판정할 수 있습니다'}</span></h2>
        <Card>
          <table className="dtable">
            <thead><tr><th>센서</th><th>종류</th><th>AI 판단</th><th>사람 판정</th><th>결과</th><th>판정한 사람</th></tr></thead>
            <tbody>
              {rows.map((r, i) => {
                const label = sensorLabel(r.i.sensor)
                const c = causesOf(spans, r.i.sensor)
                const nameCell = <><b>{label.name}</b><small>{r.i.sensor}</small></>
                return (
                  <tr key={r.i.sensor}>
                    <td>{locked ? nameCell : <Link to={`${base}/sensor/${i + 1}`}>{nameCell}</Link>}</td>
                    <td>아날로그</td>
                    <td>{r.i.ai_status === 'ANOMALY' ? <><span className="rchip red"><i />원인</span>{c.length > 0 && <small> 구간 {c.map((x) => x.span.n).join('·')}</small>}</> : <span className="rchip gray"><i />이상 아님</span>}</td>
                    <td className={r.decision === 'ACTUAL_ANOMALY' ? 'bad' : ''}>{r.decision === 'ACTUAL_ANOMALY' ? '이상' : r.decision === 'NORMAL' ? '정상' : '판정 전'}</td>
                    <td>{r.result && <span className={`rchip ${redResult(r.result) ? 'red' : 'blue'}`}><i />{RESULT_LABEL[r.result]}</span>}</td>
                    <td className="muted">{r.by}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </Card>
      </section>

      {fail && <p className="rerr" role="alert">저장하지 못했습니다. {fail} 판정은 이 브라우저에 남아 있으니 다시 시도해 주세요.</p>}
      <div className="rcta">
        {locked
          ? <Button className="big" onClick={() => navigate(`/report/${analysisId}`)}>리포트 확인하기로</Button>
          : <Button className="big" disabled={busy || left > 0} onClick={complete}>{busy ? '저장하는 중…' : left > 0 ? `센서 ${left}개를 더 판정해 주세요` : `${name} 완료하고 리포트 확인하기로`}</Button>}
      </div>
    </ReportShell>
  )
}
