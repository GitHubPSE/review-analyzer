import { describe, expect, it } from 'vitest'
import { emptyReviewText, reviewDescription, reviewTitle, shouldScrollToReviews, toggleAspect } from './reviewFilter'

describe('toggleAspect', () => {
  it('항목을 누르면 그 항목 전체를 고르고, 같은 항목을 다시 누르면 해제한다', () => {
    expect(toggleAspect(null, 'performance')).toEqual({ aspect: 'performance' })
    expect(toggleAspect({ aspect: 'performance' }, 'performance')).toBeNull()
    expect(toggleAspect({ aspect: 'performance', value: 'negative' }, 'performance')).toBeNull()
  })

  it('다른 항목을 누르면 긍정·부정 선택은 풀린다', () => {
    expect(toggleAspect({ aspect: 'performance', value: 'negative' }, 'story')).toEqual({ aspect: 'story' })
  })
})

describe('reviewTitle', () => {
  it('고른 항목 이름의 받침에 맞춰 을/를을 붙인다', () => {
    expect(reviewTitle(null)).toBe('유저 리뷰')
    expect(reviewTitle({ aspect: 'performance' })).toBe('최적화를 말한 리뷰')
    expect(reviewTitle({ aspect: 'gameplay', value: 'positive' })).toBe('게임성을 말한 리뷰')
  })
})

describe('reviewDescription', () => {
  it('한국어 언급 수를 보여 주고, 긍정·부정을 고르면 그중 일부임을 밝힌다', () => {
    expect(reviewDescription({ aspect: 'story' }, 1234)).toBe('이 항목을 말한 한국어 리뷰 1,234건')
    expect(reviewDescription({ aspect: 'story', value: 'positive' }, 82)).toBe(
      '이 항목을 말한 한국어 리뷰 82건 중 긍정으로 말한 리뷰',
    )
    expect(reviewDescription({ aspect: 'story', value: 'negative' }, 82)).toBe(
      '이 항목을 말한 한국어 리뷰 82건 중 부정으로 말한 리뷰',
    )
  })

  it('항목을 고르지 않았거나 언급 수를 모르면 기본 설명', () => {
    expect(reviewDescription(null, undefined)).toContain('Steam 한국어 리뷰')
    expect(reviewDescription({ aspect: 'story' }, undefined)).toContain('Steam 한국어 리뷰')
  })
})

describe('emptyReviewText', () => {
  it('조건에 맞는 안내를 준다', () => {
    expect(emptyReviewText(null)).toBe('아직 수집한 한국어 리뷰가 없습니다.')
    expect(emptyReviewText({ aspect: 'story' })).toBe('이 항목을 말한 한국어 리뷰가 없어요.')
    expect(emptyReviewText({ aspect: 'story', value: 'positive' })).toContain('긍정으로')
    expect(emptyReviewText({ aspect: 'story', value: 'negative' })).toContain('부정으로')
  })
})

describe('shouldScrollToReviews', () => {
  const phone = { width: 360, height: 740 }
  const desktop = { width: 1280, height: 800 }
  const at = (top: number) => ({ top, bottom: top + 22 })

  it('좁은 화면에서 고를 때 제목이 맨 아래에 걸쳐 있거나 화면 밖이면 움직인다', () => {
    expect(shouldScrollToReviews(at(718), phone, true)).toBe(true)
    expect(shouldScrollToReviews(at(730), phone, true)).toBe(true)
    expect(shouldScrollToReviews(at(1368), phone, true)).toBe(true)
    expect(shouldScrollToReviews(at(-1), phone, true)).toBe(true)
  })

  it('좁은 화면에서 고를 때 제목이 위쪽 절반에 보이면 그대로 둔다', () => {
    expect(shouldScrollToReviews(at(48), phone, true)).toBe(false)
    expect(shouldScrollToReviews(at(370), phone, true)).toBe(false)
    expect(shouldScrollToReviews(at(371), phone, true)).toBe(true)
  })

  it('넓은 화면에서 고를 때는 제목이 화면 밖일 때만 움직인다', () => {
    expect(shouldScrollToReviews(at(48), desktop, true)).toBe(false)
    expect(shouldScrollToReviews(at(542), desktop, true)).toBe(false)
    expect(shouldScrollToReviews(at(778), desktop, true)).toBe(false)
    expect(shouldScrollToReviews(at(779), desktop, true)).toBe(true)
    expect(shouldScrollToReviews(at(-1), desktop, true)).toBe(true)
  })

  it('제목이 고정된 이름 띠(48px) 뒤에 있으면 고를 때도 해제할 때도 움직인다', () => {
    for (const viewport of [phone, desktop]) {
      for (const selecting of [true, false]) {
        expect(shouldScrollToReviews(at(47), viewport, selecting)).toBe(true)
        expect(shouldScrollToReviews(at(48), viewport, selecting)).toBe(false)
      }
    }
  })

  it('1023px까지는 좁은 화면, 1024px부터는 넓은 화면의 규칙을 쓴다', () => {
    expect(shouldScrollToReviews(at(500), { width: 1023, height: 800 }, true)).toBe(true)
    expect(shouldScrollToReviews(at(500), { width: 1024, height: 800 }, true)).toBe(false)
  })

  it('해제할 때는 폭과 상관없이 제목이 위로 지나갔을 때만 움직인다', () => {
    for (const viewport of [phone, desktop]) {
      expect(shouldScrollToReviews(at(718), viewport, false)).toBe(false)
      expect(shouldScrollToReviews(at(1368), viewport, false)).toBe(false)
      expect(shouldScrollToReviews(at(-900), viewport, false)).toBe(true)
    }
  })
})
