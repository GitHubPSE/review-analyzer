import type { GameDetail } from '@/api/types'
import { GameImage } from '@/features/games/GameImage'
import { gameName } from '@/features/games/gameText'
import { TITLE_BAR_HEIGHT } from '@/lib/titleBar'
import { cn } from '@/lib/utils'

/**
 * 리뷰를 내려 읽는 동안에도 어떤 게임인지 보이게 화면 위에 고정하는 띠. 상세의 이름(h1)이 위로 지나가면 나타난다.
 * 이름이 h1 과 겹치므로 화면 읽기에서는 뺀다. 숨길 때도 DOM 에 두어 나타나고 사라지는 움직임을 준다.
 */
export function GameTitleBar({ game, visible }: { game: GameDetail; visible: boolean }) {
  return (
    <div
      aria-hidden
      data-game-title-bar
      style={{ height: TITLE_BAR_HEIGHT }}
      className={cn(
        'fixed inset-x-0 top-0 z-20 bg-header text-header-foreground shadow-sm transition-[translate,opacity,visibility] duration-200 motion-reduce:transition-none',
        visible ? 'visible translate-y-0 opacity-100' : 'invisible -translate-y-full opacity-0',
      )}
    >
      <div className="mx-auto flex h-full max-w-6xl items-center gap-3 px-4">
        <GameImage src={game.headerImageUrl} alt="" className="h-7 shrink-0 rounded-sm" />
        <span className="truncate font-heading font-semibold">{gameName(game)}</span>
      </div>
    </div>
  )
}
