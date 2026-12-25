import { useQuery } from '@tanstack/react-query'
import { aspectSummaryQuery } from '@/api/queries'
import type { AspectSummary, RatingAspectStat } from '@/api/types'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { SCORE_TONE_CLASS } from '@/features/games/scoreTone'
import { formatCount, formatInstantDate } from '@/lib/format'
import { cn } from '@/lib/utils'
import { aspectLabelText, aspectLabelTone, formatPercent, presentRatingAspects, RATING_ASPECTS } from './aspects'

/**
 * 항목별 리뷰 분석. 항목마다 등급(API 라벨)과 긍정 비율 막대를 보여 준다.
 * 등급을 정할 만큼 리뷰가 없으면(라벨 null) "리뷰 부족"으로 회색 표시하고, 위치는 바꾸지 않는다.
 * 게임 상세 조회가 성공한 뒤에만 그려지므로, 없는 게임(404)은 상세 페이지가 먼저 처리한다.
 */
export function AspectAnalysisSection({ gameId }: { gameId: number }) {
  const query = useQuery(aspectSummaryQuery(gameId))
  const analyzed = query.data !== undefined && query.data.analyzedReviewCount > 0

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>항목별 리뷰 분석</h2>
        </CardTitle>
        <CardDescription>리뷰가 게임의 각 부분을 어떻게 평가했는지 항목별로 정리했어요.</CardDescription>
      </CardHeader>
      <CardContent>
        {query.isPending ? (
          <AspectSkeleton />
        ) : query.isError ? (
          <ErrorMessage error={query.error} onRetry={() => query.refetch()} />
        ) : (
          <AspectList summary={query.data} />
        )}
      </CardContent>
      <CardFooter className="flex-col items-start gap-1 text-xs text-muted-foreground">
        {analyzed && (
          <p>
            분석 리뷰 {formatCount(query.data.analyzedReviewCount)}건
            {query.data.lastAnalyzedAt && ` · 마지막 분석 ${formatInstantDate(query.data.lastAnalyzedAt)}`}
          </p>
        )}
        <p>Steam 사용자 리뷰를 로컬 LLM으로 분석한 결과입니다.</p>
        <p>등급 이름과 비율은 Steam 평가 기준을 빌렸어요.</p>
      </CardFooter>
    </Card>
  )
}

/**
 * 한 항목 = 두 층. 위: 이름 · 등급 배지 · 긍정 %, 아래: 막대 · 언급 수.
 * 설명이 있는 항목은 이름 줄 바로 아래에 전체 폭으로 한 줄을 더한다(없으면 그 줄은 생기지 않는다).
 * "리뷰 부족" 행은 막대가 없어 한 층(이름 · 배지 · 언급 수)으로 둔다. 가운데 열이 남는 폭을 가져가 막대가 넓어진다.
 */
const GRID_BASE = 'grid grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-x-3 gap-y-1.5'
const ROW_GRID = `${GRID_BASE} [grid-template-areas:'name_badge_rate''bar_bar_mention']`
const ROW_GRID_HINT = `${GRID_BASE} [grid-template-areas:'name_badge_rate''hint_hint_hint''bar_bar_mention']`
const SHORT_ROW_GRID = `${GRID_BASE} [grid-template-areas:'name_badge_mention']`
const SHORT_ROW_GRID_HINT = `${GRID_BASE} [grid-template-areas:'name_badge_mention''hint_hint_hint']`

function AspectList({ summary }: { summary: AspectSummary }) {
  const aspects = presentRatingAspects(summary.aspects)
  if (summary.analyzedReviewCount === 0 || aspects.length === 0) {
    return <p className="py-6 text-center text-sm text-muted-foreground">아직 분석된 리뷰가 없어요</p>
  }
  return (
    <ul className="divide-y">
      {aspects.map((aspect) => (
        <AspectRow key={aspect.key} name={aspect.label} hint={aspect.hint} stat={aspect.stat} />
      ))}
    </ul>
  )
}

function AspectRow({ name, hint, stat }: { name: string; hint?: string; stat: RatingAspectStat }) {
  const rated = stat.label !== null
  // 모르는 라벨이면 null. 배지만 비우고 비율·막대·언급 수는 그대로 보여 준다
  const labelText = aspectLabelText(stat.label)
  const grid = rated ? (hint ? ROW_GRID_HINT : ROW_GRID) : hint ? SHORT_ROW_GRID_HINT : SHORT_ROW_GRID
  return (
    <li className={cn(grid, '-mx-2 rounded-md px-2 py-2.5 transition-colors hover:bg-muted/50')}>
      <span
        className={cn('text-sm font-medium whitespace-nowrap [grid-area:name]', !rated && 'text-muted-foreground')}
      >
        {name}
      </span>
      {hint && <span className="text-xs break-keep text-muted-foreground [grid-area:hint]">{hint}</span>}
      <span className="justify-self-start [grid-area:badge]">
        {rated ? (
          labelText && (
            <Badge variant="secondary" className={SCORE_TONE_CLASS[aspectLabelTone(stat.label)]}>
              {labelText}
            </Badge>
          )
        ) : (
          // 흰 바탕 + 회색 글자(4.7:1). 회색 바탕 배지는 작은 글자 대비가 4.5:1 에 못 미친다
          <Badge variant="outline" className="text-muted-foreground">
            {labelText}
          </Badge>
        )}
      </span>
      {rated && (
        <>
          <span className="text-right text-sm whitespace-nowrap [grid-area:rate]">
            <span className="text-xs text-muted-foreground">긍정 </span>
            <span className="font-semibold tabular-nums">{formatPercent(stat.positiveRate)}</span>
          </span>
          <div
            className="h-2 overflow-hidden rounded-full bg-red-200 [grid-area:bar]"
            role="img"
            aria-label={`긍정 ${formatPercent(stat.positiveRate)}, 부정 ${formatPercent(round1(100 - stat.positiveRate))}`}
          >
            <div className="h-full bg-sky-500" style={{ width: `${stat.positiveRate}%` }} />
          </div>
        </>
      )}
      <span
        className="text-right text-xs whitespace-nowrap text-muted-foreground tabular-nums [grid-area:mention]"
        title={`분석 리뷰 중 ${formatPercent(stat.mentionRate)}`}
      >
        언급 {formatCount(stat.mentionCount)}건
      </span>
    </li>
  )
}

function round1(value: number): number {
  return Math.round(value * 10) / 10
}

function AspectSkeleton() {
  return (
    <div className="space-y-4" aria-busy="true" aria-label="불러오는 중">
      {RATING_ASPECTS.map((aspect) => (
        <div key={aspect.key} className="space-y-2">
          <Skeleton className="h-4 w-1/2" />
          <Skeleton className="h-2 w-full" />
        </div>
      ))}
    </div>
  )
}
