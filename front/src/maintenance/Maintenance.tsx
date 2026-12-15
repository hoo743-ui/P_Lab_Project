import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { getAdminDashboard, todayIso } from '../api/dashboard'
import { confirmMaintenanceRecord, createMaintenanceRecord, deleteMaintenanceRecord, updateMaintenanceRecord, type MaintenanceRecord } from '../api/maintenance'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { dates } from '../dashboard/Dashboard'
import { sensorLabel } from '../report/data'
import { when } from './format'
import { DeleteModal, EditModal } from './RecordModals'
import { stateOf, useMaintenance, type Row, type RowState } from './useMaintenance'
import './maintenance.css'

const STATE_LABEL: Record<RowState, string> = { review: '확인 중', wait: '작성 대기', before: '현장 확인 전' }
const noun = (r: MaintenanceRecord) => (r.status === 'CONFIRMED' ? '정비 이력' : '정비 기록')

// 정비 기록 관리 화면. 현장 사용자는 요청받은 센서의 정비 내용을 쓰고, 관리자는 확인해서 수정·삭제·확정한다(Figma 23~31).
export default function Maintenance() {
  const navigate = useNavigate()
  const user = useAuthUser()
  const { date, record } = dates(todayIso())
  const admin = user.role === 'ADMIN'
  const { data, error, reload } = useMaintenance()
  const [analysisId, setAnalysisId] = useState<number | null>(null)
  const [writing, setWriting] = useState<number | null>(null) // 작성 폼이 열린 점검 항목
  const [editing, setEditing] = useState<MaintenanceRecord | null>(null)
  const [deleting, setDeleting] = useState<MaintenanceRecord | null>(null)
  const [toast, setToast] = useState('')
  const [fresh, setFresh] = useState<number | null>(null) // 방금 확정해 이력으로 내려간 기록
  const [actionError, setActionError] = useState('')

  useEffect(() => {
    if (admin) getAdminDashboard().then((d) => setAnalysisId(d.analysis?.analysis_id ?? null)).catch(() => setAnalysisId(null))
  }, [admin])
  useEffect(() => {
    if (!toast) return
    const t = setTimeout(() => setToast(''), 3000)
    return () => clearTimeout(t)
  }, [toast])

  const rows = data?.rows ?? []
  const history = data?.history ?? []
  const groups = [...rows.reduce((g, r) => g.set(r.item.equipment_name, [...(g.get(r.item.equipment_name) ?? []), r]), new Map<string, Row[]>())] // rows는 이미 호기순이라 Map 삽입 순서가 곧 1→2→3호기
  const done = async (message: string) => { setToast(message); setActionError(''); await reload() }

  async function confirm(r: MaintenanceRecord) {
    setActionError('')
    try {
      await confirmMaintenanceRecord(r)
      setFresh(r.record_id)
      await done(`${sensorLabel(r.sensor).name} 정비 기록을 확정했습니다. 정비 이력으로 옮겨졌습니다.`)
    } catch (e) {
      setActionError(`확정하지 못했습니다. ${(e as Error).message}`)
    }
  }

  return (
    <div className="home maintenance">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      {toast && <div className="toast" role="status">{toast}</div>}
      <main>
        <div className="m-top">
          <div>
            <Button variant="light" className="back" onClick={() => navigate('/dashboard')}>{admin ? '관리자 현황으로' : '오늘의 아침 리포트로'}</Button>
            <PageTitle title="정비 기록 관리" description={admin ? '현장 사용자가 쓴 정비 기록을 확인하고 확정하세요. 확정한 기록은 정비 이력으로 내려갑니다.' : '관리자가 요청한 정비 내용을 쓰고, 확정된 이력을 봅니다.'} />
          </div>
          {admin && <Button disabled={analysisId == null} onClick={() => navigate(`/admin/review/${analysisId}`)}>센서 점검 지시</Button>}
        </div>
        {(error || actionError) && <p className="m-err" role="alert">{error || actionError}</p>}

        <section className="sec">
          <h2>{admin ? '정비 요청 현황' : '관리자 정비 요청'} <span>진행 중 {rows.length}건</span></h2>
          <div className="scroll requests">
            {!data && !error && <Card className="empty">불러오는 중…</Card>}
            {data && rows.length === 0 && <Card className="empty">정비 요청 현황이 없습니다</Card>}
            {groups.map(([name, list]) => (
              <div key={name} className="group">
                <h3 className="group-title">{name} <span>{list.length}건</span></h3>
                {list.map((r) => (
                  <RequestCard key={r.item.item_id} row={r} admin={admin} writing={writing === r.item.item_id}
                    onWrite={() => setWriting(r.item.item_id)} onCancel={() => setWriting(null)}
                    onCheck={() => navigate(`/maintenance/inspection/${r.request.request_id}`)}
                    onSubmit={async (v) => { await createMaintenanceRecord(r.item.item_id, v.date, v.part, v.action); setWriting(null); await done('정비 기록을 제출했습니다. 관리자가 확인하면 정비 이력으로 내려갑니다.') }}
                    onEdit={setEditing} onDelete={setDeleting} onConfirm={confirm} />
                ))}
              </div>
            ))}
          </div>
        </section>

        <section className="sec">
          <h2>정비 이력 <span>설비 3대, 관리자가 확정한 기록 {history.length}건</span></h2>
          {!admin && <p className="note">정비 이력은 관리자만 수정하거나 삭제할 수 있습니다.</p>}
          {history.length === 0 ? (
            <Card className="empty">정비 이력이 없습니다</Card>
          ) : (
            <Card className="table-card">
              <table>
                <thead>
                  <tr><th>정비 날짜</th><th>설비 · 센서</th><th>부품</th><th>조치 내용</th><th>작성자</th>{admin && <th />}</tr>
                </thead>
                <tbody>
                  {history.map((h) => (
                    <tr key={h.record_id} className={h.record_id === fresh ? 'fresh' : undefined}>
                      <td>{h.maintenance_date}</td>
                      <td><b>{h.equipment_name} · {h.sensor}</b><span>{sensorLabel(h.sensor).name}</span></td>
                      <td>{h.part_name}</td>
                      <td>{h.action_description}</td>
                      <td>{h.author_name}</td>
                      {admin && (
                        <td className="acts">
                          <Button variant="outline" onClick={() => setEditing(h)}>수정</Button>
                          <Button variant="outline" className="danger-text" onClick={() => setDeleting(h)}>삭제</Button>
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </Card>
          )}
        </section>
      </main>

      {editing && (
        <EditModal record={editing} noun={noun(editing)} onClose={() => setEditing(null)}
          onSave={async (v) => { await updateMaintenanceRecord(editing, v); setEditing(null); await done(`${noun(editing)}을 수정했습니다.`) }} />
      )}
      {deleting && (
        <DeleteModal record={deleting} noun={noun(deleting)} onClose={() => setDeleting(null)}
          onDelete={async () => { await deleteMaintenanceRecord(deleting); setDeleting(null); await done(`${noun(deleting)}을 삭제했습니다.`) }} />
      )}
    </div>
  )
}

type CardProps = {
  row: Row; admin: boolean; writing: boolean
  onWrite: () => void; onCancel: () => void; onCheck: () => void
  onSubmit: (v: { date: string; part: string; action: string }) => Promise<void>
  onEdit: (r: MaintenanceRecord) => void; onDelete: (r: MaintenanceRecord) => void; onConfirm: (r: MaintenanceRecord) => void
}

function RequestCard({ row, admin, writing, onWrite, onCancel, onCheck, onSubmit, onEdit, onDelete, onConfirm }: CardProps) {
  const { item, request, record } = row
  const state = stateOf(row)
  const label = sensorLabel(item.sensor)
  const asked = `${row.dataDate ? `${row.dataDate.slice(5).replace('-', '/')} 운행 · ` : ''}${item.equipment_name} · ${request.requested_by.name}, ${when(request.created_at)} 지시.${request.memo ? ` ${request.memo}` : ''}`

  return (
    <Card className="req">
      <div className="req-head">
        <div className="req-title">
          <span className="eq">{item.equipment_name}</span>
          <h3>{label.name}</h3>
          <small>{item.sensor}</small>
          <span className={`m-chip ${state}`}><i />{STATE_LABEL[state]}</span>
        </div>
        <div className="req-acts">
          {!admin && state === 'before' && (<><Button variant="outline" onClick={onCheck}>점검 지시 확인하기</Button><Button disabled>작성</Button></>)}
          {!admin && state === 'wait' && !writing && <Button onClick={onWrite}>작성</Button>}
          {admin && record && (
            <>
              <Button variant="outline" onClick={() => onEdit(record)}>수정</Button>
              <Button variant="outline" className="danger-text" onClick={() => onDelete(record)}>삭제</Button>
              <Button onClick={() => onConfirm(record)}>확정</Button>
            </>
          )}
        </div>
      </div>
      <p className="req-meta">{asked}</p>

      {record && (
        <dl className="req-dl">
          <div><dt>정비 날짜</dt><dd>{record.maintenance_date}</dd></div>
          <div><dt>부품</dt><dd>{record.part_name}</dd></div>
          <div><dt>조치 내용</dt><dd>{record.action_description}</dd></div>
          <div><dt>작성</dt><dd>{record.author_name} {when(record.created_at)}</dd></div>
        </dl>
      )}
      {!admin && state === 'review' && <p className="req-meta">작성한 내용은 관리자가 확인하고 확정합니다. 수정·삭제는 관리자만 할 수 있습니다.</p>}
      {!admin && state === 'before' && <p className="req-warn">현장 확인 후 쓸 수 있습니다. 점검 지시에서 이 센서를 먼저 체크하세요.</p>}
      {admin && state === 'wait' && <p className="req-meta">현장 사용자가 정비 내용을 쓰고 있습니다.</p>}
      {admin && state === 'before' && <p className="req-meta">현장 사용자가 아직 이 센서를 확인하지 않았습니다.</p>}
      {!admin && state === 'wait' && writing && <WriteForm onSubmit={onSubmit} onCancel={onCancel} />}
    </Card>
  )
}

// 작성 폼(Figma 23). 정비 날짜는 오늘로 채워 둔다.
function WriteForm({ onSubmit, onCancel }: { onSubmit: CardProps['onSubmit']; onCancel: () => void }) {
  const [date, setDate] = useState(todayIso())
  const [part, setPart] = useState('')
  const [action, setAction] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit() {
    setBusy(true)
    setError('')
    try {
      await onSubmit({ date, part: part.trim(), action: action.trim() })
    } catch (e) {
      setError((e as Error).message)
      setBusy(false)
    }
  }

  return (
    <form className="write" onSubmit={(e) => { e.preventDefault(); void submit() }}>
      <label><span>정비 날짜</span><input type="date" value={date} onChange={(e) => setDate(e.target.value)} required /></label>
      <label><span>부품</span><input type="text" maxLength={100} value={part} onChange={(e) => setPart(e.target.value)} placeholder="예: 배관 연결부" required /></label>
      <label><span>조치 내용</span><input type="text" maxLength={2000} value={action} onChange={(e) => setAction(e.target.value)} placeholder="예: 누설 부위 피팅 교체" required /></label>
      <div className="write-btns">
        <Button type="submit" disabled={busy || !date || !part.trim() || !action.trim()}>{busy ? '제출 중…' : '제출'}</Button>
        <Button variant="outline" disabled={busy} onClick={onCancel}>취소</Button>
      </div>
      {error && <p className="m-err" role="alert">제출하지 못했습니다. {error}</p>}
    </form>
  )
}
