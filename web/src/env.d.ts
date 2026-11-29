interface ImportMetaEnv {
  /** 운영 API 주소(예: https://api.example.com). 비우면 같은 출처의 /api로 요청한다 */
  readonly VITE_API_BASE_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
