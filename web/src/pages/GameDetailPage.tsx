import { useQuery } from '@tanstack/react-query'
import { useRef, useState, type ReactNode } from 'react'
import { ArrowLeft } from 'lucide-react'
import { Link, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { gameQuery } from '@/api/queries'
import type { RatingAspectKey, ReviewAspectFilter } from '@/api/types'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { Skeleton } from '@/components/ui/skeleton'
import { AspectAnalysisSection } from '@/features/game-detail/AspectAnalysisSection'
import { aspectRowId } from '@/features/game-detail/aspectRowId'
import { GameInfo, GameInfoSkeleton } from '@/features/game-detail/GameInfo'
import { GameTitleBar } from '@/features/game-detail/GameTitleBar'
import { HighlightBand } from '@/features/game-detail/HighlightBand'
import { UnrankedGame } from '@/features/game-detail/UnrankedGame'
import { useScrolledPast } from '@/features/game-detail/useScrolledPast'
import { useStickyTop } from '@/features/game-detail/useStickyTop'
import { shouldScrollToReviews, toggleAspect } from '@/features/reviews/reviewFilter'
import { ReviewSection } from '@/features/reviews/ReviewSection'
import { decodeHtmlEntities } from '@/lib/text'
import { TITLE_BAR_HEIGHT } from '@/lib/titleBar'
import { NotFoundContent } from './NotFoundPage'

export function GameDetailPage() {
  const { gameId: rawId } = useParams()
  // 숫자가 아닌 id는 요청하지 않고 바로 "없음"으로 보여 준다(백엔드는 400을 준다)
  const gameId = rawId && /^\d+$/.test(rawId) ? Number(rawId) : null

  return (
    <div className="space-y-6">
      <Link to="/" className="inline-flex items-center gap-1 text-sm text-muted-foreground hover:text-foreground">
        <ArrowLeft className="size-4" aria-hidden />
        목록으로
      </Link>
      {gameId === null ? <NotFoundContent message="게임을 찾을 수 없습니다." /> : <GameDetail gameId={gameId} />}
    </div>
  )
}

function GameDetail({ gameId }: { gameId: number }) {
  const query = useQuery(gameQuery(gameId))
  const name = useScrolledPast<HTMLHeadingElement>()

  if (query.isPending) return <GameDetailSkeleton />
  if (query.isError) {
    if (query.error instanceof ApiError && query.error.isNotFound) {
      return <NotFoundContent message="게임을 찾을 수 없습니다." />
    }
    return <ErrorMessage error={query.error} onRetry={() => query.refetch()} />
  }

  const game = query.data
  const title = <title>{`${game.name ? decodeHtmlEntities(game.name) : '게임 상세'} · Review Analyzer`}</title>
  // ranked 가 없는(예전 백엔드) 응답은 순위 안으로 본다. 값이 없다고 모든 게임을 안내 화면으로 보내지 않는다
  if (game.ranked === false) {
    // 평가·가격·분석·리뷰는 그리지 않는다(리뷰·분석 API 도 부르지 않는다)
    return (
      <>
        {title}
        <UnrankedGame game={game} />
      </>
    )
  }
  return (
    <>
      {title}
      <GameTitleBar game={game} visible={name.past} />
      <GameInfo game={game} nameRef={name.ref} />
      <HighlightBand gameId={game.id} />
      <GameDetailBody key={game.id} gameId={game.id} steamAppId={game.steamAppId} />
    </>
  )
}

/**
 * 항목별 분석과 유저 리뷰. 고른 항목을 두 쪽이 함께 쓴다. 잠깐 보는 선택이라 정렬처럼 주소에 남기지 않고,
 * 게임이 바뀌면 부모가 key 로 새로 만든다.
 */
function GameDetailBody({ gameId, steamAppId }: { gameId: number; steamAppId: number }) {
  const [filter, setFilter] = useState<ReviewAspectFilter | null>(null)
  const reviewTitleRef = useRef<HTMLHeadingElement>(null)

  function selectAspect(aspect: RatingAspectKey) {
    const next = toggleAspect(filter, aspect)
    setFilter(next)
    const title = reviewTitleRef.current
    const viewport = { width: window.innerWidth, height: window.innerHeight }
    if (title && shouldScrollToReviews(title.getBoundingClientRect(), viewport, next !== null)) {
      title.scrollIntoView({ block: 'start', behavior: scrollBehavior() })
    }
  }

  function backToAspect() {
    const row = filter && document.getElementById(aspectRowId(filter.aspect))
    row?.focus({ preventScroll: true })
    row?.scrollIntoView({ block: 'center', behavior: scrollBehavior() })
  }

  return (
    <div className={BODY_GRID}>
      <StickyColumn>
        <AspectAnalysisSection gameId={gameId} selected={filter?.aspect ?? null} onSelect={selectAspect} />
      </StickyColumn>
      <ReviewSection
        gameId={gameId}
        steamAppId={steamAppId}
        filter={filter}
        onFilterChange={setFilter}
        titleRef={reviewTitleRef}
        onBackToAspect={backToAspect}
      />
    </div>
  )
}

/** "동작 줄이기"를 켠 사람은 바로 이동한다 */
function scrollBehavior(): ScrollBehavior {
  return window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'
}

/** 본문: lg 이상은 왼쪽 항목별 분석(430px) · 오른쪽 유저 리뷰, lg 미만은 분석 → 리뷰 순으로 쌓는다 */
const BODY_GRID = 'grid gap-6 lg:grid-cols-[430px_minmax(0,1fr)] lg:items-start'

/**
 * 무한 스크롤로 길어지는 리뷰 옆에서 분석이 따라오게 한다(lg 이상).
 * 위에 고정되는 게임 이름 띠를 비켜 두고, 화면보다 길면 아래 끝이 보이는 자리에 고정해 잘리지 않게 한다(useStickyTop)
 */
function StickyColumn({ children }: { children: ReactNode }) {
  const sticky = useStickyTop<HTMLDivElement>(TITLE_BAR_HEIGHT + 16, 16)
  return (
    <div ref={sticky.ref} className="lg:sticky" style={{ top: sticky.top }}>
      {children}
    </div>
  )
}

function GameDetailSkeleton() {
  return (
    <div className="space-y-6" aria-busy="true" aria-label="불러오는 중">
      <GameInfoSkeleton />
      <div className={BODY_GRID}>
        <Skeleton className="h-96 rounded-xl" />
        <Skeleton className="h-96 rounded-xl" />
      </div>
    </div>
  )
}
