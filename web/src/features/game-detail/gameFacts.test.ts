import { describe, expect, it } from 'vitest'
import type { GameFeature } from '@/api/types'
import { companyText, featureNames, publisherText } from './gameFacts'

describe('featureNames', () => {
  it('플레이 방식 코드를 짧은 이름으로 바꾸고 모르는 코드는 뺀다', () => {
    expect(featureNames(['SINGLE_PLAYER', 'MULTI_PLAYER', 'CO_OP', 'CONTROLLER'])).toEqual([
      '싱글',
      '멀티',
      '협동',
      '컨트롤러',
    ])
    expect(featureNames(['VR' as GameFeature, 'CO_OP'])).toEqual(['협동'])
  })

  it('필드가 없는 예전 응답이면 빈 배열', () => {
    expect(featureNames(undefined)).toEqual([])
  })
})

describe('companyText', () => {
  it('앞의 2개를 보여 주고 나머지는 외 N곳으로 줄인다', () => {
    expect(companyText(['Valve'])).toBe('Valve')
    expect(companyText(['FromSoftware, Inc.', 'Bandai'])).toBe('FromSoftware, Inc. · Bandai')
    expect(companyText(['A', 'B', 'C', 'D'])).toBe('A · B 외 2곳')
  })

  it('HTML 엔티티를 글자로 바꾼다', () => {
    expect(companyText(['Smith &amp; Co.'])).toBe('Smith & Co.')
  })

  it('없으면 null', () => {
    expect(companyText([])).toBeNull()
    expect(companyText(undefined)).toBeNull()
  })
})

describe('publisherText', () => {
  it('개발사와 같으면 순서가 달라도 null', () => {
    expect(publisherText(['Valve'], ['Valve'])).toBeNull()
    expect(publisherText(['A', 'B'], ['B', 'A'])).toBeNull()
  })

  it('하나라도 다르면 배급사를 모두 보여 준다', () => {
    expect(publisherText(['A'], ['A', 'B'])).toBe('A · B')
    expect(publisherText([], ['B'])).toBe('B')
  })

  it('필드가 없거나 배급사가 비었으면 null', () => {
    expect(publisherText(undefined, undefined)).toBeNull()
    expect(publisherText(['A'], [])).toBeNull()
  })
})
