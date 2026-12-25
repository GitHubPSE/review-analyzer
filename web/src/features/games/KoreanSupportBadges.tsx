import { Check, Minus, X } from 'lucide-react'
import { Badge } from '@/components/ui/badge'

type SupportBadgeProps = { label: string; supported: boolean | null }

/** 지원이면 체크와 이름, 미지원·확인 중이면 아이콘과 전체 문구. 마우스 툴팁에도 전체 문구를 준다 */
function SupportBadge({ label, supported }: SupportBadgeProps) {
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
      {full}
    </Badge>
  )
}

/** 한국어 자막(인터페이스 포함)·음성 지원 여부(상세). 목록과 상세 머리의 모바일은 짧은 글자(KoreanSupportText)를 쓴다 */
export function KoreanSupportBadges({ text, voice }: { text: boolean | null; voice: boolean | null }) {
  return (
    <div className="flex flex-wrap gap-1.5">
      <SupportBadge label="한국어 자막" supported={text} />
      <SupportBadge label="한국어 음성" supported={voice} />
    </div>
  )
}
