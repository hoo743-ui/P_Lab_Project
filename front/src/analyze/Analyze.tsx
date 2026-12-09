import { useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { useFieldDashboard } from '../dashboard/useFieldDashboard'
import { dates, SENSORS } from '../dashboard/Dashboard'
import './analyze.css'

const EQUIPMENTS = ['1호기', '2호기', '3호기']
const STEPS = ['파일 선택', '파일 확인', '분석']

// 파일 이름 "{n}호기_YYYYMMDD.csv"에서 호기와 날짜만 본다. 행 수·센서 컬럼·파일 내용은 백엔드가 확인한다.
function check(file: File, i: number, ymd: string) {
  const m = /^(\d+)호기_(\d{8})\.csv$/i.exec(file.name)
  const eq = !!m && Number(m[1]) === i + 1
  const date = !!m && m[2] === ymd
  const why = !m ? `이름이 "${i + 1}호기_${ymd}.csv" 형식이 아닙니다` : [!eq && `호기가 ${i + 1}호기가 아닙니다`, !date && `날짜가 ${ymd}가 아닙니다`].filter(Boolean).join(', ')
  return { eq, date, ok: eq && date, why }
}

// 분석하기 화면(파일 올리기). 파일은 아직 서버로 보내지 않고 이름만 확인한다. 업로드·분석 API가 정해지면 '분석 시작'에 연결한다.
export default function Analyze() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const { data, error } = useFieldDashboard()
  const [files, setFiles] = useState<(File | null)[]>([null, null, null])
  const inputs = useRef<(HTMLInputElement | null)[]>([])

  if (error) return <div className="home"><p style={{ padding: 40 }}>화면을 불러오지 못했습니다. {error}</p></div>
  if (!data) return <div className="home" />

  const { date, record, ymd } = dates(data.date)
  const set = (i: number, f: File | null) => setFiles((prev) => prev.map((p, j) => (j === i ? f : p)))
  const rows = files.map((f, i) => (f ? { f, ...check(f, i, ymd) } : null))
  const count = rows.filter(Boolean).length
  const bad = rows.flatMap((r, i) => (r && !r.ok ? [`${EQUIPMENTS[i]} 파일을 확인해 주세요. ${r.why}.`] : []))
  const ready = rows.every((r) => r?.ok)

  return (
    <div className="home analyze">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <Button variant="light" className="back" onClick={() => navigate('/dashboard')}>뒤로가기</Button>
        <PageTitle title="분석하기" description={`1호기·2호기·3호기가 어제(${record}) 00:00부터 24:00까지 10초 간격으로 기록한 CSV를 설비마다 1개씩, 총 3개 올립니다. 모델은 설비마다 센서 7개 컬럼을 모두 씁니다.`} />

        <ol className="steps">
          {STEPS.map((s, i) => <li key={s} className={i === 0 ? 'first' : i === 1 ? 'on' : ''}>{s}</li>)}
        </ol>

        <div className="drops">
          {EQUIPMENTS.map((e, i) => {
            const r = rows[i]
            return (
              <div className="drop" key={e}>
                <div className={r ? 'folder filled' : 'folder'} aria-hidden><i className="tab" /><i className="rear" /><i className="paper" /><i className="front" /></div>
                {r ? (
                  <>
                    <h3>{r.f.name}</h3>
                    <p className={r.ok ? 'ok' : 'err'}>{r.ok ? '호기·날짜 확인' : '호기·날짜 오류'}</p>
                  </>
                ) : (
                  <>
                    <h3>{e} CSV를 여기로 끌어 놓으세요</h3>
                    <p>파일 이름은 설비와 날짜로 되어 있어야 합니다.<br /><span>예: {e}_{ymd}.csv</span></p>
                    <input ref={(el) => { inputs.current[i] = el }} type="file" accept=".csv,text/csv" hidden onChange={(ev) => { const f = ev.target.files?.[0]; if (f) set(i, f); ev.target.value = '' }} />
                    <Button onClick={() => inputs.current[i]?.click()}>내 폴더에서 고르기</Button>
                  </>
                )}
              </div>
            )
          })}
        </div>

        <Card className="uploaded">
          <h2>올린 파일 <span className={bad.length ? 'err' : ''}>확인된 파일 {rows.filter((r) => r?.ok).length}개{bad.length ? ` · 오류 ${bad.length}개` : ''}</span></h2>
          {count === 0 ? (
            <div className="empty">아직 올린 파일이 없습니다. 위 칸에 설비별 CSV를 올려 주세요.</div>
          ) : (
            <div className="ftable">
              <div className="frow head"><span>파일</span><span>행 수</span><span>호기</span><span>날짜</span><span>센서 컬럼 7개</span><span /></div>
              {rows.map((r, i) => r && (
                <div className={r.ok ? 'frow' : 'frow bad'} key={i}>
                  <span className="name">{r.f.name}</span>
                  <span className="wait">—</span>
                  <b className={r.eq ? '' : 'err'}>{r.eq ? '확인' : '오류'}</b>
                  <b className={r.date ? '' : 'err'}>{r.date ? '확인' : '오류'}</b>
                  <span className="wait">—</span>
                  <span><Button variant="outline" className="remove" onClick={() => set(i, null)}>빼기</Button></span>
                </div>
              ))}
            </div>
          )}
          <div className="cols">
            <b>설비별 아날로그 센서 7개 (1·2·3호기 동일)</b>
            <div>{SENSORS.map((s) => <span key={s.code}>{s.code}<small>{s.unit}</small></span>)}</div>
          </div>
          <p className={bad.length ? 'hint err' : ready ? 'hint ok' : 'hint'}>
            {bad.length ? `${bad.join(' ')} 해당 파일을 빼고 다시 올리면 분석을 시작할 수 있습니다.` : ready ? '3개 설비 모두 호기·날짜를 확인했습니다. 행 수와 센서 컬럼은 분석을 시작하면 확인합니다. 분석을 시작하면 오늘은 다시 올릴 수 없습니다.' : '설비별 CSV 3개를 모두 올리면 센서 컬럼을 확인합니다.'}
          </p>
          <div><Button disabled={!ready}>분석 시작</Button></div>
        </Card>
      </main>
    </div>
  )
}
