import type { Plugin } from 'vite'

const INVALID_API_URL = 'VITE_API_BASE_URL 이 비었거나 https 주소가 아님'

/** Cloudflare Web Analytics 비컨. 스크립트를 받는 주소와 측정값을 보내는 주소가 다르다 */
const BEACON_SCRIPT_ORIGIN = 'https://static.cloudflareinsights.com'
const BEACON_REPORT_ORIGIN = 'https://cloudflareinsights.com'

/**
 * API 주소에서 출처(https://호스트[:포트])만 꺼낸다. 잘못된 값이면 오류이고, 메시지에 값은 넣지 않는다.
 * URL 해석은 너그러워서 두 가지를 따로 막는다.
 * - 호스트의 `*` 나 `;`: CSP 가 넓어지거나 깨진다.
 * - `https:` 뒤 슬래시 누락, 사용자 정보, 공백, `?`, `#`: 화면은 이 값 뒤에 경로를 그대로 이어 붙이므로 API 호출이 실패한다.
 */
function apiOrigin(apiBaseUrl: string): string {
  const url = URL.parse(apiBaseUrl)
  if (
    url === null ||
    !/^https:\/\//i.test(apiBaseUrl) ||
    url.username !== '' ||
    url.password !== '' ||
    !/^[a-z0-9.-]+$/.test(url.hostname) ||
    /[\s?#]/.test(apiBaseUrl)
  ) {
    throw new Error(INVALID_API_URL)
  }
  return url.origin
}

/** Cloudflare Pages 가 읽는 _headers 내용. API 주소가 비면 같은 출처의 /api 만 부를 수 있다 */
export function buildHeaders(apiBaseUrl: string | undefined): string {
  const connectSrc = ["'self'", ...(apiBaseUrl ? [apiOrigin(apiBaseUrl)] : []), BEACON_REPORT_ORIGIN]
  const csp = [
    "default-src 'self'",
    `script-src 'self' ${BEACON_SCRIPT_ORIGIN}`,
    "style-src 'self'",
    "img-src 'self' data: https://*.steamstatic.com",
    "font-src 'self'",
    `connect-src ${connectSrc.join(' ')}`,
    "object-src 'none'",
    "base-uri 'self'",
    "form-action 'none'",
    "frame-ancestors 'none'",
  ].join('; ')

  return `# 이 파일은 빌드할 때 만든다. API 출처는 VITE_API_BASE_URL 에서 읽는다.
/*
  X-Content-Type-Options: nosniff
  X-Frame-Options: DENY
  Referrer-Policy: strict-origin-when-cross-origin
  Content-Security-Policy: ${csp}
`
}

/**
 * 빌드할 때 dist/_headers 를 만든다. 값이 잘못됐으면 빌드를 시작하자마자 멈춘다.
 *
 * @param required 배포용 빌드면 true. API 주소가 비어 있을 때 경고로 넘기지 않고 실패시킨다
 */
export function pagesHeaders(apiBaseUrl: string | undefined, required: boolean): Plugin {
  let headers = ''
  return {
    name: 'pages-headers',
    apply: 'build',
    buildStart() {
      if (!apiBaseUrl) {
        if (required) throw new Error(INVALID_API_URL)
        this.warn('VITE_API_BASE_URL 이 비어 있어 같은 출처의 /api 만 허용한다')
      }
      headers = buildHeaders(apiBaseUrl)
    },
    generateBundle() {
      this.emitFile({ type: 'asset', fileName: '_headers', source: headers })
    },
  }
}
