import { ImageOff } from 'lucide-react'
import { cn } from '@/lib/utils'

/** Steam 헤더 이미지(460x215 비율). 아직 수집 전이면 빈 자리를 보여 준다 */
export function GameImage({ src, alt, className }: { src: string | null; alt: string; className?: string }) {
  return (
    <div className={cn('aspect-[460/215] overflow-hidden bg-muted', className)}>
      {src ? (
        <img src={src} alt={alt} loading="lazy" className="size-full object-cover" />
      ) : (
        <div className="flex size-full items-center justify-center text-muted-foreground">
          <ImageOff aria-hidden className="size-6" />
          <span className="sr-only">이미지 없음</span>
        </div>
      )}
    </div>
  )
}
