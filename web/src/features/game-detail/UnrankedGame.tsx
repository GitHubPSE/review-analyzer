import { ArrowLeft, ExternalLink } from 'lucide-react'
import { Link } from 'react-router'
import type { GameDetail } from '@/api/types'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { GameImage } from '@/features/games/GameImage'
import { KoreanSupportBadges } from '@/features/games/KoreanSupportBadges'
import { formatRankedAt } from '@/lib/format'
import { decodeHtmlEntities } from '@/lib/text'

/**
 * 오늘 순위에서 빠진 게임(ranked=false)의 안내 화면. 상세 대신 바뀌지 않는 정보만 보여 준다.
 * 순위 밖 게임은 가격·평가·리뷰를 갱신하지 않아 오래된 값을 오늘 값처럼 보여 주지 않으려고 그 섹션은 그리지 않는다
 */
export function UnrankedGame({ game }: { game: GameDetail }) {
  return (
    <>
      {/* 바뀌지 않는 안내라 급한 경고(alert)가 아니라 status 로 읽히게 한다 */}
      <Alert role="status">
        <AlertTitle>오늘 순위에서 빠진 게임</AlertTitle>
        <AlertDescription>
          {game.storeRankedAt && `${formatRankedAt(game.storeRankedAt)} 순위까지 Steam 최고 인기에 들어 있었어요. `}
          순위 밖 게임은 가격·평가·리뷰를 더 이상 갱신하지 않아 보여 드리지 않아요.
        </AlertDescription>
        {/* 설명 안의 링크 밑줄 스타일을 받지 않도록 버튼은 설명 밖에 둔다 */}
        <div className="mt-2">
          <Button variant="outline" size="sm" asChild>
            <Link to="/">
              <ArrowLeft data-icon="inline-start" aria-hidden />
              목록으로
            </Link>
          </Button>
        </div>
      </Alert>
      <section className="grid gap-6 md:grid-cols-[minmax(0,460px)_1fr]">
        <GameImage src={game.headerImageUrl} alt="" className="rounded-xl" />
        <div className="flex flex-col gap-3">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="font-heading text-2xl font-bold tracking-tight">
              {game.name ? decodeHtmlEntities(game.name) : `Steam 앱 ${game.steamAppId}`}
            </h1>
            {game.free && <Badge variant="secondary">무료</Badge>}
          </div>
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
    </>
  )
}
