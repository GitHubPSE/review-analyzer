import { Check, Minus, X } from 'lucide-react'
import { Badge } from '@/components/ui/badge'

type SupportBadgeProps = { label: string; supported: boolean | null; compact: boolean }

/**
 * compact(목록 카드)는 "미지원·확인 중"을 글자 대신 아이콘으로 보여 줘서 두 배지가 한 줄에 들어가게 한다.
 * 화면 낭독기와 마우스 툴팁에는 전체 문구를 준다.
 */
function SupportBadge({ label, supported, compact }: SupportBadgeProps) {
  const status = supported === null ? '확인 중' : supported ? '지원' : '미지원'
  const full = `${label} ${status}`
  if (supported) {
    return (
      <Badge variant="outline" className="border-emerald-200 bg-emerald-50 text-emerald-800" title={full}>
        <Check aria-hidden />
        {label}
        <span className="sr-only"> 지원</span>
      </Badge>
    )
  }
  const Icon = supported === null ? Minus : X
  return (
    <Badge variant="outline" className="text-muted-foreground" title={full}>
      <Icon aria-hidden />
      {compact ? (
        <>
          {label}
          <span className="sr-only"> {status}</span>
        </>
      ) : (
        full
      )}
    </Badge>
  )
}

/** 한국어 자막(인터페이스 포함)·음성 지원 여부 */
export function KoreanSupportBadges({
  text,
  voice,
  compact = false,
}: {
  text: boolean | null
  voice: boolean | null
  /** 목록 카드용: 한 줄에 고정 */
  compact?: boolean
}) {
  return (
    <div className={compact ? 'flex flex-nowrap gap-1.5 overflow-hidden' : 'flex flex-wrap gap-1.5'}>
      <SupportBadge label="한국어 자막" supported={text} compact={compact} />
      <SupportBadge label="한국어 음성" supported={voice} compact={compact} />
    </div>
  )
}
