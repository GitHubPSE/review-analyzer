import type { Ref } from 'react'
import { ExternalLink } from 'lucide-react'
import type { GameDetail } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { gameName } from '@/features/games/gameText'
import { visibleGenres } from '@/features/games/genres'
import { KoreanSupportBadges } from '@/features/games/KoreanSupportBadges'
import { MetacriticScore } from '@/features/games/MetacriticScore'
import { PriceTag } from '@/features/games/PriceTag'
import { ReviewScoreBadge } from '@/features/games/ReviewScoreBadge'
import { StoreRankBadge } from '@/features/games/StoreRankBadge'
import { formatCount, formatLocalDate, formatRankedAt, positiveRatio } from '@/lib/format'
import { decodeHtmlEntities } from '@/lib/text'
import { companyText, featureNames, publisherText } from './gameFacts'
import { GameGallery } from './GameGallery'

/**
 * 머리 칸 배치. 데스크톱(md 이상)은 이미지 · 정보와 소개 · 가격(오른쪽).
 * 모바일은 작은 이미지 옆에 정보, 그 아래 소개(2줄까지), 맨 아래 가격 줄. 머리와 스켈레톤이 같은 값을 쓴다.
 */
const HEADER_GRID =
  "grid grid-cols-[120px_minmax(0,1fr)] gap-x-4 gap-y-3 [grid-template-areas:'image_info''desc_desc''price_price'] md:grid-cols-[240px_minmax(0,1fr)_auto] md:grid-rows-[auto_1fr] md:gap-x-6 md:[grid-template-areas:'image_info_price''image_desc_price'] lg:grid-cols-[300px_minmax(0,1fr)_auto]"

/** 상세 머리: 이미지와 스크린샷, 순위·이름·출시일·장르·개발사·플레이 방식·Steam 평가·메타크리틱·한국어 지원·소개, 가격과 상점 링크. 순위 안 게임용 */
export function GameInfo({ game, nameRef }: { game: GameDetail; nameRef?: Ref<HTMLHeadingElement> }) {
  return (
    <section className={HEADER_GRID}>
      <div className="min-w-0 [grid-area:image]">
        {/* 고른 그림이 다른 게임으로 이어지지 않게 게임마다 새로 만든다 */}
        <GameGallery
          key={game.id}
          name={gameName(game)}
          headerImageUrl={game.headerImageUrl}
          screenshots={game.screenshots}
        />
      </div>

      <div className="flex min-w-0 flex-col items-start gap-2 [grid-area:info]">
        {game.storeRank !== null && (
          <p className="flex flex-wrap items-center gap-x-2 gap-y-1 text-muted-foreground">
            <StoreRankBadge rank={game.storeRank} paidRank={game.paidRank} />
            {game.storeRankedAt && <span className="text-xs">{formatRankedAt(game.storeRankedAt)} 기준</span>}
          </p>
        )}
        <div className="flex flex-wrap items-center gap-2">
          <h1 ref={nameRef} className="font-heading text-lg font-bold tracking-tight md:text-2xl">
            {gameName(game)}
          </h1>
          {game.status === 'COLLECTING' && <Badge variant="outline">수집 중</Badge>}
          {game.comingSoon && <Badge variant="secondary">출시 예정</Badge>}
        </div>
        <p className="text-sm">
          <span className="text-muted-foreground">출시일 </span>
          {game.releaseDateText ?? '-'}
        </p>
        <GameFacts game={game} />
        <SteamRating game={game} />
        <KoreanSupportBadges text={game.koreanTextSupported} voice={game.koreanVoiceSupported} />
      </div>

      {game.shortDescription && (
        <p className="line-clamp-2 text-sm leading-relaxed text-muted-foreground [grid-area:desc] md:line-clamp-none">
          {decodeHtmlEntities(game.shortDescription)}
        </p>
      )}

      <div className="flex flex-wrap items-center justify-between gap-3 border-t pt-3 [grid-area:price] md:flex-col md:flex-nowrap md:items-end md:justify-start md:border-t-0 md:pt-0">
        <div className="flex flex-col gap-1 md:items-end">
          <PriceTag price={game.price} free={game.free} size="lg" />
          {game.price && !game.free && (
            <p className="text-xs text-muted-foreground">
              {formatLocalDate(game.price.collectedDate)} 기준 · Steam 한국 상점
            </p>
          )}
        </div>
        <Button variant="outline" asChild>
          <a href={game.storeUrl} target="_blank" rel="noopener noreferrer">
            Steam 상점에서 보기
            <ExternalLink data-icon="inline-end" aria-hidden />
          </a>
        </Button>
      </div>
    </section>
  )
}

/** 장르·개발사·배급사·플레이 방식을 작은 글씨로. 값이 없는 것은 빼고, 모두 없으면 그리지 않는다 */
function GameFacts({ game }: { game: GameDetail }) {
  const facts = [
    { term: '장르', text: visibleGenres(game.genres).join(' · ') },
    { term: '개발사', text: companyText(game.developers) },
    { term: '배급사', text: publisherText(game.developers, game.publishers) },
    { term: '플레이', text: featureNames(game.features).join(' · ') },
  ].filter((fact) => fact.text)
  if (facts.length === 0) return null
  return (
    <dl className="flex max-w-full flex-wrap gap-x-3 gap-y-1 text-xs">
      {facts.map((fact) => (
        <div key={fact.term} className="flex min-w-0 gap-1">
          <dt className="shrink-0 text-muted-foreground">{fact.term}</dt>
          <dd className="min-w-0 wrap-break-word">{fact.text}</dd>
        </div>
      ))}
    </dl>
  )
}

/** Steam 사용자 평가 한 줄: 등급 배지 · 메타크리틱(있을 때) · 긍정 %, 그 옆에 작은 글자로 기준과 추천·비추천 수(좁으면 덩어리 사이에서만 줄바꿈) */
function SteamRating({ game }: { game: GameDetail }) {
  const ratio = positiveRatio(game.totalPositive, game.totalNegative)
  return (
    <p className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm">
      <span className="sr-only">Steam 사용자 평가 </span>
      <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} />
      <MetacriticScore score={game.metacriticScore ?? null} />
      {ratio !== null && (
        <>
          <span>
            긍정 <span className="font-semibold tabular-nums">{ratio}%</span>
          </span>
          <span className="text-xs text-muted-foreground tabular-nums">
            <span className="whitespace-nowrap">모든 언어 기준 ·</span>{' '}
            <span className="whitespace-nowrap">추천 {formatCount(game.totalPositive ?? 0)} ·</span>{' '}
            <span className="whitespace-nowrap">비추천 {formatCount(game.totalNegative ?? 0)}</span>
          </span>
        </>
      )}
    </p>
  )
}

export function GameInfoSkeleton() {
  return (
    <div className={HEADER_GRID}>
      <Skeleton className="aspect-[460/215] rounded-lg [grid-area:image] md:rounded-xl" />
      <div className="space-y-3 [grid-area:info]">
        <Skeleton className="h-5 w-40" />
        <Skeleton className="h-7 w-2/3" />
        <Skeleton className="h-4 w-1/2" />
        <Skeleton className="h-5 w-3/4" />
      </div>
      <div className="space-y-2 [grid-area:desc]">
        <Skeleton className="h-4 w-full" />
        <Skeleton className="h-4 w-5/6" />
      </div>
      <div className="flex items-center justify-between gap-3 [grid-area:price] md:flex-col md:items-end md:justify-start">
        <Skeleton className="h-8 w-28" />
        <Skeleton className="h-9 w-40" />
      </div>
    </div>
  )
}
