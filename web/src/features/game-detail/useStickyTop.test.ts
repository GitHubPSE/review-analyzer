import { describe, expect, it } from 'vitest'
import { stickyTop } from './useStickyTop'

describe('stickyTop', () => {
  it('화면 안에 들어가면 위에서 gapTop 만큼 띄운다', () => {
    expect(stickyTop(900, 600, 64, 16)).toBe(64)
  })

  it('화면보다 길면 아래 끝이 화면 아래에서 gapBottom 만큼 떨어지게 음수로 올린다', () => {
    expect(stickyTop(700, 1000, 64, 16)).toBe(-316)
  })

  it('화면보다 짧아도 위아래 여백까지 더해 넘치면 아래 끝을 맞춘다', () => {
    expect(stickyTop(700, 640, 64, 16)).toBe(44)
  })

  it('딱 맞는 경계에서는 gapTop 을 넘지 않는다', () => {
    expect(stickyTop(680, 600, 64, 16)).toBe(64)
    expect(stickyTop(679, 600, 64, 16)).toBe(63)
  })
})
