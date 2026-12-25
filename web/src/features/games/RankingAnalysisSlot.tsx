import { positiveRatio } from '@/lib/format'

/**
 * 순위표 평가 칸의 오른쪽 자리. 지금은 Steam 추천 비율 막대이고, 항목 분석이 붙으면 이 안만 바꾼다(열 너비는 그대로).
 * 비율은 막대 아래 글자로도 보여 줘서 색만으로 뜻을 전하지 않는다.
 */
export function RankingAnalysisSlot({
  totalPositive,
  totalNegative,
}: {
  totalPositive: number | null
  totalNegative: number | null
}) {
  const ratio = positiveRatio(totalPositive, totalNegative)
  if (ratio === null) {
    return <p className="text-xs text-muted-foreground">추천 비율 없음</p>
  }
  return (
    <div className="space-y-1">
      <div aria-hidden className="flex h-2 overflow-hidden rounded-full bg-red-200">
        <div className="bg-sky-500" style={{ width: `${ratio}%` }} />
      </div>
      <p className="flex justify-between gap-2 text-xs text-muted-foreground tabular-nums">
        <span>추천 {ratio}%</span>
        <span>비추천 {100 - ratio}%</span>
      </p>
    </div>
  )
}
