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

  it('모르는 라벨(예전 API 의 긍정적·부정적 등)이면 오류 없이 null', () => {
    expect(aspectLabelText('POSITIVE' as AspectLabel)).toBeNull()
    expect(aspectLabelText('NEGATIVE' as AspectLabel)).toBeNull()
  })
})

describe('aspectLabelTone', () => {
  it('긍정 단계는 positive, 복합은 mixed, 부정 단계는 negative, null은 none', () => {
    expect(aspectLabelTone('MOSTLY_POSITIVE')).toBe('positive')
    expect(aspectLabelTone('MIXED')).toBe('mixed')
    expect(aspectLabelTone('MOSTLY_NEGATIVE')).toBe('negative')
    expect(aspectLabelTone(null)).toBe('none')
  })

  it('모르는 라벨이면 오류 없이 none', () => {
    expect(aspectLabelTone('POSITIVE' as AspectLabel)).toBe('none')
    expect(aspectLabelTone('NEGATIVE' as AspectLabel)).toBe('none')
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
  it('평가형 8개를 정해진 이름과 순서로 둔다', () => {
    expect(RATING_ASPECTS.map((a) => [a.key, a.label])).toEqual([
      ['fun', '재미'],
      ['gameplay', '게임성'],
      ['story', '스토리'],
      ['graphics', '비주얼'],
      ['sound', '사운드'],
      ['performance', '최적화'],
      ['value', '가성비'],
      ['service', '운영'],
    ])
  })

  it('짧은 설명은 헷갈리는 재미와 게임성에만 있다', () => {
    expect(RATING_ASPECTS.filter((a) => a.hint).map((a) => a.key)).toEqual(['fun', 'gameplay'])
  })
})

describe('presentRatingAspects', () => {
  type Aspects = Partial<Record<RatingAspectKey, RatingAspectStat>>
  const stat = (label: AspectLabel | null, mentionCount = 20): RatingAspectStat => ({
    mentionCount,
    mentionRate: 10,
    positiveCount: mentionCount,
    negativeCount: 0,
    mixedCount: 0,
    positiveRate: 100,
    label,
  })
  // 화면 순서가 응답 순서가 아니라 목록 순서에서 나오는지 보려고 일부러 섞어 둔다
  const v4 = (): Aspects => {
    const response = {
      service: stat('VERY_NEGATIVE'),
      gameplay: stat('VERY_POSITIVE'),
      difficulty: { mentionCount: 14, topValue: 'hard', topRate: 78.6 },
      story: stat('VERY_POSITIVE'),
      graphics: stat('MIXED'),
      length: { mentionCount: 10, topValue: 'long', topRate: 80 },
      sound: stat('VERY_POSITIVE'),
      performance: stat('MOSTLY_NEGATIVE'),
      value: stat('VERY_POSITIVE'),
    }
    return response
  }
  const v5 = (): Aspects => ({
    service: stat('VERY_NEGATIVE'),
    gameplay: stat('VERY_POSITIVE'),
    story: stat('VERY_POSITIVE'),
    graphics: stat('MIXED'),
    sound: stat('VERY_POSITIVE'),
    performance: stat('MOSTLY_NEGATIVE'),
    value: stat('VERY_POSITIVE'),
    fun: stat('VERY_POSITIVE'),
  })

  it('aspect-v4 응답이면 재미 없이 7개만 그리고 난이도·분량은 무시한다', () => {
    expect(presentRatingAspects(v4()).map((a) => a.label)).toEqual([
      '게임성',
      '스토리',
      '비주얼',
      '사운드',
      '최적화',
      '가성비',
      '운영',
    ])
  })

  it('aspect-v5 응답이면 8개를 정해진 순서와 이름으로 그린다', () => {
    expect(presentRatingAspects(v5()).map((a) => a.label)).toEqual([
      '재미',
      '게임성',
      '스토리',
      '비주얼',
      '사운드',
      '최적화',
      '가성비',
      '운영',
    ])
  })

  it('aspect-v5 에서 언급이 적은 항목은 제자리에 리뷰 부족으로 둔다', () => {
    const present = presentRatingAspects({ ...v5(), fun: stat(null, 2), sound: stat(null, 0) })
    expect(present).toHaveLength(8)
    expect(present[0]).toMatchObject({ key: 'fun', label: '재미', stat: { mentionCount: 2 } })
    expect(present[4]).toMatchObject({ key: 'sound', label: '사운드', stat: { mentionCount: 0 } })
    expect(present.filter((a) => aspectLabelText(a.stat.label) === '리뷰 부족').map((a) => a.key)).toEqual([
      'fun',
      'sound',
    ])
  })

  it('항목 객체가 없으면 빈 목록', () => {
    expect(presentRatingAspects(undefined)).toEqual([])
    expect(presentRatingAspects({})).toEqual([])
  })
})
