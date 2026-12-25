import { useLayoutEffect, useRef, type RefObject } from 'react'
import { prefersReducedMotion } from '@/lib/motion'

/** 새 목록을 떠오르게 할지. 처음 보여 줄 때(prev 가 null)와 같은 조건일 때는 움직이지 않는다 */
export function shouldRise(prev: string | null, current: string): boolean {
  return prev !== null && prev !== current
}

/**
 * 조건(정렬·항목·긍정/부정)이 바뀌어 새 목록이 보일 때 한 번 살짝 떠오르게 한다.
 * 직전에 보여 준 조건을 기억해 비교하므로, 다음 페이지를 이어 받거나 effect 가 두 번 돌아도 다시 움직이지 않는다.
 *
 * @param condition 지금 조건을 나타내는 문자열
 * @param shown     그 조건의 결과가 화면에 보이는지. 이전 목록을 흐리게 보여 주는 동안은 false
 */
export function useRiseOnChange(ref: RefObject<HTMLElement | null>, condition: string, shown: boolean) {
  const shownCondition = useRef<string | null>(null)

  useLayoutEffect(() => {
    if (!shown) return
    const rise = shouldRise(shownCondition.current, condition)
    shownCondition.current = condition
    if (!rise || prefersReducedMotion()) return
    ref.current?.animate(
      [
        { opacity: 0.3, transform: 'translateY(8px)' },
        { opacity: 1, transform: 'translateY(0)' },
      ],
      { duration: 200, easing: 'ease-out' },
    )
  }, [ref, condition, shown])
}
