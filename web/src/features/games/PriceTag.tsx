import type { Price } from '@/api/types'
import { cn } from '@/lib/utils'
import { formatWon } from '@/lib/format'

/**
 * 가격. 할인 중이면 할인율과 원래 가격(취소선)을 함께 보여 준다.
 * 무료 게임은 price가 null이고 free가 true다. 둘 다 없으면 아직 수집 전이다.
 */
export function PriceTag({
  price,
  free,
  size = 'default',
}: {
  price: Price | null
  free: boolean | null
  size?: 'default' | 'lg'
}) {
  const large = size === 'lg'

  if (free) {
    return <span className={cn('font-semibold', large && 'text-2xl')}>무료</span>
  }
  if (!price) {
    return <span className="text-sm text-muted-foreground">가격 정보 없음</span>
  }

  const discounted = price.discountPercent > 0
  return (
    <span className="inline-flex flex-wrap items-center gap-2">
      {discounted && (
        <span
          className={cn(
            'rounded bg-lime-600 px-1.5 py-0.5 font-semibold text-white',
            large ? 'text-base' : 'text-xs',
          )}
        >
          -{price.discountPercent}%
        </span>
      )}
      {discounted && (
        <span className={cn('text-muted-foreground line-through', large ? 'text-sm' : 'text-xs')}>
          <span className="sr-only">원래 가격 </span>
          {formatWon(price.initialPrice)}
        </span>
      )}
      <span className={cn('font-semibold', large && 'text-2xl')}>
        {discounted && <span className="sr-only">할인 가격 </span>}
        {formatWon(price.finalPrice)}
      </span>
    </span>
  )
}
