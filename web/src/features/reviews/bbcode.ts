/**
 * Steam 리뷰 원문의 BBCode를 지우고 읽을 수 있는 글로 바꾼다.
 * 백엔드는 원문 전체를 건드리지 않고 준다. 말줄임은 이 함수로 태그를 지운 뒤에 한다(truncate.ts).
 * 원문 자체가 닫히지 않은 태그로 끝나는 경우가 있어 끝의 태그 조각도 지운다.
 */

const SPOILER_TEXT = '(스포일러)'

const KNOWN_TAGS = [
  'b', 'i', 'u', 'strike', 'spoiler', 'noparse', 'code', 'quote',
  'h1', 'h2', 'h3', 'url', 'list', 'olist', 'table', 'tr', 'th', 'td', 'img', 'hr',
].join('|')

/** 여는/닫는 태그. 속성이 붙는 경우도 있다: [url=https://...], [quote=작성자] */
const TAG = new RegExp(`\\[\\/?(?:${KNOWN_TAGS})(?:=[^\\]]*)?\\]`, 'gi')

/** 글 끝에 남은 태그 조각. 예: "...[/ur", "...[url=https://exa" */
const TRUNCATED_TAG_AT_END = /\[\/?[a-z0-9*]{0,8}(?:=[^\]\n]*)?$/i

export function stripBBCode(text: string): string {
  return (
    text
      // 스포일러 내용은 보여주지 않는다(펼쳐도 가린다). 닫는 태그가 없으면 끝까지 가린다
      .replace(/\[spoiler\][\s\S]*?(?:\[\/spoiler\]|$)/gi, SPOILER_TEXT)
      // [url=주소]글자[/url] → 글자 (주소는 버린다)
      .replace(/\[url=[^\]]*\]([\s\S]*?)\[\/url\]/gi, '$1')
      // 목록 항목
      .replace(/\[\*\]/g, '\n• ')
      .replace(TAG, '')
      .replace(TRUNCATED_TAG_AT_END, '')
      // 태그를 지우고 남은 빈 줄 정리
      .replace(/[ \t]+\n/g, '\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim()
  )
}
