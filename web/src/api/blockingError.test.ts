import { describe, expect, it } from 'vitest'
import { blockingError } from './blockingError'
import { ApiError } from './client'

describe('blockingError', () => {
  const network = new ApiError(0, 'NETWORK_ERROR', '서버에 연결할 수 없습니다.')
  const notFound = new ApiError(404, 'GAME_NOT_FOUND', '게임을 찾을 수 없습니다.')

  it('받은 데이터가 없으면 오류를 보여 준다', () => {
    expect(blockingError({ data: undefined, error: network })).toBe(network)
  })

  it('받은 데이터가 있으면 다시 받기에 실패해도 그대로 둔다', () => {
    expect(blockingError({ data: { id: 1 }, error: network })).toBeNull()
  })

  it('404는 받은 데이터가 있어도 오류로 친다', () => {
    expect(blockingError({ data: { id: 1 }, error: notFound })).toBe(notFound)
  })

  it('오류가 없으면(받는 중, 성공) null이다', () => {
    expect(blockingError({ data: undefined, error: null })).toBeNull()
    expect(blockingError({ data: { id: 1 }, error: null })).toBeNull()
  })
})
