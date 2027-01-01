import type { AspectTone } from './aspects'

/**
 * 항목 등급 7단계 색. 상세의 배지와 목록의 칸이 함께 쓴다. Steam 평가 배지(scoreTone.ts)와는 따로 둔다.
 * 글자는 모두 바탕과 4.5:1 이상이다(흰 글자 10.0:1 이상, 진한 글자 5.5:1 이상)
 */
export const ASPECT_TONE_CLASS: Record<AspectTone, string> = {
  overwhelminglyPositive: 'bg-[#123f66] text-white',
  veryPositive: 'bg-[#6aa5d8] text-[#0f2a44]',
  mostlyPositive: 'bg-[#c9dcee] text-[#1e3a5f]',
  mixed: 'bg-[#e7e7e7] text-[#404040]',
  mostlyNegative: 'bg-[#f1cccc] text-[#7a2626]',
  veryNegative: 'bg-[#e08a85] text-[#4a1010]',
  overwhelminglyNegative: 'bg-[#7a2323] text-white',
  none: 'bg-muted text-foreground',
}

/** 강점·긍정, 약점·부정 칩의 색 */
export const POSITIVE_CHIP_CLASS = ASPECT_TONE_CLASS.mostlyPositive
export const NEGATIVE_CHIP_CLASS = ASPECT_TONE_CLASS.mostlyNegative

/** 흰 카드 위 강점·약점 글자(목록). 흰 바탕 대비 9:1 이상 */
export const POSITIVE_TEXT_CLASS = 'text-[#1e3a5f]'
export const NEGATIVE_TEXT_CLASS = 'text-[#7a2626]'

/** 긍정 비율 막대. 등급과 상관없이 모든 항목이 같은 두 색이다(배지는 등급, 막대는 긍정과 부정의 비율) */
export const BAR_POSITIVE_CLASS = 'bg-[#1e5a8a]'
export const BAR_NEGATIVE_CLASS = 'bg-[#f1cccc]'
