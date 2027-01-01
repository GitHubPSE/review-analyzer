import type { AspectLabel, AspectSummary, GameAspectScore, RatingAspectKey, RatingAspectStat, Review } from '@/api/types'
import { formatCount } from '@/lib/format'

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

/** 항목 이름 */
export function aspectName(key: RatingAspectKey): string {
  return RATING_ASPECTS.find((aspect) => aspect.key === key)?.label ?? key
}

/** 등급 배지 색 단계(등급마다 하나). 색 값은 aspectTone.ts 에 있다 */
export type AspectTone =
  | 'overwhelminglyPositive'
  | 'veryPositive'
  | 'mostlyPositive'
  | 'mixed'
  | 'mostlyNegative'
  | 'veryNegative'
  | 'overwhelminglyNegative'
  | 'none'

/** 라벨 코드 → Steam 스토어와 같은 한국어 문구, 배지 색 */
const LABELS: Record<AspectLabel, { text: string; tone: AspectTone }> = {
  OVERWHELMINGLY_POSITIVE: { text: '압도적으로 긍정적', tone: 'overwhelminglyPositive' },
  VERY_POSITIVE: { text: '매우 긍정적', tone: 'veryPositive' },
  MOSTLY_POSITIVE: { text: '대체로 긍정적', tone: 'mostlyPositive' },
  MIXED: { text: '복합적', tone: 'mixed' },
  MOSTLY_NEGATIVE: { text: '대체로 부정적', tone: 'mostlyNegative' },
  VERY_NEGATIVE: { text: '매우 부정적', tone: 'veryNegative' },
  OVERWHELMINGLY_NEGATIVE: { text: '압도적으로 부정적', tone: 'overwhelminglyNegative' },
}

/** API 가 이 화면이 모르는 라벨을 보낼 수 있다(웹과 API 의 배포 시점이 다름). 그때는 undefined */
function findLabel(label: string): { text: string; tone: AspectTone } | undefined {
  return (LABELS as Partial<Record<string, { text: string; tone: AspectTone }>>)[label]
}

/** null(라벨을 정할 만큼 리뷰가 없음)이면 "리뷰 부족". 모르는 라벨이면 null(배지를 그리지 않는다) */
export function aspectLabelText(label: AspectLabel | null): string | null {
  return label === null ? '리뷰 부족' : (findLabel(label)?.text ?? null)
}

export function aspectLabelTone(label: AspectLabel | null): AspectTone {
  return label === null ? 'none' : (findLabel(label)?.tone ?? 'none')
}

/** 백분율 표시. 소수 첫째 자리가 0이면 정수로(86.0 → "86%", 76.9 → "76.9%") */
export function formatPercent(rate: number): string {
  return `${Number.isInteger(rate) ? rate : rate.toFixed(1)}%`
}

/**
 * 화면에 그릴 항목과 집계. RATING_ASPECTS 순서를 지키고, "리뷰 부족"(label null) 항목도 제자리에 둔다.
 * 상세의 집계와 목록의 점수가 함께 쓴다. 응답에 없는 항목은 건너뛰고, RATING_ASPECTS 에 없는 키는 무시한다. 항목이 늘거나 빠져도 화면 코드는 그대로다.
 */
export function presentRatingAspects<T>(
  aspects: Partial<Record<RatingAspectKey, T>> | null | undefined,
): (RatingAspect & { stat: T })[] {
  return RATING_ASPECTS.flatMap((aspect) => {
    const stat = aspects?.[aspect.key]
    return stat ? [{ ...aspect, stat }] : []
  })
}

/** 등급 옆에 "참고용"을 붙일지. 개수 기준은 API 가 판단하고 화면은 그 값만 본다. 예전 응답이면 붙이지 않는다 */
export function isReferenceOnly(stat: RatingAspectStat | GameAspectScore): boolean {
  return stat.confidence === 'REFERENCE'
}

/** 목록 칸의 툴팁·화면 읽기 글. 예: "재미 매우 긍정적 91%", "재미 대체로 긍정적 75%, 참고용", "사운드 리뷰 부족" */
export function aspectScoreText(name: string, score: GameAspectScore): string {
  if (score.label === null) return `${name} 리뷰 부족`
  // 모르는 등급이면 등급 이름 대신 비율만 알린다
  const label = aspectLabelText(score.label) ?? '긍정'
  return `${name} ${label} ${formatPercent(score.positiveRate)}${isReferenceOnly(score) ? ', 참고용' : ''}`
}

/** 목록 칸의 기호. 긍정 쪽 ▲, 부정 쪽 ▼. 복합적·참고용·리뷰 부족·모르는 등급은 기호가 없다 */
export function aspectScoreMark(score: GameAspectScore): '▲' | '▼' | null {
  if (isReferenceOnly(score)) return null
  const tone = aspectLabelTone(score.label)
  if (tone.endsWith('Positive')) return '▲'
  return tone.endsWith('Negative') ? '▼' : null
}

/**
 * 눌러서 그 항목의 리뷰를 볼 수 있는지. 언급이 있으면 "리뷰 부족"이어도 된다.
 * koreanMentionCount 가 없으면 리뷰를 항목으로 거르지 못하는 예전 API 일 수 있다. 그런 API 는 조건을 무시하고
 * 전체 리뷰를 주므로, 거른 것처럼 보이지 않게 막는다
 */
export function canSelectAspect(stat: RatingAspectStat): boolean {
  return stat.koreanMentionCount != null && stat.mentionCount > 0
}

/** 강점·약점 항목 이름, API 가 준 순서대로. 필드가 없으면 빈 배열, 모르는 키는 뺀다 */
export function highlightNames(keys: readonly RatingAspectKey[] | null | undefined): string[] {
  return (keys ?? []).flatMap((key) => RATING_ASPECTS.find((aspect) => aspect.key === key)?.label ?? [])
}

/** "한국어 300 · 영어 180건 분석". 언어별 건수가 없는 예전 응답이면 null */
export function analyzedCountsText(summary: AspectSummary): string | null {
  const { analyzedKoreanCount: korean, analyzedEnglishCount: english } = summary
  if (korean == null || english == null) return null
  return `한국어 ${formatCount(korean)} · 영어 ${formatCount(english)}건 분석`
}

/** 리뷰 하나가 말한 항목, 화면 순서대로. 모르는 항목(난이도·분량 등)과 모르는 값은 뺀다 */
export function reviewAspectMarks(aspects: Review['aspects']): { key: RatingAspectKey; label: string; positive: boolean }[] {
  return RATING_ASPECTS.flatMap(({ key, label }) => {
    const value = aspects?.[key]
    return value === 'positive' || value === 'negative' ? [{ key, label, positive: value === 'positive' }] : []
  })
}
