import { describe, expect, it } from 'vitest'
import { listGenres, visibleGenres } from './genres'

describe('listGenres', () => {
  it('"무료 플레이"를 뺀 다음 장르를 최대 2개 보여 준다', () => {
    expect(listGenres(['액션', '무료 플레이', 'RPG', '인디'])).toEqual(['액션', 'RPG'])
    expect(listGenres(['무료 플레이', '액션'])).toEqual(['액션'])
    expect(listGenres(['무료 플레이'])).toEqual([])
  })

  it('다른 장르는 순서대로 앞에서 2개', () => {
    expect(listGenres(['액션', '어드벤처', '인디'])).toEqual(['액션', '어드벤처'])
  })

  it('장르가 없는 예전 API 응답이면 빈 배열', () => {
    expect(listGenres(undefined)).toEqual([])
    expect(listGenres(null)).toEqual([])
  })
})

describe('visibleGenres', () => {
  it('무료 플레이만 빼고 3개 이상도 모두 보여 준다', () => {
    expect(visibleGenres(['액션', '무료 플레이', 'RPG', '인디', '전략'])).toEqual(['액션', 'RPG', '인디', '전략'])
  })

  it('필드가 없는 예전 응답이면 빈 배열', () => {
    expect(visibleGenres(undefined)).toEqual([])
  })
})
