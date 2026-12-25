/** 한 화면 높이보다 더 내려갔는지. "맨 위로" 버튼을 보일지 정하는 기준 */
export function isPastFirstScreen(scrollY: number, viewportHeight: number): boolean {
  return scrollY > viewportHeight
}

/** 맨 위까지 걸리는 시간(ms). 페이지 길이와 상관없이 같다 */
export const SCROLL_TO_TOP_MS = 250

/** 처음 빠르고 끝에서 느려지는 움직임(ease-out cubic). progress 는 0~1 로 자른다 */
export function easeOutCubic(progress: number): number {
  const t = Math.min(Math.max(progress, 0), 1)
  return 1 - (1 - t) ** 3
}

/** start 에서 출발해 elapsed ms 가 지났을 때의 스크롤 위치. duration 이 지나면 0 */
export function scrollPositionAt(start: number, elapsed: number, duration = SCROLL_TO_TOP_MS): number {
  if (duration <= 0 || elapsed >= duration) return 0
  return Math.round(start * (1 - easeOutCubic(elapsed / duration)))
}

/** 맨 위로 움직이는 데 쓰는 창 기능. 테스트에서 바꿔 넣을 수 있게 분리한다 */
export type ScrollWindow = Pick<
  Window,
  'scrollY' | 'scrollTo' | 'requestAnimationFrame' | 'cancelAnimationFrame' | 'addEventListener' | 'removeEventListener'
>

/**
 * requestAnimationFrame 으로 SCROLL_TO_TOP_MS 안에 맨 위로 움직인다.
 * 올라가는 중에 사용자가 휠이나 터치로 움직이면 멈춘다. 멈추는 함수를 돌려준다(여러 번 불러도 된다).
 */
export function animateScrollToTop(win: ScrollWindow = window): () => void {
  const start = win.scrollY
  let startedAt: number | null = null
  let frame = 0

  function stop() {
    win.cancelAnimationFrame(frame)
    win.removeEventListener('wheel', stop)
    win.removeEventListener('touchstart', stop)
  }

  function step(now: number) {
    startedAt ??= now
    const top = scrollPositionAt(start, now - startedAt)
    // 'instant': 페이지에 CSS scroll-behavior 가 있어도 한 프레임 안에서 바로 그 위치로
    win.scrollTo({ top, behavior: 'instant' })
    if (top > 0) {
      frame = win.requestAnimationFrame(step)
    } else {
      stop()
    }
  }

  win.addEventListener('wheel', stop, { passive: true })
  win.addEventListener('touchstart', stop, { passive: true })
  frame = win.requestAnimationFrame(step)
  return stop
}
