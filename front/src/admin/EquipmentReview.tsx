import { useEffect, useState } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import { getAnalysisDetail, type AnalysisDetail } from '../api/analyses'
import { useAuthUser } from '../components/RequireAuth'
import Button from '../components/Button'
import Card from '../components/Card'
import PageTitle from '../components/PageTitle'
import ReportShell from '../report/ReportShell'
import { useJudgments } from '../report/data'
import { confirmedOf } from './confirmed'
import './admin.css'

// 설비 결과 확인하기(Figma 15). 설비마다 결과를 확인하고 센서 점검 지시를 보낸다. 3대를 모두 확인해야 홈으로 이동할 수 있다.
export default function EquipmentReview() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const analysisId = Number(useParams().analysisId)
  const [data, setData] = useState<AnalysisDetail | null>(null)
  const [error, setError] = useState('')
  const { list } = useJudgments(analysisId)

  useEffect(() => {
    getAnalysisDetail(analysisId).then(setData, (e: Error) => setError(e.message))
  }, [analysisId])

  if (user.role !== 'ADMIN') return <Navigate to="/dashboard" replace />
  if (error) return <ReportShell><p style={{ padding: 40 }}>설비 결과를 불러오지 못했습니다. {error}</p></ReportShell>
  if (!data || !list) return <ReportShell />
  if (!data.submitted) return <Navigate to="/dashboard" replace /> // 현장 사용자가 보내기 전에는 볼 수 없다

  const confirmed = confirmedOf(analysisId)
  const rows = data.equipments.map((e) => {
    const items = list.items.filter((i) => i.equipment_id === e.equipment_id)
    const count = (r: string) => items.filter((i) => i.result === r).length
    return {
      e,
      sure: confirmed.includes(e.equipment_id),
      sent: items.some((i) => i.inspection_requested),
      text: `현장 판정 ${items.filter((i) => i.reviewed).length}/${e.total_sensor_count} · 정탐 ${count('TRUE_POSITIVE')} · 오경보 ${count('FALSE_POSITIVE')} · 탐지 놓침 ${count('FALSE_NEGATIVE')}`,
    }
  })
  const total = rows.length
  const sure = rows.filter((r) => r.sure).length
  const sent = rows.filter((r) => r.sent).length

  return (
    <ReportShell>
      <PageTitle title="설비 결과 확인하기" description={`설비를 골라 결과를 확인하고, 그 설비의 센서 점검 지시를 보내세요(0개 선택 가능). ${total}대를 모두 마치면 홈으로 이동할 수 있습니다.`} />

      <div className="arows">
        {rows.map(({ e, sure: ok, sent: did, text }) => (
          <Card className={`arow${ok ? ' done' : ''}`} key={e.equipment_id}>
            <h3>{e.equipment_name}</h3>
            <span className="abadge">{ok ? '✓ 확인 완료' : '● 미확인'}</span>
            <p>{ok ? '결과를 확인했습니다 · ' : '아직 확인하지 않았습니다 · '}{text}</p>
            <span className={`abadge sent${did ? ' on' : ''}`}>{did ? '✓ 지시 완료' : '○ 지시 전'}</span>
            <Button disabled={e.status !== 'COMPLETED'} onClick={() => navigate(`/admin/review/${analysisId}/equipment/${e.equipment_id}`)}>결과 보기</Button>
          </Card>
        ))}
      </div>

      <Card className="rsend">
        <h2>확인 · 센서 점검 지시 현황 <span>확인 {sure} / {total} · 지시 완료 {sent} / {total}</span></h2>
        <p>설비마다 결과를 확인하고 센서 점검 지시를 보내면(0개 선택 가능) {total}대가 끝난 뒤 홈으로 이동할 수 있어요.</p>
        <div><Button disabled={sent < total} onClick={() => navigate('/dashboard')}>홈으로</Button></div>
      </Card>
    </ReportShell>
  )
}
