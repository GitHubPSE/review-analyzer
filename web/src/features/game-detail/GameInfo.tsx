import type { Ref } from 'react'
import { ExternalLink } from 'lucide-react'
import type { GameDetail } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { gameName } from '@/features/games/gameText'
import { visibleGenres } from '@/features/games/genres'
import { KoreanSupportBadges } from '@/features/games/KoreanSupportBadges'
import { KoreanSupportText } from '@/features/games/KoreanSupportText'
import { MetacriticScore } from '@/features/games/MetacriticScore'
import { PriceTag } from '@/features/games/PriceTag'
import { ReviewScoreBadge } from '@/features/games/ReviewScoreBadge'
import { StoreRankBadge } from '@/features/games/StoreRankBadge'
import { formatCount, formatLocalDate, formatRankedAt, positiveRatio } from '@/lib/format'
import { decodeHtmlEntities } from '@/lib/text'
import { cn } from '@/lib/utils'
import { companyText, featureNames, publisherText } from './gameFacts'
import { GameGallery } from './GameGallery'
import { MobilePrice } from './MobilePrice'

/**
 * 머리 칸 배치. 데스크톱(md 이상)은 이미지 · 정보와 소개 · 가격(오른쪽).
 * 모바일은 한 열로 이미지 · 정보 · 소개(2줄까지) · 가격 줄. 머리와 스켈레톤이 같은 값을 쓴다.
 * 배지 색이 페이지 바탕에 묻히지 않게 흰 카드에 넣는다. 모바일은 목록 카드처럼 이미지를 카드 끝까지 붙이고 나머지만 안쪽 여백을 준다.
 */
const HEADER_GRID =
  "grid grid-cols-[minmax(0,1fr)] gap-y-2 rounded-xl border bg-card pb-3 md:p-5 [grid-template-areas:'image''info''desc''price'] md:grid-cols-[240px_minmax(0,1fr)_auto] md:grid-rows-[auto_1fr] md:gap-x-6 md:gap-y-3 md:[grid-template-areas:'image_info_price''image_desc_price'] lg:grid-cols-[300px_minmax(0,1fr)_auto]"

/** 상세 머리: 이미지와 스크린샷, 순위·이름·출시일·장르·개발사·플레이 방식·Steam 평가·메타크리틱·한국어 지원·소개, 가격과 상점 링크. 순위 안 게임용.
 * 모바일에서 읽는 순서대로 쓰고, 데스크톱의 순서(출시일 · 정보 · 평가 · 한국어 지원)는 order 로 맞춘다.
 * 폭에 따라 모양이 다른 것은 안 쓰는 쪽을 display:none 으로 숨겨 화면 읽기가 두 번 읽지 않는다 */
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

      <div className="flex min-w-0 flex-col items-start gap-1.5 px-4 [grid-area:info] md:gap-2 md:px-0">
        {game.storeRank !== null && (
          <p className="flex flex-wrap items-center gap-x-2 gap-y-1 text-muted-foreground">
            <StoreRankBadge rank={game.storeRank} paidRank={game.paidRank} />
            {game.storeRankedAt && <span className="hidden text-xs md:inline">{formatRankedAt(game.storeRankedAt)} 기준</span>}
          </p>
        )}
        <div className="flex flex-wrap items-center gap-2">
          <h1 ref={nameRef} className="font-heading text-xl leading-snug font-bold tracking-tight md:text-2xl">
            {gameName(game)}
          </h1>
          {game.status === 'COLLECTING' && <Badge variant="outline">수집 중</Badge>}
          {game.comingSoon && <Badge variant="secondary">출시 예정</Badge>}
        </div>
        <SteamRating game={game} />
        <p className="hidden text-sm md:order-1 md:block">
          <span className="text-muted-foreground">출시일 </span>
          {game.releaseDateText ?? '-'}
        </p>
        <GameFacts game={game} />
        <div className="hidden md:order-4 md:block">
          <KoreanSupportBadges text={game.koreanTextSupported} voice={game.koreanVoiceSupported} />
        </div>
      </div>

      {game.shortDescription && (
        <p className="mx-4 line-clamp-2 text-sm leading-relaxed text-muted-foreground [grid-area:desc] md:mx-0 md:line-clamp-none">
          {decodeHtmlEntities(game.shortDescription)}
        </p>
      )}

      <div className="mx-4 flex flex-wrap items-center justify-between gap-3 border-t pt-2 [grid-area:price] md:mx-0 md:flex-col md:flex-nowrap md:items-end md:justify-start md:border-t-0 md:pt-0">
        <div className="md:hidden">
          <MobilePrice price={game.price} free={game.free} />
        </div>
        <div className="hidden flex-col gap-1 md:flex md:items-end">
          <PriceTag price={game.price} free={game.free} size="lg" />
          {game.price && !game.free && (
            <p className="text-xs text-muted-foreground">
              {formatLocalDate(game.price.collectedDate)} 기준 · Steam 한국 상점
            </p>
          )}
        </div>
        <Button variant="outline" asChild>
          <a href={game.storeUrl} target="_blank" rel="noopener noreferrer">
            {/* 모바일은 "Steam 상점"만 보이고, 화면 읽기는 전체 문구를 읽는다 */}
            <span>
              Steam 상점<span className="max-md:sr-only">에서 보기</span>
            </span>
            <ExternalLink data-icon="inline-end" aria-hidden />
          </a>
        </Button>
      </div>
    </section>
  )
}

/**
 * 장르·개발사·배급사·플레이 방식을 작은 글씨로. 값이 없는 것은 뺀다.
 * 모바일은 출시일과 한국어 지원도 여기에 이어 쓴다(데스크톱은 따로 한 줄씩).
 */
function GameFacts({ game }: { game: GameDetail }) {
  const facts = [
    { term: '장르', text: visibleGenres(game.genres).join(' · ') },
    { term: '개발사', text: companyText(game.developers) },
    { term: '배급사', text: publisherText(game.developers, game.publishers) },
    { term: '플레이', text: featureNames(game.features).join(' · ') },
  ].filter((fact) => fact.text)
  return (
    <div
      className={cn(
        'flex max-w-full flex-wrap gap-x-3 gap-y-1 text-xs md:order-2',
        // 데스크톱에서 보여 줄 것이 없으면 빈 줄 간격도 남기지 않는다
        facts.length === 0 && 'md:hidden',
      )}
    >
      <dl className="contents">
        {game.releaseDateText && <Fact term="출시일" text={game.releaseDateText} className="md:hidden" />}
        {facts.map((fact) => (
          <Fact key={fact.term} term={fact.term} text={fact.text} />
        ))}
      </dl>
      <div className="md:hidden">
        <KoreanSupportText text={game.koreanTextSupported} voice={game.koreanVoiceSupported} />
      </div>
    </div>
  )
}

function Fact({ term, text, className }: { term: string; text: string | null; className?: string }) {
  return (
    <div className={cn('flex min-w-0 gap-1', className)}>
      <dt className="shrink-0 text-muted-foreground">{term}</dt>
      <dd className="min-w-0 wrap-break-word">{text}</dd>
    </div>
  )
}

/**
 * Steam 사용자 평가 한 줄: 등급 배지 · 메타크리틱(있을 때) · 긍정 %, 그 옆에 작은 글자로 기준과 추천·비추천 수
 * (좁으면 덩어리 사이에서만 줄바꿈). 모바일은 메타크리틱 글자를 빼고, 작은 글자는 리뷰 수만 둔다.
 */
function SteamRating({ game }: { game: GameDetail }) {
  const ratio = positiveRatio(game.totalPositive, game.totalNegative)
  return (
    <p className="flex flex-wrap items-center gap-x-2 gap-y-1 text-sm md:order-3">
      <span className="sr-only">Steam 사용자 평가 </span>
      <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} />
      {game.metacriticScore != null && (
        <>
          <span className="inline-flex md:hidden">
            <MetacriticScore score={game.metacriticScore} showLabel={false} />
          </span>
          <span className="hidden md:inline-flex">
            <MetacriticScore score={game.metacriticScore} />
          </span>
        </>
      )}
      {ratio !== null && (
        <>
          <span>
            긍정 <span className="font-semibold tabular-nums">{ratio}%</span>
          </span>
          <span className="hidden text-xs text-muted-foreground tabular-nums md:inline">
            <span className="whitespace-nowrap">모든 언어 기준 ·</span>{' '}
            <span className="whitespace-nowrap">추천 {formatCount(game.totalPositive ?? 0)} ·</span>{' '}
            <span className="whitespace-nowrap">비추천 {formatCount(game.totalNegative ?? 0)}</span>
          </span>
        </>
      )}
      {game.totalReviews !== null && game.totalReviews > 0 && (
        <span className="text-xs text-muted-foreground tabular-nums md:hidden">
          리뷰 {formatCount(game.totalReviews)}개
        </span>
      )}
    </p>
  )
}

export function GameInfoSkeleton() {
  return (
    <div className={HEADER_GRID}>
      <div className="space-y-2 [grid-area:image]">
        <Skeleton className="aspect-[460/215] rounded-t-xl rounded-b-none md:rounded-xl" />
        <Skeleton className="mx-4 h-13.5 rounded-md md:mx-0" />
      </div>
      <div className="space-y-1.5 px-4 [grid-area:info] md:space-y-3 md:px-0">
        <Skeleton className="h-5 w-40" />
        <Skeleton className="h-7 w-2/3" />
        <Skeleton className="h-5 w-3/4" />
        <Skeleton className="h-9 w-full md:h-4 md:w-1/2" />
      </div>
      <div className="space-y-2 px-4 [grid-area:desc] md:px-0">
        <Skeleton className="h-4 w-full" />
        <Skeleton className="h-4 w-5/6" />
      </div>
      <div className="mx-4 flex items-center justify-between gap-3 border-t pt-2 [grid-area:price] md:mx-0 md:flex-col md:items-end md:justify-start md:border-t-0 md:pt-0">
        <Skeleton className="h-8 w-28" />
        <Skeleton className="h-9 w-40" />
      </div>
    </div>
  )
}
