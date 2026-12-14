import { useEffect, useState } from 'react'
import type { MaintenanceRecord } from '../api/maintenance'
import Button from '../components/Button'
import { sensorLabel } from '../report/data'
import '../admin/admin.css'

type Common = { record: MaintenanceRecord; noun: string; onClose: () => void }

function useEsc(busy: boolean, onClose: () => void) {
  useEffect(() => {
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && !busy && onClose()
    document.addEventListener('keydown', esc)
    return () => document.removeEventListener('keydown', esc)
  }, [busy, onClose])
}

// 정비 이력 수정 팝업(Figma 30). 관리자만 쓴다.
export function EditModal({ record, noun, onClose, onSave }: Common & { onSave: (v: { maintenance_date: string; part_name: string; action_description: string }) => Promise<void> }) {
  const [date, setDate] = useState(record.maintenance_date)
  const [part, setPart] = useState(record.part_name)
  const [action, setAction] = useState(record.action_description)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEsc(busy, onClose)

  const valid = date !== '' && part.trim() !== '' && action.trim() !== ''
  async function save() {
    setBusy(true)
    setError('')
    try {
      await onSave({ maintenance_date: date, part_name: part.trim(), action_description: action.trim() })
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <div className="modal-dim" onClick={() => !busy && onClose()}>
      <div className="modal pop edit" role="dialog" aria-modal="true" aria-label={`${noun} 수정`} onClick={(e) => e.stopPropagation()}>
        <h2>{noun} 수정</h2>
        <p>{record.equipment_name} {sensorLabel(record.sensor).name} · 센서 점검 지시, {record.author_name} 작성</p>
        <label className="field"><span>정비 날짜</span><input type="date" value={date} onChange={(e) => setDate(e.target.value)} /></label>
        <label className="field"><span>부품</span><input type="text" maxLength={100} value={part} onChange={(e) => setPart(e.target.value)} /></label>
        <label className="field"><span>조치 내용</span><input type="text" maxLength={2000} value={action} onChange={(e) => setAction(e.target.value)} /></label>
        {error && <p className="err" role="alert">저장하지 못했습니다. {error}</p>}
        <div className="pop-btns">
          <Button variant="outline" disabled={busy} onClick={onClose}>취소</Button>
          <Button disabled={busy || !valid} onClick={save}>{busy ? '저장 중…' : '수정 저장'}</Button>
        </div>
      </div>
    </div>
  )
}

// 정비 이력 삭제 확인(Figma 31).
export function DeleteModal({ record, noun, onClose, onDelete }: Common & { onDelete: () => Promise<void> }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  useEsc(busy, onClose)

  async function remove() {
    setBusy(true)
    setError('')
    try {
      await onDelete()
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <div className="modal-dim" onClick={() => !busy && onClose()}>
      <div className="modal ask" role="alertdialog" aria-modal="true" aria-label={`${noun} 삭제 확인`} onClick={(e) => e.stopPropagation()}>
        <h2>{noun}을 삭제할까요?</h2>
        <p><b>{record.maintenance_date} {sensorLabel(record.sensor).name}</b> {record.part_name}: {record.action_description}</p>
        <p className="small">삭제한 {noun}은 되돌릴 수 없고, 현장 사용자 화면에서도 사라집니다.</p>
        {error && <p className="err" role="alert">삭제하지 못했습니다. {error}</p>}
        <div className="pop-btns">
          <Button variant="outline" disabled={busy} onClick={onClose}>취소</Button>
          <Button className="danger" disabled={busy} onClick={remove}>{busy ? '삭제 중…' : '삭제'}</Button>
        </div>
      </div>
    </div>
  )
}
