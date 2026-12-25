import { describe, expect, it } from 'vitest'
import { screenshotAlt, scrollRoom, visibleScreenshots } from './screenshots'

const shot = (id: number) => ({ thumbnailUrl: `https://a/${id}.jpg`, fullUrl: `https://a/${id}-full.jpg` })

describe('visibleScreenshots', () => {
  it('받지 못한 그림만 빼고 순서를 지킨다', () => {
    expect(visibleScreenshots([shot(1), shot(2), shot(3)], new Set([shot(2).thumbnailUrl]))).toEqual([shot(1), shot(3)])
  })

  it('0장이거나 필드가 없는 예전 응답이면 빈 배열', () => {
    expect(visibleScreenshots([], new Set())).toEqual([])
    expect(visibleScreenshots(undefined, new Set())).toEqual([])
  })
})

describe('screenshotAlt', () => {
  it('몇 번째인지 1부터 센다', () => {
    expect(screenshotAlt('ELDEN RING', 0, 5)).toBe('ELDEN RING 스크린샷 1/5')
  })
})

describe('scrollRoom', () => {
  it('처음에는 뒤쪽만, 끝에서는 앞쪽만, 중간에서는 양쪽에 더 있다', () => {
    expect(scrollRoom({ scrollLeft: 0, clientWidth: 300, scrollWidth: 600 })).toEqual({ before: false, after: true })
    expect(scrollRoom({ scrollLeft: 150, clientWidth: 300, scrollWidth: 600 })).toEqual({ before: true, after: true })
    expect(scrollRoom({ scrollLeft: 299.5, clientWidth: 300, scrollWidth: 600 })).toEqual({ before: true, after: false })
  })

  it('모두 보이면 양쪽 다 없다', () => {
    expect(scrollRoom({ scrollLeft: 0, clientWidth: 300, scrollWidth: 300 })).toEqual({ before: false, after: false })
  })
})
