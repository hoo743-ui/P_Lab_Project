import { useEffect, useState } from 'react'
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
import { getAnalysisDetail, type AnalysisDetail } from '../api/analyses'
import { aiOf, classify, RESULT_LABEL, type Result } from '../api/judgments'
import { Sparkline } from '../report/Charts'
import { causesOf, hm, RISK_LABEL, useEquipmentData, useJudgments } from '../report/data'
import SensorTable from '../report/SensorTable'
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
  const [eq, setEq] = useState(0)
  const user = useAuthUser()
  const { data, error } = useFieldDashboard()
  // 판정 단계(JUDGING·SUBMITTED)부터는 분석 결과와 판정 내역을 실제 데이터로 채운다
  const aid = data?.analysis && (data.analysis.status === 'JUDGING' || data.analysis.status === 'SUBMITTED') ? data.analysis.analysis_id : undefined
  const [detail, setDetail] = useState<AnalysisDetail | null>(null)
  useEffect(() => {
    if (aid) getAnalysisDetail(aid).then(setDetail, () => setDetail(null))
  }, [aid])
  const { list } = useJudgments(aid)
  const eqs = detail?.equipments ?? []
  const { data: eqData } = useEquipmentData(aid ?? 0, eqs[eq]?.equipment_id)

  if (error) return <div className="home"><p style={{ padding: 40 }}>대시보드를 불러오지 못했습니다. {error}</p></div>
  if (!data) return <div className="home" />

  const { date, record } = dates(todayIso())
  const a = data.analysis
  const state = !a || a.status === 'UPLOADING' ? 'ready' : a.status === 'QUEUED' || a.status === 'PROCESSING' ? 'running' : a.status === 'FAILED' ? 'failed' : a.submitted ? 'submitted' : 'done'
  const r = data.review
  const items = list?.items ?? []
  const done = eqs.filter((e) => e.reviewed).length
  const human = (id: number) => items.some((i) => i.equipment_id === id && i.judgment === 'ACTUAL_ANOMALY') // 센서 하나라도 이상으로 판정하면 실제 이상
  const count = (res: Result) => items.filter((i) => i.result === res).length
  // 하루 상태는 경보 시간이 가장 긴 설비 기준
  const worst = [...eqs].sort((a, b) => (b.alarm_hours ?? 0) - (a.alarm_hours ?? 0))[0]
  const view = {
    ready: { chip: '오늘 할 일', title: `어제(${record}) 운행 기록 파일을 올려 주세요`, text: '1호기·2호기·3호기 각각의 하루치 CSV 1개씩, 총 3개입니다. 10초 간격 8,640행, 설비마다 센서 7개 컬럼. 하루에 한 번 올릴 수 있습니다.', btn: '분석하기', to: '/analyze' },
    running: { chip: '분석 중', title: '분석이 진행 중입니다', text: '3개 설비 분석이 모두 끝나면 리포트를 확인할 수 있습니다.', btn: '진행 상황 보기', to: `/analyze?analysis=${a?.analysis_id}` },
    failed: { chip: '분석 실패', title: '분석에 실패한 설비가 있습니다', text: '실패한 설비의 CSV를 다시 올리고 분석을 시작해 주세요.', btn: '실패 내용 보기', to: `/analyze?analysis=${a?.analysis_id}` },
    done: { chip: '분석 완료', title: '분석이 끝났습니다', text: '설비별 AI 결과를 확인하고 센서마다 이상·정상을 판정해 주세요.', btn: '리포트 확인하기', to: `/report/${a?.analysis_id}` },
    submitted: { chip: '오늘 분석 완료', title: '설비 3대 판정을 마쳤습니다', text: `${a?.submitted_at ? `${a.submitted_at.slice(5, 10).replace('-', '/')} ${new Date(a.submitted_at).toTimeString().slice(0, 5)} ` : ''}관리자에게 결과를 보냈습니다. 이상 구간과 경보 시간은 설비를 골라 확인하세요.`, btn: '분석 결과 보기', to: `/report/${a?.analysis_id}` },
  }[state]

  return (
    <div className="home">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <PageTitle title="오늘의 아침 리포트" description={state === 'submitted' ? '설비 3대의 센서 7개씩 하루 기록입니다. 설비나 이상 구간을 누르면 자세한 결과가 열립니다.' : '파일을 올려 분석하면 아래에 설비 3대(1호기·2호기·3호기)의 센서 7개씩 하루 기록과 이상 구간이 표시됩니다.'} />

        <Card className="todo">
          <h2>할 일{state === 'submitted' && <span>급한 일 없음</span>}</h2>
          <div className={`todo-row${state === 'submitted' ? ' one' : ''}`}>
            {state !== 'submitted' && <div className="todo-item alert">
              <div>
                <h3>어제 운행 기록 분석하기</h3>
                <p>1호기·2호기·3호기 CSV 3개를 올립니다.</p>
              </div>
              <Button onClick={() => navigate(view.to)}>{view.btn}</Button>
            </div>}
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
            <div className="stat-head"><h2>센서 판정</h2><span className="pill">{list && detail ? (done === eqs.length ? '판정 완료' : '진행 중') : r.total_sensors ? '진행 중' : '분석 후 시작'}</span></div>
            {list && detail ? (
              <>
                <div className="big">{done}<small> / {eqs.length} 설비</small></div>
                <div className="bars">{eqs.map((e) => <i key={e.equipment_id} className={e.reviewed ? (human(e.equipment_id) ? 'bad' : 'ok') : ''} />)}</div>
                <div className="counts"><span>정탐 {count('TRUE_POSITIVE')}</span><span>오경보 {count('FALSE_POSITIVE')}</span><span>탐지 놓침 {count('FALSE_NEGATIVE')}</span></div>
                {done === eqs.length && eqs.length > 0 ? (
                  <div className="eqres">
                    <span>설비 결과</span>
                    {eqs.map((e) => { const res = classify(aiOf(e.ai_status), human(e.equipment_id) ? 'ACTUAL_ANOMALY' : 'NORMAL'); return <span key={e.equipment_id}>{e.equipment_name} <span className={`rchip ${res === 'TRUE_POSITIVE' || res === 'FALSE_NEGATIVE' ? 'red' : 'blue'}`}><i />{RESULT_LABEL[res]}</span></span> })}
                  </div>
                ) : <p>설비 3대의 센서 7개씩을 모두 판정하면<br />AI 경보와 비교해 설비 결과가 나옵니다.</p>}
              </>
            ) : (
              <>
                <div className="big">{r.reviewed_sensors}<small> / {r.total_sensors || 21} 센서</small></div>
                <div className="bars"><i /><i /><i /></div>
                <div className="counts"><span>판정 완료 {r.reviewed_sensors}</span><span>판정 대기 {r.pending_reviews}</span></div>
                <p>설비 3대의 센서 7개씩을 모두 판정하면<br />AI 경보와 비교해 설비 결과가 나옵니다.</p>
              </>
            )}
          </Card>

          <Card className="stat">
            <div className="stat-head"><h2>설비 3대 하루 상태</h2>{worst ? <span className={`rchip ${worst.risk_level === 'NORMAL' ? 'blue' : 'red'}`}><i />{RISK_LABEL[worst.risk_level ?? ''] ?? worst.risk_level}</span> : <span className="pill">설비별 센서 7개</span>}</div>
            {worst ? (
              <>
                <div className="big">{hm((worst.alarm_hours ?? 0) * 60)}</div>
                <p className="sub">{worst.equipment_name} 하루 경보 시간{worst.health_index != null && ` · 건강지수 ${Math.round(worst.health_index)}`}</p>
                <div className="eq-label">설비 3대</div>
                <div className="eq-chips">{eqs.map((e) => <span key={e.equipment_id} className={(e.alarm_hours ?? 0) > 0 ? 'bad' : ''}>{e.equipment_name}</span>)}</div>
                <p className="sub"><i className="swatch" /> 이상 구간이 있는 설비</p>
              </>
            ) : (
              <>
                <div className="big">{state === 'ready' ? '–' : STATE_LABEL[state]}{state === 'ready' && <small> 분석 전</small>}</div>
                <div className="eq-label">설비 3대</div>
                <div className="eq-chips">{EQUIPMENTS.map((e) => <span key={e}>{e}</span>)}</div>
              </>
            )}
          </Card>
        </div>

        <Card className="records">
          <h2>센서 기록 · 설비 선택 <span>{state === 'ready' ? '분석 전' : STATE_LABEL[state]}</span></h2>
          <div className="eq-toggle" role="tablist" aria-label="설비 선택">
            {(eqs.length ? eqs.map((e) => e.equipment_name) : EQUIPMENTS).map((name, i) => (
              <button key={name} type="button" role="tab" aria-selected={i === eq} className={i === eq ? 'on' : ''} onClick={() => setEq(i)}>
                {name}
              </button>
            ))}
          </div>
          {eqData && eqData.detail.status === 'COMPLETED' ? (
            <SensorTable data={eqData} onOpen={() => navigate(`/report/${aid}/equipment/${eqData.detail.equipment_id}`)} group={`${eqData.detail.equipment_name} · 아날로그 센서 ${eqData.detail.sensor_results.length}개`}>
              {(sensor) => <Sparkline pts={eqData.pts[sensor] ?? []} spans={eqData.spans} cause={causesOf(eqData.spans, sensor).map((c) => c.span)} />}
            </SensorTable>
          ) : (
            <div className="stable">
              <div className="st-row head"><span>센서</span><span className="hours">{HOURS.map((h) => <span key={h}>{h}</span>)}</span><span className="state">상태</span></div>
              <div className="group"><b>{EQUIPMENTS[eq]} · 아날로그 센서 7개</b> 선 그래프, 빨간 선은 원인으로 꼽힌 구간</div>
              {SENSORS.map((s) => (
                <div className="st-row" key={s.code}>
                  <div><b>{s.name}</b><small>{s.code} · {s.unit}</small></div>
                  <img src={emptyLine} alt="" className="spark" />
                  <span className="state">대기</span>
                </div>
              ))}
            </div>
          )}
        </Card>
      </main>
    </div>
  )
}
