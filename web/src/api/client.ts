import type { ApiErrorBody } from './types'

/**
 * API 호출 실패. status 0은 네트워크 오류(서버에 닿지 못함)다.
 * code는 백엔드 ErrorCode 이름(예: GAME_NOT_FOUND)이다.
 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }

  get isNotFound(): boolean {
    return this.status === 404
  }

  /** 다시 시도해도 결과가 같은 요청 오류(4xx) */
  get isClientError(): boolean {
    return this.status >= 400 && this.status < 500
  }
}

export type QueryParams = Record<string, string | number | undefined>

export interface ApiClient {
  get<T>(path: string, params?: QueryParams, signal?: AbortSignal): Promise<T>
}

/**
 * fetch를 감싼 API 클라이언트. 성공 응답 {success, data}에서 data만 돌려주고,
 * 실패는 ApiError로 던진다. fetch를 주입받아 테스트에서 실제 서버 없이 확인한다.
 *
 * @param baseUrl 비어 있으면 같은 출처의 상대 경로(/api/...)로 요청한다
 */
export function createApiClient(fetchFn: typeof fetch, baseUrl = ''): ApiClient {
  return {
    async get<T>(path: string, params?: QueryParams, signal?: AbortSignal): Promise<T> {
      const url = baseUrl.replace(/\/$/, '') + path + toQueryString(params)

      let response: Response
      try {
        response = await fetchFn(url, { headers: { Accept: 'application/json' }, signal })
      } catch (error) {
        if (error instanceof DOMException && error.name === 'AbortError') {
          throw error
        }
        throw new ApiError(0, 'NETWORK_ERROR', '서버에 연결할 수 없습니다.')
      }

      const body: unknown = await response.json().catch(() => null)

      if (!response.ok) {
        if (isErrorBody(body)) {
          throw new ApiError(response.status, body.code, body.message)
        }
        throw new ApiError(response.status, 'UNKNOWN', `요청에 실패했습니다. (HTTP ${response.status})`)
      }

      if (!isSuccessBody(body)) {
        throw new ApiError(response.status, 'INVALID_RESPONSE', '서버 응답 형식이 올바르지 않습니다.')
      }
      return body.data as T
    },
  }
}

function toQueryString(params?: QueryParams): string {
  if (!params) return ''
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== '') search.set(key, String(value))
  }
  const query = search.toString()
  return query ? `?${query}` : ''
}

function isErrorBody(body: unknown): body is ApiErrorBody {
  return (
    typeof body === 'object' &&
    body !== null &&
    typeof (body as ApiErrorBody).code === 'string' &&
    typeof (body as ApiErrorBody).message === 'string'
  )
}

function isSuccessBody(body: unknown): body is { success: true; data: unknown } {
  return typeof body === 'object' && body !== null && (body as { success?: unknown }).success === true && 'data' in body
}

/** 앱에서 쓰는 기본 클라이언트. 운영 API 주소는 빌드 시 VITE_API_BASE_URL로 넣는다 */
export const api = createApiClient((input, init) => fetch(input, init), import.meta.env.VITE_API_BASE_URL ?? '')
