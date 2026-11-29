import { TrendingUp } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { cn } from '@/lib/utils'
import { formatCount } from '@/lib/format'

/**
 * Steam 최고 동시접속자 차트 순위.
 * rank 는 목록 안 순위(무료·비게임 등을 뺀 순서, 1위부터)다. Steam 원래 순위가 아니다.
 */
export function ChartRankBadge({
  rank,
  peakPlayers,
  className,
  compact = false,
}: {
  rank: number
  peakPlayers: number | null
  className?: string
  /** 목록 카드용: "N위"만 보여 준다. 기준(전 세계 동시접속)은 목록 설명과 툴팁에 있다 */
  compact?: boolean
}) {
  const title = peakPlayers !== null ? `최고 동시접속 ${formatCount(peakPlayers)}명` : undefined
  return (
    <Badge className={cn('bg-foreground/85 text-background tabular-nums', className)} title={title}>
      <TrendingUp aria-hidden />
      <span>
        {compact ? <span className="sr-only">Steam 전 세계 동시접속 </span> : <span className="sr-only">Steam </span>}
        {!compact && '전 세계 동시접속 '}
        {rank}위
      </span>
    </Badge>
  )
}
