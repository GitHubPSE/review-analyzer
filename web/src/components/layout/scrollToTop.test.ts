import { describe, expect, it } from 'vitest'
import { isPastFirstScreen } from './scrollToTop'

describe('isPastFirstScreen', () => {
  it('한 화면 높이보다 더 내려가야 true', () => {
    expect(isPastFirstScreen(0, 800)).toBe(false)
    expect(isPastFirstScreen(800, 800)).toBe(false)
    expect(isPastFirstScreen(801, 800)).toBe(true)
  })

  it('화면 높이가 바뀌면 같은 위치도 기준이 달라진다', () => {
    expect(isPastFirstScreen(900, 800)).toBe(true)
    expect(isPastFirstScreen(900, 1000)).toBe(false)
  })
})
