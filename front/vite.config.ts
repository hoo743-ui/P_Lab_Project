import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// 개발 서버(npm run dev)에서 /api 요청을 로컬 Spring Boot(8080)로 넘긴다.
// 배포 환경에서는 nginx.conf 가 같은 역할을 한다.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://127.0.0.1:8080',
    },
  },
})
