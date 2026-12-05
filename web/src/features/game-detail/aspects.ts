import type { AspectLabel, RatingAspectKey, ScaleAspectKey } from '@/api/types'
import type { ScoreTone } from '@/lib/format'

/**
 * LLM 리뷰 분석 항목. 화면 순서는 이 목록 순서다(API 응답 aspects 는 객체라 순서가 없다).
 * key 는 백엔드 항목 키와 같다.
 */
export const RATING_ASPECTS: readonly { key: RatingAspectKey; label: string }[] = [
  { key: 'gameplay', label: '게임플레이' },
  { key: 'story', label: '스토리' },
  { key: 'graphics', label: '그래픽' },
  { key: 'sound', label: '사운드' },
  { key: 'performance', label: '최적화·안정성' },
  { key: 'value', label: '가격 대비 가치' },
  { key: 'service', label: '운영·서비스' },
]

/** 성향형: 등급 없이 가장 많은 값과 그 비율을 보여 준다 */
export const SCALE_ASPECTS: readonly { key: ScaleAspectKey; label: string }[] = [
  { key: 'difficulty', label: '난이도' },
  { key: 'length', label: '플레이 분량' },
]

/** 라벨 코드 → Steam 스토어와 같은 한국어 문구, 배지 색 */
const LABELS: Record<AspectLabel, { text: string; tone: ScoreTone }> = {
  OVERWHELMINGLY_POSITIVE: { text: '압도적으로 긍정적', tone: 'positive' },
  VERY_POSITIVE: { text: '매우 긍정적', tone: 'positive' },
  POSITIVE: { text: '긍정적', tone: 'positive' },
  MOSTLY_POSITIVE: { text: '대체로 긍정적', tone: 'positive' },
  MIXED: { text: '복합적', tone: 'mixed' },
  MOSTLY_NEGATIVE: { text: '대체로 부정적', tone: 'negative' },
  NEGATIVE: { text: '부정적', tone: 'negative' },
  VERY_NEGATIVE: { text: '매우 부정적', tone: 'negative' },
  OVERWHELMINGLY_NEGATIVE: { text: '압도적으로 부정적', tone: 'negative' },
}

/** 라벨이나 가장 많은 값을 정할 만큼 리뷰가 없을 때 */
export const NOT_ENOUGH_REVIEWS = '리뷰 부족'

/** null(긍정 + 부정 10건 미만)이면 "리뷰 부족" */
export function aspectLabelText(label: AspectLabel | null): string {
  return label === null ? NOT_ENOUGH_REVIEWS : LABELS[label].text
}

export function aspectLabelTone(label: AspectLabel | null): ScoreTone {
  return label === null ? 'none' : LABELS[label].tone
}

const SCALE_VALUES: Record<string, string> = {
  easy: '쉬움',
  normal: '보통',
  hard: '어려움',
  short: '짧음',
  medium: '보통',
  long: '김',
}

/** 난이도·분량의 가장 많은 값. null(언급 10건 미만이거나 동점)이면 "리뷰 부족", 모르는 값은 그대로 */
export function scaleValueText(value: string | null): string {
  return value === null ? NOT_ENOUGH_REVIEWS : (SCALE_VALUES[value] ?? value)
}

/** 백분율 표시. 소수 첫째 자리가 0이면 정수로(86.0 → "86%", 76.9 → "76.9%") */
export function formatPercent(rate: number): string {
  return `${Number.isInteger(rate) ? rate : rate.toFixed(1)}%`
}

/**
 * 화면에 보여 줄 평가형 순서. 라벨이 있는 항목을 RATING_ASPECTS 순서대로 앞에 두고,
 * "리뷰 부족"(label null) 항목은 같은 순서를 지켜 맨 아래로 보낸다.
 */
export function orderRatingAspects(
  stats: Record<RatingAspectKey, { label: AspectLabel | null }>,
): readonly { key: RatingAspectKey; label: string }[] {
  return [
    ...RATING_ASPECTS.filter((aspect) => stats[aspect.key].label !== null),
    ...RATING_ASPECTS.filter((aspect) => stats[aspect.key].label === null),
  ]
}
