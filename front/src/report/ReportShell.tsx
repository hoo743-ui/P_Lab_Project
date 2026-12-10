import type { ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { logout, ROLE_LABEL } from '../api/auth'
import { todayIso } from '../api/dashboard'
import AppHeader from '../components/AppHeader'
import { useAuthUser } from '../components/RequireAuth'
import { dates } from '../dashboard/Dashboard'
import './report.css'

/** 리포트 화면 공통 틀: 헤더와 본문 영역. */
export default function ReportShell({ children }: { children?: ReactNode }) {
  const navigate = useNavigate()
  const user = useAuthUser()
  const { date, record } = dates(todayIso())
  return (
    <div className="home report">
      <AppHeader date={date} record={`${record} 운행 기록`} role={ROLE_LABEL[user.role]} initial={user.name.slice(0, 1)} onLogout={() => logout().finally(() => navigate('/login'))} />
      <main>{children}</main>
    </div>
  )
}
