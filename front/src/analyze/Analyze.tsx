import { useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import AnalysisWait from './AnalysisWait'
import { startAnalysis } from '../api/analyses'
import { ApiError } from '../api/client'
import { uploadCsv, type UploadedFileResult, type UploadResult } from '../api/uploads'
import { rememberRecordDate, todayIso } from '../api/dashboard'
import { dates, SENSORS } from '../dashboard/Dashboard'
import './analyze.css'

const EQUIPMENTS = ['1호기', '2호기', '3호기']
const STEPS = ['파일 선택', '파일 확인', '분석']

// 파일 이름 "{n}호기_YYYYMMDD.csv" 형식만 본다(날짜는 실제 있는 날짜인지만). 날짜가 맞는지·행 수·센서 컬럼은 백엔드가 확인한다.
function checkName(file: File, i: number) {
  // macOS는 한글 파일 이름을 자모 분해형(NFD)으로 줄 때가 있어, 조합형(NFC)으로 바꿔서 비교한다.
  const m = /^(\d+)호기_(\d{4})(\d{2})(\d{2})\.csv$/i.exec(file.name.normalize('NFC'))
  const [y, mo, d] = m ? [Number(m[2]), Number(m[3]), Number(m[4])] : [0, 0, 0]
  const real = new Date(y, mo - 1, d)
  const dateOk = !!m && real.getFullYear() === y && real.getMonth() === mo - 1 && real.getDate() === d
  const eq = !!m && Number(m[1]) === i + 1
  const why = !m ? `이름이 "${i + 1}호기_YYYYMMDD.csv" 형식이 아닙니다` : [!eq && `호기가 ${i + 1}호기가 아닙니다`, !dateOk && '날짜 형식이 올바르지 않습니다'].filter(Boolean).join(', ')
  return { eq, dateOk, ok: eq && dateOk, why, date: dateOk && m ? `${m[2]}-${m[3]}-${m[4]}` : '' }
}

// 서버 검증 오류 코드(validation_errors)를 화면 문구로
const SERVER_WHY: Record<string, string> = {
  date_mismatch: '파일 안의 날짜가 이름의 날짜와 다릅니다',
  missing_columns: '센서 컬럼 7개가 모두 있어야 합니다',
  invalid_interval: '측정 간격이 10초가 아닙니다',
  empty_body: '데이터 행이 없습니다',
  invalid_csv: 'CSV 형식이 올바르지 않습니다',
  invalid_timestamp: 'timestamp 값이 올바르지 않습니다',
  invalid_encoding: '파일 인코딩을 읽을 수 없습니다 (UTF-8 필요)',
  file_too_large: '파일이 너무 큽니다',
}

// 칸마다 파일 1개의 상태. skip=이름 오류로 올리지 않음, wait=서버 검사 중, done=서버 검사 끝, fail=올리기 실패
type Slot = { file: File; name: ReturnType<typeof checkName>; run: 'skip' | 'wait' | 'done' | 'fail'; conflict?: boolean; up?: UploadResult; res?: UploadedFileResult; error?: string }

// 분석하기 화면(파일 올리기). 고른 파일은 이름 형식을 보고 바로 서버(POST /api/uploads)로 올려 검사 결과를 표에 보여준다. '분석 시작'은 POST /api/analyses로 보내고 분석 대기 화면으로 넘어간다.
export default function Analyze() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const [slots, setSlots] = useState<(Slot | null)[]>([null, null, null])
  const inputs = useRef<(HTMLInputElement | null)[]>([])
  // 분석을 시작하면 주소(?analysis=ID)에 담아, 새로고침해도 대기 화면으로 돌아온다. 분석 ID는 업로드 ID와 같은 값이다.
  const [params, setParams] = useSearchParams()
  const run = Number(params.get('analysis')) || null
  const [redo, setRedo] = useState<number[]>([]) // 분석이 실패해 CSV를 다시 올려야 하는 호기(1~3). 다시 올려 검증을 통과하면 빠진다
  const [starting, setStarting] = useState(false)
  const [startErr, setStartErr] = useState('')

  const { date, record, ymd } = dates(todayIso())
  const set = (i: number, v: Slot | null) => setSlots((prev) => prev.map((p, j) => (j === i ? v : p)))
  // 서버 응답이 올 때 그 칸의 파일이 아직 같은 파일일 때만 반영한다(빼거나 바꾼 뒤 늦게 온 응답 무시).
  const patch = (i: number, file: File, v: Partial<Slot>) => setSlots((prev) => prev.map((p, j) => (j === i && p?.file === file ? { ...p, ...v } : p)))
  const pick = async (i: number, file: File) => {
    const name = checkName(file, i)
    set(i, { file, name, run: name.ok ? 'wait' : 'skip' })
    if (!name.ok) return
    try {
      const id = i + 1 // 첫 번째 칸=1호기=설비 ID 1
      const up = await uploadCsv(name.date, id, file)
      const res = up.files.find((f) => f.equipment_id === id)
      if (res?.validation_status === 'VALID') setRedo((r) => r.filter((n) => n !== id))
      patch(i, file, res ? { run: 'done', up, res } : { run: 'fail', error: '서버 응답에 파일이 없습니다' })
    } catch (e) {
      // 409 = 그 날짜의 분석이 이미 시작돼 서버가 파일을 받지 않는 상태
      const conflict = e instanceof ApiError && e.status === 409
      patch(i, file, { run: 'fail', conflict, error: conflict ? '이 날짜는 이미 분석이 시작되어 파일을 올릴 수 없습니다' : e instanceof Error ? e.message : '올리기에 실패했습니다' })
    }
  }

  const rows = slots.map((s) => (s ? { ...s, why: s.run === 'skip' ? s.name.why : s.run === 'fail' ? s.error ?? '' : s.res?.validation_errors.map((c) => SERVER_WHY[c] ?? c).join(', ') ?? '' } : null))
  const valid = (r: (typeof rows)[number]) => r?.run === 'done' && r.res?.validation_status === 'VALID'
  const count = rows.filter(Boolean).length
  const okCount = rows.filter(valid).length
  const bad = rows.flatMap((r, i) => (r && r.run !== 'wait' && !valid(r) ? [`${EQUIPMENTS[i]} 파일을 확인해 주세요. ${r.why}.`] : []))
  const checking = rows.some((r) => r?.run === 'wait')
  const sameSession = new Set(rows.map((r) => r?.up?.upload_id)).size === 1 // 3개 파일이 같은 날짜(같은 업로드)로 묶였는지
  const ready = okCount === 3 && sameSession && redo.length === 0
  const conflict = rows.find((r) => r?.conflict)
  const resumeId = Number(conflict && sessionStorage.getItem(`analysis:${conflict.name.date}`)) || null
  const start = async () => {
    const uploadId = rows[0]?.up?.upload_id
    if (!uploadId) return
    setStarting(true)
    setStartErr('')
    try {
      const r = await startAnalysis(uploadId)
      sessionStorage.setItem(`analysis:${rows[0]?.name.date}`, String(r.analysis_id)) // 같은 날짜 업로드가 막혔을 때 이어 가기용
      if (rows[0]) rememberRecordDate(rows[0].name.date)
      setParams({ analysis: String(r.analysis_id) })
    } catch (e) {
      setStartErr(e instanceof Error ? e.message : '분석을 시작하지 못했습니다')
    } finally {
      setStarting(false)
    }
  }

  return (
    <div className="home analyze">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <Button variant="light" className="back" onClick={() => navigate('/dashboard')}>뒤로가기</Button>
        <PageTitle title="분석하기" description={run ? '1·2·3호기 분석이 진행 중입니다. 3개 설비 분석이 모두 완료되어야 리포트로 이동할 수 있고, 상태는 자동으로 갱신됩니다.' : `1호기·2호기·3호기가 어제(${record}) 00:00부터 24:00까지 10초 간격으로 기록한 CSV를 설비마다 1개씩, 총 3개 올립니다. 모델은 설비마다 센서 7개 컬럼을 모두 씁니다.`} />

        <ol className="steps">
          {STEPS.map((s, i) => <li key={s} className={run ? (i === 2 ? 'on' : 'first') : i === 0 ? 'first' : i === 1 ? 'on' : ''}>{s}</li>)}
        </ol>

        {run ? <AnalysisWait analysisId={run} onBack={(failed) => { setRedo(failed); setParams({}) }} /> : <>
        <div className="drops">
          {EQUIPMENTS.map((e, i) => {
            const r = rows[i]
            return (
              <div className="drop" key={e}>
                <div className={r ? 'folder filled' : 'folder'} aria-hidden><i className="tab" /><i className="rear" /><i className="paper" /><i className="front" /></div>
                {r ? (
                  <>
                    <h3>{r.file.name}</h3>
                    <p className={r.run === 'wait' ? '' : valid(r) ? 'ok' : 'err'}>{r.run === 'wait' ? '서버에서 확인 중' : valid(r) ? '모든 검사 통과' : '검사 오류'}</p>
                  </>
                ) : (
                  <>
                    <h3>{e} CSV를 여기로 끌어 놓으세요</h3>
                    <p>파일 이름은 설비와 날짜로 되어 있어야 합니다.<br /><span>예: {e}_{ymd}.csv</span></p>
                    <input ref={(el) => { inputs.current[i] = el }} type="file" accept=".csv,text/csv" hidden onChange={(ev) => { const f = ev.target.files?.[0]; if (f) pick(i, f); ev.target.value = '' }} />
                    <Button onClick={() => inputs.current[i]?.click()}>내 폴더에서 고르기</Button>
                  </>
                )}
              </div>
            )
          })}
        </div>

        <Card className="uploaded">
          <h2>올린 파일 <span className={bad.length ? 'err' : ''}>확인된 파일 {okCount}개{bad.length ? ` · 오류 ${bad.length}개` : ''}</span></h2>
          {count === 0 ? (
            <div className="empty">아직 올린 파일이 없습니다. 위 칸에 설비별 CSV를 올려 주세요.</div>
          ) : (
            <div className="ftable">
              <div className="frow head"><span>파일</span><span>행 수</span><span>호기</span><span>날짜</span><span>센서 컬럼 7개</span><span /></div>
              {rows.map((r, i) => {
                if (!r) return null
                const v = r.res
                const wait = r.run === 'wait'
                const sent = r.run === 'done' && !!v // 서버가 검사한 파일만 칸마다 결과를 보여준다
                const cell = (ok: boolean | null) => (ok === null ? <span className="wait">{wait ? '확인 중' : '—'}</span> : <b className={ok ? '' : 'err'}>{ok ? '확인' : '오류'}</b>)
                const cols = v?.measurement_column_count
                return (
                  <div className={r.run === 'wait' || valid(r) ? 'frow' : 'frow bad'} key={i}>
                    <span className="name">{r.file.name}</span>
                    <span className="wait">{v?.row_count != null ? `${v.row_count.toLocaleString()}행` : '—'}</span>
                    {cell(sent ? true : r.run === 'skip' ? r.name.eq : null)}
                    {cell(sent ? !v.validation_errors.includes('date_mismatch') && !!v.start_timestamp : r.run === 'skip' ? r.name.dateOk : null)}
                    {cols == null ? cell(null) : cell(cols === 7)}
                    <span><Button variant="outline" className="remove" onClick={() => set(i, null)}>빼기</Button></span>
                  </div>
                )
              })}
            </div>
          )}
          <div className="cols">
            <b>설비별 아날로그 센서 7개 (1·2·3호기 동일)</b>
            <div>{SENSORS.map((s) => <span key={s.code}>{s.code}<small>{s.unit}</small></span>)}</div>
          </div>
          <p className={conflict || bad.length || redo.length ? 'hint err' : ready ? 'hint ok' : 'hint'}>
            {conflict ? '이 날짜는 이미 분석이 시작되어 파일을 올릴 수 없습니다. 진행 중인 분석을 이어서 보거나, 다른 날짜의 파일을 올려 주세요.' : bad.length ? `${bad.join(' ')} 해당 파일을 빼고 다시 올리면 분석을 시작할 수 있습니다.` : okCount === 3 && !sameSession ? '3개 파일의 날짜가 서로 다릅니다. 같은 날짜의 파일로 다시 올려 주세요.' : redo.length ? `분석에 실패한 ${redo.map((n) => `${n}호기`).join('·')} CSV를 빼고 다시 올려야 분석을 시작할 수 있습니다.` : ready ? '3개 설비 모두 행 수·호기·날짜·센서 컬럼 검사를 통과했습니다. 분석을 시작하면 오늘은 다시 올릴 수 없습니다.' : checking ? '서버에서 파일을 확인하고 있습니다.' : '설비별 CSV 3개를 모두 올리면 서버가 행 수·호기·날짜·센서 컬럼을 확인합니다.'}
          </p>
          {resumeId && <div><Button variant="outline" onClick={() => setParams({ analysis: String(resumeId) })}>진행 중인 분석 화면으로 이동</Button></div>}
          {startErr && <p className="hint err">{startErr}</p>}
          <div><Button disabled={!ready || starting} onClick={start}>{starting ? '시작하는 중' : '분석 시작'}</Button></div>
        </Card>
        </>}
      </main>
    </div>
  )
}
