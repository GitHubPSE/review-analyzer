import { useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { gamesQuery } from '@/api/queries'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { RankingHeader, RankingRow, RankingRowSkeleton } from '@/features/games/RankingRow'
import { formatRankedAt, latestInstant } from '@/lib/format'

/** 무료 포함이 기본이라(Steam 상점 화면과 같게) URL에는 껐을 때만 ?free=0을 남긴다 */
const FREE_PARAM = 'free'

export function GameListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const includeFree = searchParams.get(FREE_PARAM) !== '0'
  const query = useQuery(gamesQuery(includeFree))
  const rankedAt = query.data ? latestInstant(query.data.map((g) => g.storeRankedAt)) : null
  const rankedDate = rankedAt ? formatRankedAt(rankedAt) : null

  function toggleFree(checked: boolean) {
    setSearchParams(
      (params) => {
        if (checked) params.delete(FREE_PARAM)
        else params.set(FREE_PARAM, '0')
        return params
      },
      { replace: true },
    )
  }

  return (
    <>
      <title>Review Analyzer · 이 게임, 나한테 맞을까?</title>
      <div className="mb-6 flex flex-wrap items-end justify-between gap-x-6 gap-y-3">
        <div className="space-y-1">
          <h1 className="font-heading text-2xl font-bold tracking-tight">
            Steam 최고 인기 순위
            {rankedDate && (
              <span className="ml-2 align-middle text-xs font-normal tracking-normal text-muted-foreground/70">
                ({rankedDate} 기준)
              </span>
            )}
          </h1>
          <p className="text-sm text-muted-foreground">
            {includeFree
              ? 'Steam 상점(한국)의 최고 인기 순위입니다. 순위 번호는 상점과 같습니다.'
              : 'Steam 상점(한국)의 최고 인기 순위에서 유료 게임만 골라 1위부터 다시 매겼습니다.'}
          </p>
        </div>
        <label className="flex cursor-pointer items-center gap-2 text-sm select-none">
          <input
            type="checkbox"
            className="size-4 accent-primary"
            checked={includeFree}
            onChange={(e) => toggleFree(e.target.checked)}
          />
          무료 플레이 게임 포함
        </label>
      </div>

      {query.isError && <ErrorMessage error={query.error} onRetry={() => query.refetch()} />}

      {query.isSuccess && query.data.length === 0 && (
        <p className="py-16 text-center text-sm text-muted-foreground">아직 등록된 게임이 없습니다.</p>
      )}

      {/* 다시 받기가 실패해도 이미 받은 목록은 오류 안내 아래에 그대로 둔다 */}
      {(query.isPending || (query.data?.length ?? 0) > 0) && (
        <div className="overflow-hidden rounded-lg border bg-card">
          <RankingHeader />
          <ul className="divide-y lg:border-t">
            {query.isPending &&
              Array.from({ length: 8 }, (_, i) => (
                <li key={i}>
                  <RankingRowSkeleton />
                </li>
              ))}
            {query.data?.map((game) => (
              <li key={game.id}>
                <RankingRow game={game} />
              </li>
            ))}
          </ul>
        </div>
      )}
    </>
  )
}
