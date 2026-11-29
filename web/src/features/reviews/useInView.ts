import { useCallback, useEffect, useState } from 'react'

/**
 * 요소가 화면(과 rootMargin 만큼의 여유) 안에 들어와 있는지 알려 준다. 무한 스크롤의 "목록 끝" 감지에 쓴다.
 * 반환한 ref를 감시할 요소에 붙인다. IntersectionObserver가 없는 브라우저에서는 supported가 false다.
 */
export function useInView<T extends Element>(rootMargin = '0px') {
  const [element, setElement] = useState<T | null>(null)
  const [inView, setInView] = useState(false)
  const supported = typeof IntersectionObserver !== 'undefined'

  useEffect(() => {
    if (!element || !supported) return
    const observer = new IntersectionObserver(([entry]) => setInView(entry.isIntersecting), { rootMargin })
    observer.observe(element)
    return () => observer.disconnect()
  }, [element, rootMargin, supported])

  const ref = useCallback((node: T | null) => setElement(node), [])
  // 감시할 요소가 없으면 화면 밖으로 본다. 새 요소를 감시하기 시작하면 observer가 바로 한 번 알려 준다
  return { ref, inView: element !== null && inView, supported }
}
