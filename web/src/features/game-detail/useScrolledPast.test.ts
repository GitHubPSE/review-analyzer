import { describe, expect, it } from 'vitest'
import { isScrolledPast } from './useScrolledPast'

const entry = (isIntersecting: boolean, bottom: number) => ({ isIntersecting, boundingClientRect: { bottom } })

describe('isScrolledPast', () => {
  it('화면 위로 완전히 지나갔을 때만 true', () => {
    expect(isScrolledPast(entry(false, 0))).toBe(true)
    expect(isScrolledPast(entry(false, -300))).toBe(true)
  })

  it('조금이라도 보이면 false', () => {
    expect(isScrolledPast(entry(true, 5))).toBe(false)
  })

  it('화면 아래에 있어서 안 보이는 것은 지나간 것이 아니다', () => {
    expect(isScrolledPast(entry(false, 900))).toBe(false)
  })
})
