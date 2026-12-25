import { cn } from '@/lib/utils'
import { metacriticBand, type MetacriticTone } from './metacritic'

/**
 * 숫자 상자 색. 흰 바탕 대비가 아니라 상자 안 숫자의 대비를 4.5:1 이상으로 맞춘 값이다
 * (초록 5.0:1, 노랑 13.7:1, 빨강 6.5:1). Tailwind 기본 색표와 값이 달라서 hex 로 고정한다.
 */
const TONE_CLASS: Record<MetacriticTone, string> = {
  favorable: 'bg-[#15803d] text-white',
  mixed: 'bg-[#facc15] text-black',
  unfavorable: 'bg-[#b91c1c] text-white',
}

/**
 * 메타크리틱 점수. 진한 네모 상자 안 숫자 + 작은 회색 "메타크리틱"(Steam 평가의 연한 둥근 배지와 구분된다).
 * 색만으로 뜻을 전하지 않게 숫자를 늘 보여 주고, 화면 읽기와 툴팁에는 "메타크리틱 86점, 호평"처럼 구간 이름을 준다.
 * 로고·이미지는 쓰지 않는다(상표). 점수가 없으면 아무것도 그리지 않는다. 목록·상세 공통 크기.
 * showLabel=false 면 보이는 "메타크리틱" 글자만 뺀다(목록 카드, 상세 머리의 모바일). 화면 읽기·툴팁 문구는 그대로다.
 */
export function MetacriticScore({ score, showLabel = true }: { score: number | null; showLabel?: boolean }) {
  // == null: 필드가 없는 예전 API 응답(undefined)도 그리지 않는다
  if (score == null) return null
  const band = metacriticBand(score)
  const text = `메타크리틱 ${score}점, ${band.label}`
  return (
    <span className="inline-flex shrink-0 items-center gap-1" title={text}>
      <span
        aria-hidden
        className={cn(
          'inline-flex h-5 min-w-6 items-center justify-center rounded-sm px-1 text-xs font-bold tabular-nums',
          TONE_CLASS[band.tone],
        )}
      >
        {score}
      </span>
      {showLabel && (
        <span aria-hidden className="text-xs text-muted-foreground">
          메타크리틱
        </span>
      )}
      <span className="sr-only">{text}</span>
    </span>
  )
}
