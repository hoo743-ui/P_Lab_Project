import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { dates } from '../dashboard/Dashboard'
import './maintenance.css'

function today() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

// 정비 기록 관리 화면. 정비 요청·이력 API가 없어 두 목록은 비어 있는 상태로 둔다. API가 오면 아래 빈 배열을 응답으로 바꾼다.
export default function Maintenance() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const { date, record } = dates(today())
  const admin = user.role === 'ADMIN'
  const requests: unknown[] = []
  const history: unknown[] = []

  return (
    <div className="home maintenance">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <Button variant="light" className="back" onClick={() => navigate('/dashboard')}>{admin ? '관리자 현황으로' : '뒤로가기'}</Button>
        <PageTitle title="정비 기록 관리" description={admin ? '현장 사용자가 쓴 정비 기록을 확인하고 확정하세요. 확정한 기록은 정비 이력으로 내려갑니다.' : '관리자 정비 요청과 확정된 정비 이력을 확인합니다.'} />

        <section className="sec">
          <h2>정비 요청 현황 <span>진행 중 {requests.length}건</span></h2>
          <div className="scroll requests">
            {requests.length === 0 && <Card className="empty">정비 요청 현황이 없습니다</Card>}
          </div>
        </section>

        <section className="sec">
          <h2>정비 이력 <span>설비 3대, 관리자가 확정한 기록 {history.length}건</span></h2>
          <div className="scroll history">
            {history.length === 0 && <Card className="empty">정비 이력이 없습니다</Card>}
          </div>
        </section>
      </main>
    </div>
  )
}
