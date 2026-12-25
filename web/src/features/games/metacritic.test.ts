import { describe, expect, it } from 'vitest'
import { metacriticBand } from './metacritic'

describe('metacriticBand', () => {
  it('75 이상은 호평, 50~74는 보통, 49 이하는 혹평', () => {
    expect(metacriticBand(0)).toEqual({ tone: 'unfavorable', label: '혹평' })
    expect(metacriticBand(49)).toEqual({ tone: 'unfavorable', label: '혹평' })
    expect(metacriticBand(50)).toEqual({ tone: 'mixed', label: '보통' })
    expect(metacriticBand(74)).toEqual({ tone: 'mixed', label: '보통' })
    expect(metacriticBand(75)).toEqual({ tone: 'favorable', label: '호평' })
    expect(metacriticBand(100)).toEqual({ tone: 'favorable', label: '호평' })
  })
})
