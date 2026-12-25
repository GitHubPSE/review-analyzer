import { Link } from 'react-router'
import type { GameSummary } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCount } from '@/lib/format'
import { decodeHtmlEntities } from '@/lib/text'
import { cn } from '@/lib/utils'
import { GameImage } from './GameImage'
import { listGenres } from './genres'
import { KoreanSupportText } from './KoreanSupportText'
import { ListPrice } from './ListPrice'
import { MetacriticScore } from './MetacriticScore'
import { RankingAnalysisSlot } from './RankingAnalysisSlot'
import { ReviewScoreBadge } from './ReviewScoreBadge'

/**
 * 순위표 칸 배치. 모바일은 순위 · 이미지 · 내용, 데스크톱(lg)은 순위 · 이미지 · 게임 · 평가 · 가격.
 * 머리줄·줄·스켈레톤이 같은 값을 써야 칸이 맞는다. 평가 칸 너비는 항목 분석이 붙어도 그대로 쓴다.
 */
const ROW_GRID =
  'grid grid-cols-[2.25rem_88px_minmax(0,1fr)] items-center gap-3 px-3 py-3 lg:grid-cols-[3rem_120px_250px_minmax(0,1fr)_104px] lg:gap-4 lg:px-4'
/**
 * 평가 칸 안쪽: 왼쪽 Steam 평가 + 메타크리틱(고정 폭), 오른쪽 분석 자리.
 * 왼쪽 폭은 가장 긴 등급("압도적으로 긍정적") 배지와 메타크리틱 상자가 한 줄에 들어가는 만큼이다.
 */
const RATING_GRID = 'grid grid-cols-[230px_minmax(0,1fr)] items-center gap-4'

/** 데스크톱 열 머리줄. 내용은 각 줄이 스스로 읽히므로 화면 읽기에서는 뺀다 */
export function RankingHeader() {
  return (
    <div aria-hidden className={cn(ROW_GRID, 'hidden py-2 text-xs text-muted-foreground lg:grid')}>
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
  const name = game.name ? decodeHtmlEntities(game.name) : `Steam 앱 ${game.steamAppId}`
  const year = game.releaseDate?.slice(0, 4)
  // 새 필드가 없는 예전 API 응답(웹이 API보다 먼저 배포된 동안)에도 깨지지 않게 listGenres 가 빈 값으로 본다
  const genres = listGenres(game.genres).join(' · ')
  const topThree = game.rank !== null && game.rank <= 3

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
          'text-center font-heading text-xl font-bold tabular-nums lg:text-2xl',
          topThree ? 'text-primary' : 'text-foreground',
        )}
        title={
          game.storeRank !== null && game.storeRank !== game.rank ? `Steam 최고 인기 ${game.storeRank}위` : undefined
        }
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

      <GameImage src={game.headerImageUrl} alt="" className="rounded-sm" />

      <div className="min-w-0 space-y-1">
        <div className="flex min-w-0 items-baseline gap-2">
          <h2
            className="truncate font-heading font-semibold leading-snug transition-colors group-hover:text-primary-text"
            title={name}
          >
            {name}
          </h2>
          {year && <span className="hidden shrink-0 text-xs text-muted-foreground lg:inline">{year}</span>}
          {game.status === 'COLLECTING' && (
            <Badge variant="outline" className="shrink-0">
              수집 중
            </Badge>
          )}
        </div>

        {/* 데스크톱: 장르, 한국어 지원 */}
        {genres && <p className="hidden truncate text-xs text-muted-foreground lg:block">{genres}</p>}
        <div className="hidden lg:block">
          <KoreanSupportText text={game.koreanTextSupported} voice={game.koreanVoiceSupported} />
        </div>

        {/* 모바일: Steam 평가 + 메타크리틱, 가격 */}
        <div className="flex min-w-0 flex-wrap items-center gap-1.5 lg:hidden">
          <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} />
          <MetacriticScore score={game.metacriticScore} showLabel={false} />
        </div>
        <div className="lg:hidden">
          <ListPrice price={game.price} free={game.free} layout="inline" />
        </div>
      </div>

      <div className={cn(RATING_GRID, 'hidden lg:grid')}>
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

      <div className="hidden text-right lg:block">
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
      <div className={cn(RATING_GRID, 'hidden lg:grid')}>
        <div className="space-y-2">
          <Skeleton className="h-5 w-24" />
          <Skeleton className="h-3 w-20" />
        </div>
        <Skeleton className="h-2 w-full" />
      </div>
      <div className="hidden justify-end lg:flex">
        <Skeleton className="h-4 w-16" />
      </div>
    </div>
  )
}
