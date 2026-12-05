import { Badge } from '@/components/ui/badge'
import { cn } from '@/lib/utils'
import { reviewScoreTone } from '@/lib/format'
import { SCORE_TONE_CLASS } from './scoreTone'

/** Steam 사용자 평가(전체 언어 기준). 점수 구간별로 색을 나눈다 */
export function ReviewScoreBadge({
  score,
  label,
  className,
}: {
  score: number | null
  label: string | null
  className?: string
}) {
  return (
    <Badge variant="secondary" className={cn(SCORE_TONE_CLASS[reviewScoreTone(score)], className)}>
      {label ?? '평가 수집 중'}
    </Badge>
  )
}
