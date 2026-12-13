import { useEffect, useState } from 'react'
import { getFieldDashboard, type FieldDashboard } from '../api/dashboard'

export function useFieldDashboard() {
  const [data, setData] = useState<FieldDashboard | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    getFieldDashboard().then(setData, (e: Error) => setError(e.message))
  }, [])

  return { data, error }
}
