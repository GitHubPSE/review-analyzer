import { describe, expect, it } from 'vitest'
import { gameName, isTopRank, storeRankTitle } from './gameText'

describe('gameName', () => {
  it('이름의 HTML 문자를 풀어서 보여 준다', () => {
    expect(gameName({ name: 'Baldur&#39;s Gate 3', steamAppId: 1 })).toBe("Baldur's Gate 3")
  })

  it('이름이 없으면 앱 번호로 대신한다', () => {
    expect(gameName({ name: null, steamAppId: 730 })).toBe('Steam 앱 730')
  })
})

describe('storeRankTitle', () => {
  it('화면 순위가 상점 순위와 다를 때만 상점 순위를 알려 준다', () => {
    expect(storeRankTitle({ rank: 2, storeRank: 5 })).toBe('Steam 최고 인기 5위')
    expect(storeRankTitle({ rank: 5, storeRank: 5 })).toBeUndefined()
    expect(storeRankTitle({ rank: 1, storeRank: null })).toBeUndefined()
  })
})

describe('isTopRank', () => {
  it('3위까지만 강조한다', () => {
    expect([1, 3, 4, null].map(isTopRank)).toEqual([true, true, false, false])
  })
})
