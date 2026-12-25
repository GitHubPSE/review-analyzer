import { describe, expect, it } from 'vitest'
import { stickyTop } from './useStickyTop'

describe('stickyTop', () => {
  it('화면 안에 들어가면 위에서 gap 만큼 띄운다', () => {
    expect(stickyTop(900, 600, 16)).toBe(16)
  })

  it('화면보다 길면 아래 끝이 화면 아래에서 gap 만큼 떨어지게 음수로 올린다', () => {
    expect(stickyTop(700, 1000, 16)).toBe(-316)
  })

  it('딱 맞는 경계에서는 gap 을 넘지 않는다', () => {
    expect(stickyTop(632, 600, 16)).toBe(16)
    expect(stickyTop(631, 600, 16)).toBe(15)
  })
})
