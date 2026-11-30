import { useEffect, useState } from 'react'

type Health = { data: { status: string } }

// 배포 구조(Nginx → Spring Boot)가 이어졌는지 확인하는 임시 화면. 실제 화면으로 교체한다.
export default function App() {
  const [status, setStatus] = useState('확인 중...')

  useEffect(() => {
    fetch('/api/health')
      .then((res) => {
        if (!res.ok) throw new Error(String(res.status))
        return res.json() as Promise<Health>
      })
      .then((body) => setStatus(body.data.status))
      .catch(() => setStatus('연결 실패'))
  }, [])

  return (
    <main style={{ fontFamily: 'sans-serif', padding: 24 }}>
      <h1>P-Lab</h1>
      <p>백엔드 상태: {status}</p>
    </main>
  )
}
