import { useQuery } from '@tanstack/react-query'
import { blockingError } from '@/api/blockingError'
import { aspectSummaryQuery } from '@/api/queries'
import { Badge } from '@/components/ui/badge'
import { Skeleton } from '@/components/ui/skeleton'
import { analyzedCountsText, highlightNames } from '@/features/aspects/aspects'
import { NEGATIVE_CHIP_CLASS, POSITIVE_CHIP_CLASS } from '@/features/aspects/aspectTone'

/**
 * 머리와 본문 사이의 강점·약점 띠와 언어별 분석 건수. 항목은 API 가 고른 것을 그대로 쓴다.
 * %와 등급은 바로 아래 항목별 분석에 있어서 이름만 둔다. 보여 줄 것이 없으면(분석 0건, 예전 응답, 조회 실패) 그리지 않는다.
 */
export function HighlightBand({ gameId }: { gameId: number }) {
  const query = useQuery(aspectSummaryQuery(gameId))
  if (blockingError(query)) return null
  if (!query.data) return <Skeleton className="h-11 rounded-xl border bg-card" />
  if (query.data.analyzedReviewCount === 0) return null

  const strengths = highlightNames(query.data.strengths)
  const weaknesses = highlightNames(query.data.weaknesses)
  const counts = analyzedCountsText(query.data)
  if (strengths.length === 0 && weaknesses.length === 0 && counts === null) return null

  return (
    <section
      aria-label="강점과 약점"
      className="flex flex-wrap items-center gap-x-5 gap-y-2 rounded-xl border bg-card px-4 py-3 text-sm"
    >
      <Highlights title="강점" names={strengths} chipClass={POSITIVE_CHIP_CLASS} />
      <Highlights title="약점" names={weaknesses} chipClass={NEGATIVE_CHIP_CLASS} />
      {counts && <p className="ml-auto text-xs text-foreground/80 tabular-nums">{counts}</p>}
    </section>
  )
}

function Highlights({ title, names, chipClass }: { title: string; names: string[]; chipClass: string }) {
  if (names.length === 0) return null
  return (
    <div className="flex flex-wrap items-center gap-1.5">
      <span className="font-medium">{title}</span>
      <ul className="flex flex-wrap gap-1.5">
        {names.map((name) => (
          <li key={name}>
            <Badge variant="secondary" className={chipClass}>
              {name}
            </Badge>
          </li>
        ))}
      </ul>
    </div>
  )
}
