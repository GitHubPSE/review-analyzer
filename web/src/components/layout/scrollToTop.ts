/** 한 화면 높이보다 더 내려갔는지. "맨 위로" 버튼을 보일지 정하는 기준 */
export function isPastFirstScreen(scrollY: number, viewportHeight: number): boolean {
  return scrollY > viewportHeight
}
