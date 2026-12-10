import { Link } from 'react-router'
import logo from '../landing/assets/logo.svg'
import Button from './Button'
import './components.css'

type Props = {
  date: string // 예: 2026년 11월 26일 목요일
  record: string // 예: 11/25 운행 기록
  role: string // 예: 현장 사용자, 관리자
  initial: string // 아바타 글자
  onLogout: () => void
}

export default function AppHeader({ date, record, role, initial, onLogout }: Props) {
  return (
    <header className="ui-header">
      <Link to="/dashboard" className="brand" aria-label="대시보드로 이동">
        <img src={logo} width={26} height={26} alt="" />
        설비 아침 리포트
      </Link>
      <div className="tabs">
        <div>
          <span>{date}</span>
          <b>{record}</b>
        </div>
      </div>
      <div className="user">
        <span className="role">{role}</span>
        <span className="avatar">{initial}</span>
        <Button variant="light" onClick={onLogout}>로그아웃</Button>
      </div>
    </header>
  )
}
