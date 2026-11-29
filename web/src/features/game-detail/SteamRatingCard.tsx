import type { GameDetail } from '@/api/types'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { ReviewScoreBadge } from '@/features/games/ReviewScoreBadge'
import { formatCount, positiveRatio } from '@/lib/format'

/** Steam 사용자 평가 요약(전체 언어 기준) */
export function SteamRatingCard({ game }: { game: GameDetail }) {
  const ratio = positiveRatio(game.totalPositive, game.totalNegative)

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>Steam 사용자 평가</h2>
        </CardTitle>
        <CardDescription>모든 언어의 리뷰 기준</CardDescription>
      </CardHeader>
      <CardContent className="space-y-3">
        <div className="flex flex-wrap items-baseline gap-2">
          <ReviewScoreBadge score={game.reviewScore} label={game.reviewScoreLabel} className="text-sm" />
          {ratio !== null && <span className="text-sm text-muted-foreground">긍정 {ratio}%</span>}
        </div>
        {ratio !== null && (
          <>
            <div
              className="h-2 overflow-hidden rounded-full bg-red-200"
              role="img"
              aria-label={`긍정 ${ratio}%, 부정 ${100 - ratio}%`}
            >
              <div className="h-full bg-sky-500" style={{ width: `${ratio}%` }} />
            </div>
            <p className="text-xs text-muted-foreground">
              추천 {formatCount(game.totalPositive ?? 0)} · 비추천 {formatCount(game.totalNegative ?? 0)}
            </p>
          </>
        )}
      </CardContent>
    </Card>
  )
}
