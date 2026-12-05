import { describe, expect, it } from 'vitest'
import type { AspectLabel, RatingAspectKey } from '@/api/types'
import {
  aspectLabelText,
  aspectLabelTone,
  formatPercent,
  orderRatingAspects,
  RATING_ASPECTS,
  SCALE_ASPECTS,
  scaleValueText,
} from './aspects'

describe('aspectLabelText', () => {
  it('라벨 코드를 Steam 스토어와 같은 한국어 문구로 바꾼다', () => {
    expect(aspectLabelText('OVERWHELMINGLY_POSITIVE')).toBe('압도적으로 긍정적')
    expect(aspectLabelText('MIXED')).toBe('복합적')
    expect(aspectLabelText('VERY_NEGATIVE')).toBe('매우 부정적')
  })

  it('null이면 리뷰 부족', () => {
    expect(aspectLabelText(null)).toBe('리뷰 부족')
  })
})

describe('aspectLabelTone', () => {
  it('긍정 단계는 positive, 복합은 mixed, 부정 단계는 negative, null은 none', () => {
    expect(aspectLabelTone('MOSTLY_POSITIVE')).toBe('positive')
    expect(aspectLabelTone('MIXED')).toBe('mixed')
    expect(aspectLabelTone('MOSTLY_NEGATIVE')).toBe('negative')
    expect(aspectLabelTone(null)).toBe('none')
  })
})

describe('scaleValueText', () => {
  it('난이도·분량 값을 한국어로 바꾸고 null이면 리뷰 부족', () => {
    expect(scaleValueText('hard')).toBe('어려움')
    expect(scaleValueText('long')).toBe('김')
    expect(scaleValueText(null)).toBe('리뷰 부족')
  })

  it('모르는 값은 그대로 보여 준다', () => {
    expect(scaleValueText('extreme')).toBe('extreme')
  })
})

describe('formatPercent', () => {
  it('소수 첫째 자리가 0이면 정수로 보여 준다', () => {
    expect(formatPercent(86)).toBe('86%')
    expect(formatPercent(76.9)).toBe('76.9%')
    expect(formatPercent(0)).toBe('0%')
  })
})

describe('항목 목록', () => {
  it('평가형 7개, 성향형 2개를 정해진 순서로 둔다', () => {
    expect(RATING_ASPECTS.map((a) => a.key)).toEqual([
      'gameplay',
      'story',
      'graphics',
      'sound',
      'performance',
      'value',
      'service',
    ])
    expect(SCALE_ASPECTS.map((a) => a.key)).toEqual(['difficulty', 'length'])
  })
})

describe('orderRatingAspects', () => {
  const stats = (labels: Partial<Record<RatingAspectKey, AspectLabel | null>>) =>
    Object.fromEntries(RATING_ASPECTS.map((a) => [a.key, { label: labels[a.key] ?? null }])) as Record<
      RatingAspectKey,
      { label: AspectLabel | null }
    >

  it('리뷰 부족 항목은 정해진 순서를 지켜 맨 아래로 보낸다', () => {
    const ordered = orderRatingAspects(
      stats({ gameplay: 'POSITIVE', graphics: 'MIXED', performance: 'MOSTLY_NEGATIVE', value: 'MIXED' }),
    )
    expect(ordered.map((a) => a.key)).toEqual([
      'gameplay',
      'graphics',
      'performance',
      'value',
      'story',
      'sound',
      'service',
    ])
  })

  it('모두 리뷰 부족이면 원래 순서 그대로', () => {
    expect(orderRatingAspects(stats({})).map((a) => a.key)).toEqual(RATING_ASPECTS.map((a) => a.key))
  })
})
