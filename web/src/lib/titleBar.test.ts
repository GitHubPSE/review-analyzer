import { describe, expect, it } from 'vitest'
import css from '../index.css?raw'
import { TITLE_BAR_HEIGHT } from './titleBar'

describe('TITLE_BAR_HEIGHT', () => {
  it('index.css 의 스크롤 여백이 띠 높이와 같다', () => {
    const rem = css.match(/html:has\(\[data-game-title-bar\]\)\s*\{\s*scroll-padding-top:\s*([\d.]+)rem/)?.[1]
    expect(Number(rem) * 16).toBe(TITLE_BAR_HEIGHT)
  })
})
