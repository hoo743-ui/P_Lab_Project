import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../api/client'
import { getAnalysisStatus, startAnalysis, type AnalysisStatus } from '../api/analyses'
import Button from '../components/Button'
import Card from '../components/Card'

const EQUIPMENTS = ['1호기', '2호기', '3호기']
const POLL_MS = 3000
const CHIP = { QUEUED: '대기 중', PROCESSING: '분석 중', COMPLETED: '분석 완료', FAILED: '분석 실패' }

// 분석 대기 화면(Figma 04). 진행률·남은 시간은 보여주지 않고, 설비별 상태만 3초마다 갱신한다.
// 분석 시작(POST)은 부모가 이미 불렀고, 여기서는 analysisId로 상태만 조회한다. 실패하면 같은 업로드로 다시 분석(POST)할 수 있다.
export default function AnalysisWait({ analysisId, onBack }: { analysisId: number; onBack: (redo: number[]) => void }) {
  const navigate = useNavigate()
  const [st, setSt] = useState<AnalysisStatus | null>(null)
  const [err, setErr] = useState('') // 조회·재시도 요청이 실패했을 때 문구
  const [retrying, setRetrying] = useState(false)
  const [id, setId] = useState(analysisId)

  const done = st?.status === 'JUDGING' || st?.status === 'SUBMITTED'
  const failed = st?.status === 'FAILED'

  useEffect(() => {
    if (done || failed) return
    let stop = false
    let timer: ReturnType<typeof setTimeout>
    const poll = async () => {
      try {
        const s = await getAnalysisStatus(id)
        if (stop) return
        setSt(s)
        setErr('')
        if (s.status === 'UPLOADING') return onBack([]) // 아직 시작 전인 세션이면 업로드 화면으로
        if (s.status === 'FAILED' || s.status === 'JUDGING' || s.status === 'SUBMITTED') return
      } catch (e) {
        if (stop) return
        if (e instanceof ApiError && e.status === 404) return onBack([]) // 없는 분석 주소
        setErr(e instanceof Error ? e.message : '상태를 불러오지 못했습니다') // 일시 오류일 수 있어 계속 시도한다
      }
      timer = setTimeout(poll, POLL_MS)
    }
    poll()
    return () => { stop = true; clearTimeout(timer) }
  }, [id, done, failed])

  const retry = async () => {
    setRetrying(true)
    try {
      const r = await startAnalysis(id)
      setSt(null)
      setId(r.analysis_id)
      setErr('')
    } catch (e) {
      setErr(e instanceof Error ? e.message : '다시 분석을 시작하지 못했습니다')
    } finally {
      setRetrying(false)
    }
  }

  const eqs = EQUIPMENTS.map((_, i) => st?.equipments.find((e) => e.equipment_id === i + 1))
  const failedNames = eqs.flatMap((e, i) => (e?.status === 'FAILED' ? [EQUIPMENTS[i]] : []))
  const redo = eqs.flatMap((e, i) => (e?.status === 'FAILED' && !e.can_retry ? [i + 1] : [])) // CSV를 다시 올려야 재분석할 수 있는 호기
  const retryable = failedNames.length > 0 && eqs.every((e) => e?.status !== 'FAILED' || e.can_retry)
  const completed = st?.completed_count ?? 0
  const total = st?.total_count || 3

  return (
    <>
      <div className="waits">
        {EQUIPMENTS.map((name, i) => {
          const e = eqs[i]
          const s = e?.status ?? 'QUEUED'
          return (
            <Card className={s === 'FAILED' ? 'wait-card bad' : 'wait-card'} key={name}>
              <div className="wait-head"><h3>{name}</h3><span className={`chip ${s.toLowerCase()}`}>{CHIP[s]}</span></div>
              {s === 'FAILED' && <p className="err">{e?.error_message || '분석 중 오류가 발생했습니다.'}</p>}
            </Card>
          )
        })}
      </div>

      <Card className="wait-status">
        <h2>분석 진행 상태 <small>{failed ? '분석이 멈췄습니다' : done ? '분석 완료' : '자동으로 갱신 중'}</small></h2>
        {failed ? (
          <>
            <p className="err">{failedNames.length ? `${failedNames.join('·')} 분석에 실패했습니다.` : st?.failure_reason || '분석에 실패했습니다.'} ({completed}/{total} 완료)</p>
            <p className="note">{retryable ? '같은 파일로 다시 분석할 수 있습니다.' : '실패한 설비의 CSV를 이전 단계에서 다시 올린 뒤 분석을 시작해 주세요.'}</p>
            <div className="wait-actions">
              {retryable && <Button disabled={retrying} onClick={retry}>{retrying ? '시작하는 중' : '다시 분석'}</Button>}
              <Button variant="outline" onClick={() => onBack(redo)}>이전 단계로 (CSV 다시 올리기)</Button>
            </div>
          </>
        ) : (
          <>
            <p>3개 설비 분석이 모두 완료되어야 리포트로 이동할 수 있습니다. ({completed}/{total} 완료)</p>
            <div><Button disabled={!done} onClick={() => navigate(`/report/${id}`)}>리포트 확인하기</Button></div>
          </>
        )}
        {err && <p className="err">{err}</p>}
      </Card>
    </>
  )
}
