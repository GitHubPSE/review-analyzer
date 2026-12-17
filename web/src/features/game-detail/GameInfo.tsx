import { ExternalLink } from 'lucide-react'
import type { GameDetail } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { GameImage } from '@/features/games/GameImage'
import { KoreanSupportBadges } from '@/features/games/KoreanSupportBadges'
import { StoreRankBadge } from '@/features/games/StoreRankBadge'
import { formatRankedAt } from '@/lib/format'
import { decodeHtmlEntities } from '@/lib/text'

/** 상세 머리: 이미지, 이름, 순위(무료 포함·유료)와 기준 시각, 소개, 출시일, 한국어 지원, 상점 링크. 순위 안 게임용 */
export function GameInfo({ game }: { game: GameDetail }) {
  return (
    <section className="grid gap-6 md:grid-cols-[minmax(0,460px)_1fr]">
      <GameImage src={game.headerImageUrl} alt="" className="rounded-xl" />
      <div className="flex flex-col gap-3">
        <div className="flex flex-wrap items-center gap-2">
          <h1 className="font-heading text-2xl font-bold tracking-tight">
            {game.name ? decodeHtmlEntities(game.name) : `Steam 앱 ${game.steamAppId}`}
          </h1>
          {game.status === 'COLLECTING' && <Badge variant="outline">수집 중</Badge>}
          {game.comingSoon && <Badge variant="secondary">출시 예정</Badge>}
        </div>
        {game.storeRank !== null && (
          <p className="flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
            <StoreRankBadge rank={game.storeRank} paidRank={game.paidRank} />
            {game.storeRankedAt && <span className="text-xs">{formatRankedAt(game.storeRankedAt)} 기준</span>}
          </p>
        )}
        {game.shortDescription && (
          <p className="text-sm leading-relaxed text-muted-foreground">{decodeHtmlEntities(game.shortDescription)}</p>
        )}
        <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
          <dt className="text-muted-foreground">출시일</dt>
          <dd>{game.releaseDateText ?? '-'}</dd>
        </dl>
        <KoreanSupportBadges text={game.koreanTextSupported} voice={game.koreanVoiceSupported} />
        <div className="mt-auto pt-2">
          <Button variant="outline" asChild>
            <a href={game.storeUrl} target="_blank" rel="noopener noreferrer">
              Steam 상점에서 보기
              <ExternalLink data-icon="inline-end" aria-hidden />
            </a>
          </Button>
        </div>
      </div>
    </section>
  )
}
