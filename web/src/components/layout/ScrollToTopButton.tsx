import { ArrowUp } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { animateScrollToTop, isPastFirstScreen } from './scrollToTop'

/** 한 화면 넘게 내려가면 오른쪽 아래에 나타나는 "맨 위로" 버튼 */
export function ScrollToTopButton() {
  const [visible, setVisible] = useState(false)
  const stopAnimation = useRef<(() => void) | null>(null)

  useEffect(() => {
    const update = () => setVisible(isPastFirstScreen(window.scrollY, window.innerHeight))
    update()
    window.addEventListener('scroll', update, { passive: true })
    // 화면을 돌리거나 모바일 주소창이 접히면 한 화면 높이가 바뀐다
    window.addEventListener('resize', update)
    return () => {
      window.removeEventListener('scroll', update)
      window.removeEventListener('resize', update)
      stopAnimation.current?.()
    }
  }, [])

  if (!visible) return null

  function scrollToTop() {
    stopAnimation.current?.()
    if (window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      window.scrollTo({ top: 0, behavior: 'auto' })
      return
    }
    stopAnimation.current = animateScrollToTop()
  }

  return (
    <Button
      variant="outline"
      size="icon"
      aria-label="맨 위로"
      title="맨 위로"
      onClick={scrollToTop}
      className="fixed right-4 bottom-4 z-10 size-11 rounded-full shadow-md sm:right-6 sm:bottom-6 [&_svg]:size-5"
    >
      <ArrowUp aria-hidden />
    </Button>
  )
}
