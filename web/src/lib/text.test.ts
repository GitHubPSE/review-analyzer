import { describe, expect, it } from 'vitest'
import { decodeHtmlEntities, objectParticle } from './text'

describe('decodeHtmlEntities', () => {
  it('자주 쓰는 이름 엔티티를 바꾼다', () => {
    expect(decodeHtmlEntities('Dungeons &amp; Dragons')).toBe('Dungeons & Dragons')
    expect(decodeHtmlEntities('&quot;최고&quot; &lt;3 &#39;')).toBe('"최고" <3 \'')
  })

  it('숫자 엔티티(10진·16진)를 바꾼다', () => {
    expect(decodeHtmlEntities('&#8482; &#x2122;')).toBe('™ ™')
  })

  it('엔티티가 아니거나 모르는 이름은 그대로 둔다', () => {
    expect(decodeHtmlEntities('A & B')).toBe('A & B')
    expect(decodeHtmlEntities('&unknown;')).toBe('&unknown;')
  })

  it('태그는 해석하지 않고 글자로 남긴다', () => {
    expect(decodeHtmlEntities('&lt;script&gt;')).toBe('<script>')
  })
})

describe('objectParticle', () => {
  it('받침이 있으면 을, 없으면 를', () => {
    expect(['게임성', '비주얼', '사운드', '운영'].map(objectParticle)).toEqual(['을', '을', '를', '을'])
    expect(['재미', '스토리', '최적화', '가성비'].map(objectParticle)).toEqual(['를', '를', '를', '를'])
  })

  it('한글로 끝나지 않거나 비어 있으면 를', () => {
    expect(objectParticle('PC')).toBe('를')
    expect(objectParticle('')).toBe('를')
  })
})
