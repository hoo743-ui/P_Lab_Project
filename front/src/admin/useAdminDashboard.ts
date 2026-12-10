import { useEffect, useState } from 'react'
import { getAdminDashboard, type AdminDashboard } from '../api/dashboard'

export function useAdminDashboard() {
  const [data, setData] = useState<AdminDashboard | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    getAdminDashboard().then(setData, (e: Error) => setError(e.message))
  }, [])

  return { data, error }
}
