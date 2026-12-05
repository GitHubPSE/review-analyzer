import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { aspectSummaryQuery } from '@/api/queries'
import type { AspectSummary, RatingAspectStat, ScaleAspectStat } from '@/api/types'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { SCORE_TONE_CLASS } from '@/features/games/scoreTone'
import { formatCount, formatInstantDate } from '@/lib/format'
import { cn } from '@/lib/utils'
import {
  aspectLabelText,
  aspectLabelTone,
  formatPercent,
  orderRatingAspects,
  SCALE_ASPECTS,
  scaleValueText,
} from './aspects'

/**
 * 항목별 리뷰 분석. 평가형은 등급과 긍정 비율 막대, 성향형(난이도·분량)은 가장 많은 값과 그 비율을 보여 준다.
 * 등급이나 가장 많은 값을 정할 만큼 리뷰가 없으면(API 가 null) "리뷰 부족"으로 흐리게 표시하고, 평가형은 맨 아래로 보낸다.
 * 게임 상세 조회가 성공한 뒤에만 그려지므로, 없는 게임(404)은 상세 페이지가 먼저 처리한다.
 */
export function AspectAnalysisSection({ gameId }: { gameId: number }) {
  const query = useQuery(aspectSummaryQuery(gameId))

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
        ) : query.data.analyzedReviewCount === 0 ? (
          <p className="py-6 text-center text-sm text-muted-foreground">아직 분석된 리뷰가 없어요</p>
        ) : (
          <AspectGroups summary={query.data} />
        )}
      </CardContent>
      <CardFooter className="flex-col items-start gap-1 text-xs text-muted-foreground">
        {query.data && query.data.analyzedReviewCount > 0 && (
          <p>
            분석 리뷰 {formatCount(query.data.analyzedReviewCount)}건
            {query.data.lastAnalyzedAt && ` · 마지막 분석 ${formatInstantDate(query.data.lastAnalyzedAt)}`}
          </p>
        )}
        <p>Steam 사용자 리뷰를 로컬 LLM으로 분석한 결과입니다.</p>
      </CardFooter>
    </Card>
  )
}

/**
 * 한 행 = 항목 하나. 넓은 화면(md 이상)은 모든 행이 같은 열 너비라 위아래가 맞는다.
 *   이름 7rem · 배지 8rem · 막대(최소 12rem, 남는 폭 전부) · % 4rem · 언급 5.5rem (가장 긴 문구 "최적화·안정성", "압도적으로 긍정적" 기준)
 * 좁은 화면은 첫 줄에 이름·배지·%, 둘째 줄에 막대·언급. "리뷰 부족" 행은 막대가 없어 한 줄(이름·배지·언급)로 둔다.
 * sm(640px)에서는 고정 열 합계(약 39.5rem)가 카드 안에 들어가지 않아 md 부터 한 줄로 둔다.
 */
const GRID_BASE =
  "grid grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-x-3 gap-y-1.5 md:grid-cols-[7rem_8rem_minmax(12rem,1fr)_4rem_5.5rem] md:[grid-template-areas:'name_badge_bar_rate_mention']"
const ROW_GRID = `${GRID_BASE} [grid-template-areas:'name_badge_rate''bar_bar_mention']`
const SHORT_ROW_GRID = `${GRID_BASE} [grid-template-areas:'name_badge_mention']`

function AspectGroups({ summary }: { summary: AspectSummary }) {
  return (
    <div className="space-y-6">
      <AspectGroup title="평가" rateHeader="긍정">
        {orderRatingAspects(summary.aspects).map((aspect) => (
          <RatingRow key={aspect.key} name={aspect.label} stat={summary.aspects[aspect.key]} />
        ))}
      </AspectGroup>
      <AspectGroup title="성향" rateHeader="비율">
        {SCALE_ASPECTS.map((aspect) => (
          <ScaleRow key={aspect.key} name={aspect.label} stat={summary.aspects[aspect.key]} />
        ))}
      </AspectGroup>
    </div>
  )
}

/** 그룹 제목과 열 머리(넓은 화면에서만). % 열의 뜻이 그룹마다 달라 머리에 적는다 */
function AspectGroup({ title, rateHeader, children }: { title: string; rateHeader: string; children: ReactNode }) {
  return (
    <section>
      <div className={cn(ROW_GRID, 'pb-1 text-xs font-medium text-muted-foreground')}>
        <h3 className="[grid-area:name]">{title}</h3>
        <span className="hidden text-right [grid-area:rate] md:block">{rateHeader}</span>
      </div>
      <ul className="divide-y">{children}</ul>
    </section>
  )
}

function RatingRow({ name, stat }: { name: string; stat: RatingAspectStat }) {
  const rated = stat.label !== null
  return (
    <AspectRow
      name={name}
      badge={
        <Badge variant="secondary" className={SCORE_TONE_CLASS[aspectLabelTone(stat.label)]}>
          {aspectLabelText(stat.label)}
        </Badge>
      }
      rate={rated ? stat.positiveRate : null}
      barLabel={`긍정 ${formatPercent(stat.positiveRate)}, 부정 ${formatPercent(round1(100 - stat.positiveRate))}`}
      fillClass="bg-sky-500"
      trackClass="bg-red-200"
      stat={stat}
    />
  )
}

function ScaleRow({ name, stat }: { name: string; stat: ScaleAspectStat }) {
  const value = scaleValueText(stat.topValue)
  return (
    <AspectRow
      name={name}
      badge={
        <Badge variant="secondary" className={stat.topValue === null ? SCORE_TONE_CLASS.none : undefined}>
          {value}
        </Badge>
      }
      rate={stat.topValue !== null ? stat.topRate : null}
      barLabel={`언급 중 ${value} ${formatPercent(stat.topRate ?? 0)}`}
      fillClass="bg-slate-500"
      trackClass="bg-muted"
      stat={stat}
    />
  )
}

/** rate 가 null 이면 "리뷰 부족": 행을 흐리게 하고 막대 없이 % 자리에 "–" */
function AspectRow({
  name,
  badge,
  rate,
  barLabel,
  fillClass,
  trackClass,
  stat,
}: {
  name: string
  badge: ReactNode
  rate: number | null
  barLabel: string
  fillClass: string
  trackClass: string
  stat: { mentionCount: number; mentionRate: number }
}) {
  return (
    <li
      className={cn(
        rate === null ? SHORT_ROW_GRID : ROW_GRID,
        '-mx-2 rounded-md px-2 py-2.5 transition-colors hover:bg-muted/50',
        rate === null && 'opacity-60',
      )}
    >
      <span className="text-sm font-medium whitespace-nowrap [grid-area:name]">{name}</span>
      <span className="justify-self-start [grid-area:badge]">{badge}</span>
      {rate !== null && (
        <div
          className={cn('h-2 overflow-hidden rounded-full [grid-area:bar]', trackClass)}
          role="img"
          aria-label={barLabel}
        >
          <div className={cn('h-full', fillClass)} style={{ width: `${rate}%` }} />
        </div>
      )}
      {rate === null ? (
        <span className="hidden text-right text-sm font-semibold [grid-area:rate] md:block">–</span>
      ) : (
        <span className="text-right text-sm font-semibold tabular-nums [grid-area:rate]">{formatPercent(rate)}</span>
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
      {Array.from({ length: 5 }, (_, i) => (
        <div key={i} className="space-y-2">
          <Skeleton className="h-4 w-1/3" />
          <Skeleton className="h-2 w-full" />
        </div>
      ))}
    </div>
  )
}
