import { Link } from 'react-router'
import type { GameSummary } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCount } from '@/lib/format'
import { decodeHtmlEntities } from '@/lib/text'
import { GameImage } from './GameImage'
import { KoreanSupportBadges } from './KoreanSupportBadges'
import { PriceTag } from './PriceTag'
import { ReviewScoreBadge } from './ReviewScoreBadge'
import { StoreRankBadge } from './StoreRankBadge'

export function GameCard({ game }: { game: GameSummary }) {
  const name = game.name ? decodeHtmlEntities(game.name) : `Steam 앱 ${game.steamAppId}`

  return (
    <Link
      to={`/games/${game.id}`}
      className="group block rounded-xl focus-visible:ring-3 focus-visible:ring-ring/50 focus-visible:outline-none"
    >
      <Card className="h-full gap-0 overflow-hidden py-0 transition-shadow group-hover:shadow-md">
        <div className="relative">
          <GameImage src={game.headerImageUrl} alt="" />
          {game.rank !== null && (
            <StoreRankBadge
              rank={game.rank}
              title={
                game.storeRank !== null && game.storeRank !== game.rank
                  ? `Steam 최고 인기 ${game.storeRank}위`
                  : undefined
              }
              className="absolute top-2 left-2 shadow-sm"
              compact
            />
          )}
        </div>
        <CardContent className="flex flex-1 flex-col gap-3 p-4">
          <div className="flex items-start justify-between gap-2">
            <h2 className="line-clamp-2 min-h-[2lh] font-heading font-semibold leading-snug">{name}</h2>
            {game.status === 'COLLECTING' && (
              <Badge variant="outline" className="shrink-0">
                수집 중
              </Badge>
            )}
          </div>
          <div className="flex flex-nowrap items-center gap-2 overflow-hidden text-sm whitespace-nowrap">
            <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} />
            {game.totalReviews !== null && game.totalReviews > 0 && (
              <span className="text-xs text-muted-foreground">리뷰 {formatCount(game.totalReviews)}개</span>
            )}
          </div>
          <KoreanSupportBadges text={game.koreanTextSupported} voice={game.koreanVoiceSupported} compact />
          <div className="mt-auto pt-1">
            <PriceTag price={game.price} free={game.free} />
          </div>
        </CardContent>
      </Card>
    </Link>
  )
}

export function GameCardSkeleton() {
  return (
    <Card className="gap-0 overflow-hidden py-0">
      <Skeleton className="aspect-[460/215] rounded-none" />
      <CardContent className="space-y-3 p-4">
        <Skeleton className="h-5 w-3/4" />
        <Skeleton className="h-5 w-1/2" />
        <Skeleton className="h-5 w-2/3" />
        <Skeleton className="h-5 w-1/3" />
      </CardContent>
    </Card>
  )
}
