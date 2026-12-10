import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { getAnalysisDetail, type AnalysisDetail } from '../api/analyses'
import { todayIso } from '../api/dashboard'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { dates } from '../dashboard/Dashboard'
import './report.css'

// 리포트 확인하기(Figma 05). 설비별 확인 상태를 보여준다. 센서 판정 화면과 관리자 제출 API가 생기면 '결과 보기'·'관리자에게 보내기'를 연결한다.
export default function Report() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const analysisId = Number(useParams().analysisId)
  const [data, setData] = useState<AnalysisDetail | null>(null)
  const [error, setError] = useState('')
  const { date, record } = dates(todayIso())

  useEffect(() => {
    getAnalysisDetail(analysisId).then((d) => {
      // 분석이 끝나지 않았으면 분석 대기 화면으로 보낸다
      if (d.status === 'UPLOADING' || d.status === 'QUEUED' || d.status === 'PROCESSING' || d.status === 'FAILED') navigate(`/analyze?analysis=${analysisId}`, { replace: true })
      else setData(d)
    }, (e: Error) => setError(e.message))
  }, [analysisId, navigate])

  const header = <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
  if (error) return <div className="home report">{header}<main><p style={{ padding: 40 }}>리포트를 불러오지 못했습니다. {error}</p></main></div>
  if (!data) return <div className="home report">{header}</div>

  const done = data.equipments.filter((e) => e.reviewed).length
  const total = data.equipments.length

  return (
    <div className="home report">
      {header}
      <main>
        <PageTitle title="리포트 확인하기" description={`설비를 골라 결과를 확인하고 센서 7개를 판정하세요. ${total}대를 모두 완료해야 다른 화면으로 이동할 수 있습니다.`} />

        <div className="rrows">
          {data.equipments.map((e) => {
            const state = e.reviewed ? 'done' : e.reviewed_sensor_count > 0 ? 'part' : 'none'
            const count = `센서 ${e.reviewed_sensor_count}/${e.total_sensor_count}`
            return (
              <Card className={`rrow ${state}`} key={e.equipment_id}>
                <h3>{e.equipment_name}</h3>
                <span className="rbadge">{state === 'done' ? '✓ 확인 완료' : state === 'part' ? `● 확인 중 ${e.reviewed_sensor_count}/${e.total_sensor_count}` : '● 미확인'}</span>
                <p>{state === 'done' ? `확인 완료 ${e.reviewed_sensor_count}/${e.total_sensor_count} · 확정되어 보기만 가능` : state === 'part' ? `확인하던 중입니다 · ${count}` : `아직 확인하지 않은 리포트입니다 · ${count}`}</p>
                {/* 센서 판정 화면이 아직 없다 */}
                <Button variant={state === 'done' ? 'outline' : 'dark'} disabled title="센서 판정 화면은 준비 중입니다">결과 보기</Button>
              </Card>
            )
          })}
        </div>

        <Card className="rsend">
          <h2>관리자에게 보내기 <span>확인 {done} / {total}</span></h2>
          <p>{data.submitted ? '관리자에게 보냈습니다.' : `${total}건을 모두 확인하면 관리자에게 보낼 수 있어요. 확인 전에는 다른 화면으로 이동할 수 없습니다.`}</p>
          {/* 제출 API가 아직 없어 항상 비활성 */}
          <div><Button disabled>관리자에게 보내기</Button></div>
        </Card>
      </main>
    </div>
  )
}
