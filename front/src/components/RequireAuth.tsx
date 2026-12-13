import { useEffect, useState } from 'react'
import { Navigate, Outlet, useOutletContext } from 'react-router'
import { me, type AuthUser } from '../api/auth'

/** 로그인한 사람만 하위 라우트를 보여 준다. 아니면 /login으로 보낸다. */
export default function RequireAuth() {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    me().then(setUser, () => setFailed(true))
  }, [])

  if (failed) return <Navigate to="/login" replace />
  if (!user) return null // 확인 중
  return <Outlet context={user} />
}

export const useAuthUser = () => useOutletContext<AuthUser>()
