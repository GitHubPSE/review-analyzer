import { ChevronLeft, ChevronRight } from 'lucide-react'
import { useEffect, useRef, useState, type ReactNode } from 'react'
import type { Screenshot } from '@/api/types'
import { GameImage } from '@/features/games/GameImage'
import { scrollBehavior } from '@/lib/motion'
import { cn } from '@/lib/utils'
import { ScreenshotDialog } from './ScreenshotDialog'
import { screenshotAlt, scrollRoom, visibleScreenshots } from './screenshots'

/**
 * 대표 이미지와 그 아래 스크린샷 줄. 작은 그림을 누르면 위 자리에 나오고, 위의 스크린샷을 누르면 화면 가득 띄운다.
 * 위 자리의 크기는 늘 대표 이미지와 같다(16:9 스크린샷은 위아래가 조금 잘린다). 스크린샷이 없으면 대표 이미지만 그린다.
 */
export function GameGallery({
  name,
  headerImageUrl,
  screenshots,
}: {
  name: string
  headerImageUrl: string | null
  screenshots: Screenshot[] | undefined
}) {
  const [failedUrls, setFailedUrls] = useState<ReadonlySet<string>>(new Set())
  /** 위 자리에 보여 줄 스크린샷의 작은 그림 주소. null 이면 대표 이미지 */
  const [selectedUrl, setSelectedUrl] = useState<string | null>(null)
  /** 화면 가득 띄운 그림. 띄운 동안 작은 그림이 늦게 실패해 줄에서 빠져도 보던 것이 바뀌지 않게 그때의 목록을 함께 둔다 */
  const [opened, setOpened] = useState<{ shots: Screenshot[]; index: number } | null>(null)
  const openerRef = useRef<HTMLButtonElement>(null)

  const shots = visibleScreenshots(screenshots, failedUrls)
  // 고른 그림을 받지 못해 빠졌으면 -1 이 되어 대표 이미지로 돌아간다
  const selectedIndex = shots.findIndex((shot) => shot.thumbnailUrl === selectedUrl)

  function dropFailed(url: string) {
    setFailedUrls((urls) => new Set(urls).add(url))
  }

  function closeDialog() {
    setOpened(null)
    // 버튼을 눌러도 포커스를 주지 않는 브라우저가 있어 직접 돌려준다
    openerRef.current?.focus()
  }

  return (
    <div className="space-y-2">
      {selectedIndex === -1 ? (
        <GameImage src={headerImageUrl} alt="" className="rounded-t-xl md:rounded-xl" />
      ) : (
        <button
          ref={openerRef}
          type="button"
          onClick={() => setOpened({ shots, index: selectedIndex })}
          className="block aspect-[460/215] w-full cursor-zoom-in overflow-hidden rounded-t-xl bg-muted outline-none focus-visible:ring-3 focus-visible:ring-ring md:rounded-xl"
        >
          <img
            src={shots[selectedIndex].thumbnailUrl}
            alt={screenshotAlt(name, selectedIndex, shots.length)}
            onError={() => dropFailed(shots[selectedIndex].thumbnailUrl)}
            className="size-full object-cover"
          />
          <span className="sr-only"> 크게 보기</span>
        </button>
      )}

      {shots.length > 0 && (
        <ThumbnailStrip>
          <Thumbnail
            src={headerImageUrl}
            alt={`${name} 대표 이미지`}
            selected={selectedIndex === -1}
            onSelect={() => setSelectedUrl(null)}
          />
          {shots.map((shot, index) => (
            <Thumbnail
              key={shot.thumbnailUrl}
              src={shot.thumbnailUrl}
              alt={screenshotAlt(name, index, shots.length)}
              selected={index === selectedIndex}
              onSelect={() => setSelectedUrl(shot.thumbnailUrl)}
              onError={() => dropFailed(shot.thumbnailUrl)}
            />
          ))}
        </ThumbnailStrip>
      )}

      {opened && (
        <ScreenshotDialog
          name={name}
          shots={opened.shots}
          index={opened.index}
          onIndexChange={(index) => setOpened({ ...opened, index })}
          onClose={closeDialog}
        />
      )}
    </div>
  )
}

/** 옆으로 넘기는 줄. 손가락은 그대로 밀고, 마우스를 쓰는 화면에는 화살표를 둔다(더 볼 것이 없는 쪽은 숨긴다) */
function ThumbnailStrip({ children }: { children: ReactNode }) {
  const listRef = useRef<HTMLUListElement>(null)
  const [room, setRoom] = useState({ before: false, after: false })

  useEffect(() => {
    const list = listRef.current
    if (!list) return
    const update = () => {
      const next = scrollRoom(list)
      setRoom((prev) => (prev.before === next.before && prev.after === next.after ? prev : next))
    }
    update()
    list.addEventListener('scroll', update, { passive: true })
    // 칸 폭이 바뀌거나 받지 못한 그림이 빠지면 다시 계산한다
    const resize = typeof ResizeObserver !== 'undefined' ? new ResizeObserver(update) : null
    resize?.observe(list)
    const mutation = new MutationObserver(update)
    mutation.observe(list, { childList: true })
    return () => {
      list.removeEventListener('scroll', update)
      resize?.disconnect()
      mutation.disconnect()
    }
  }, [])

  function scrollPage(direction: 1 | -1) {
    const list = listRef.current
    list?.scrollBy({ left: direction * list.clientWidth * 0.8, behavior: scrollBehavior() })
  }

  return (
    <div className="relative mx-4 md:mx-0">
      {/* 안쪽 여백은 포커스 테두리가 잘리지 않을 자리다 */}
      <ul
        ref={listRef}
        aria-label="스크린샷"
        className="-m-1 flex snap-x scroll-px-1 gap-1.5 overflow-x-auto p-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
      >
        {children}
      </ul>
      {room.before && <StripArrow direction="before" onClick={() => scrollPage(-1)} />}
      {room.after && <StripArrow direction="after" onClick={() => scrollPage(1)} />}
    </div>
  )
}

/** 마우스 전용이다. 키보드와 화면 읽기는 작은 그림을 바로 옮겨 다니므로(줄이 따라 움직인다) 화살표는 건너뛴다 */
function StripArrow({ direction, onClick }: { direction: 'before' | 'after'; onClick: () => void }) {
  const Icon = direction === 'before' ? ChevronLeft : ChevronRight
  return (
    <button
      type="button"
      aria-hidden
      tabIndex={-1}
      onClick={onClick}
      className={cn(
        'absolute top-1/2 hidden size-7 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full border bg-background shadow-sm hover:bg-muted pointer-fine:flex',
        direction === 'before' ? 'left-1' : 'right-1',
      )}
    >
      <Icon className="size-4" />
    </button>
  )
}

function Thumbnail({
  src,
  alt,
  selected,
  onSelect,
  onError,
}: {
  src: string | null
  alt: string
  selected: boolean
  onSelect: () => void
  onError?: () => void
}) {
  return (
    <li className="w-24 shrink-0 snap-start">
      <button
        type="button"
        aria-pressed={selected}
        onClick={onSelect}
        className={cn(
          'block aspect-video w-full cursor-pointer overflow-hidden rounded-md border-2 bg-muted outline-none focus-visible:ring-2 focus-visible:ring-ring',
          selected ? 'border-primary' : 'border-transparent',
        )}
      >
        {src ? (
          <img src={src} alt={alt} loading="lazy" onError={onError} className="size-full object-cover" />
        ) : (
          <span className="sr-only">{alt}</span>
        )}
      </button>
    </li>
  )
}
