import { describe, expect, it } from 'vitest'
import type { AspectLabel, RatingAspectKey, RatingAspectStat } from '@/api/types'
import { aspectLabelText, aspectLabelTone, formatPercent, presentRatingAspects, RATING_ASPECTS } from './aspects'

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

describe('formatPercent', () => {
  it('소수 첫째 자리가 0이면 정수로 보여 준다', () => {
    expect(formatPercent(86)).toBe('86%')
    expect(formatPercent(76.9)).toBe('76.9%')
    expect(formatPercent(0)).toBe('0%')
  })
})

describe('항목 목록', () => {
  it('평가형 7개를 정해진 순서로 둔다', () => {
    expect(RATING_ASPECTS.map((a) => a.key)).toEqual([
      'gameplay',
      'story',
      'graphics',
      'sound',
      'performance',
      'value',
      'service',
    ])
  })
})

describe('presentRatingAspects', () => {
  const stat = (label: AspectLabel | null): RatingAspectStat => ({
    mentionCount: 20,
    mentionRate: 10,
    positiveCount: 15,
    negativeCount: 5,
    mixedCount: 0,
    positiveRate: 75,
    label,
  })
  const all = (labels: Partial<Record<RatingAspectKey, AspectLabel | null>> = {}) =>
    Object.fromEntries(RATING_ASPECTS.map((a) => [a.key, stat(labels[a.key] ?? null)])) as Record<
      RatingAspectKey,
      RatingAspectStat
    >

  it('리뷰 부족 항목도 정해진 순서의 제자리에 둔다', () => {
    const present = presentRatingAspects(all({ gameplay: 'POSITIVE', graphics: 'MIXED', service: 'NEGATIVE' }))
    expect(present.map((a) => a.key)).toEqual(RATING_ASPECTS.map((a) => a.key))
    expect(present[1]).toMatchObject({ key: 'story', label: '스토리', stat: { label: null } })
  })

  it('응답에 없는 항목은 건너뛴다', () => {
    const { story: _story, sound: _sound, ...rest } = all()
    expect(presentRatingAspects(rest).map((a) => a.key)).toEqual([
      'gameplay',
      'graphics',
      'performance',
      'value',
      'service',
    ])
  })

  it('모르는 항목(난이도·분량 등)은 무시한다', () => {
    const response = { ...all(), difficulty: { topValue: 'hard' }, length: { topValue: 'long' } }
    expect(presentRatingAspects(response as Record<RatingAspectKey, RatingAspectStat>).map((a) => a.key)).toEqual(
      RATING_ASPECTS.map((a) => a.key),
    )
  })

  it('항목 객체가 없으면 빈 목록', () => {
    expect(presentRatingAspects(undefined)).toEqual([])
    expect(presentRatingAspects({})).toEqual([])
  })
})
