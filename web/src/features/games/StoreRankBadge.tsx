import { Badge } from '@/components/ui/badge'

/**
 * Steam 상점(한국) "최고 인기" 순위 배지(상세). 상점 순위와, 유료 게임이면 유료 순위를 함께 보여 준다.
 * 화살표 아이콘은 "순위 상승"으로 읽혀서 두지 않는다. 목록은 이 배지 대신 순위 숫자만 크게 쓴다.
 */
export function StoreRankBadge({
  rank,
  paidRank = null,
}: {
  rank: number
  /** 유료 게임이면 "· 유료 M위"를 붙인다. 무료 게임은 null */
  paidRank?: number | null
}) {
  return (
    <Badge className="bg-foreground/85 text-background tabular-nums">
      Steam 최고 인기 {rank}위{paidRank !== null && ` · 유료 ${paidRank}위`}
    </Badge>
  )
}
