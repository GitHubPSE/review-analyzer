import { ExternalLink } from 'lucide-react'
import type { GameDetail } from '@/api/types'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { ChartRankBadge } from '@/features/games/ChartRankBadge'
import { GameImage } from '@/features/games/GameImage'
import { KoreanSupportBadges } from '@/features/games/KoreanSupportBadges'
import { formatCount } from '@/lib/format'
import { decodeHtmlEntities } from '@/lib/text'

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
        {game.rank !== null ? (
          <p className="flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
            <ChartRankBadge rank={game.rank} peakPlayers={game.chartPeakPlayers} />
            {game.chartPeakPlayers !== null && <span>최고 동시접속 {formatCount(game.chartPeakPlayers)}명</span>}
          </p>
        ) : game.free ? (
          <p className="text-sm text-muted-foreground">
            무료 게임은 목록(Steam 전 세계 동시접속 순위의 유료 게임)에 포함하지 않아 리뷰를 더 이상 갱신하지 않습니다.
          </p>
        ) : (
          <p className="text-sm text-muted-foreground">
            현재 Steam 전 세계 동시접속 순위 TOP 밖이라 목록에 보이지 않고, 리뷰는 더 이상 갱신하지 않습니다. 가격은
            계속 수집합니다.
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
