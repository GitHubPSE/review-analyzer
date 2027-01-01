import { Link } from 'react-router'
import type { GameSummary } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Card } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { positiveRatio } from '@/lib/format'
import { cn } from '@/lib/utils'
import { AspectHighlightLine } from './AspectHighlightLine'
import { GameImage } from './GameImage'
import { gameName, isTopRank, storeRankTitle } from './gameText'
import { listGenres } from './genres'
import { KoreanSupportText } from './KoreanSupportText'
import { ListPrice } from './ListPrice'
import { MetacriticScore } from './MetacriticScore'
import { ReviewScoreBadge } from './ReviewScoreBadge'

/** 카드 본문. 줄을 위에서 아래로 쌓으므로 새 줄은 맨 아래에 더하면 된다 */
const CARD_BODY = 'flex flex-col gap-2 p-4'

/** 휴대폰·태블릿(lg 미만) 목록의 게임 1개. 큰 이미지 위에 순위, 아래에 이름 · 평가와 가격 · 강점과 약점 · 장르와 한국어 지원 */
export function RankingCard({ game }: { game: GameSummary }) {
  const genres = listGenres(game.genres).join(' · ')
  const ratio = positiveRatio(game.totalPositive, game.totalNegative)

  return (
    <Link
      to={`/games/${game.id}`}
      className="group block h-full rounded-xl outline-none focus-visible:ring-3 focus-visible:ring-ring"
    >
      <Card className="h-full gap-0 py-0">
        <div className="relative">
          <GameImage src={game.headerImageUrl} alt="" zoomOnHover />
          {game.rank !== null && (
            <span
              className={cn(
                'absolute top-2 left-2 inline-flex h-7 min-w-7 items-center justify-center rounded-md px-1.5 font-heading text-base font-bold tabular-nums shadow-sm',
                isTopRank(game.rank) ? 'bg-primary-text text-primary-foreground' : 'bg-background text-foreground',
              )}
              title={storeRankTitle(game)}
            >
              {game.rank}
              <span className="sr-only">위</span>
            </span>
          )}
        </div>

        <div className={CARD_BODY}>
          <div className="flex items-start justify-between gap-2">
            <h2 className="line-clamp-2 min-w-0 font-heading text-base leading-snug font-semibold break-words transition-colors group-hover:text-primary-text">
              {gameName(game)}
            </h2>
            {game.status === 'COLLECTING' && (
              <Badge variant="outline" className="shrink-0">
                수집 중
              </Badge>
            )}
          </div>

          {/* 평가 쪽에 가장 긴 등급 배지가 들어갈 폭(basis)이 남지 않으면 가격이 다음 줄 오른쪽 끝으로 내려간다 */}
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
            <div className="flex min-w-0 flex-1 basis-32 flex-wrap items-center gap-1.5">
              <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} />
              <MetacriticScore score={game.metacriticScore} showLabel={false} />
              {ratio !== null && <span className="text-xs text-muted-foreground tabular-nums">추천 {ratio}%</span>}
            </div>
            <div className="ml-auto shrink-0">
              <ListPrice price={game.price} free={game.free} layout="inline" />
            </div>
          </div>

          <AspectHighlightLine summary={game.aspectSummary} />

          {/* 좁으면 장르만 말줄임한다 */}
          <div className="flex min-w-0 text-xs text-muted-foreground">
            {genres && (
              <>
                <span className="truncate">{genres}</span>
                <span aria-hidden className="shrink-0 whitespace-pre">
                  {' · '}
                </span>
              </>
            )}
            <div className="shrink-0">
              <KoreanSupportText text={game.koreanTextSupported} voice={game.koreanVoiceSupported} />
            </div>
          </div>
        </div>
      </Card>
    </Link>
  )
}

export function RankingCardSkeleton() {
  return (
    <Card className="gap-0 py-0">
      <Skeleton className="aspect-[460/215] rounded-none" />
      <div className={CARD_BODY}>
        <Skeleton className="h-5 w-3/4" />
        <div className="flex justify-between gap-3">
          <Skeleton className="h-5 w-24" />
          <Skeleton className="h-5 w-16" />
        </div>
        <Skeleton className="h-4 w-2/3" />
      </div>
    </Card>
  )
}
