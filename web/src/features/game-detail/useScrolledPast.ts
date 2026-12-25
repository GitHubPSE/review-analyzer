import { useCallback, useEffect, useState } from 'react'

/** 화면 위로 완전히 지나갔는지. 아직 화면 아래에 있어서 안 보이는 것은 지나간 것이 아니다 */
export function isScrolledPast(entry: { isIntersecting: boolean; boundingClientRect: { bottom: number } }): boolean {
  return !entry.isIntersecting && entry.boundingClientRect.bottom <= 0
}

/**
 * 요소가 화면 위로 완전히 지나갔는지 알려 준다. 반환한 ref 를 볼 요소에 붙인다.
 * IntersectionObserver 가 없는 브라우저에서는 늘 false 다.
 */
export function useScrolledPast<T extends Element>() {
  const [element, setElement] = useState<T | null>(null)
  const [past, setPast] = useState(false)

  useEffect(() => {
    if (!element || typeof IntersectionObserver === 'undefined') return
    // 빠르게 오가면 한 번에 여러 건이 온다. 마지막 것이 지금 상태다
    const observer = new IntersectionObserver((entries) => setPast(isScrolledPast(entries[entries.length - 1])))
    observer.observe(element)
    return () => {
      observer.disconnect()
      setPast(false)
    }
  }, [element])

  const ref = useCallback((node: T | null) => setElement(node), [])
  return { ref, past }
}
