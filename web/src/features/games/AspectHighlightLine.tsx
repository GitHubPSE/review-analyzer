import type { GameAspectSummary } from '@/api/types'
import { highlightNames } from '@/features/aspects/aspects'
import { NEGATIVE_TEXT_CLASS, POSITIVE_TEXT_CLASS } from '@/features/aspects/aspectTone'
import { cn } from '@/lib/utils'

/** 강점(▲)과 약점(▼) 이름 한 줄. 항목과 순서는 API 가 고른 그대로다. 보여 줄 것이 없으면 그리지 않는다. 순위표·카드 공통 */
export function AspectHighlightLine({ summary }: { summary: GameAspectSummary | null | undefined }) {
  const strengths = highlightNames(summary?.strengths)
  const weaknesses = highlightNames(summary?.weaknesses)
  if (strengths.length === 0 && weaknesses.length === 0) return null
  return (
    <p className="flex flex-wrap gap-x-2 gap-y-0.5 text-xs font-medium">
      {strengths.map((name) => (
        <Highlight key={name} mark="▲" kind="강점" name={name} className={POSITIVE_TEXT_CLASS} />
      ))}
      {weaknesses.map((name) => (
        <Highlight key={name} mark="▼" kind="약점" name={name} className={NEGATIVE_TEXT_CLASS} />
      ))}
    </p>
  )
}

function Highlight({ mark, kind, name, className }: { mark: string; kind: string; name: string; className: string }) {
  return (
    <span className={cn('whitespace-nowrap', className)} title={`${kind} ${name}`}>
      <span aria-hidden>{mark} </span>
      <span className="sr-only">{kind} </span>
      {name}
    </span>
  )
}
