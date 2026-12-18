import { useQuery } from '@tanstack/react-query'
import { ArrowLeft } from 'lucide-react'
import { Link, useParams } from 'react-router'
import { ApiError } from '@/api/client'
import { gameQuery } from '@/api/queries'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { Skeleton } from '@/components/ui/skeleton'
import { AspectAnalysisSection } from '@/features/game-detail/AspectAnalysisSection'
import { GameInfo } from '@/features/game-detail/GameInfo'
import { PriceCard } from '@/features/game-detail/PriceCard'
import { SteamRatingCard } from '@/features/game-detail/SteamRatingCard'
import { UnrankedGame } from '@/features/game-detail/UnrankedGame'
import { ReviewSection } from '@/features/reviews/ReviewSection'
import { decodeHtmlEntities } from '@/lib/text'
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
      <GameInfo game={game} />
      <div className="grid gap-4 md:grid-cols-2">
        <SteamRatingCard game={game} />
        <PriceCard game={game} />
      </div>
      <AspectAnalysisSection gameId={game.id} />
      <ReviewSection key={game.id} gameId={game.id} steamAppId={game.steamAppId} />
    </>
  )
}

function GameDetailSkeleton() {
  return (
    <div className="space-y-6" aria-busy="true" aria-label="불러오는 중">
      <div className="grid gap-6 md:grid-cols-[minmax(0,460px)_1fr]">
        <Skeleton className="aspect-[460/215] rounded-xl" />
        <div className="space-y-3">
          <Skeleton className="h-8 w-2/3" />
          <Skeleton className="h-4 w-full" />
          <Skeleton className="h-4 w-5/6" />
        </div>
      </div>
      <div className="grid gap-4 md:grid-cols-2">
        <Skeleton className="h-36 rounded-xl" />
        <Skeleton className="h-36 rounded-xl" />
      </div>
    </div>
  )
}
