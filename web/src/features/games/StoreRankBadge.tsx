import { Badge } from '@/components/ui/badge'

/**
 * Steam 상점(한국) "최고 인기" 순위 배지(상세). 상점 순위와, 유료 게임이면 유료 순위를 함께 보여 준다.
 * 화살표 아이콘은 "순위 상승"으로 읽혀서 두지 않는다. 목록은 이 배지 대신 순위 숫자만 크게 쓴다.
 * 좁은 칸(모바일 상세 머리)에서 넘치지 않게 "· 유료 M위"는 칸이 모자라면 다음 줄로 내려간다.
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
    <Badge className="h-auto max-w-full flex-wrap justify-start gap-x-1 gap-y-0 bg-foreground/85 text-background tabular-nums">
      <span className="whitespace-nowrap">Steam 최고 인기 {rank}위</span>
      {paidRank !== null && <span className="whitespace-nowrap"> · 유료 {paidRank}위</span>}
    </Badge>
  )
}
