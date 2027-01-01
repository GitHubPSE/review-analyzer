import { describe, expect, it } from 'vitest'
import type { AspectLabel, AspectSummary, GameAspectScore, RatingAspectKey, RatingAspectStat, Review } from '@/api/types'
import {
  analyzedCountsText,
  aspectLabelText,
  aspectLabelTone,
  aspectName,
  aspectScoreMark,
  aspectScoreText,
  canSelectAspect,
  formatPercent,
  highlightNames,
  isReferenceOnly,
  presentRatingAspects,
  RATING_ASPECTS,
  reviewAspectMarks,
} from './aspects'
import { ASPECT_TONE_CLASS } from './aspectTone'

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
  it('등급 7단계가 저마다 다른 색이고 null은 none', () => {
    const tones: [AspectLabel | null, string, string][] = [
      ['OVERWHELMINGLY_POSITIVE', 'overwhelminglyPositive', '#123f66'],
      ['VERY_POSITIVE', 'veryPositive', '#6aa5d8'],
      ['MOSTLY_POSITIVE', 'mostlyPositive', '#c9dcee'],
      ['MIXED', 'mixed', '#e7e7e7'],
      ['MOSTLY_NEGATIVE', 'mostlyNegative', '#f1cccc'],
      ['VERY_NEGATIVE', 'veryNegative', '#e08a85'],
      ['OVERWHELMINGLY_NEGATIVE', 'overwhelminglyNegative', '#7a2323'],
    ]
    for (const [label, tone, color] of tones) {
      expect(aspectLabelTone(label)).toBe(tone)
      expect(ASPECT_TONE_CLASS[aspectLabelTone(label)]).toContain(`bg-[${color}]`)
    }
    expect(new Set(tones.map(([, tone]) => tone)).size).toBe(7)
    expect(aspectLabelTone(null)).toBe('none')
  })

  it('등급 색은 모두 글자와 바탕의 대비가 4.5:1 이상이다', () => {
    for (const [tone, className] of Object.entries(ASPECT_TONE_CLASS)) {
      if (tone === 'none') continue
      const background = /bg-\[(#\w{6})\]/.exec(className)![1]
      const text = /text-\[(#\w{6})\]/.exec(className)?.[1] ?? '#ffffff'
      expect(contrast(background, text), tone).toBeGreaterThanOrEqual(4.5)
    }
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

const base: RatingAspectStat = {
  mentionCount: 40,
  koreanMentionCount: 25,
  mentionRate: 10,
  positiveCount: 36,
  negativeCount: 4,
  mixedCount: 0,
  positiveRate: 90,
  label: 'VERY_POSITIVE',
}

describe('aspectName', () => {
  it('키를 화면 이름으로 바꾼다', () => {
    expect(aspectName('performance')).toBe('최적화')
  })
})

describe('isReferenceOnly', () => {
  it('API 가 REFERENCE 로 준 항목만 참고용이고 개수를 다시 비교하지 않는다', () => {
    expect(isReferenceOnly({ ...base, confidence: 'REFERENCE' })).toBe(true)
    expect(isReferenceOnly({ ...base, confidence: 'NORMAL' })).toBe(false)
    expect(isReferenceOnly({ ...base, confidence: 'INSUFFICIENT', label: null })).toBe(false)
  })

  it('필드가 없는 예전 응답이면 붙이지 않는다', () => {
    expect(isReferenceOnly(base)).toBe(false)
  })
})

const score = (label: AspectLabel | null, positiveRate: number, confidence: GameAspectScore['confidence']) => ({
  label,
  positiveRate,
  confidence,
})

describe('aspectScoreText', () => {
  it('항목 이름, 등급, 긍정 비율을 적고 참고용과 리뷰 부족을 글로 알린다', () => {
    expect(aspectScoreText('재미', score('VERY_POSITIVE', 91, 'NORMAL'))).toBe('재미 매우 긍정적 91%')
    expect(aspectScoreText('재미', score('MOSTLY_POSITIVE', 75, 'REFERENCE'))).toBe('재미 대체로 긍정적 75%, 참고용')
    expect(aspectScoreText('사운드', score(null, 100, 'INSUFFICIENT'))).toBe('사운드 리뷰 부족')
  })

  it('모르는 등급이면 비율만 적는다', () => {
    expect(aspectScoreText('재미', score('POSITIVE' as AspectLabel, 76.9, 'NORMAL'))).toBe('재미 긍정 76.9%')
  })
})

describe('aspectScoreMark', () => {
  it('긍정 쪽은 ▲, 부정 쪽은 ▼, 복합적은 기호가 없다', () => {
    const marks: [AspectLabel, string | null][] = [
      ['OVERWHELMINGLY_POSITIVE', '▲'],
      ['VERY_POSITIVE', '▲'],
      ['MOSTLY_POSITIVE', '▲'],
      ['MIXED', null],
      ['MOSTLY_NEGATIVE', '▼'],
      ['VERY_NEGATIVE', '▼'],
      ['OVERWHELMINGLY_NEGATIVE', '▼'],
    ]
    for (const [label, mark] of marks) {
      expect(aspectScoreMark(score(label, 50, 'NORMAL'))).toBe(mark)
    }
  })

  it('참고용, 리뷰 부족, 모르는 등급은 기호가 없다', () => {
    expect(aspectScoreMark(score('VERY_POSITIVE', 90, 'REFERENCE'))).toBeNull()
    expect(aspectScoreMark(score(null, 0, 'INSUFFICIENT'))).toBeNull()
    expect(aspectScoreMark(score('POSITIVE' as AspectLabel, 90, 'NORMAL'))).toBeNull()
  })
})

describe('canSelectAspect', () => {
  it('언급이 있으면 리뷰 부족이거나 한국어가 0건이어도 누를 수 있다', () => {
    expect(canSelectAspect(base)).toBe(true)
    expect(canSelectAspect({ ...base, mentionCount: 2, koreanMentionCount: 0, label: null })).toBe(true)
  })

  it('언급이 없거나 한국어 언급 수가 없는 예전 응답이면 누를 수 없다', () => {
    expect(canSelectAspect({ ...base, mentionCount: 0, koreanMentionCount: 0 })).toBe(false)
    expect(canSelectAspect({ ...base, koreanMentionCount: undefined })).toBe(false)
  })
})

describe('highlightNames', () => {
  it('API 순서대로 이름을 주고 모르는 키는 뺀다', () => {
    expect(highlightNames(['story', 'gameplay'])).toEqual(['스토리', '게임성'])
    expect(highlightNames(['difficulty' as RatingAspectKey, 'value'])).toEqual(['가성비'])
  })

  it('비었거나 필드가 없는 예전 응답이면 빈 배열', () => {
    expect(highlightNames([])).toEqual([])
    expect(highlightNames(undefined)).toEqual([])
  })
})

describe('analyzedCountsText', () => {
  const summary: AspectSummary = { gameId: 1, analyzedReviewCount: 1500, lastAnalyzedAt: null, aspects: {} }

  it('한국어와 영어 건수를 나눠 적는다', () => {
    expect(analyzedCountsText({ ...summary, analyzedKoreanCount: 300, analyzedEnglishCount: 1200 })).toBe(
      '한국어 300 · 영어 1,200건 분석',
    )
    expect(analyzedCountsText({ ...summary, analyzedKoreanCount: 0, analyzedEnglishCount: 4 })).toBe(
      '한국어 0 · 영어 4건 분석',
    )
  })

  it('필드가 없는 예전 응답이면 null', () => {
    expect(analyzedCountsText(summary)).toBeNull()
  })
})

describe('reviewAspectMarks', () => {
  it('말한 항목을 화면 순서로 주고 모르는 항목과 값은 뺀다', () => {
    const aspects = { service: 'negative', difficulty: 'hard', story: 'positive', sound: 'mixed', new: 'positive' }
    expect(reviewAspectMarks(aspects as Review['aspects'])).toEqual([
      { key: 'story', label: '스토리', positive: true },
      { key: 'service', label: '운영', positive: false },
    ])
  })

  it('빈 객체이거나 필드가 없는 예전 응답이면 빈 배열', () => {
    expect(reviewAspectMarks({})).toEqual([])
    expect(reviewAspectMarks(undefined)).toEqual([])
  })
})

/** WCAG 명암 대비 */
function contrast(a: string, b: string): number {
  const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (light + 0.05) / (dark + 0.05)
}

function luminance(hex: string): number {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const channel = parseInt(hex.slice(i, i + 2), 16) / 255
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}
