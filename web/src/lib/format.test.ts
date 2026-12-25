import { describe, expect, it } from 'vitest'
import {
  formatInstantDate,
  formatLocalDate,
  formatPlaytime,
  formatRankedAt,
  formatRankedDate,
  latestInstant,
  formatWon,
  positiveRatio,
  reviewScoreTone,
} from './format'

describe('formatWon', () => {
  it('천 단위 구분 기호와 원을 붙인다', () => {
    expect(formatWon(66000)).toBe('66,000원')
    expect(formatWon(0)).toBe('0원')
  })
})

describe('formatLocalDate', () => {
  it('yyyy-MM-dd를 시간대 변환 없이 그대로 보여준다', () => {
    expect(formatLocalDate('2026-11-05')).toBe('2026. 11. 5.')
  })
})

describe('formatInstantDate', () => {
  it('UTC 시각을 KST 날짜로 바꾼다 (UTC 전날 15시 이후는 KST 다음 날)', () => {
    expect(formatInstantDate('2026-11-14T15:30:00Z')).toBe('2026. 11. 15.')
    expect(formatInstantDate('2026-11-14T14:59:59Z')).toBe('2026. 11. 14.')
  })
})

describe('formatRankedAt', () => {
  it('UTC 시각을 KST 월.일 시:분으로 바꾼다', () => {
    expect(formatRankedAt('2026-12-16T16:00:03Z')).toBe('12.17 01:00')
    expect(formatRankedAt('2026-12-17T05:07:00Z')).toBe('12.17 14:07')
  })

  it('UTC 전날 15시 이후는 KST 다음 날 0시대다(자정 넘김)', () => {
    expect(formatRankedAt('2026-12-16T15:30:00Z')).toBe('12.17 00:30')
    expect(formatRankedAt('2026-12-16T14:59:00Z')).toBe('12.16 23:59')
  })

  it('연말 UTC 시각은 KST 새해 1.1이 된다', () => {
    expect(formatRankedAt('2026-12-31T16:00:00Z')).toBe('1.1 01:00')
  })

  it('한 자리 월·일은 앞에 0을 붙이지 않는다', () => {
    expect(formatRankedAt('2026-03-04T21:05:00Z')).toBe('3.5 06:05')
  })
})

describe('formatRankedDate', () => {
  it('UTC 시각을 KST 월.일로 바꾸고 시각은 뺀다', () => {
    expect(formatRankedDate('2026-12-12T05:07:00Z')).toBe('12.12')
  })

  it('UTC 전날 15시 이후는 KST 다음 날이다(자정 넘김)', () => {
    expect(formatRankedDate('2026-12-11T15:00:00Z')).toBe('12.12')
    expect(formatRankedDate('2026-12-11T14:59:00Z')).toBe('12.11')
  })

  it('연말 UTC 시각은 KST 새해 1.1이 된다', () => {
    expect(formatRankedDate('2026-12-31T16:00:00Z')).toBe('1.1')
  })
})

describe('formatPlaytime', () => {
  it('없으면 null, 0시간은 1시간 미만으로 보여준다', () => {
    expect(formatPlaytime(null)).toBeNull()
    expect(formatPlaytime(0)).toBe('1시간 미만 플레이')
    expect(formatPlaytime(1234)).toBe('1,234시간 플레이')
  })
})

describe('positiveRatio', () => {
  it('반올림한 긍정 비율을 돌려준다', () => {
    expect(positiveRatio(900, 100)).toBe(90)
    expect(positiveRatio(2, 1)).toBe(67)
  })

  it('값이 없거나 리뷰가 0건이면 null', () => {
    expect(positiveRatio(null, 10)).toBeNull()
    expect(positiveRatio(0, 0)).toBeNull()
    // 필드가 없는 예전 API 응답
    expect(positiveRatio(undefined as unknown as null, undefined as unknown as null)).toBeNull()
  })
})

describe('reviewScoreTone', () => {
  it.each([
    [null, 'none'],
    [0, 'none'],
    [1, 'negative'],
    [4, 'negative'],
    [5, 'mixed'],
    [6, 'positive'],
    [9, 'positive'],
  ] as const)('%s → %s', (score, tone) => {
    expect(reviewScoreTone(score)).toBe(tone)
  })
})

describe('latestInstant', () => {
  it('가장 늦은 시각을 고르고 null 은 무시한다', () => {
    expect(latestInstant([null, '2026-11-27T16:00:00Z', '2026-11-28T16:00:00.5Z', '2026-11-28T00:00:00Z'])).toBe(
      '2026-11-28T16:00:00.5Z',
    )
  })
  it('값이 없으면 null', () => {
    expect(latestInstant([])).toBeNull()
    expect(latestInstant([null])).toBeNull()
  })
})
