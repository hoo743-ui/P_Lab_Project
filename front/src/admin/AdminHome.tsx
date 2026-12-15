import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { dates, SENSORS } from '../dashboard/Dashboard'
import { todayIso } from '../api/dashboard'
import { useAdminDashboard } from './useAdminDashboard'
import { confirmedOf } from './confirmed'
import { getAnalysisDetail, type AnalysisDetail } from '../api/analyses'
import { aiOf, classify, RESULT_LABEL, type Result } from '../api/judgments'
import { Sparkline } from '../report/Charts'
import { causesOf, hm, RISK_LABEL, useEquipmentData, useJudgments } from '../report/data'
import SensorTable from '../report/SensorTable'
import emptyLine from '../dashboard/assets/sensor-empty.svg'
import '../dashboard/dashboard.css'
import './admin.css'

const EQUIPMENTS = ['1호기', '2호기', '3호기']
const HOURS = ['00:00', '06:00', '12:00', '18:00', '24:00']
const RISK: Record<string, string> = { NORMAL: '정상', WARNING: '주의', DANGER: '위험' }

// 관리자 홈(Figma 13). GET /api/dashboard/admin 응답으로 설비 상태와 정비 이력 건수를 채운다.
// 판정 현황·정탐·오경보 등은 통계 API(GET /api/statistics/judgments)를 연결할 때 채운다.
export default function AdminHome() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const [eq, setEq] = useState(EQUIPMENTS[0])
  const { data, error } = useAdminDashboard()
  const { date, record } = dates(todayIso())
  // 판정이 제출된 분석이면 설비 결과와 판정 내역을 실제 데이터로 채운다
  const aid = data?.analysis?.submitted ? data.analysis.analysis_id : undefined
  const [detail, setDetail] = useState<AnalysisDetail | null>(null)
  useEffect(() => {
    if (aid) getAnalysisDetail(aid).then(setDetail, () => setDetail(null))
  }, [aid])
  const { list } = useJudgments(aid)
  const eqs = detail?.equipments ?? []
  const picked = eqs[EQUIPMENTS.indexOf(eq)]
  const { data: eqData } = useEquipmentData(aid ?? 0, picked?.equipment_id)

  if (error) return <div className="home"><p style={{ padding: 40 }}>관리자 현황을 불러오지 못했습니다. {error}</p></div>
  if (!data) return <div className="home" />

  const analyzed = !!data.analysis // 판정 제출까지 끝난 세션이 있을 때만 채워진다
  const items = list?.items ?? []
  const real = analyzed && !!detail && !!list
  const human = (id: number) => items.some((i) => i.equipment_id === id && i.judgment === 'ACTUAL_ANOMALY') // 센서 하나라도 이상으로 판정하면 실제 이상
  const count = (res: Result, id?: number) => items.filter((i) => i.result === res && (id == null || i.equipment_id === id)).length
  const bad = items.filter((i) => i.judgment === 'ACTUAL_ANOMALY').length
  const worst = [...eqs].sort((a, b) => (b.alarm_hours ?? 0) - (a.alarm_hours ?? 0))[0] // 하루 상태는 경보 시간이 가장 긴 설비 기준
  const review = `/admin/review/${data.analysis?.analysis_id}`
  // 3대 모두 점검 지시를 보냈거나 지시 없이 확인을 마쳤으면(0개 선택 포함) 할 일에서 뺀다
  const done = real && eqs.every((e) => confirmedOf(aid ?? 0).includes(e.equipment_id) || items.some((i) => i.equipment_id === e.equipment_id && i.inspection_requested))
  const todo = analyzed && !done
  const result = (id: number) => classify(aiOf(eqs.find((e) => e.equipment_id === id)?.ai_status), human(id) ? 'ACTUAL_ANOMALY' : 'NORMAL')
  const chip = (res: Result) => <span className={`rchip ${res === 'TRUE_POSITIVE' || res === 'FALSE_NEGATIVE' ? 'red' : 'blue'}`}><i />{RESULT_LABEL[res]}</span>

  return (
    <div className="home admin">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <PageTitle title="관리자 현황" description="현장 사용자가 분석과 판정을 마치면 결과가 이곳으로 옵니다." />

        <Card className="todo">
          <h2>할 일{todo && <span>지금 할 일 1개</span>}</h2>
          <div className={`todo-row${todo ? ' two' : ''}`}>
            {todo && <div className="todo-item alert">
              <div>
                <h3>센서 점검 지시 보내기</h3>
                <p>현장 판정 {eqs.length || 3}대 완료{real && `(설비별 ${eqs[0]?.reviewed_sensor_count}/${eqs[0]?.total_sensor_count})`}{real && `, 이상으로 판정한 센서 ${bad}개`}. 판정을 검토하고 정비할 센서를 고르세요.</p>
              </div>
              <Button onClick={() => navigate(review)}>판정 검토하기</Button>
            </div>}
            <div className="todo-item">
              <div>
                <h3>정비 기록 관리</h3>
                <p>{data.maintenance.submitted ? `정비 기록 ${data.maintenance.submitted}건 확인 대기` : '진행 중인 요청 없음'} · 정비 이력 {data.maintenance.confirmed}건 (수정·삭제 가능)</p>
              </div>
              <Button variant="outline" onClick={() => navigate('/maintenance')}>정비 기록 열기</Button>
            </div>
          </div>
        </Card>

        <div className="summary">
          <section className="home-hero">
            <span className="home-chip">{analyzed ? '판정 제출 완료' : '대기 중'}</span>
            <h2>{analyzed ? <>설비 3대의 분석 결과가<br />도착했습니다</> : <>오늘 분석 결과가<br />아직 없습니다</>}</h2>
            <p>{analyzed ? <>설비 3대 모두 현장 판정이 끝났습니다. 설비를 골라 센서별 현장 판정을 확인하고 정비할 센서를 지시하세요.</> : <>현장 사용자가 설비 3대의 파일을 올려 분석하고 판정을 제출하면<br />이곳이 열립니다.</>}</p>
            <Button variant="outline" disabled={!analyzed} onClick={() => navigate(review)}>분석 결과 보기</Button>
          </section>

          <Card className="stat">
            <div className="stat-head"><h2>센서 판정</h2><span className="pill">{real ? '판정 완료' : '분석 후 시작'}</span></div>
            <div className="big">{real ? eqs.filter((e) => e.reviewed).length : 0}<small> / {real ? eqs.length : 3} 설비</small></div>
            <div className="bars">{real ? eqs.map((e) => <i key={e.equipment_id} className={e.reviewed ? (human(e.equipment_id) ? 'bad' : 'ok') : ''} />) : <><i /><i /><i /></>}</div>
            <div className="counts"><span>정탐 {count('TRUE_POSITIVE')}</span><span>오경보 {count('FALSE_POSITIVE')}</span><span>탐지 놓침 {count('FALSE_NEGATIVE')}</span></div>
            {real ? <div className="eqres"><span>설비 결과</span>{eqs.map((e) => <span key={e.equipment_id}>{e.equipment_name} {chip(result(e.equipment_id))}</span>)}</div> : <p>설비 3대의 센서 7개씩을 모두 판정하면<br />AI 경보와 비교해 설비 결과가 나옵니다.</p>}
          </Card>

          <Card className="stat">
            <div className="stat-head"><h2>설비 3대 하루 상태</h2>{worst ? <span className={`rchip ${worst.risk_level === 'NORMAL' ? 'blue' : 'red'}`}><i />{RISK_LABEL[worst.risk_level ?? ''] ?? worst.risk_level}</span> : <span className="pill">설비별 센서 7개</span>}</div>
            {worst ? <>
              <div className="big">{hm((worst.alarm_hours ?? 0) * 60)}</div>
              <p className="sub">{worst.equipment_name} 하루 경보 시간{worst.health_index != null && ` · 건강지수 ${Math.round(worst.health_index)}`}</p>
              <div className="eq-label">설비 3대</div>
              <div className="eq-chips">{eqs.map((e) => <span key={e.equipment_id} className={(e.alarm_hours ?? 0) > 0 ? 'bad' : ''}>{e.equipment_name}</span>)}</div>
              <p className="sub"><i className="swatch" /> 이상 구간이 있는 설비</p>
            </> : <>
              <div className="big">{analyzed ? data.equipments.length : '–'}<small> {analyzed ? '/ 3 설비' : '분석 전'}</small></div>
              <div className="eq-label">설비 3대</div>
              <div className="eq-chips">{analyzed ? data.equipments.map((e) => <span key={e.equipment_id}>{e.equipment_name}{e.risk_level ? ` · ${RISK[e.risk_level] ?? e.risk_level}` : ''}</span>) : EQUIPMENTS.map((e) => <span key={e}>{e}</span>)}</div>
            </>}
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
              {[['판정한 설비', real ? `${eqs.filter((e) => e.reviewed).length} / ${eqs.length}` : '0 / 3'], ['정탐', String(count('TRUE_POSITIVE', picked?.equipment_id))], ['오경보', String(count('FALSE_POSITIVE', picked?.equipment_id))], ['탐지 놓침', String(count('FALSE_NEGATIVE', picked?.equipment_id))]].map(([label, value]) => (
                <div className="kpi" key={label}><span>{label}</span><b>{value}</b></div>
              ))}
            </div>
            {real && picked ? <p>설비 판정: <b>{human(picked.equipment_id) ? '실제 이상' : '정상'}</b> (이상으로 판정한 센서 {items.filter((i) => i.equipment_id === picked.equipment_id && i.judgment === 'ACTUAL_ANOMALY').length}개) → AI 경보와 비교한 설비 결과 {chip(result(picked.equipment_id))} · 정상 확인 {count('TRUE_NEGATIVE', picked.equipment_id)}개</p> : <p>설비 판정: 설비 3대의 센서를 모두 판정하면 설비 결과가 나옵니다. · 정상 확인 0개</p>}
          </section>

          <Card className="records">
            <h2>{eq} 센서 기록 <span>{eqData ? `${record} 00:00~24:00` : '분석 전'}</span></h2>
            {eqData && eqData.detail.status === 'COMPLETED' ? (
              <SensorTable data={eqData} group={`${eq} · 아날로그 센서 ${eqData.detail.sensor_results.length}개`}>
                {(sensor) => <Sparkline pts={eqData.pts[sensor] ?? []} spans={eqData.spans} cause={causesOf(eqData.spans, sensor).map((c) => c.span)} />}
              </SensorTable>
            ) : <div className="stable">
              <div className="st-row head">
                <span>센서</span>
                <span className="hours">{HOURS.map((h) => <span key={h}>{h}</span>)}</span>
                <span className="state">상태</span>
              </div>
              <div className="group"><b>{eq} · 아날로그 센서 7개</b> 선 그래프, 빨간 선은 원인으로 꼽힌 구간</div>
              {SENSORS.map((s) => (
                <div className="st-row" key={s.code}>
                  <div>
                    <b>{s.name}</b>
                    <small>{s.code} · {s.unit}</small>
                  </div>
                  <img src={emptyLine} alt="" className="spark" />
                  <span className="state">대기</span>
                </div>
              ))}
            </div>}
          </Card>
        </div>
      </main>
    </div>
  )
}
