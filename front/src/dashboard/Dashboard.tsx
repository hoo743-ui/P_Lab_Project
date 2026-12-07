import AppHeader from '../components/AppHeader'
import PageTitle from '../components/PageTitle'

// 로그인 후 이동 확인용 임시 화면. 실제 대시보드(Figma)는 다음 작업에서 채운다.
export default function Dashboard() {
  const role = sessionStorage.getItem('role') ?? '현장 사용자'
  return (
    <div style={{ minHeight: '100vh', background: 'var(--page)' }}>
      <AppHeader date="" record="" role={role} initial={role[0]} onLogout={() => (location.hash = '#login')} />
      <div style={{ maxWidth: 1180, margin: '0 auto', padding: '24px 20px' }}>
        <PageTitle title="대시보드" description="로그인 후 이동 확인용 임시 화면입니다." />
      </div>
    </div>
  )
}
