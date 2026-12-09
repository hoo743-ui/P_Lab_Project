import { useState } from 'react'
import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { dates, SENSORS } from '../dashboard/Dashboard'
import emptyLine from '../dashboard/assets/sensor-empty.svg'
import '../dashboard/dashboard.css'
import './admin.css'

const EQUIPMENTS = ['1호기', '2호기', '3호기']
const HOURS = ['00:00', '06:00', '12:00', '18:00', '24:00']
// 관리자 대시보드 API(GET /api/dashboard/admin)가 준비되기 전까지 "분석 전" 상태를 하드코딩한다. API가 오면 이 값들을 응답으로 바꾼다.
const MAINTENANCE_HISTORY = 0 // 응답이 없으면 0건

function today() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

// 분석 전 상태의 관리자 홈(Figma 13).
export default function AdminHome() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const [eq, setEq] = useState(EQUIPMENTS[0])
  const { date, record } = dates(today())

  return (
    <div className="home admin">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <PageTitle title="관리자 현황" description="현장 사용자가 분석과 판정을 마치면 결과가 이곳으로 옵니다." />

        <Card className="todo">
          <h2>할 일</h2>
          <div className="todo-row">
            <div className="todo-item">
              <div>
                <h3>정비 기록 관리</h3>
                <p>진행 중인 요청 없음 · 정비 이력 {MAINTENANCE_HISTORY}건 (수정·삭제 가능)</p>
              </div>
              <Button variant="outline" onClick={() => navigate('/maintenance')}>정비 기록 열기</Button>
            </div>
          </div>
        </Card>

        <div className="summary">
          <section className="home-hero">
            <span className="home-chip">대기 중</span>
            <h2>오늘 분석 결과가<br />아직 없습니다</h2>
            <p>현장 사용자가 설비 3대의 파일을 올려 분석하면<br />이곳이 열립니다.</p>
            <Button variant="outline" disabled>분석 결과 보기</Button>
          </section>

          <Card className="stat">
            <div className="stat-head"><h2>센서 판정</h2><span className="pill">분석 후 시작</span></div>
            <div className="big">0<small> / 3 설비</small></div>
            <div className="bars"><i /><i /><i /></div>
            <div className="counts"><span>정탐 0</span><span>오경보 0</span><span>탐지 놓침 0</span></div>
            <p>설비 3대의 센서 7개씩을 모두 판정하면<br />AI 경보와 비교해 설비 결과가 나옵니다.</p>
          </Card>

          <Card className="stat">
            <div className="stat-head"><h2>설비 3대 하루 상태</h2><span className="pill">설비별 센서 7개</span></div>
            <div className="big">–<small> 분석 전</small></div>
            <div className="eq-label">설비 3대</div>
            <div className="eq-chips">{EQUIPMENTS.map((e) => <span key={e}>{e}</span>)}</div>
          </Card>
        </div>

        <div className="sel">
          <div className="sel-bar">
            <b>설비 선택</b>
            <div className="eq-toggle" role="tablist" aria-label="설비 선택">
              {EQUIPMENTS.map((e) => (
                <button key={e} type="button" role="tab" aria-selected={e === eq} className={e === eq ? 'on' : ''} onClick={() => setEq(e)}>{e}</button>
              ))}
            </div>
            <span>선택한 설비의 판정 현황과 센서 기록이 아래에 표시됩니다</span>
          </div>

          <section className="sel-sec">
            <h2>{record} {eq} 판정 현황 <span>분석 후 사람 판정과 AI 판단을 조합해 분류 · 판정한 설비는 3대 기준</span></h2>
            <div className="kpis">
              {[['판정한 설비', '0 / 3'], ['정탐', '0'], ['오경보', '0'], ['탐지 놓침', '0']].map(([label, value]) => (
                <div className="kpi" key={label}><span>{label}</span><b>{value}</b></div>
              ))}
            </div>
            <p>설비 판정: 설비 3대의 센서를 모두 판정하면 설비 결과가 나옵니다. · 정상 확인 0개</p>
          </section>

          <Card className="records">
            <h2>{eq} 센서 기록 <span>분석 전</span></h2>
            <div className="table">
              <div className="row head">
                <span>센서</span>
                <span className="hours">{HOURS.map((h) => <span key={h}>{h}</span>)}</span>
                <span className="state">상태</span>
              </div>
              <div className="group"><b>{eq} · 아날로그 센서 7개</b> 선 그래프, 빨간 선은 원인으로 꼽힌 구간</div>
              {SENSORS.map((s) => (
                <div className="row" key={s.code}>
                  <div>
                    <b>{s.name}</b>
                    <small>{s.code} · {s.unit}</small>
                  </div>
                  <img src={emptyLine} alt="" />
                  <span className="state">대기</span>
                </div>
              ))}
            </div>
          </Card>
        </div>
      </main>
    </div>
  )
}
