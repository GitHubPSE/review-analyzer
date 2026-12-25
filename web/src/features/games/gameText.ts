import { decodeHtmlEntities } from '@/lib/text'

/** 화면에 보여 줄 게임 이름. 이름을 아직 받지 못했으면 Steam 앱 번호로 대신한다 */
export function gameName(game: { name: string | null; steamAppId: number }): string {
  return game.name ? decodeHtmlEntities(game.name) : `Steam 앱 ${game.steamAppId}`
}

/** 목록 순위 숫자의 툴팁. 유료만 보기처럼 화면 순위가 상점 순위와 다를 때만 상점 순위를 알려 준다 */
export function storeRankTitle(game: { rank: number | null; storeRank: number | null }): string | undefined {
  return game.storeRank !== null && game.storeRank !== game.rank ? `Steam 최고 인기 ${game.storeRank}위` : undefined
}

/** 주황으로 강조할 순위(1~3위)인지 */
export function isTopRank(rank: number | null): boolean {
  return rank !== null && rank <= 3
}
