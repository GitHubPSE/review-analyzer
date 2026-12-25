/** 목록용 짧은 한국어 지원 표시: "한국어 자막 ✓ · 음성 ✕". 화면 읽기와 툴팁에는 전체 문구를 준다 */
export function KoreanSupportText({ text, voice }: { text: boolean | null; voice: boolean | null }) {
  const full = `한국어 자막 ${status(text)}, 한국어 음성 ${status(voice)}`
  return (
    <p className="truncate text-xs text-muted-foreground" title={full}>
      <span aria-hidden>
        한국어 자막 {mark(text)} · 음성 {mark(voice)}
      </span>
      <span className="sr-only">{full}</span>
    </p>
  )
}

function status(supported: boolean | null): string {
  return supported === null ? '확인 중' : supported ? '지원' : '미지원'
}

function mark(supported: boolean | null): string {
  return supported === null ? '–' : supported ? '✓' : '✕'
}
