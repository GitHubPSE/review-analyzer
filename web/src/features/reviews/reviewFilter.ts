import type { RatingAspectKey, ReviewAspectFilter } from '@/api/types'
import { aspectName } from '@/features/aspects/aspects'
import { formatCount } from '@/lib/format'
import { objectParticle } from '@/lib/text'
import { TITLE_BAR_HEIGHT } from '@/lib/titleBar'

/** 항목을 눌렀을 때의 다음 조건. 이미 고른 항목이면 해제하고, 다른 항목이면 긍정·부정 없이 새로 시작한다 */
export function toggleAspect(current: ReviewAspectFilter | null, aspect: RatingAspectKey): ReviewAspectFilter | null {
  return current?.aspect === aspect ? null : { aspect }
}

/** 리뷰 카드 제목. 항목을 고르면 "최적화를 말한 리뷰" */
export function reviewTitle(filter: ReviewAspectFilter | null): string {
  if (filter === null) return '유저 리뷰'
  const name = aspectName(filter.aspect)
  return `${name}${objectParticle(name)} 말한 리뷰`
}

/** 제목 아래 설명. 언급 수는 긍정과 부정을 더한 값뿐이라, 하나를 고르면 그 안에서 고른 것임을 밝힌다 */
export function reviewDescription(filter: ReviewAspectFilter | null, koreanCount: number | null | undefined): string {
  if (filter === null || koreanCount == null) return 'Steam 한국어 리뷰 · 항목별 분석에 쓰는 리뷰'
  const count = `이 항목을 말한 한국어 리뷰 ${formatCount(koreanCount)}건`
  if (filter.value === undefined) return count
  return `${count} 중 ${filter.value === 'positive' ? '긍정' : '부정'}으로 말한 리뷰`
}

/** 목록이 비었을 때의 안내 */
export function emptyReviewText(filter: ReviewAspectFilter | null): string {
  if (filter === null) return '아직 수집한 한국어 리뷰가 없습니다.'
  if (filter.value === 'positive') return '이 항목을 긍정으로 말한 한국어 리뷰가 없어요.'
  if (filter.value === 'negative') return '이 항목을 부정으로 말한 한국어 리뷰가 없어요.'
  return '이 항목을 말한 한국어 리뷰가 없어요.'
}

/** 이 폭(px)부터 항목별 분석과 리뷰가 나란히 놓인다. 상세 본문의 lg 와 같은 값이다 */
const SIDE_BY_SIDE_MIN_WIDTH = 1024

/**
 * 항목을 누른 뒤 리뷰 제목으로 움직일지. 제목이 위로 지나갔으면(위에 고정된 이름 띠 뒤도 포함)
 * 고를 때도 해제할 때도 움직인다.
 * 고를 때 제목이 아래쪽에 있으면 배치에 따라 다르다.
 * - 위아래로 쌓인 좁은 화면: 제목이 아래쪽 절반에 있으면 움직인다. 맨 아래에 걸치면 제목만 보이고 리뷰는 안 보인다
 * - 나란히 놓인 넓은 화면: 제목이 화면 밖일 때만 움직인다. 리뷰가 바로 옆에 보여 누를 때마다 움직이면 불편하다
 * 해제할 때 제목이 아래쪽에 있으면 그대로 둔다. 항목을 보던 사람을 아래로 끌고 가지 않으려는 것이다
 */
export function shouldScrollToReviews(
  title: { top: number; bottom: number },
  viewport: { width: number; height: number },
  selecting: boolean,
): boolean {
  if (title.top < TITLE_BAR_HEIGHT) return true
  if (!selecting) return false
  return viewport.width < SIDE_BY_SIDE_MIN_WIDTH ? title.top > viewport.height / 2 : title.bottom > viewport.height
}
