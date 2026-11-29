import type { GameDetail } from '@/api/types'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { PriceTag } from '@/features/games/PriceTag'
import { formatLocalDate } from '@/lib/format'

/** 최근 가격. 수집이 오래 실패했을 수 있어 수집일을 함께 보여 준다 */
export function PriceCard({ game }: { game: GameDetail }) {
  return (
    <Card>
      <CardHeader>
        <CardTitle>
          <h2>가격</h2>
        </CardTitle>
        {game.price && !game.free && (
          <CardDescription>{formatLocalDate(game.price.collectedDate)} 기준 · Steam 한국 상점</CardDescription>
        )}
      </CardHeader>
      <CardContent>
        <PriceTag price={game.price} free={game.free} size="lg" />
      </CardContent>
    </Card>
  )
}
