/** 화면에서 빼는 장르(Steam 한국어 장르 이름). "무료 플레이"는 가격 칸의 "무료"와 겹친다. API·DB 는 그대로 둔다 */
const HIDDEN_GENRES = new Set(['무료 플레이'])

/** 순위표에 보여 줄 장르 수 */
export const LIST_GENRE_LIMIT = 2

/** 화면에 보여 줄 장르 전부(상세). 새 필드가 없는 예전 API 응답이면 빈 배열 */
export function visibleGenres(genres: readonly string[] | null | undefined): string[] {
  return (genres ?? []).filter((genre) => !HIDDEN_GENRES.has(genre))
}

/** 순위표에 보여 줄 장르. 뺄 장르를 먼저 빼고 앞에서 최대 LIST_GENRE_LIMIT 개. 새 필드가 없는 예전 API 응답이면 빈 배열 */
export function listGenres(genres: readonly string[] | null | undefined): string[] {
  return visibleGenres(genres).slice(0, LIST_GENRE_LIMIT)
}
