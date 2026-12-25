import { ImageOff } from 'lucide-react'
import { cn } from '@/lib/utils'

/**
 * Steam 헤더 이미지(460x215 비율). 아직 수집 전이면 빈 자리를 보여 준다.
 * zoomOnHover 면 바깥 group 에 마우스를 올릴 때 칸 크기는 그대로 두고 그림만 살짝 커진다.
 */
export function GameImage({
  src,
  alt,
  className,
  zoomOnHover = false,
}: {
  src: string | null
  alt: string
  className?: string
  zoomOnHover?: boolean
}) {
  return (
    <div className={cn('aspect-[460/215] overflow-hidden bg-muted', className)}>
      {src ? (
        <img
          src={src}
          alt={alt}
          loading="lazy"
          className={cn(
            'size-full object-cover',
            zoomOnHover && 'motion-safe:transition-[scale] motion-safe:duration-200 motion-safe:group-hover:scale-105',
          )}
        />
      ) : (
        <div className="flex size-full items-center justify-center text-muted-foreground">
          <ImageOff aria-hidden className="size-6" />
          <span className="sr-only">이미지 없음</span>
        </div>
      )}
    </div>
  )
}
