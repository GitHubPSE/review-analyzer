import { hashKey } from '@tanstack/react-query'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { ReviewAspectFilter, ReviewSort } from './types'
import { fetchReviews } from './games'
import { gameKeys } from './queries'

const key = (sort: ReviewSort, filter: ReviewAspectFilter | null) => hashKey(gameKeys.reviews(1, sort, filter))

describe('gameKeys.reviews', () => {
  it('정렬, 항목, 값이 하나라도 다르면 따로 저장한다', () => {
    const keys = [
      key('recent', null),
      key('helpful', null),
      key('recent', { aspect: 'performance' }),
      key('recent', { aspect: 'performance', value: 'positive' }),
      key('recent', { aspect: 'performance', value: 'negative' }),
      key('helpful', { aspect: 'performance', value: 'negative' }),
      key('recent', { aspect: 'story' }),
    ]
    expect(new Set(keys).size).toBe(keys.length)
  })

  it('같은 조건이면 같은 저장 키다', () => {
    expect(key('recent', { aspect: 'story' })).toBe(key('recent', { aspect: 'story', value: undefined }))
  })
})

describe('fetchReviews', () => {
  afterEach(() => vi.unstubAllGlobals())

  async function requestedUrl(filter: ReviewAspectFilter | null, cursor?: string): Promise<string> {
    const fetchFn = vi.fn(async (_url: string) => Response.json({ success: true, data: { reviews: [] } }))
    vi.stubGlobal('fetch', fetchFn)
    await fetchReviews(1, 'recent', filter, cursor)
    return fetchFn.mock.calls[0][0]
  }

  it('항목을 고르지 않으면 항목 조건 없이 요청한다', async () => {
    expect(await requestedUrl(null)).toMatch(/\/api\/games\/1\/reviews\?sort=recent&size=20$/)
  })

  it('항목과 값, 커서를 요청에 넣는다', async () => {
    expect(await requestedUrl({ aspect: 'performance' })).toMatch(/\?sort=recent&aspect=performance&size=20$/)
    expect(await requestedUrl({ aspect: 'performance', value: 'negative' }, 'abc')).toMatch(
      /\?sort=recent&aspect=performance&value=negative&cursor=abc&size=20$/,
    )
  })
})
