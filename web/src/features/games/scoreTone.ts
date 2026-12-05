import type { ScoreTone } from '@/lib/format'

/** 평가 배지 색. Steam 평가와 항목 분석 라벨이 같은 색 구분을 쓴다 */
export const SCORE_TONE_CLASS: Record<ScoreTone, string> = {
  positive: 'bg-sky-100 text-sky-800',
  mixed: 'bg-amber-100 text-amber-800',
  negative: 'bg-red-100 text-red-800',
  none: 'bg-muted text-muted-foreground',
}
