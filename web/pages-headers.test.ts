import { describe, expect, it, vi } from 'vitest'
import { buildHeaders, pagesHeaders } from './pages-headers.ts'

/** 배포 화면의 응답 헤더. CSP 가 API 와 비컨만 열고, 잘못된 API 주소는 빌드를 멈추는지 확인한다 */
describe('buildHeaders', () => {
  it('API 주소가 있으면 정해 둔 헤더 네 개를 만든다', () => {
    expect(headerLines(buildHeaders('https://api.example.com'))).toEqual([
      'X-Content-Type-Options: nosniff',
      'X-Frame-Options: DENY',
      'Referrer-Policy: strict-origin-when-cross-origin',
      "Content-Security-Policy: default-src 'self'; script-src 'self' https://static.cloudflareinsights.com; " +
        "style-src 'self'; img-src 'self' data: https://*.steamstatic.com; font-src 'self'; " +
        "connect-src 'self' https://api.example.com https://cloudflareinsights.com; " +
        "object-src 'none'; base-uri 'self'; form-action 'none'; frame-ancestors 'none'",
    ])
  })

  it('API 주소의 경로와 끝 슬래시는 버리고 출처만 넣는다', () => {
    expect(connectSrc('https://api.example.com/some/path/')).toBe(
      "connect-src 'self' https://api.example.com https://cloudflareinsights.com",
    )
    expect(connectSrc('https://api.example.com:8443/')).toContain(' https://api.example.com:8443 ')
  })

  it.each([undefined, ''])('API 주소가 비면(%j) 같은 출처와 비컨만 허용한다', (empty) => {
    expect(connectSrc(empty)).toBe("connect-src 'self' https://cloudflareinsights.com")
  })

  it.each(['https://api.example.com', undefined])('막지 않는 Report-Only 헤더는 넣지 않는다(%j)', (apiBaseUrl) => {
    expect(buildHeaders(apiBaseUrl)).not.toContain('Report-Only')
  })

  it.each([
    'http://api.example.com',
    'api.example.com',
    '/api',
    'https://',
    ' ',
    ' https://api.example.com',
    'https://api.example.com\n',
    'https://*',
    'https://*.example.com',
    'https://a;b.example.com',
    'https://user:password@api.example.com',
    'https:api.example.com',
    'https://api.example.com?x=1',
    'https://api.example.com?',
    'https://api.example.com#top',
  ])('https 주소가 아니거나 CSP 를 넓힐 수 있는 값(%j)은 오류이고 메시지에 값을 넣지 않는다', (bad) => {
    expect(() => buildHeaders(bad)).toThrow(/^VITE_API_BASE_URL 이 비었거나 https 주소가 아님$/)
  })
})

/** 배포용 빌드는 API 주소 없이 나가면 안 되고, 로컬 빌드는 경고만 하고 계속한다 */
describe('pagesHeaders', () => {
  it.each([undefined, ''])('배포용 빌드에서 API 주소가 비면(%j) 빌드를 멈춘다', (empty) => {
    expect(() => startBuild(empty, true)).toThrow('VITE_API_BASE_URL 이 비었거나 https 주소가 아님')
  })

  it('로컬 빌드에서 API 주소가 비면 경고 한 줄만 남긴다', () => {
    expect(startBuild(undefined, false)).toHaveBeenCalledTimes(1)
  })

  it.each([true, false])('API 주소 형식이 틀리면 어디서든 빌드를 멈춘다(배포용=%j)', (required) => {
    expect(() => startBuild('http://api.example.com', required)).toThrow()
  })

  it('API 주소가 맞으면 경고 없이 시작한다', () => {
    expect(startBuild('https://api.example.com', true)).not.toHaveBeenCalled()
  })
})

/** 플러그인의 빌드 시작 단계만 부르고, 경고를 받는 함수를 돌려준다 */
function startBuild(apiBaseUrl: string | undefined, required: boolean) {
  const warn = vi.fn()
  const buildStart = pagesHeaders(apiBaseUrl, required).buildStart as unknown as (this: { warn: typeof warn }) => void
  buildStart.call({ warn })
  return warn
}

function headerLines(headers: string): string[] {
  return headers
    .split('\n')
    .filter((line) => line.startsWith('  '))
    .map((line) => line.trim())
}

function connectSrc(apiBaseUrl: string | undefined): string | undefined {
  return buildHeaders(apiBaseUrl)
    .split('; ')
    .find((directive) => directive.startsWith('connect-src'))
}
