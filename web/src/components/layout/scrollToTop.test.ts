import { describe, expect, it } from 'vitest'
import {
  animateScrollToTop,
  easeOutCubic,
  isPastFirstScreen,
  SCROLL_TO_TOP_MS,
  type ScrollWindow,
  scrollPositionAt,
} from './scrollToTop'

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

describe('scrollPositionAt', () => {
  it('페이지 길이와 상관없이 SCROLL_TO_TOP_MS 에 맨 위(0)에 도착한다', () => {
    expect(scrollPositionAt(1_000, SCROLL_TO_TOP_MS)).toBe(0)
    expect(scrollPositionAt(200_000, SCROLL_TO_TOP_MS)).toBe(0)
    expect(scrollPositionAt(200_000, SCROLL_TO_TOP_MS + 30)).toBe(0)
  })

  it('처음에 빠르고 끝에서 느리다', () => {
    const firstQuarter = 10_000 - scrollPositionAt(10_000, SCROLL_TO_TOP_MS / 4)
    const lastQuarter = scrollPositionAt(10_000, (SCROLL_TO_TOP_MS * 3) / 4)
    expect(firstQuarter).toBeGreaterThan(lastQuarter * 10)
    expect(scrollPositionAt(10_000, 0)).toBe(10_000)
  })

  it('easeOutCubic 은 0~1 밖의 값을 자른다', () => {
    expect(easeOutCubic(-1)).toBe(0)
    expect(easeOutCubic(2)).toBe(1)
  })
})

describe('animateScrollToTop', () => {
  /** 프레임을 손으로 돌리는 가짜 창 */
  function fakeWindow(scrollY: number) {
    const frames = new Map<number, FrameRequestCallback>()
    const listeners = new Map<string, EventListener>()
    const positions: number[] = []
    let nextId = 1
    const win = {
      scrollY,
      scrollTo: (options: ScrollToOptions) => positions.push(options.top ?? 0),
      requestAnimationFrame: (callback: FrameRequestCallback) => {
        frames.set(nextId, callback)
        return nextId++
      },
      cancelAnimationFrame: (id: number) => frames.delete(id),
      addEventListener: (type: string, listener: EventListener) => listeners.set(type, listener),
      removeEventListener: (type: string) => listeners.delete(type),
    } as unknown as ScrollWindow
    function runFrame(now: number) {
      const [id, callback] = [...frames.entries()][0]
      frames.delete(id)
      callback(now)
    }
    return { win, frames, listeners, positions, runFrame }
  }

  it('SCROLL_TO_TOP_MS 가 지나면 0 에서 멈추고 이벤트를 뗀다', () => {
    const { win, frames, listeners, positions, runFrame } = fakeWindow(50_000)
    animateScrollToTop(win)

    runFrame(1_000)
    runFrame(1_000 + SCROLL_TO_TOP_MS / 2)
    runFrame(1_000 + SCROLL_TO_TOP_MS)

    expect(positions[0]).toBe(50_000)
    expect(positions[1]).toBeLessThan(10_000)
    expect(positions.at(-1)).toBe(0)
    expect(frames.size).toBe(0)
    expect(listeners.size).toBe(0)
  })

  it('올라가는 중에 휠이나 터치가 오면 멈춘다', () => {
    const { win, frames, listeners, positions, runFrame } = fakeWindow(50_000)
    animateScrollToTop(win)
    runFrame(0)

    listeners.get('touchstart')?.(new Event('touchstart'))

    expect(frames.size).toBe(0)
    expect(listeners.size).toBe(0)
    expect(positions).toEqual([50_000])
  })
})
