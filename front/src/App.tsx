import { Route, Routes } from 'react-router'
import Landing from './landing/Landing'
import Login from './login/Login'
import Dashboard from './dashboard/Dashboard'
import RequireAuth from './components/RequireAuth'

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Landing />} />
      <Route path="/login" element={<Login />} />
      <Route element={<RequireAuth />}>
        <Route path="/dashboard" element={<Dashboard />} />
      </Route>
    </Routes>
  )
}
