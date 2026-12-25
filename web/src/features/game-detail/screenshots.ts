import type { Screenshot } from '@/api/types'

/** 화면에 보여 줄 스크린샷. 받지 못한 그림은 뺀다. 필드가 없는 예전 응답이면 빈 배열 */
export function visibleScreenshots(
  screenshots: readonly Screenshot[] | null | undefined,
  failedUrls: ReadonlySet<string>,
): Screenshot[] {
  return (screenshots ?? []).filter((shot) => !failedUrls.has(shot.thumbnailUrl))
}

/** 대체 글자. index 는 0부터 */
export function screenshotAlt(gameName: string, index: number, total: number): string {
  return `${gameName} 스크린샷 ${index + 1}/${total}`
}

/** 가로로 넘기는 줄에서 앞과 뒤에 더 볼 것이 있는지. 화면 배율에 따라 생기는 1px 미만 오차는 끝으로 본다 */
export function scrollRoom(el: { scrollLeft: number; clientWidth: number; scrollWidth: number }): {
  before: boolean
  after: boolean
} {
  return { before: el.scrollLeft > 1, after: el.scrollLeft + el.clientWidth < el.scrollWidth - 1 }
}
