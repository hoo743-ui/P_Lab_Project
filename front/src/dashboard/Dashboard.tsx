import { useState } from 'react'
import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { useFieldDashboard } from './useFieldDashboard'
import emptyLine from './assets/sensor-empty.svg'
import './dashboard.css'

const EQUIPMENTS = ['1호기', '2호기', '3호기']
export const SENSORS = [
  { name: 'TP2 압축기 압력', code: 'TP2', unit: 'bar' },
  { name: 'TP3 공압 패널 압력', code: 'TP3', unit: 'bar' },
  { name: 'H1 필터 배출 압력', code: 'H1', unit: 'bar' },
  { name: 'DV 압력', code: 'DV_pressure', unit: 'bar' },
  { name: 'Reservoirs 저장 탱크 압력', code: 'Reservoirs', unit: 'bar' },
  { name: '오일 온도', code: 'Oil_temperature', unit: '°C' },
  { name: '모터 전류', code: 'Motor_current', unit: 'A' },
]
const HOURS = ['00:00', '06:00', '12:00', '18:00', '24:00']

const DAYS = '일월화수목금토'
// 서버가 준 data.date(YYYY-MM-DD)로 헤더 날짜와 "어제" 기록 날짜를 만든다. new Date(문자열)은 UTC로 읽혀 하루 밀릴 수 있어 직접 쪼갠다.
export function dates(date: string) {
  const [y, m, d] = date.split('-').map(Number)
  const day = new Date(y, m - 1, d)
  const prev = new Date(y, m - 1, d - 1)
  return {
    date: `${y}년 ${m}월 ${d}일 ${DAYS[day.getDay()]}요일`,
    record: `${prev.getMonth() + 1}/${prev.getDate()}`,
    ymd: `${prev.getFullYear()}${String(prev.getMonth() + 1).padStart(2, '0')}${String(prev.getDate()).padStart(2, '0')}`, // 파일 이름 날짜 비교용(어제)
  }
}

// 분석 전 상태의 현장 사용자 메인. 분석·정비 기록 화면이 생기면 버튼 onClick을 연결한다.
export default function Dashboard() {
  const navigate = useNavigate()
  const [eq, setEq] = useState(EQUIPMENTS[0])
  const user = useAuthUser()
  const { data, error } = useFieldDashboard()

  if (error) return <div className="home"><p style={{ padding: 40 }}>대시보드를 불러오지 못했습니다. {error}</p></div>
  if (!data) return <div className="home" />

  const { date, record } = dates(data.date)

  return (
    <div className="home">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <PageTitle title="오늘의 아침 리포트" description="파일을 올려 분석하면 아래에 설비 3대(1호기·2호기·3호기)의 센서 7개씩 하루 기록과 이상 구간이 표시됩니다." />

        <Card className="todo">
          <h2>할 일</h2>
          <div className="todo-row">
            <div className="todo-item alert">
              <div>
                <h3>어제 운행 기록 분석하기</h3>
                <p>1호기·2호기·3호기 CSV 3개를 올립니다.</p>
              </div>
              <Button disabled={!data.can_upload} onClick={() => navigate('/analyze')}>분석하기</Button>
            </div>
            <div className="todo-item">
              <div>
                <h3>정비 기록 관리</h3>
                <p>관리자 정비 요청과 확정된 정비 이력</p>
              </div>
              <Button variant="outline" onClick={() => navigate('/maintenance')}>정비 기록 열기</Button>
            </div>
          </div>
        </Card>

        <div className="summary">
          <section className="home-hero">
            <span className="home-chip">오늘 할 일</span>
            <h2>어제({record}) 운행 기록 파일을 올려 주세요</h2>
            <p>1호기·2호기·3호기 각각의 하루치 CSV 1개씩, 총 3개입니다. 10초 간격 8,640행, 설비마다 센서 7개 컬럼. 하루에 한 번 올릴 수 있습니다.</p>
            <Button variant="outline" disabled={!data.can_upload} onClick={() => navigate('/analyze')}>분석하기</Button>
          </section>

          <Card className="stat">
            <div className="stat-head"><h2>센서 판정</h2><span className="pill">분석 후 시작</span></div>
            <div className="big">0<small> / 3 설비</small></div>
            <div className="bars"><i /><i /><i /></div>
            <div className="counts">{/* TODO: 정탐·오경보·탐지 놓침은 현장 대시보드 API에 없다(통계 API는 관리자 전용). 값이 정해지면 연결 */}
            <span>정탐 0</span><span>오경보 0</span><span>탐지 놓침 0</span></div>
            <p>설비 3대의 센서 7개씩을 모두 판정하면<br />AI 경보와 비교해 설비 결과가 나옵니다.</p>
          </Card>

          <Card className="stat">
            <div className="stat-head"><h2>설비 3대 하루 상태</h2><span className="pill">설비별 센서 7개</span></div>
            <div className="big">–<small> 분석 전</small></div>
            <div className="eq-label">설비 3대</div>
            <div className="eq-chips">{EQUIPMENTS.map((e) => <span key={e}>{e}</span>)}</div>
          </Card>
        </div>

        <Card className="records">
          <h2>센서 기록 · 설비 선택 <span>분석 전</span></h2>
          <div className="eq-toggle" role="tablist" aria-label="설비 선택">
            {EQUIPMENTS.map((e) => (
              <button key={e} type="button" role="tab" aria-selected={e === eq} className={e === eq ? 'on' : ''} onClick={() => setEq(e)}>
                {e}
              </button>
            ))}
          </div>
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
      </main>
    </div>
  )
}
