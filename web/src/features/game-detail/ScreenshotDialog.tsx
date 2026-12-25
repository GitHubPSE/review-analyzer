import { ChevronLeft, ChevronRight, X } from 'lucide-react'
import { useEffect, useRef, useState, type ReactNode } from 'react'
import type { Screenshot } from '@/api/types'
import { cn } from '@/lib/utils'
import { screenshotAlt } from './screenshots'

/**
 * 스크린샷을 화면 가득 띄운다. 큰 그림은 여기서 보는 것만 받는다. 이전·다음 버튼과 좌우 화살표 키로 넘기고 Esc 로 닫는다.
 * 브라우저 기본 dialog 라 다른 고정 요소보다 항상 위에 뜨고, 뒤쪽은 누르거나 포커스할 수 없다.
 */
export function ScreenshotDialog({
  name,
  shots,
  index,
  onIndexChange,
  onClose,
}: {
  name: string
  shots: Screenshot[]
  index: number
  onIndexChange: (index: number) => void
  onClose: () => void
}) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const [failedUrl, setFailedUrl] = useState<string | null>(null)
  const last = shots.length - 1
  const shot = shots[index]

  useEffect(() => {
    const dialog = dialogRef.current
    if (dialog && !dialog.open) dialog.showModal()
  }, [])

  function move(next: number) {
    if (next < 0 || next > last) return
    // 끝에 닿으면 누른 버튼이 사라지므로 포커스를 창으로 옮겨 화살표 키가 계속 듣게 한다
    if (next === 0 || next === last) dialogRef.current?.focus()
    onIndexChange(next)
  }

  return (
    <dialog
      ref={dialogRef}
      tabIndex={-1}
      aria-label={`${name} 스크린샷`}
      onClose={onClose}
      onKeyDown={(e) => {
        if (e.key === 'ArrowLeft') move(index - 1)
        if (e.key === 'ArrowRight') move(index + 1)
      }}
      className="h-dvh max-h-none w-dvw max-w-none bg-black text-white outline-none"
    >
      {failedUrl === shot.fullUrl ? (
        <p className="flex size-full items-center justify-center px-16 text-center text-sm">그림을 불러오지 못했어요.</p>
      ) : (
        <img
          key={shot.fullUrl}
          src={shot.fullUrl}
          alt={screenshotAlt(name, index, shots.length)}
          onError={() => setFailedUrl(shot.fullUrl)}
          className="size-full object-contain"
        />
      )}
      <p aria-live="polite" className="absolute top-4 left-4 rounded-md bg-black/60 px-2 py-1 text-sm tabular-nums">
        <span className="sr-only">스크린샷 </span>
        {index + 1}/{shots.length}
      </p>
      <DialogButton label="닫기" className="top-3 right-3" onClick={() => dialogRef.current?.close()}>
        <X aria-hidden />
      </DialogButton>
      {index > 0 && (
        <DialogButton label="이전 스크린샷" className="top-1/2 left-3 -translate-y-1/2" onClick={() => move(index - 1)}>
          <ChevronLeft aria-hidden />
        </DialogButton>
      )}
      {index < last && (
        <DialogButton label="다음 스크린샷" className="top-1/2 right-3 -translate-y-1/2" onClick={() => move(index + 1)}>
          <ChevronRight aria-hidden />
        </DialogButton>
      )}
    </dialog>
  )
}

function DialogButton({
  label,
  className,
  onClick,
  children,
}: {
  label: string
  className: string
  onClick: () => void
  children: ReactNode
}) {
  return (
    <button
      type="button"
      aria-label={label}
      onClick={onClick}
      className={cn(
        'absolute flex size-11 cursor-pointer items-center justify-center rounded-full bg-black/60 outline-none hover:bg-black/80 focus-visible:ring-3 focus-visible:ring-ring',
        className,
      )}
    >
      {children}
    </button>
  )
}
