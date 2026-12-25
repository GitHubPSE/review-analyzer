import { keepPreviousData, useInfiniteQuery, useQuery } from '@tanstack/react-query'
import { ArrowUp, ExternalLink, X } from 'lucide-react'
import { useEffect, useRef, useState, type RefObject } from 'react'
import { aspectSummaryQuery, reviewsQuery } from '@/api/queries'
import type { AspectValue, ReviewAspectFilter, ReviewSort } from '@/api/types'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { Button } from '@/components/ui/button'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { cn } from '@/lib/utils'
import { emptyReviewText, reviewDescription, reviewTitle } from './reviewFilter'
import { ReviewItem } from './ReviewItem'
import { useInView } from './useInView'
import { useRiseOnChange } from './useRiseOnChange'

const SORT_OPTIONS: { value: ReviewSort; label: string }[] = [
  { value: 'recent', label: '최신순' },
  { value: 'helpful', label: '도움순' },
]

const VALUE_OPTIONS: { value: AspectValue | undefined; label: string }[] = [
  { value: undefined, label: '전체' },
  { value: 'positive', label: '긍정' },
  { value: 'negative', label: '부정' },
]

/**
 * 항목별 분석에 쓰는 한국어 리뷰 목록. 최신순(기본)·도움순을 고를 수 있고, 목록 끝에 가까워지면 다음 페이지를 받는다(무한 스크롤).
 * 정렬을 바꾸면 첫 페이지부터 다시 받는다. 정렬은 잠깐 보는 선택이라 주소에 남기지 않고(새로고침하면 최신순),
 * 새 목록이 올 때까지 이전 목록을 보여 줘 높이가 줄며 화면이 튀지 않게 한다. 게임이 바뀌면 부모가 key 로 새로 만든다.
 * 분석 항목(filter)을 고르면 그 항목을 말한 리뷰만 같은 방식으로 받는다.
 * 데이터 출처(Steam)와 Steam 리뷰 페이지 링크를 함께 둔다.
 */
export function ReviewSection({
  gameId,
  steamAppId,
  filter,
  onFilterChange,
  titleRef,
  onBackToAspect,
}: {
  gameId: number
  steamAppId: number
  filter: ReviewAspectFilter | null
  onFilterChange: (filter: ReviewAspectFilter | null) => void
  /** 항목을 고르면 부모가 이 제목으로 스크롤한다 */
  titleRef: RefObject<HTMLHeadingElement | null>
  /** 좁은 화면에서 고른 항목 줄로 돌아간다 */
  onBackToAspect: () => void
}) {
  const [sort, setSort] = useState<ReviewSort>('recent')
  // 항목별 분석 카드와 같은 저장 키라 따로 요청하지 않는다
  const summary = useQuery(aspectSummaryQuery(gameId))
  const koreanCount = filter && summary.data?.aspects[filter.aspect]?.koreanMentionCount
  // 한국어 언급이 0건이면 결과가 비어 있는 것을 이미 알아 요청하지 않는다
  const englishOnly = koreanCount === 0
  const query = useInfiniteQuery({
    ...reviewsQuery(gameId, sort, filter),
    placeholderData: keepPreviousData,
    enabled: !englishOnly,
  })
  const { isPlaceholderData, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = query
  // 이전 정렬·항목의 목록을 보여 주는 동안에는 다음 페이지를 받지 않는다(라이브러리도 false를 주지만 명시)
  const hasNextPage = query.hasNextPage && !isPlaceholderData
  const listRef = useRef<HTMLDivElement>(null)
  // 영어에서만 언급된 항목의 안내도 보여 준 조건으로 친다(목록이 없어 움직이지는 않는다)
  useRiseOnChange(
    listRef,
    [sort, filter?.aspect, filter?.value].join('/'),
    englishOnly || (query.isSuccess && !isPlaceholderData),
  )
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

  function clearFilter() {
    onFilterChange(null)
    // 누른 해제 버튼이 사라지므로 포커스를 제목으로 옮긴다
    titleRef.current?.focus({ preventScroll: true })
  }

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2 ref={titleRef} tabIndex={-1} className="scroll-mt-6 outline-none">
            {reviewTitle(filter)}
          </h2>
        </CardTitle>
        {/* 항목을 고르면 화면 읽기 도구에도 바뀐 문구를 읽어 준다 */}
        <CardDescription aria-live="polite">
          {reviewDescription(filter, koreanCount)}
        </CardDescription>
        <CardAction>
          <div className="flex gap-1" role="group" aria-label="리뷰 정렬">
            {SORT_OPTIONS.map((option) => (
              <Button
                key={option.value}
                size="sm"
                variant={sort === option.value ? 'secondary' : 'ghost'}
                aria-pressed={sort === option.value}
                onClick={() => setSort(option.value)}
              >
                {option.label}
              </Button>
            ))}
          </div>
        </CardAction>
      </CardHeader>
      <CardContent>
        {filter && (
          <div className="flex flex-wrap items-center gap-x-3 gap-y-2 border-b pb-3">
            {!englishOnly && (
              <div className="flex gap-1" role="group" aria-label="긍정·부정">
                {VALUE_OPTIONS.map((option) => (
                  <Button
                    key={option.label}
                    size="sm"
                    variant={filter.value === option.value ? 'secondary' : 'ghost'}
                    aria-pressed={filter.value === option.value}
                    onClick={() => onFilterChange({ aspect: filter.aspect, value: option.value })}
                  >
                    {option.label}
                  </Button>
                ))}
              </div>
            )}
            <Button size="sm" variant="outline" onClick={clearFilter}>
              <X data-icon="inline-start" aria-hidden />
              항목 해제
            </Button>
            <Button size="sm" variant="ghost" className="lg:hidden" onClick={onBackToAspect}>
              <ArrowUp data-icon="inline-start" aria-hidden />
              항목으로 돌아가기
            </Button>
          </div>
        )}
        {englishOnly ? (
          <p className="py-8 text-center text-sm text-muted-foreground">이 항목은 영어 리뷰에서만 언급됐어요.</p>
        ) : (
          <div
            ref={listRef}
            className={cn('divide-y transition-opacity', isPlaceholderData && 'opacity-60')}
            aria-busy={query.isPending || isPlaceholderData || isFetchingNextPage}
          >
            {query.isPending && <ReviewListSkeleton />}
            {query.isError && !isFetchNextPageError && (
              <div className="py-4">
                <ErrorMessage error={query.error} onRetry={() => query.refetch()} />
              </div>
            )}
            {query.isSuccess && reviews.length === 0 && (
              <p className="py-8 text-center text-sm text-muted-foreground">{emptyReviewText(filter)}</p>
            )}
            {reviews.map((review) => (
              <ReviewItem key={review.id} review={review} />
            ))}
            {isFetchingNextPage && <ReviewListSkeleton />}
          </div>
        )}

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
