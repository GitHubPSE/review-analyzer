import { Badge } from '@/components/ui/badge'
import { cn } from '@/lib/utils'
import { reviewScoreTone, type ScoreTone } from '@/lib/format'

const TONE_CLASS: Record<ScoreTone, string> = {
  positive: 'bg-sky-100 text-sky-800',
  mixed: 'bg-amber-100 text-amber-800',
  negative: 'bg-red-100 text-red-800',
  none: 'bg-muted text-muted-foreground',
}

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
    <Badge variant="secondary" className={cn(TONE_CLASS[reviewScoreTone(score)], className)}>
      {label ?? '평가 수집 중'}
    </Badge>
  )
}
