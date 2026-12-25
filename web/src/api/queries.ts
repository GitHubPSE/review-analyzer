import { infiniteQueryOptions, queryOptions } from '@tanstack/react-query'
import { fetchAspectSummary, fetchGame, fetchGames, fetchReviews } from './games'
import type { ReviewAspectFilter, ReviewSort } from './types'

/** 쿼리 키는 여기서만 만든다 */
export const gameKeys = {
  all: ['games'] as const,
  list: (includeFree: boolean) => [...gameKeys.all, 'list', { includeFree }] as const,
  detail: (gameId: number) => [...gameKeys.all, 'detail', gameId] as const,
  reviews: (gameId: number, sort: ReviewSort, filter: ReviewAspectFilter | null) =>
    [
      ...gameKeys.detail(gameId),
      'reviews',
      { sort, aspect: filter?.aspect ?? null, value: filter?.value ?? null },
    ] as const,
  aspects: (gameId: number) => [...gameKeys.detail(gameId), 'aspects'] as const,
}

export const gamesQuery = (includeFree: boolean) =>
  queryOptions({
    queryKey: gameKeys.list(includeFree),
    queryFn: ({ signal }) => fetchGames(includeFree, signal),
  })

export const gameQuery = (gameId: number) =>
  queryOptions({
    queryKey: gameKeys.detail(gameId),
    queryFn: ({ signal }) => fetchGame(gameId, signal),
  })

/**
 * 키셋 페이지네이션: 다음 페이지 요청에 직전 응답의 nextCursor를 그대로 넘긴다.
 * 정렬과 항목 조건이 키에 들어 있어 바꾸면 첫 페이지부터 따로 받는다. 커서에는 항목 조건이 없어 다른 조건에 이어 쓰면 안 된다
 */
export const reviewsQuery = (gameId: number, sort: ReviewSort, filter: ReviewAspectFilter | null) =>
  infiniteQueryOptions({
    queryKey: gameKeys.reviews(gameId, sort, filter),
    queryFn: ({ pageParam, signal }) => fetchReviews(gameId, sort, filter, pageParam, signal),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
  })

export const aspectSummaryQuery = (gameId: number) =>
  queryOptions({
    queryKey: gameKeys.aspects(gameId),
    queryFn: ({ signal }) => fetchAspectSummary(gameId, signal),
  })
