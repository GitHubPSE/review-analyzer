import { Link } from 'react-router'
import type { GameSummary } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCount } from '@/lib/format'
import { cn } from '@/lib/utils'
import { GameImage } from './GameImage'
import { gameName, isTopRank, storeRankTitle } from './gameText'
import { listGenres } from './genres'
import { KoreanSupportText } from './KoreanSupportText'
import { ListPrice } from './ListPrice'
import { MetacriticScore } from './MetacriticScore'
import { RankingAnalysisSlot } from './RankingAnalysisSlot'
import { ReviewScoreBadge } from './ReviewScoreBadge'

/**
 * 순위표 칸 배치: 순위 · 이미지 · 게임 · 평가 · 가격. lg 이상에서만 쓴다(좁은 화면은 RankingCard).
 * 머리줄·줄·스켈레톤이 같은 값을 써야 칸이 맞는다. 평가 칸 너비는 항목 분석이 붙어도 그대로 쓴다.
 */
const ROW_GRID =
  'grid grid-cols-[2.5rem_120px_250px_minmax(0,1fr)_104px] items-center gap-4 px-4 py-3'
/**
 * 평가 칸 안쪽: 왼쪽 Steam 평가 + 메타크리틱(고정 폭), 오른쪽 분석 자리.
 * 왼쪽 폭은 가장 긴 등급("압도적으로 긍정적") 배지와 메타크리틱 상자가 한 줄에 들어가는 만큼이다.
 */
const RATING_GRID = 'grid grid-cols-[230px_minmax(0,1fr)] items-center gap-4'

/** 열 머리줄. 내용은 각 줄이 스스로 읽히므로 화면 읽기에서는 뺀다 */
export function RankingHeader() {
  return (
    <div aria-hidden className={cn(ROW_GRID, 'py-2 text-xs text-muted-foreground')}>
      <span className="text-center">순위</span>
      <span />
      <span>게임</span>
      <span className={RATING_GRID}>
        <span>Steam 평가 · 메타크리틱</span>
        <span>Steam 추천 비율</span>
      </span>
      <span className="text-right">가격</span>
    </div>
  )
}

export function RankingRow({ game }: { game: GameSummary }) {
  const name = gameName(game)
  const year = game.releaseDate?.slice(0, 4)
  // 새 필드가 없는 예전 API 응답(웹이 API보다 먼저 배포된 동안)에도 깨지지 않게 listGenres 가 빈 값으로 본다
  const genres = listGenres(game.genres).join(' · ')

  return (
    <Link
      to={`/games/${game.id}`}
      className={cn(
        ROW_GRID,
        'group transition-colors outline-none hover:bg-muted/50 focus-visible:ring-3 focus-visible:ring-ring focus-visible:ring-inset',
      )}
    >
      <span
        className={cn(
          'text-center font-heading text-lg font-semibold tabular-nums',
          isTopRank(game.rank) ? 'text-primary-text' : 'text-muted-foreground',
        )}
        title={storeRankTitle(game)}
      >
        {game.rank !== null ? (
          <>
            {game.rank}
            <span className="sr-only">위</span>
          </>
        ) : (
          '–'
        )}
      </span>

      <GameImage src={game.headerImageUrl} alt="" className="rounded-sm" zoomOnHover />

      <div className="min-w-0 space-y-1">
        <div className="flex min-w-0 items-baseline gap-2">
          <h2
            className="truncate font-heading font-semibold leading-snug transition-colors group-hover:text-primary-text"
            title={name}
          >
            {name}
          </h2>
          {year && <span className="shrink-0 text-xs text-muted-foreground">{year}</span>}
          {game.status === 'COLLECTING' && (
            <Badge variant="outline" className="shrink-0">
              수집 중
            </Badge>
          )}
        </div>

        {genres && <p className="truncate text-xs text-muted-foreground">{genres}</p>}
        <KoreanSupportText text={game.koreanTextSupported} voice={game.koreanVoiceSupported} />
      </div>

      <div className={RATING_GRID}>
        <div className="min-w-0 space-y-1">
          <div className="flex flex-nowrap items-center gap-2">
            <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} />
            <MetacriticScore score={game.metacriticScore} />
          </div>
          {game.totalReviews !== null && game.totalReviews > 0 && (
            <p className="text-xs text-muted-foreground tabular-nums">리뷰 {formatCount(game.totalReviews)}개</p>
          )}
        </div>
        <RankingAnalysisSlot totalPositive={game.totalPositive} totalNegative={game.totalNegative} />
      </div>

      <div className="text-right">
        <ListPrice price={game.price} free={game.free} layout="stacked" />
      </div>
    </Link>
  )
}

export function RankingRowSkeleton() {
  return (
    <div className={ROW_GRID}>
      <Skeleton className="mx-auto h-6 w-5" />
      <Skeleton className="aspect-[460/215] rounded-sm" />
      <div className="space-y-2">
        <Skeleton className="h-4 w-3/4" />
        <Skeleton className="h-3 w-1/2" />
        <Skeleton className="h-3 w-1/3" />
      </div>
      <div className={RATING_GRID}>
        <div className="space-y-2">
          <Skeleton className="h-5 w-24" />
          <Skeleton className="h-3 w-20" />
        </div>
        <Skeleton className="h-2 w-full" />
      </div>
      <div className="flex justify-end">
        <Skeleton className="h-4 w-16" />
      </div>
    </div>
  )
}
