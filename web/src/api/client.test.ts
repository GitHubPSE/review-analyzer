import { describe, expect, it } from 'vitest'
import { ApiError, createApiClient } from './client'

function fakeFetch(status: number, body: unknown, calls: string[] = []): typeof fetch {
  return async (input) => {
    calls.push(String(input))
    return new Response(typeof body === 'string' ? body : JSON.stringify(body), {
      status,
      headers: { 'Content-Type': 'application/json;charset=UTF-8' },
    })
  }
}

async function catchError(promise: Promise<unknown>): Promise<ApiError> {
  try {
    await promise
  } catch (error) {
    if (error instanceof ApiError) return error
    throw error
  }
  throw new Error('ApiError가 발생하지 않았다')
}

describe('createApiClient', () => {
  it('성공 응답에서 data만 돌려준다', async () => {
    const client = createApiClient(fakeFetch(200, { success: true, data: [{ id: 1 }] }))

    await expect(client.get('/api/games')).resolves.toEqual([{ id: 1 }])
  })

  it('baseUrl과 쿼리 파라미터를 붙이고, 값이 없는 파라미터는 뺀다', async () => {
    const calls: string[] = []
    const client = createApiClient(fakeFetch(200, { success: true, data: null }, calls), 'https://api.example.com/')

    await client.get('/api/games/1/reviews', { language: undefined, sort: 'recent', page: 0 })

    expect(calls).toEqual(['https://api.example.com/api/games/1/reviews?sort=recent&page=0'])
  })

  it('에러 응답({code, message})을 ApiError로 바꾼다', async () => {
    const client = createApiClient(fakeFetch(404, { code: 'GAME_NOT_FOUND', message: '게임을 찾을 수 없습니다.' }))

    const error = await catchError(client.get('/api/games/99'))

    expect(error.status).toBe(404)
    expect(error.code).toBe('GAME_NOT_FOUND')
    expect(error.message).toBe('게임을 찾을 수 없습니다.')
    expect(error.isNotFound).toBe(true)
    expect(error.isClientError).toBe(true)
  })

  it('에러 본문이 JSON이 아니어도 상태 코드로 ApiError를 만든다', async () => {
    const client = createApiClient(fakeFetch(502, '<html>Bad Gateway</html>'))

    const error = await catchError(client.get('/api/games'))

    expect(error.status).toBe(502)
    expect(error.code).toBe('UNKNOWN')
    expect(error.isClientError).toBe(false)
  })

  it('200이라도 success가 없으면 형식 오류로 본다', async () => {
    const client = createApiClient(fakeFetch(200, { data: [] }))

    expect((await catchError(client.get('/api/games'))).code).toBe('INVALID_RESPONSE')
  })

  it('서버에 닿지 못하면 status 0의 NETWORK_ERROR', async () => {
    const client = createApiClient(async () => {
      throw new TypeError('Failed to fetch')
    })

    const error = await catchError(client.get('/api/games'))

    expect(error.status).toBe(0)
    expect(error.code).toBe('NETWORK_ERROR')
  })
})
