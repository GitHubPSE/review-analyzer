import type { GameAspectScore, GameAspectSummary } from '@/api/types'
import {
  aspectLabelTone,
  aspectScoreMark,
  aspectScoreText,
  isReferenceOnly,
  presentRatingAspects,
} from '@/features/aspects/aspects'
import { ASPECT_TONE_CLASS } from '@/features/aspects/aspectTone'
import { cn } from '@/lib/utils'
import { AspectHighlightLine } from './AspectHighlightLine'

/**
 * 순위표 평가 칸의 오른쪽: 항목별 등급 색 칸과 강점·약점 한 줄.
 * 분석이 없으면(null) 안내 글을 두고, 필드가 없는 예전 API 응답(undefined)이면 자리를 비운다.
 */
export function RankingAnalysisSlot({ summary }: { summary: GameAspectSummary | null | undefined }) {
  if (summary === undefined) return null
  if (summary === null) return <p className="text-xs text-muted-foreground">아직 항목 분석이 없어요</p>
  return (
    <div className="min-w-0 space-y-1.5">
      <ul className="grid grid-cols-8 gap-x-0.5">
        {presentRatingAspects(summary.aspects).map(({ key, label, stat }) => {
          const text = aspectScoreText(label, stat)
          return (
            <li key={key} title={text}>
              <AspectCell score={stat} />
              <span
                aria-hidden
                className="mt-0.5 block text-center text-[10px] leading-tight whitespace-nowrap text-muted-foreground xl:text-[11px]"
              >
                {label}
              </span>
              <span className="sr-only">{text}</span>
            </li>
          )
        })}
      </ul>
      <AspectHighlightLine summary={summary} />
    </div>
  )
}

/** 등급 색 칸. 리뷰 부족은 빗금, 참고용은 흐린 색과 점선 테두리로 구분한다. 뜻은 옆의 글(aspectScoreText)이 전한다 */
function AspectCell({ score }: { score: GameAspectScore }) {
  const box = 'flex h-5 items-center justify-center rounded-sm text-[10px] leading-none'
  if (score.label === null) return <span aria-hidden className={cn(box, 'bg-hatch border')} />

  const tone = ASPECT_TONE_CLASS[aspectLabelTone(score.label)]
  if (isReferenceOnly(score)) {
    return (
      <span aria-hidden className={cn(box, 'border border-dashed border-muted-foreground p-px')}>
        <span className={cn('size-full rounded-[2px] opacity-50', tone)} />
      </span>
    )
  }
  return (
    <span aria-hidden className={cn(box, tone)}>
      {aspectScoreMark(score)}
    </span>
  )
}
