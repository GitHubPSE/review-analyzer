import { useCallback, useEffect, useState } from 'react'

/**
 * 요소가 화면에 한 번이라도 들어왔는지. 처음 보일 때 한 번만 움직이는 데 쓴다.
 * IntersectionObserver 가 없는 브라우저에서는 처음부터 true 다.
 */
export function useSeenOnce<T extends Element>() {
  const [element, setElement] = useState<T | null>(null)
  const [seen, setSeen] = useState(typeof IntersectionObserver === 'undefined')

  useEffect(() => {
    if (!element || seen) return
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) setSeen(true)
    })
    observer.observe(element)
    return () => observer.disconnect()
  }, [element, seen])

  const ref = useCallback((node: T | null) => setElement(node), [])
  return { ref, seen }
}
