/** 리뷰 목록에서 접힌 상태로 보여 줄 글자 수 */
export const REVIEW_PREVIEW_LENGTH = 300

export interface Truncated {
  text: string
  truncated: boolean
}

const segmenter = typeof Intl !== 'undefined' && 'Segmenter' in Intl ? new Intl.Segmenter('ko') : null

/** 화면에 보이는 글자(자소 결합·이모지 묶음 포함) 단위로 나눈다. Segmenter가 없으면 코드 포인트 단위 */
function graphemes(text: string): string[] {
  return segmenter ? Array.from(segmenter.segment(text), (s) => s.segment) : Array.from(text)
}

/**
 * 앞에서 limit 글자까지만 남긴다. 이모지·결합 문자를 중간에서 자르지 않는다.
 * 잘랐으면 끝 공백·빈 줄을 지운다. BBCode를 지운 뒤의 글에 쓴다.
 */
export function truncateText(text: string, limit: number = REVIEW_PREVIEW_LENGTH): Truncated {
  // 대부분의 리뷰는 짧으므로 UTF-16 길이로 먼저 거른다(글자 수는 UTF-16 길이보다 클 수 없다)
  if (text.length <= limit) {
    return { text, truncated: false }
  }
  const parts = graphemes(text)
  if (parts.length <= limit) {
    return { text, truncated: false }
  }
  return { text: parts.slice(0, limit).join('').trimEnd(), truncated: true }
}
