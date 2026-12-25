import { useQuery } from '@tanstack/react-query'
import { blockingError } from '@/api/blockingError'
import { aspectSummaryQuery } from '@/api/queries'
import type { AspectSummary, RatingAspectKey, RatingAspectStat } from '@/api/types'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import {
  analyzedCountsText,
  aspectLabelText,
  aspectLabelTone,
  canSelectAspect,
  formatPercent,
  isReferenceOnly,
  presentRatingAspects,
  RATING_ASPECTS,
} from '@/features/aspects/aspects'
import { ASPECT_TONE_CLASS, BAR_NEGATIVE_CLASS, BAR_POSITIVE_CLASS } from '@/features/aspects/aspectTone'
import { formatCount, formatInstantDate } from '@/lib/format'
import { useSeenOnce } from '@/lib/useSeenOnce'
import { cn } from '@/lib/utils'
import { aspectRowId } from './aspectRowId'

/**
 * 항목별 리뷰 분석. 항목마다 등급(API 라벨)과 긍정 비율 막대를 보여 준다.
 * 등급을 정할 만큼 리뷰가 없으면(라벨 null) "리뷰 부족"으로 회색 표시하고, 위치는 바꾸지 않는다.
 * 항목을 누르면 그 항목을 말한 리뷰를 옆(좁은 화면은 아래)에 보여 준다. 고른 항목은 상세 페이지가 갖고 있다.
 * 게임 상세 조회가 성공한 뒤에만 그려지므로, 없는 게임(404)은 상세 페이지가 먼저 처리한다.
 */
export function AspectAnalysisSection({
  gameId,
  selected,
  onSelect,
}: {
  gameId: number
  selected: RatingAspectKey | null
  onSelect: (aspect: RatingAspectKey) => void
}) {
  const query = useQuery(aspectSummaryQuery(gameId))
  const error = blockingError(query)
  const analyzed = query.data !== undefined && query.data.analyzedReviewCount > 0
  const selectable = presentRatingAspects(query.data?.aspects).some((aspect) => canSelectAspect(aspect.stat))

  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>항목별 리뷰 분석</h2>
        </CardTitle>
        <CardDescription>
          리뷰가 게임의 각 부분을 어떻게 평가했는지 항목별로 정리했어요.
          {selectable && ' 항목을 누르면 그 항목을 말한 리뷰를 볼 수 있어요.'}
        </CardDescription>
      </CardHeader>
      <CardContent>
        {error ? (
          <ErrorMessage error={error} onRetry={() => query.refetch()} />
        ) : !query.data ? (
          <AspectSkeleton />
        ) : (
          <AspectList summary={query.data} selected={selected} onSelect={onSelect} />
        )}
      </CardContent>
      <CardFooter className="flex-col items-start gap-1 text-xs text-muted-foreground">
        {analyzed && <AnalyzedNote summary={query.data} />}
        <p>Steam 사용자 리뷰를 로컬 LLM으로 분석한 결과입니다.</p>
        <p>등급 이름과 비율은 Steam 평가 기준을 빌렸어요.</p>
      </CardFooter>
    </Card>
  )
}

/** 분석 건수와 마지막 분석 날짜. 언어별 건수는 강점·약점 띠에 있어서, 그 필드가 없는 예전 응답일 때만 전체 건수를 적는다 */
function AnalyzedNote({ summary }: { summary: AspectSummary }) {
  const parts = [
    analyzedCountsText(summary) === null && `분석 리뷰 ${formatCount(summary.analyzedReviewCount)}건`,
    summary.lastAnalyzedAt && `마지막 분석 ${formatInstantDate(summary.lastAnalyzedAt)}`,
  ].filter(Boolean)
  return parts.length > 0 && <p>{parts.join(' · ')}</p>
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

function AspectList({
  summary,
  selected,
  onSelect,
}: {
  summary: AspectSummary
  selected: RatingAspectKey | null
  onSelect: (aspect: RatingAspectKey) => void
}) {
  const aspects = presentRatingAspects(summary.aspects)
  if (summary.analyzedReviewCount === 0 || aspects.length === 0) {
    return <p className="py-6 text-center text-sm text-muted-foreground">아직 분석된 리뷰가 없어요</p>
  }
  return (
    <ul className="divide-y">
      {aspects.map((aspect) => (
        <AspectRow
          key={aspect.key}
          id={aspectRowId(aspect.key)}
          name={aspect.label}
          hint={aspect.hint}
          stat={aspect.stat}
          selected={selected === aspect.key}
          onSelect={() => onSelect(aspect.key)}
        />
      ))}
    </ul>
  )
}

function AspectRow({
  id,
  name,
  hint,
  stat,
  selected,
  onSelect,
}: {
  id: string
  name: string
  hint?: string
  stat: RatingAspectStat
  selected: boolean
  onSelect: () => void
}) {
  const rated = stat.label !== null
  // 모르는 라벨이면 null. 배지만 비우고 비율·막대·언급 수는 그대로 보여 준다
  const labelText = aspectLabelText(stat.label)
  const grid = rated ? (hint ? ROW_GRID_HINT : ROW_GRID) : hint ? SHORT_ROW_GRID_HINT : SHORT_ROW_GRID
  // 고른 줄(연한 주황 바탕)은 작은 글자를 더 진하게 해 눈에 띄게 한다
  const weak = selected ? 'text-foreground/80' : 'text-muted-foreground'
  const rowClass = cn(
    grid,
    // 고르지 않은 줄에도 투명한 선을 둬서 고를 때 글자가 밀리지 않는다
    'w-full rounded-md border-l-3 border-transparent px-2 py-2.5 text-left',
  )
  const content = (
    <>
      <span className={cn('text-sm font-medium whitespace-nowrap [grid-area:name]', !rated && weak)}>{name}</span>
      {hint && <span className={cn('text-xs break-keep [grid-area:hint]', weak)}>{hint}</span>}
      <span className="flex flex-wrap items-center gap-x-1.5 gap-y-0.5 justify-self-start [grid-area:badge]">
        {rated ? (
          labelText && (
            <Badge variant="secondary" className={ASPECT_TONE_CLASS[aspectLabelTone(stat.label)]}>
              {labelText}
            </Badge>
          )
        ) : (
          // 흰 바탕 + 회색 글자(5.9:1)
          <Badge variant="outline" className="bg-background text-muted-foreground">
            {labelText}
          </Badge>
        )}
        {isReferenceOnly(stat) && <span className={cn('text-xs whitespace-nowrap', weak)}>참고용</span>}
      </span>
      {rated && (
        <>
          <span className="text-right text-sm whitespace-nowrap [grid-area:rate]">
            <span className={cn('text-xs', weak)}>긍정 </span>
            <span className="font-semibold tabular-nums">{formatPercent(stat.positiveRate)}</span>
          </span>
          <RateBar positiveRate={stat.positiveRate} />
        </>
      )}
      <span
        className={cn('text-right text-xs whitespace-nowrap tabular-nums [grid-area:mention]', weak)}
        title={`분석 리뷰 중 ${formatPercent(stat.mentionRate)}`}
      >
        언급 {formatCount(stat.mentionCount)}건
      </span>
    </>
  )
  return (
    <li className="-mx-2 py-0.5">
      {canSelectAspect(stat) ? (
        <button
          id={id}
          type="button"
          aria-pressed={selected}
          onClick={onSelect}
          className={cn(
            rowClass,
            'cursor-pointer scroll-mt-4 transition-colors outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset',
            selected ? 'border-primary bg-primary/10' : 'hover:bg-muted/50',
          )}
        >
          {content}
        </button>
      ) : (
        <div className={rowClass}>{content}</div>
      )}
    </li>
  )
}

/** 긍정·부정 비율 막대. 처음 화면에 들어올 때 한 번 왼쪽에서 차오른다. 폭과 읽는 문구는 처음부터 최종 값이다 */
function RateBar({ positiveRate }: { positiveRate: number }) {
  const { ref, seen } = useSeenOnce<HTMLSpanElement>()
  return (
    <span
      ref={ref}
      className={cn('block h-2 overflow-hidden rounded-full [grid-area:bar]', BAR_NEGATIVE_CLASS)}
      role="img"
      aria-label={`긍정 ${formatPercent(positiveRate)}, 부정 ${formatPercent(round1(100 - positiveRate))}`}
    >
      <span
        className={cn(
          'block h-full origin-left motion-safe:transition-[scale] motion-safe:duration-500 motion-safe:ease-out',
          BAR_POSITIVE_CLASS,
          !seen && 'motion-safe:scale-x-0',
        )}
        style={{ width: `${positiveRate}%` }}
      />
    </span>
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
