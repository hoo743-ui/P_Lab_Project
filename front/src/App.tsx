import { useEffect, useState } from 'react'
import { api, ApiError } from './api/client'

type Deps = { db: string; redis: string; ai: string; status: string }

// 배포 구조(Nginx → Spring Boot → DB·Redis·AI)가 이어졌는지 확인하는 임시 화면. 실제 화면으로 교체한다.
export default function App() {
  const [deps, setDeps] = useState<Deps | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    api
      .get<Deps>('/health/deps')
      .then(setDeps)
      .catch((e: unknown) => setError(e instanceof ApiError ? `${e.code}: ${e.message}` : '연결 실패'))
  }, [])

  return (
    <main style={{ fontFamily: 'sans-serif', padding: 24 }}>
      <h1>P-Lab</h1>
      {error && <p>연결 실패 — {error}</p>}
      {!deps && !error && <p>확인 중...</p>}
      {deps && (
        <ul>
          <li>전체: {deps.status}</li>
          <li>DB: {deps.db}</li>
          <li>Redis: {deps.redis}</li>
          <li>AI: {deps.ai}</li>
        </ul>
      )}
    </main>
  )
}
