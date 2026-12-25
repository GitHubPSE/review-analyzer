import { describe, expect, it } from 'vitest'
import { shouldRise } from './useRiseOnChange'

describe('shouldRise', () => {
  it('처음 보여 줄 때는 움직이지 않는다', () => {
    expect(shouldRise(null, 'recent')).toBe(false)
  })

  it('조건이 바뀌면 움직이고, 같으면(다음 페이지, 다시 받기) 움직이지 않는다', () => {
    expect(shouldRise('recent', 'helpful')).toBe(true)
    expect(shouldRise('recent', 'recent')).toBe(false)
  })
})
