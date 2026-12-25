import { ApiError } from './client'

/**
 * 화면을 오류로 바꿔야 하는 오류. 이미 받은 데이터가 있으면 뒤에서 다시 받다가 실패해도 보던 내용을 그대로 둔다(null).
 * 없는 게임(404)은 데이터가 있어도 더는 보여 줄 수 없으므로 오류로 친다.
 */
export function blockingError(query: { data: unknown; error: Error | null }): Error | null {
  const { data, error } = query
  return data === undefined || (error instanceof ApiError && error.isNotFound) ? error : null
}
