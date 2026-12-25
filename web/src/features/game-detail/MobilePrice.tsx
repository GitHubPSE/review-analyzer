import type { Price } from '@/api/types'
import { formatLocalDate, formatWon } from '@/lib/format'

/** 상세 머리의 모바일 가격. 할인율과 지금 가격 아래에 원래 가격(취소선)과 기준 날짜를 작게 둔다 */
export function MobilePrice({ price, free }: { price: Price | null; free: boolean | null }) {
  if (free) return <span className="text-xl font-semibold">무료</span>
  if (!price) return <span className="text-sm text-muted-foreground">가격 정보 없음</span>

  const discounted = price.discountPercent > 0
  return (
    <>
      <p className="flex items-center gap-2">
        {discounted && (
          <span className="rounded bg-lime-700 px-1.5 py-0.5 text-sm font-semibold text-white">
            -{price.discountPercent}%
          </span>
        )}
        <span className="text-xl font-semibold">
          {discounted && <span className="sr-only">할인 가격 </span>}
          {formatWon(price.finalPrice)}
        </span>
      </p>
      <p className="text-xs text-muted-foreground">
        {discounted && (
          <>
            <span className="sr-only">원래 가격 </span>
            <span className="line-through">{formatWon(price.initialPrice)}</span>{' '}
          </>
        )}
        {formatLocalDate(price.collectedDate)} 기준
      </p>
    </>
  )
}
