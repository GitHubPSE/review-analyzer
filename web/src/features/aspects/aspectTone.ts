import type { AspectTone } from './aspects'

/**
 * 항목 등급 배지의 5단계 색. Steam 평가 배지(scoreTone.ts)와는 따로 둔다.
 * 글자는 모두 바탕과 4.5:1 이상이다(흰 글자 6.8:1 이상, 진한 글자 6.6:1 이상)
 */
export const ASPECT_TONE_CLASS: Record<AspectTone, string> = {
  strongPositive: 'bg-[#1e5a8a] text-white',
  positive: 'bg-[#c9dcee] text-[#1e3a5f]',
  mixed: 'bg-[#e7e7e7] text-[#404040]',
  negative: 'bg-[#f1cccc] text-[#7a2626]',
  strongNegative: 'bg-[#9b3b3b] text-white',
  none: 'bg-muted text-foreground',
}

/** 강점·긍정, 약점·부정 칩의 색 */
export const POSITIVE_CHIP_CLASS = ASPECT_TONE_CLASS.positive
export const NEGATIVE_CHIP_CLASS = ASPECT_TONE_CLASS.negative

/** 긍정 비율 막대. 등급과 상관없이 모든 항목이 같은 두 색이다(배지는 등급, 막대는 긍정과 부정의 비율) */
export const BAR_POSITIVE_CLASS = 'bg-[#1e5a8a]'
export const BAR_NEGATIVE_CLASS = 'bg-[#f1cccc]'
