import { TrendingUp } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { cn } from '@/lib/utils'

/**
 * Steam 상점(한국) "최고 인기" 순위 배지.
 * 목록 카드는 화면 순위(유료만 볼 때는 1부터 다시 매긴 번호)를, 상세는 상점 순위와 유료 순위를 넘긴다.
 */
export function StoreRankBadge({
  rank,
  className,
  title,
  compact = false,
  paidRank = null,
}: {
  rank: number
  className?: string
  /** 툴팁. 유료만 보는 목록에서 상점 순위를 알려 줄 때 쓴다 */
  title?: string
  /** 목록 카드용: "N위"만 보여 준다. 기준(Steam 최고 인기)은 목록 제목에 있다 */
  compact?: boolean
  /** 상세용: 유료 게임이면 "· 유료 M위"를 붙인다. 무료 게임은 null */
  paidRank?: number | null
}) {
  return (
    <Badge className={cn('bg-foreground/85 text-background tabular-nums', className)} title={title}>
      <TrendingUp aria-hidden />
      <span>
        {compact ? <span className="sr-only">Steam 최고 인기 </span> : 'Steam 최고 인기 '}
        {rank}위
        {paidRank !== null && ` · 유료 ${paidRank}위`}
      </span>
    </Badge>
  )
}
