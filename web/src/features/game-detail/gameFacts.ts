import type { GameFeature } from '@/api/types'
import { decodeHtmlEntities } from '@/lib/text'

/** 머리에 보여 줄 회사 수. 더 있으면 "외 N곳" */
export const COMPANY_LIMIT = 2

const FEATURE_TEXT: Record<GameFeature, string> = {
  SINGLE_PLAYER: '싱글',
  MULTI_PLAYER: '멀티',
  CO_OP: '협동',
  CONTROLLER: '컨트롤러',
}

/** 플레이 방식 이름. 필드가 없는 예전 응답이면 빈 배열, 모르는 코드는 뺀다 */
export function featureNames(features: readonly GameFeature[] | null | undefined): string[] {
  return (features ?? []).flatMap((feature) => (FEATURE_TEXT as Partial<Record<string, string>>)[feature] ?? [])
}

/** 회사 이름을 잇는다. 이름 안에 쉼표가 있어(예: "FromSoftware, Inc.") 쉼표로 잇지 않는다. 없으면 null */
export function companyText(names: readonly string[] | null | undefined): string | null {
  if (names == null || names.length === 0) return null
  const shown = names.slice(0, COMPANY_LIMIT).map(decodeHtmlEntities).join(' · ')
  const rest = names.length - COMPANY_LIMIT
  return rest > 0 ? `${shown} 외 ${rest}곳` : shown
}

/** 배급사는 개발사와 다를 때만 보여 준다. 순서만 다르면 같은 것으로 본다 */
export function publisherText(
  developers: readonly string[] | null | undefined,
  publishers: readonly string[] | null | undefined,
): string | null {
  const sorted = (names: readonly string[] | null | undefined) => JSON.stringify([...(names ?? [])].sort())
  return sorted(developers) === sorted(publishers) ? null : companyText(publishers)
}
