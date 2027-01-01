import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { loadEnv } from 'vite'
import { defineConfig } from 'vitest/config'
import { pagesHeaders } from './pages-headers.ts'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  // .env 파일과 셸 환경변수를 함께 읽는다
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  return {
    plugins: [
      react(),
      tailwindcss(),
      // CF_PAGES 는 Cloudflare Pages 빌드에서만 1 이다
      pagesHeaders(env.VITE_API_BASE_URL, process.env.CF_PAGES === '1'),
    ],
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
  }
})
