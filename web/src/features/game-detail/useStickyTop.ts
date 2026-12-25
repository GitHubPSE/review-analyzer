import { useCallback, useEffect, useState } from 'react'

/**
 * sticky 요소의 top 값. 요소가 화면 안에 들어가면 위에서 gapTop 만큼 띄워 고정하고,
 * 화면보다 길면 음수 top 으로 아래쪽 끝이 화면 아래에서 gapBottom 만큼 떨어진 자리에 고정해 아래 내용이 잘리지 않게 한다.
 */
export function stickyTop(viewportHeight: number, elementHeight: number, gapTop: number, gapBottom: number): number {
  return Math.min(gapTop, viewportHeight - elementHeight - gapBottom)
}

/**
 * 옆 단보다 짧은 단을 따라오게 할 때 쓴다. 반환한 ref 를 sticky 요소에 붙이고 style.top 에 top 을 넣는다.
 * 요소 높이(분석을 받아 늘어남 등)와 화면 높이(창 크기·회전)가 바뀌면 다시 계산한다.
 * sticky 가 아닌 화면 폭에서는 top 이 무시되므로 그대로 둬도 된다.
 */
export function useStickyTop<T extends HTMLElement>(gapTop: number, gapBottom: number) {
  const [element, setElement] = useState<T | null>(null)
  const [top, setTop] = useState(gapTop)

  useEffect(() => {
    if (!element) return
    const update = () => setTop(stickyTop(window.innerHeight, element.offsetHeight, gapTop, gapBottom))
    update()
    const observer = typeof ResizeObserver !== 'undefined' ? new ResizeObserver(update) : null
    observer?.observe(element)
    window.addEventListener('resize', update)
    return () => {
      observer?.disconnect()
      window.removeEventListener('resize', update)
    }
  }, [element, gapTop, gapBottom])

  const ref = useCallback((node: T | null) => setElement(node), [])
  return { ref, top }
}
