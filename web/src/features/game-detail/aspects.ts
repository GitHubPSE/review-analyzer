import type { AspectLabel, RatingAspectKey, RatingAspectStat } from '@/api/types'
import type { ScoreTone } from '@/lib/format'

interface RatingAspect {
  key: RatingAspectKey
  label: string
  /** 이름만으로 헷갈리는 항목(재미와 게임성)에만 붙이는 짧은 설명 */
  hint?: string
}

/**
 * 화면에 보여 줄 LLM 리뷰 분석 항목. 화면 순서는 이 목록 순서다(API 응답 aspects 는 객체라 순서가 없다).
 * key 는 백엔드 항목 키와 같다. 여기 없는 키는 응답에 있어도 보여 주지 않는다.
 */
export const RATING_ASPECTS: readonly RatingAspect[] = [
  { key: 'fun', label: '재미', hint: '전체적으로 재밌는지' },
  { key: 'gameplay', label: '게임성', hint: '전투·조작·시스템' },
  { key: 'story', label: '스토리' },
  { key: 'graphics', label: '비주얼' },
  { key: 'sound', label: '사운드' },
  { key: 'performance', label: '최적화' },
  { key: 'value', label: '가성비' },
  { key: 'service', label: '운영' },
]

/** 라벨 코드 → Steam 스토어와 같은 한국어 문구, 배지 색 */
const LABELS: Record<AspectLabel, { text: string; tone: ScoreTone }> = {
  OVERWHELMINGLY_POSITIVE: { text: '압도적으로 긍정적', tone: 'positive' },
  VERY_POSITIVE: { text: '매우 긍정적', tone: 'positive' },
  MOSTLY_POSITIVE: { text: '대체로 긍정적', tone: 'positive' },
  MIXED: { text: '복합적', tone: 'mixed' },
  MOSTLY_NEGATIVE: { text: '대체로 부정적', tone: 'negative' },
  VERY_NEGATIVE: { text: '매우 부정적', tone: 'negative' },
  OVERWHELMINGLY_NEGATIVE: { text: '압도적으로 부정적', tone: 'negative' },
}

/** API 가 이 화면이 모르는 라벨을 보낼 수 있다(웹과 API 의 배포 시점이 다름). 그때는 undefined */
function findLabel(label: string): { text: string; tone: ScoreTone } | undefined {
  return (LABELS as Partial<Record<string, { text: string; tone: ScoreTone }>>)[label]
}

/** null(라벨을 정할 만큼 리뷰가 없음)이면 "리뷰 부족". 모르는 라벨이면 null(배지를 그리지 않는다) */
export function aspectLabelText(label: AspectLabel | null): string | null {
  return label === null ? '리뷰 부족' : (findLabel(label)?.text ?? null)
}

export function aspectLabelTone(label: AspectLabel | null): ScoreTone {
  return label === null ? 'none' : (findLabel(label)?.tone ?? 'none')
}

/** 백분율 표시. 소수 첫째 자리가 0이면 정수로(86.0 → "86%", 76.9 → "76.9%") */
export function formatPercent(rate: number): string {
  return `${Number.isInteger(rate) ? rate : rate.toFixed(1)}%`
}

/**
 * 화면에 그릴 항목과 집계. RATING_ASPECTS 순서를 지키고, "리뷰 부족"(label null) 항목도 제자리에 둔다.
 * 응답에 없는 항목은 건너뛰고, RATING_ASPECTS 에 없는 키는 무시한다. 항목이 늘거나 빠져도 화면 코드는 그대로다.
 */
export function presentRatingAspects(
  aspects: Partial<Record<RatingAspectKey, RatingAspectStat>> | null | undefined,
): (RatingAspect & { stat: RatingAspectStat })[] {
  return RATING_ASPECTS.flatMap((aspect) => {
    const stat = aspects?.[aspect.key]
    return stat ? [{ ...aspect, stat }] : []
  })
}
