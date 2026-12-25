import type { RatingAspectKey } from '@/api/types'

/** 리뷰 쪽에서 고른 항목 줄로 돌아올 때 쓰는 id */
export function aspectRowId(aspect: RatingAspectKey): string {
  return `aspect-${aspect}`
}
