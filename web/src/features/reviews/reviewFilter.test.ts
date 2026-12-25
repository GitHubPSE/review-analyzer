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
  it('제목이 화면 안에 다 보이면 움직이지 않는다', () => {
    expect(shouldScrollToReviews({ top: 0, bottom: 24 }, 800, true)).toBe(false)
    expect(shouldScrollToReviews({ top: 776, bottom: 800 }, 800, true)).toBe(false)
  })

  it('고를 때는 제목이 위나 아래로 벗어나 있으면 움직인다', () => {
    expect(shouldScrollToReviews({ top: -1, bottom: 23 }, 800, true)).toBe(true)
    expect(shouldScrollToReviews({ top: 790, bottom: 814 }, 800, true)).toBe(true)
  })

  it('해제할 때는 제목이 아래에 있으면 그대로 둔다', () => {
    expect(shouldScrollToReviews({ top: 790, bottom: 814 }, 800, false)).toBe(false)
    expect(shouldScrollToReviews({ top: -900, bottom: -876 }, 800, false)).toBe(true)
  })
})
