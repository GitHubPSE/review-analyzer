/** 운영체제에서 "동작 줄이기"를 켰는지 */
export function prefersReducedMotion(): boolean {
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/** 스크롤 이동 방식. "동작 줄이기"를 켠 사람은 바로 이동한다 */
export function scrollBehavior(): ScrollBehavior {
  return prefersReducedMotion() ? 'auto' : 'smooth'
}
