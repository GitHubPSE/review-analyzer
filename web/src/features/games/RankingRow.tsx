import { Link } from 'react-router'
import type { GameSummary } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCount, positiveRatio } from '@/lib/format'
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
 * 머리줄·줄·스켈레톤이 같은 값을 써야 칸이 맞는다. 평가 칸은 항목 이름 8개가 들어가게 게임 칸보다 넓다.
 */
const ROW_GRID =
  'grid grid-cols-[2.5rem_120px_minmax(0,1fr)_minmax(0,2.6fr)_120px] items-center gap-4 px-4 py-3'
/**
 * 평가 칸 안쪽: 왼쪽 Steam 평가 + 메타크리틱(고정 폭), 오른쪽 항목별 평가.
 * 왼쪽은 좁게 두고, 한 줄에 들어가지 않는 것(메타크리틱 상자, 리뷰 수)은 다음 줄로 내린다.
 */
const RATING_GRID = 'grid grid-cols-[150px_minmax(0,1fr)] items-center gap-4'

/** 열 머리줄. 내용은 각 줄이 스스로 읽히므로 화면 읽기에서는 뺀다 */
export function RankingHeader() {
  return (
    <div aria-hidden className={cn(ROW_GRID, 'py-2 text-xs text-muted-foreground')}>
      <span className="text-center">순위</span>
      <span />
      <span>게임</span>
      <span className={RATING_GRID}>
        <span>Steam 평가 · 메타크리틱</span>
        <span>항목별 평가 (AI 리뷰 분석)</span>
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
  const ratio = positiveRatio(game.totalPositive, game.totalNegative)
  const hasReviews = game.totalReviews !== null && game.totalReviews > 0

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
          <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
            <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} />
            <MetacriticScore score={game.metacriticScore} showLabel={false} />
          </div>
          {(ratio !== null || hasReviews) && (
            <p className="flex flex-wrap gap-x-1 text-xs whitespace-nowrap text-muted-foreground tabular-nums">
              {ratio !== null && (
                <span>
                  추천 {ratio}%{hasReviews && ' ·'}
                </span>
              )}
              {hasReviews && <span>리뷰 {formatCount(game.totalReviews ?? 0)}개</span>}
            </p>
          )}
        </div>
        <RankingAnalysisSlot summary={game.aspectSummary} />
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
        <div className="space-y-2">
          <Skeleton className="h-5 w-full" />
          <Skeleton className="h-3 w-1/2" />
        </div>
      </div>
      <div className="flex justify-end">
        <Skeleton className="h-4 w-16" />
      </div>
    </div>
  )
}
