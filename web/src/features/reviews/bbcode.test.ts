import { describe, expect, it } from 'vitest'
import { stripBBCode } from './bbcode'

describe('stripBBCode', () => {
  it('서식 태그를 지우고 글자는 남긴다', () => {
    expect(stripBBCode('[h1]최고[/h1] [b]강력 추천[/b] [i]기울임[/i] [u]밑줄[/u] [strike]취소[/strike]'))
      .toBe('최고 강력 추천 기울임 밑줄 취소')
  })

  it('대소문자를 가리지 않는다', () => {
    expect(stripBBCode('[B]굵게[/B]')).toBe('굵게')
  })

  it('링크는 글자만 남기고 주소는 버린다', () => {
    expect(stripBBCode('공략은 [url=https://example.com]여기[/url] 참고')).toBe('공략은 여기 참고')
  })

  it('목록 항목은 줄을 바꿔 점으로 표시한다', () => {
    expect(stripBBCode('장점[list][*]스토리[*]음악[/list]')).toBe('장점\n• 스토리\n• 음악')
  })

  it('스포일러 내용은 가린다', () => {
    expect(stripBBCode('엔딩은 [spoiler]주인공이 죽는다[/spoiler] 충격')).toBe('엔딩은 (스포일러) 충격')
  })

  it('닫는 스포일러 태그가 없으면 끝까지 가린다', () => {
    expect(stripBBCode('엔딩은 [spoiler]주인공이 죽')).toBe('엔딩은 (스포일러)')
  })

  it('글 끝에 남은 태그 조각을 지운다', () => {
    expect(stripBBCode('[b]좋다[/b] 다만 [/ur')).toBe('좋다 다만')
    expect(stripBBCode('참고: [url=https://exa')).toBe('참고:')
    expect(stripBBCode('끝 [')).toBe('끝')
  })

  it('태그가 아닌 대괄호는 그대로 둔다', () => {
    expect(stripBBCode('[10/10] 갓겜')).toBe('[10/10] 갓겜')
    expect(stripBBCode('평점 [9점]')).toBe('평점 [9점]')
  })

  it('태그를 지우고 남은 빈 줄을 정리한다', () => {
    expect(stripBBCode('[h1]제목[/h1]\n\n\n\n본문[hr][/hr]')).toBe('제목\n\n본문')
  })
})
