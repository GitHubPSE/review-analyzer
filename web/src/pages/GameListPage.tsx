import { useQuery } from '@tanstack/react-query'
import { gamesQuery } from '@/api/queries'
import { ErrorMessage } from '@/components/layout/StatusMessages'
import { GameCard, GameCardSkeleton } from '@/features/games/GameCard'
import { formatInstantDate, latestInstant } from '@/lib/format'

export function GameListPage() {
  const query = useQuery(gamesQuery())
  const rankedAt = query.data ? latestInstant(query.data.map((g) => g.chartRankedAt)) : null
  const rankedDate = rankedAt ? formatInstantDate(rankedAt) : null

  return (
    <>
      <title>Review Analyzer · 이 게임, 나한테 맞을까?</title>
      <div className="mb-6 space-y-1">
        <h1 className="font-heading text-2xl font-bold tracking-tight">
          전 세계 동시접속 순위
          {rankedDate && (
            <span className="ml-2 align-middle text-xs font-normal tracking-normal text-muted-foreground/70">
              ({rankedDate} 기준)
            </span>
          )}
        </h1>
        <p className="text-sm text-muted-foreground">Steam 전 세계 최고 동시접속자 순위에서 고른 유료 인기 게임입니다.</p>
      </div>

      {query.isError && <ErrorMessage error={query.error} onRetry={() => query.refetch()} />}

      {query.isSuccess && query.data.length === 0 && (
        <p className="py-16 text-center text-sm text-muted-foreground">아직 등록된 게임이 없습니다.</p>
      )}

      <ul className="grid auto-rows-fr gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {query.isPending &&
          Array.from({ length: 8 }, (_, i) => (
            <li key={i}>
              <GameCardSkeleton />
            </li>
          ))}
        {query.data?.map((game) => (
          <li key={game.id}>
            <GameCard game={game} />
          </li>
        ))}
      </ul>
    </>
  )
}
