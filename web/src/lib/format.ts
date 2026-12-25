const numberFormat = new Intl.NumberFormat('ko-KR')

/** 66000 → "66,000원" */
export function formatWon(amount: number): string {
  return `${numberFormat.format(amount)}원`
}

/** 761237 → "761,237" */
export function formatCount(count: number): string {
  return numberFormat.format(count)
}

/**
 * 날짜 문자열(yyyy-MM-dd)을 "2026. 11. 15." 형태로 바꾼다.
 * 백엔드의 LocalDate는 이미 KST 기준 날짜라 시간대 변환 없이 그대로 쓴다.
 */
export function formatLocalDate(date: string): string {
  const [year, month, day] = date.split('-').map(Number)
  return `${year}. ${month}. ${day}.`
}

const kstDateFormat = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul',
  year: 'numeric',
  month: 'numeric',
  day: 'numeric',
})

/** ISO-8601 시각(UTC)을 KST 날짜로 바꾼다. 보는 기기의 시간대와 관계없이 같은 날짜를 보여준다 */
export function formatInstantDate(instant: string): string {
  return kstDateFormat.format(new Date(instant))
}

const kstDateTimeParts = new Intl.DateTimeFormat('en-US', {
  timeZone: 'Asia/Seoul',
  month: 'numeric',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
})

/**
 * 순위 기준 시각. ISO-8601 시각(UTC)을 KST "월.일 시:분"(예: "12.17 01:00")으로 바꾼다.
 * 보는 기기의 시간대와 관계없이 같은 값을 보여준다. 24시간제다
 */
export function formatRankedAt(instant: string): string {
  const parts = Object.fromEntries(
    kstDateTimeParts.formatToParts(new Date(instant)).map((part) => [part.type, part.value]),
  )
  return `${parts.month}.${parts.day} ${parts.hour}:${parts.minute}`
}

/** 순위에 든 날짜. ISO-8601 시각(UTC)을 KST "월.일"(예: "12.12")로 바꾼다. 보는 기기의 시간대와 관계없다 */
export function formatRankedDate(instant: string): string {
  return formatRankedAt(instant).split(' ')[0]
}

/** ISO 시각 중 가장 늦은 값. 하나도 없으면 null */
export function latestInstant(instants: (string | null)[]): string | null {
  let latest: string | null = null
  for (const instant of instants) {
    if (instant !== null && (latest === null || Date.parse(instant) > Date.parse(latest))) latest = instant
  }
  return latest
}

/** 작성 시점 플레이 시간. 0시간(1시간 미만)도 구분해서 보여준다 */
export function formatPlaytime(hours: number | null): string | null {
  if (hours === null) return null
  if (hours === 0) return '1시간 미만 플레이'
  return `${formatCount(hours)}시간 플레이`
}

/** 긍정 비율(%), 소수점 없이. 리뷰가 없으면 null */
export function positiveRatio(positive: number | null, negative: number | null): number | null {
  // == null: 필드가 없는 예전 API 응답(undefined)이어도 NaN 대신 "비율 없음"으로 본다
  if (positive == null || negative == null || positive + negative === 0) return null
  return Math.round((positive / (positive + negative)) * 100)
}

export type ScoreTone = 'positive' | 'mixed' | 'negative' | 'none'

/** Steam 리뷰 요약 점수(0~9)를 색 구분용 톤으로 바꾼다. 6 이상 긍정, 5 복합, 1~4 부정 */
export function reviewScoreTone(score: number | null): ScoreTone {
  if (score === null || score <= 0) return 'none'
  if (score >= 6) return 'positive'
  if (score === 5) return 'mixed'
  return 'negative'
}
