import { useEffect, useState } from 'react'
import { RESULT_LABEL, type JudgmentItem, type Result } from '../api/judgments'
import Button from '../components/Button'
import { causesOf, sensorLabel, type Span } from '../report/data'

type Props = { name: string; items: JudgmentItem[]; spans: Span[]; onClose: () => void; onSend: (judgmentIds: number[], memo: string) => Promise<void> }

const red = (r: Result) => r === 'TRUE_POSITIVE' || r === 'FALSE_NEGATIVE'

// 센서 점검 지시 팝업(Figma 18)과 보내기 확인(19). 이상으로 판정한 센서를 미리 골라 두고, 확인하면 설비 단위로 1회 보낸다.
export default function InspectionModal({ name, items, spans, onClose, onSend }: Props) {
  const [picked, setPicked] = useState<Set<number>>(() => new Set(items.flatMap((i) => (i.judgment === 'ACTUAL_ANOMALY' && i.can_request_inspection && i.judgment_id != null ? [i.judgment_id] : []))))
  const [memo, setMemo] = useState('')
  const [asking, setAsking] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && !busy && (asking ? setAsking(false) : onClose())
    document.addEventListener('keydown', esc)
    return () => document.removeEventListener('keydown', esc)
  }, [asking, busy, onClose])

  const toggle = (id: number) => setPicked((prev) => {
    const next = new Set(prev)
    if (!next.delete(id)) next.add(id)
    return next
  })
  const ids = [...picked]

  async function send() {
    setBusy(true)
    setError('')
    try {
      await onSend(ids, memo.trim())
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <div className="modal-dim" onClick={() => !busy && onClose()}>
      <div className="modal pop" role="dialog" aria-modal="true" aria-label={`${name} 센서 점검 지시`} onClick={(e) => e.stopPropagation()}>
        <h2>{name} 센서 점검 지시</h2>
        <p>{name} 결과를 확인하는 중입니다. 이 설비의 센서만 지시할 수 있고, 지시는 1회만 보낼 수 있습니다. 현장에서 이상으로 판정한 센서를 미리 골라 두었습니다.</p>
        <div className="pick-group">{name} · 아날로그 센서 {items.length}개</div>
        <ul className="picks">
          {items.map((i) => {
            const label = sensorLabel(i.sensor)
            const c = causesOf(spans, i.sensor)
            const id = i.judgment_id
            return (
              <li key={i.sensor}>
                <label>
                  <input type="checkbox" disabled={!i.can_request_inspection || id == null} checked={id != null && picked.has(id)} onChange={() => id != null && toggle(id)} />
                  <span className="eqtag">{name}</span>
                  <span className="pname"><b>{label.name}</b> <small>{i.sensor}</small>
                    {i.result && <span className={`rchip ${red(i.result) ? 'red' : 'blue'}`}><i />{RESULT_LABEL[i.result]}</span>}
                    {c.length > 0 && <small> 구간 {c.map((x) => x.span.n).join('·')} 원인</small>}
                  </span>
                </label>
              </li>
            )
          })}
        </ul>
        <label className="memo">
          <span>전할 말 (선택)</span>
          <input type="text" maxLength={1000} value={memo} onChange={(e) => setMemo(e.target.value)} placeholder="예: 오전 중 확인 바랍니다" />
        </label>
        <div className="pop-btns">
          <Button variant="outline" onClick={onClose}>취소</Button>
          <Button disabled={ids.length === 0} onClick={() => setAsking(true)}>지시 보내기 ({ids.length}개)</Button>
        </div>
      </div>

      {asking && (
        <div className="modal-dim over" onClick={(e) => { e.stopPropagation(); if (!busy) setAsking(false) }}>
          <div className="modal ask" role="alertdialog" aria-modal="true" aria-label="센서 점검 지시 확인" onClick={(e) => e.stopPropagation()}>
            <h2>센서 점검 지시를 보낼까요?</h2>
            <p>{ids.length}건에 대한 지시를 보낼까요?<br />확인하면 {name} 지시가 확정되며 다시 보낼 수 없습니다.</p>
            {error && <p className="err" role="alert">보내지 못했습니다. {error}</p>}
            <div className="pop-btns left">
              <Button variant="outline" disabled={busy} onClick={() => setAsking(false)}>뒤로가기</Button>
              <Button disabled={busy} onClick={send}>{busy ? '보내는 중…' : '확인'}</Button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
