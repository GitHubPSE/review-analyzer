import { describe, expect, it } from 'vitest'
import { REVIEW_PREVIEW_LENGTH, truncateText } from './truncate'

describe('truncateText', () => {
  it('기준보다 짧거나 같으면 그대로 둔다', () => {
    expect(truncateText('짧은 리뷰')).toEqual({ text: '짧은 리뷰', truncated: false })
    const exact = '가'.repeat(REVIEW_PREVIEW_LENGTH)
    expect(truncateText(exact)).toEqual({ text: exact, truncated: false })
  })

  it('기준보다 길면 기준 글자 수까지만 남긴다', () => {
    const result = truncateText('가'.repeat(REVIEW_PREVIEW_LENGTH + 1))
    expect(result.truncated).toBe(true)
    expect(result.text).toBe('가'.repeat(REVIEW_PREVIEW_LENGTH))
  })

  it('이모지를 반으로 자르지 않는다', () => {
    // 이모지 1개는 UTF-16으로 2칸이지만 1글자로 센다
    expect(truncateText('😀'.repeat(3), 3)).toEqual({ text: '😀😀😀', truncated: false })
    expect(truncateText('😀'.repeat(4), 3)).toEqual({ text: '😀😀😀', truncated: true })
  })

  it('여러 코드 포인트로 된 이모지도 한 글자로 센다', () => {
    const family = '👨‍👩‍👧'
    expect(truncateText(`${family}${family}가`, 2)).toEqual({ text: `${family}${family}`, truncated: true })
  })

  it('자른 끝의 공백과 빈 줄은 지운다', () => {
    expect(truncateText('ab \n\ncd', 4)).toEqual({ text: 'ab', truncated: true })
  })
})
