import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { getAnalysisDetail, type AnalysisDetail } from '../api/analyses'
import { submitAnalysis } from '../api/judgments'
import { useAuthUser } from '../components/RequireAuth'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { loadStaged, stamp, useJudgments } from './data'
import ReportShell from './ReportShell'

// 리포트 확인하기(Figma 05). 설비별 확인 상태를 보여주고, 3대를 모두 확인하면 관리자에게 보낸다.
export default function Report() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const analysisId = Number(useParams().analysisId)
  const [data, setData] = useState<AnalysisDetail | null>(null)
  const [error, setError] = useState('')
  const [sendError, setSendError] = useState('')
  const [sending, setSending] = useState(false)
  const { list, reload } = useJudgments(analysisId)

  useEffect(() => {
    getAnalysisDetail(analysisId).then((d) => {
      // 분석이 끝나지 않았으면 분석 대기 화면으로 보낸다
      if (d.status === 'UPLOADING' || d.status === 'QUEUED' || d.status === 'PROCESSING' || d.status === 'FAILED') navigate(`/analyze?analysis=${analysisId}`, { replace: true })
      else setData(d)
    }, (e: Error) => setError(e.message))
  }, [analysisId, navigate])

  if (error) return <ReportShell><p style={{ padding: 40 }}>리포트를 불러오지 못했습니다. {error}</p></ReportShell>
  if (!data) return <ReportShell />

  const done = data.equipments.filter((e) => e.reviewed).length
  const total = data.equipments.length
  const admin = user.role === 'ADMIN'

  async function send() {
    setSending(true)
    setSendError('')
    try {
      await submitAnalysis(analysisId)
      setData(await getAnalysisDetail(analysisId))
      reload()
    } catch (e) {
      setSendError((e as Error).message)
    } finally {
      setSending(false)
    }
  }

  return (
    <ReportShell>
      <PageTitle title="리포트 확인하기" description={`설비를 골라 결과를 확인하고 센서 7개를 판정하세요. ${total}대를 모두 완료해야 다른 화면으로 이동할 수 있습니다.`} />

      <div className="rrows">
        {data.equipments.map((e) => {
          // 판정은 설비를 완료할 때까지 브라우저에만 있어, 서버 확인 수가 0이어도 임시저장분이 있으면 '확인 중'으로 본다
          const staged = e.reviewed ? 0 : Object.keys(loadStaged(analysisId, e.equipment_id)).length
          const progress = Math.max(e.reviewed_sensor_count, staged)
          const state = e.reviewed ? 'done' : progress > 0 ? 'part' : 'none'
          const count = `센서 ${progress}/${e.total_sensor_count}`
          const ok = e.status === 'COMPLETED'
          return (
            <Card className={`rrow ${state}`} key={e.equipment_id}>
              <h3>{e.equipment_name}</h3>
              <span className="rbadge">{state === 'done' ? '✓ 확인 완료' : state === 'part' ? `● 확인 중 ${progress}/${e.total_sensor_count}` : '● 미확인'}</span>
              <p>{!ok ? (e.unanalyzed_reason ?? '분석하지 못한 설비입니다') : state === 'done' ? `확인 완료 ${count} · 확정되어 보기만 가능` : state === 'part' ? `확인하던 중입니다 · ${count}` : `아직 확인하지 않은 리포트입니다 · ${count}`}</p>
              <Button variant={state === 'done' ? 'outline' : 'dark'} disabled={!ok} onClick={() => navigate(`/report/${analysisId}/equipment/${e.equipment_id}`)}>{state === 'part' ? '이어하기' : '결과 보기'}</Button>
            </Card>
          )
        })}
      </div>

      <Card className="rsend">
        <h2>관리자에게 보내기 <span>확인 {done} / {total}</span></h2>
        <p>{data.submitted ? `관리자에게 보냈습니다.${data.submitted_at ? ` (${stamp(data.submitted_at)})` : ''}` : `${total}건을 모두 확인하면 관리자에게 보낼 수 있어요. 확인 전에는 다른 화면으로 이동할 수 없습니다.`}</p>
        {sendError && <p className="rerr" role="alert">보내지 못했습니다. {sendError}</p>}
        <div className="rsend-btns">
          <Button disabled={data.submitted || admin || sending || !list?.can_submit} onClick={send}>{data.submitted ? '보냈습니다' : sending ? '보내는 중…' : '관리자에게 보내기'}</Button>
          {data.submitted && <Button variant="outline" onClick={() => navigate('/dashboard')}>대시보드로 돌아가기</Button>}
        </div>
      </Card>
    </ReportShell>
  )
}
