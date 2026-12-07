import { useEffect, useState } from 'react'
import Landing from './landing/Landing'
import Login from './login/Login'
import Dashboard from './dashboard/Dashboard'

// 라우터 없이 해시로 화면을 바꾼다. Landing의 "#login" 링크가 그대로 로그인 화면으로 이어진다.
// shortcut: 화면이 늘어나면 react-router 도입
export default function App() {
  const [hash, setHash] = useState(location.hash)
  useEffect(() => {
    const on = () => setHash(location.hash)
    addEventListener('hashchange', on)
    return () => removeEventListener('hashchange', on)
  }, [])
  if (hash === '#login') return <Login />
  if (hash === '#dashboard') return <Dashboard />
  return <Landing />
}
