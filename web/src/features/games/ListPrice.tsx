import type { Price } from '@/api/types'
import { formatWon } from '@/lib/format'
import { cn } from '@/lib/utils'

/**
 * 목록 전용 가격 배치. stacked(순위표 가격 칸)는 원래 가격(취소선)을 위 줄, 할인율과 할인 가격을 아래 줄에 둔다.
 * inline(카드)은 한 줄로 둔다. 상세의 PriceTag 모양은 건드리지 않으려고 따로 둔다.
 */
export function ListPrice({
  price,
  free,
  layout,
}: {
  price: Price | null
  free: boolean | null
  layout: 'stacked' | 'inline'
}) {
  if (free) return <span className="text-sm font-semibold">무료</span>
  if (!price) return <span className="text-xs text-muted-foreground">가격 정보 없음</span>

  const discounted = price.discountPercent > 0
  const final = (
    <span className="text-sm font-semibold whitespace-nowrap tabular-nums">
      {discounted && <span className="sr-only">할인 가격 </span>}
      {formatWon(price.finalPrice)}
    </span>
  )
  if (!discounted) return final

  const percent = (
    <span className="rounded-sm bg-lime-700 px-1 py-0.5 text-xs font-semibold text-white tabular-nums">
      -{price.discountPercent}%
    </span>
  )
  const initial = (
    <span className="text-xs text-muted-foreground tabular-nums line-through">
      <span className="sr-only">원래 가격 </span>
      {formatWon(price.initialPrice)}
    </span>
  )
  return (
    <span className={cn('inline-flex gap-1', layout === 'stacked' ? 'flex-col items-end' : 'flex-wrap items-center gap-x-2')}>
      {layout === 'stacked' ? (
        <>
          {initial}
          <span className="inline-flex items-center gap-1.5">
            {percent}
            {final}
          </span>
        </>
      ) : (
        <>
          {percent}
          {final}
          {initial}
        </>
      )}
    </span>
  )
}
