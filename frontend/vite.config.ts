import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  // 저장소 최상위의 .env를 읽는다 (VITE_로 시작하는 값만 화면 코드에 전달됨)
  envDir: '..',
  // 로컬 개발: /api, /ws 요청을 백엔드(8080)로 넘긴다
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
      '/ws': { target: 'ws://localhost:8080', ws: true },
    },
  },
})
