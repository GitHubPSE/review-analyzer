import { useInfiniteQuery } from '@tanstack/react-query'
import { ExternalLink } from 'lucide-react'
import { useEffect } from 'react'
import { useSearchParams } from 'react-router'
import { reviewsQuery } from '@/api/queries'
import type { ReviewSort } from '@/api/types'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { Button } from '@/components/ui/button'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { ReviewItem } from './ReviewItem'
import { useInView } from './useInView'

/** 최신순이 기본이라 URL에는 도움순일 때만 ?sort=helpful을 남긴다 */
const SORT_PARAM = 'sort'

const SORT_OPTIONS: { value: ReviewSort; label: string }[] = [
  { value: 'recent', label: '최신순' },
  { value: 'helpful', label: '도움순' },
]

/**
 * 항목별 분석에 쓰는 한국어 리뷰 목록. 최신순(기본)·도움순을 고를 수 있고, 목록 끝에 가까워지면 다음 페이지를 받는다(무한 스크롤).
 * 정렬을 바꾸면 첫 페이지부터 다시 받는다. 데이터 출처(Steam)와 Steam 리뷰 페이지 링크를 함께 둔다.
 */
export function ReviewSection({ gameId, steamAppId }: { gameId: number; steamAppId: number }) {
  const [searchParams, setSearchParams] = useSearchParams()
  const sort: ReviewSort = searchParams.get(SORT_PARAM) === 'helpful' ? 'helpful' : 'recent'
  const query = useInfiniteQuery(reviewsQuery(gameId, sort))
  const { hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = query
  const reviews = query.data?.pages.flatMap((page) => page.reviews) ?? []
  // 응답이 오기 전에도 링크를 보여 줄 수 있도록 앱 ID로 만든다(백엔드 steamReviewsUrl과 같은 주소)
  const steamReviewsUrl =
    query.data?.pages[0]?.steamReviewsUrl ?? `https://steamcommunity.com/app/${steamAppId}/reviews/`

  // 목록 끝 표시가 화면 아래 600px 안에 들어오면 미리 받는다. 받은 뒤에도 끝이 보이면 이어서 받는다.
  // 다음 페이지 요청이 실패하면 자동으로 다시 받지 않고 "다시 시도" 버튼을 보여 준다
  const sentinel = useInView<HTMLDivElement>('600px')
  useEffect(() => {
    if (sentinel.inView && hasNextPage && !isFetchingNextPage && !isFetchNextPageError) {
      void fetchNextPage()
    }
  }, [sentinel.inView, hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage])

  function changeSort(next: ReviewSort) {
    setSearchParams(
      (params) => {
        if (next === 'recent') params.delete(SORT_PARAM)
        else params.set(SORT_PARAM, next)
        return params
      },
      { replace: true },
    )
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>유저 리뷰</h2>
        </CardTitle>
        <CardDescription>Steam 한국어 리뷰 · 항목별 분석에 쓰는 리뷰</CardDescription>
        <CardAction>
          <div className="flex gap-1" role="group" aria-label="리뷰 정렬">
            {SORT_OPTIONS.map((option) => (
              <Button
                key={option.value}
                size="sm"
                variant={sort === option.value ? 'secondary' : 'ghost'}
                aria-pressed={sort === option.value}
                onClick={() => changeSort(option.value)}
              >
                {option.label}
              </Button>
            ))}
          </div>
        </CardAction>
      </CardHeader>
      <CardContent>
        <div className="divide-y" aria-busy={query.isPending || isFetchingNextPage}>
          {query.isPending && <ReviewListSkeleton />}
          {query.isError && !isFetchNextPageError && (
            <div className="py-4">
              <ErrorMessage error={query.error} onRetry={() => query.refetch()} />
            </div>
          )}
          {query.isSuccess && reviews.length === 0 && (
            <p className="py-8 text-center text-sm text-muted-foreground">아직 수집한 한국어 리뷰가 없습니다.</p>
          )}
          {reviews.map((review) => (
            <ReviewItem key={review.id} review={review} />
          ))}
          {isFetchingNextPage && <ReviewListSkeleton />}
        </div>

        {isFetchNextPageError && (
          <div className="py-4">
            <ErrorMessage error={query.error} onRetry={() => fetchNextPage()} />
          </div>
        )}
        {/* IntersectionObserver가 없는 브라우저에서는 버튼으로 받는다 */}
        {hasNextPage && !sentinel.supported && !isFetchNextPageError && (
          <Button variant="outline" className="mt-4" onClick={() => fetchNextPage()} disabled={isFetchingNextPage}>
            {isFetchingNextPage ? '불러오는 중…' : '더 보기'}
          </Button>
        )}
        {hasNextPage && <div ref={sentinel.ref} aria-hidden />}

        <div className="mt-4 flex justify-end">
          <Button variant="link" asChild className="px-0">
            <a href={steamReviewsUrl} target="_blank" rel="noopener noreferrer">
              Steam에서 전체 리뷰 보기
              <ExternalLink data-icon="inline-end" aria-hidden />
            </a>
          </Button>
        </div>
      </CardContent>
    </Card>
  )
}

function ReviewListSkeleton() {
  return (
    <>
      {[0, 1, 2].map((i) => (
        <div key={i} className="space-y-2 py-4">
          <Skeleton className="h-4 w-1/3" />
          <Skeleton className="h-4 w-full" />
          <Skeleton className="h-4 w-4/5" />
        </div>
      ))}
    </>
  )
}
