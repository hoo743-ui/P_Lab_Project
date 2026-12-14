import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { todayIso } from '../api/dashboard'
import { checkInspectionItem, getInspection, type InspectionDetail } from '../api/inspections'
import { useAuthUser } from '../components/RequireAuth'
import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'
import Button from '../components/Button'
import Card from '../components/Card'
import { dates } from '../dashboard/Dashboard'
import { sensorLabel } from '../report/data'
import { when } from './format'
import './maintenance.css'

// 센서 점검 지시 확인(Figma 22). 현장에서 센서를 확인하고 체크하면 그 센서부터 정비 기록을 쓸 수 있다.
export default function InspectionCheck() {
  const { requestId } = useParams()
  const navigate = useNavigate()
  const user = useAuthUser()
  const { date, record } = dates(todayIso())
  const [detail, setDetail] = useState<InspectionDetail | null>(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState<number | null>(null)

  const load = useCallback(() => getInspection(Number(requestId)).then(setDetail).catch((e: Error) => setError(e.message)), [requestId])
  useEffect(() => { void load() }, [load])

  async function check(itemId: number) {
    setBusy(itemId)
    setError('')
    try {
      await checkInspectionItem(Number(requestId), itemId, true)
      await load()
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setBusy(null)
    }
  }

  const items = detail?.items ?? []
  const perEquipment = [...items.reduce((m, i) => m.set(i.equipment_name, (m.get(i.equipment_name) ?? 0) + 1), new Map<string, number>())]
  const checked = items.filter((i) => i.checked).length

  return (
    <div className="home maintenance">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>
        <Button variant="light" className="back" onClick={() => navigate('/dashboard')}>오늘의 아침 리포트로</Button>
        <PageTitle title="센서 점검 지시" description="관리자가 지시한 센서를 현장에서 확인하고 체크하세요. 체크한 센서부터 정비 기록을 쓸 수 있습니다." />
        {error && <p className="m-err" role="alert">{error}</p>}
        {!detail && !error && <Card className="empty">불러오는 중…</Card>}
        {detail && (
          <>
            <Card className="check-card">
              <div className="check-head">
                <h2>점검할 센서 {items.length}개{perEquipment.length > 0 && ` · ${perEquipment.map(([n, c]) => `${n} ${c}개`).join(', ')}`}</h2>
                <span>{detail.requested_by.name}, {when(detail.created_at)} 지시</span>
              </div>
              {detail.memo && <p className="check-memo">{detail.memo}</p>}
              <ul className="check-list">
                {items.map((i) => (
                  <li key={i.item_id}>
                    <label>
                      <input type="checkbox" checked={i.checked} disabled={i.checked || busy === i.item_id} onChange={() => void check(i.item_id)} />
                      <span className="eq">{i.equipment_name}</span>
                      <b>{sensorLabel(i.sensor).name}</b> <small>{i.sensor}</small>
                    </label>
                  </li>
                ))}
              </ul>
            </Card>
            <div className="check-bar">
              <span>현장 확인 {checked} / {items.length}개. 체크한 센서는 정비 기록을 쓸 수 있습니다.</span>
              <Button onClick={() => navigate('/maintenance')}>정비 기록 쓰러 가기</Button>
            </div>
          </>
        )}
      </main>
    </div>
  )
}
