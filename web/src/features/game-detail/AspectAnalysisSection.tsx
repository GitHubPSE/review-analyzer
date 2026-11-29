import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { RATING_ASPECTS, TENDENCY_ASPECTS } from './aspects'

/**
 * 항목별 리뷰 분석 자리(2단계). 지금은 어떤 항목을 보여 줄지만 "준비 중"으로 표시한다.
 * 2단계에서는 같은 자리에 항목별 "언급 N건 중 긍정 N% → 등급", 성향형은 분포를 채운다.
 * API 형식이 정해지기 전이라 응답 타입은 미리 만들지 않는다.
 */
export function AspectAnalysisSection() {
  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-2">
          <CardTitle>
            <h2>항목별 리뷰 분석</h2>
          </CardTitle>
          <Badge variant="secondary">준비 중</Badge>
        </div>
        <CardDescription>
          추천·비추천만으로는 알 수 없는 "왜"를 보여 드리려고 합니다. 리뷰를 항목별로 나눠 각 항목에서 긍정
          평가가 얼마나 되는지 정리할 예정입니다.
        </CardDescription>
      </CardHeader>
      <CardContent className="grid gap-4 sm:grid-cols-2">
        <AspectGroup title="평가" items={RATING_ASPECTS} placeholder="긍정 비율" />
        <AspectGroup title="성향" items={TENDENCY_ASPECTS} placeholder="분포" />
      </CardContent>
    </Card>
  )
}

function AspectGroup({
  title,
  items,
  placeholder,
}: {
  title: string
  items: readonly { key: string; label: string }[]
  placeholder: string
}) {
  return (
    <section>
      <h3 className="mb-2 text-xs font-medium text-muted-foreground">{title}</h3>
      <ul className="divide-y rounded-lg border border-dashed">
        {items.map((item) => (
          <li key={item.key} className="flex items-center justify-between px-3 py-2 text-sm">
            <span>{item.label}</span>
            <span className="text-xs text-muted-foreground">{placeholder} · 준비 중</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
