import { useEffect } from 'react'
import { Route, Routes, useNavigate } from 'react-router'
import { setUnauthorizedHandler } from './api/client'
import Landing from './landing/Landing'
import Login from './login/Login'
import Dashboard from './dashboard/Dashboard'
import AdminHome from './admin/AdminHome'
import EquipmentReview from './admin/EquipmentReview'
import AdminEquipmentResult from './admin/AdminEquipmentResult'
import Analyze from './analyze/Analyze'
import Maintenance from './maintenance/Maintenance'
import InspectionCheck from './maintenance/InspectionCheck'
import Report from './report/Report'
import EquipmentResult from './report/EquipmentResult'
import SensorJudge from './report/SensorJudge'
import EquipmentDone from './report/EquipmentDone'
import RequireAuth, { useAuthUser } from './components/RequireAuth'

// 같은 /dashboard 주소에서 역할에 따라 관리자 홈 또는 현장 사용자 홈을 보여 준다.
function Home() {
  return useAuthUser().role === 'ADMIN' ? <AdminHome /> : <Dashboard />
}

export default function App() {
  const navigate = useNavigate()
  // 세션이 만료돼 401이 오면 로그인 화면으로 보낸다. 로그인 화면에서 난 401(비밀번호 오류 등)은 그대로 둔다.
  useEffect(() => {
    setUnauthorizedHandler(() => {
      if (location.pathname !== '/login') navigate('/login', { replace: true })
    })
  }, [navigate])

  return (
    <Routes>
      <Route path="/" element={<Landing />} />
      <Route path="/login" element={<Login />} />
      <Route element={<RequireAuth />}>
        <Route path="/dashboard" element={<Home />} />
        <Route path="/analyze" element={<Analyze />} />
        <Route path="/report/:analysisId" element={<Report />} />
        <Route path="/report/:analysisId/equipment/:equipmentId" element={<EquipmentResult />} />
        <Route path="/report/:analysisId/equipment/:equipmentId/sensor/:index" element={<SensorJudge />} />
        <Route path="/report/:analysisId/equipment/:equipmentId/done" element={<EquipmentDone />} />
        <Route path="/admin/review/:analysisId" element={<EquipmentReview />} />
        <Route path="/admin/review/:analysisId/equipment/:equipmentId" element={<AdminEquipmentResult />} />
        <Route path="/maintenance" element={<Maintenance />} />
        <Route path="/maintenance/inspection/:requestId" element={<InspectionCheck />} />
      </Route>
    </Routes>
  )
}
