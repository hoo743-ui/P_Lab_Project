import { useState } from 'react'
import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { todayIso } from '../api/dashboard'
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

// 분석 세션 상태 → 화면 문구와 버튼 이동. 세션이 없으면(파일 올리기 전) ready.
const STATE_LABEL = { ready: '분석 전', running: '분석 중', failed: '분석 실패', done: '분석 완료', submitted: '판정 제출 완료' }

// 현장 사용자 메인. GET /api/dashboard/field 응답(어제 기록 날짜의 세션)으로 분석 전·중·후 상태를 보여준다.

export default function Dashboard() {
  const navigate = useNavigate()
  const [eq, setEq] = useState(EQUIPMENTS[0])
  const user = useAuthUser()
  const { data, error } = useFieldDashboard()

  if (error) return <div className="home"><p style={{ padding: 40 }}>대시보드를 불러오지 못했습니다. {error}</p></div>
  if (!data) return <div className="home" />

  const { date, record } = dates(todayIso())
  const a = data.analysis
  const state = !a || a.status === 'UPLOADING' ? 'ready' : a.status === 'QUEUED' || a.status === 'PROCESSING' ? 'running' : a.status === 'FAILED' ? 'failed' : a.submitted ? 'submitted' : 'done'
  const r = data.review
  const view = {
    ready: { chip: '오늘 할 일', title: `어제(${record}) 운행 기록 파일을 올려 주세요`, text: '1호기·2호기·3호기 각각의 하루치 CSV 1개씩, 총 3개입니다. 10초 간격 8,640행, 설비마다 센서 7개 컬럼. 하루에 한 번 올릴 수 있습니다.', btn: '분석하기', to: '/analyze' },
    running: { chip: '분석 중', title: '분석이 진행 중입니다', text: '3개 설비 분석이 모두 끝나면 리포트를 확인할 수 있습니다.', btn: '진행 상황 보기', to: `/analyze?analysis=${a?.analysis_id}` },
    failed: { chip: '분석 실패', title: '분석에 실패한 설비가 있습니다', text: '실패한 설비의 CSV를 다시 올리고 분석을 시작해 주세요.', btn: '실패 내용 보기', to: `/analyze?analysis=${a?.analysis_id}` },
    done: { chip: '분석 완료', title: '분석이 끝났습니다', text: '설비별 AI 결과를 확인하고 센서마다 이상·정상을 판정해 주세요.', btn: '리포트 확인하기', to: `/report/${a?.analysis_id}` },
    submitted: { chip: '판정 제출 완료', title: '오늘 판정을 모두 제출했습니다', text: '관리자가 결과를 확인하고 필요하면 점검을 지시합니다.', btn: '리포트 확인하기', to: `/report/${a?.analysis_id}` },
  }[state]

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
              <Button onClick={() => navigate(view.to)}>{view.btn}</Button>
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
            <span className="home-chip">{view.chip}</span>
            <h2>{view.title}</h2>
            <p>{view.text}</p>
            <Button variant="outline" onClick={() => navigate(view.to)}>{view.btn}</Button>
          </section>

          <Card className="stat">
            <div className="stat-head"><h2>센서 판정</h2><span className="pill">{r.total_sensors ? '진행 중' : '분석 후 시작'}</span></div>
            <div className="big">{r.reviewed_sensors}<small> / {r.total_sensors || 21} 센서</small></div>
            <div className="bars"><i /><i /><i /></div>
            {/* 정탐·오경보·탐지 놓침은 현장 대시보드 API에 없다(통계 API는 관리자 전용). 대신 판정 현황을 보여준다 */}
            <div className="counts"><span>판정 완료 {r.reviewed_sensors}</span><span>판정 대기 {r.pending_reviews}</span></div>
            <p>설비 3대의 센서 7개씩을 모두 판정하면<br />AI 경보와 비교해 설비 결과가 나옵니다.</p>
          </Card>

          <Card className="stat">
            <div className="stat-head"><h2>설비 3대 하루 상태</h2><span className="pill">설비별 센서 7개</span></div>
            <div className="big">{state === 'ready' ? '–' : STATE_LABEL[state]}{state === 'ready' && <small> 분석 전</small>}</div>
            <div className="eq-label">설비 3대</div>
            <div className="eq-chips">{EQUIPMENTS.map((e) => <span key={e}>{e}</span>)}</div>
          </Card>
        </div>

        <Card className="records">
          <h2>센서 기록 · 설비 선택 <span>{state === 'ready' ? '분석 전' : STATE_LABEL[state]}</span></h2>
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
