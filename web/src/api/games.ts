import { api } from './client'
import type { AspectSummary, GameDetail, GameSummary, ReviewAspectFilter, ReviewPage, ReviewSort } from './types'

/** 리뷰 한 번에 받는 개수. 백엔드 기본값과 같다(최대 50) */
export const REVIEW_PAGE_SIZE = 20

/** includeFree가 true면 상점 순위 상위권(free-max-rank 이내)의 유료·무료, false면 유료 게임만 */
export function fetchGames(includeFree: boolean, signal?: AbortSignal): Promise<GameSummary[]> {
  return api.get('/api/games', { includeFree: String(includeFree) }, signal)
}

export function fetchGame(gameId: number, signal?: AbortSignal): Promise<GameDetail> {
  return api.get(`/api/games/${gameId}`, undefined, signal)
}

/** 항목별 분석에 쓰는 한국어 리뷰를 sort 순서로. filter가 null이면 전체, cursor를 주지 않으면 첫 페이지 */
export function fetchReviews(
  gameId: number,
  sort: ReviewSort,
  filter: ReviewAspectFilter | null,
  cursor: string | undefined,
  signal?: AbortSignal,
): Promise<ReviewPage> {
  return api.get(
    `/api/games/${gameId}/reviews`,
    { sort, aspect: filter?.aspect, value: filter?.value, cursor, size: REVIEW_PAGE_SIZE },
    signal,
  )
}

/** 항목별 리뷰 분석 집계. 분석이 없어도 200(analyzedReviewCount 0) */
export function fetchAspectSummary(gameId: number, signal?: AbortSignal): Promise<AspectSummary> {
  return api.get(`/api/games/${gameId}/aspects`, undefined, signal)
}
