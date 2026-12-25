import { Check, Minus, X } from 'lucide-react'

/**
 * 목록과 상세 머리(모바일)에 쓰는 짧은 한국어 지원 표시: "한국어 자막 ✓ · 음성 ✕". ✓·✕·– 는 같은 크기 아이콘으로 그린다.
 * 화면 읽기는 숨긴 전체 문구만 한 번 읽는다. 툴팁(title)은 화면 읽기에서 뺀 쪽에 두어 같은 말을 두 번 읽지 않게 한다.
 */
export function KoreanSupportText({ text, voice }: { text: boolean | null; voice: boolean | null }) {
  const full = `한국어 자막 ${status(text)}, 한국어 음성 ${status(voice)}`
  return (
    <p className="truncate text-xs text-muted-foreground">
      <span aria-hidden title={full}>
        한국어 자막 <Mark supported={text} /> · 음성 <Mark supported={voice} />
      </span>
      <span className="sr-only">{full}</span>
    </p>
  )
}

function status(supported: boolean | null): string {
  return supported === null ? '확인 중' : supported ? '지원' : '미지원'
}

function Mark({ supported }: { supported: boolean | null }) {
  const Icon = supported === null ? Minus : supported ? Check : X
  return <Icon className="inline size-3 align-[-0.125em]" strokeWidth={2.5} />
}
