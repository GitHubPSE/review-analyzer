const NAMED_ENTITIES: Record<string, string> = {
  amp: '&',
  lt: '<',
  gt: '>',
  quot: '"',
  apos: "'",
  nbsp: ' ',
}

/**
 * Steam appdetails의 문자열(short_description 등)은 HTML 엔티티가 들어 있는 채로 저장돼 있다.
 * 예: "Dungeons &amp; Dragons". 화면에 글자로 보여 주기 위해 엔티티만 바꾼다(태그를 해석하지 않는다).
 * 모르는 이름 엔티티는 그대로 둔다.
 */
export function decodeHtmlEntities(text: string): string {
  return text.replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (match, entity: string) => {
    if (entity[0] === '#') {
      const codePoint =
        entity[1] === 'x' || entity[1] === 'X' ? parseInt(entity.slice(2), 16) : parseInt(entity.slice(1), 10)
      return codePoint > 0 && codePoint <= 0x10ffff ? String.fromCodePoint(codePoint) : match
    }
    return NAMED_ENTITIES[entity.toLowerCase()] ?? match
  })
}

/** 목적격 조사. 마지막 글자에 받침이 있으면 "을", 없으면 "를"(한글이 아니면 "를") */
export function objectParticle(word: string): '을' | '를' {
  const code = word.charCodeAt(word.length - 1) - 0xac00
  return code >= 0 && code < 11172 && code % 28 !== 0 ? '을' : '를'
}
