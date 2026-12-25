import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      '@': path.resolve(import.meta.dirname, './src'),
    },
  },
  server: {
    // 개발 중에는 /api 를 로컬 백엔드로 넘겨 같은 출처로 요청한다(CORS 불필요)
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    environment: 'node',
    // 테스트는 CSS 를 빈 파일로 읽는다. 띠 높이를 비교하는 index.css 만 실제 내용으로 읽는다
    css: { include: [/src\/index\.css/] },
  },
})
