/**
 * 2단계 LLM 리뷰 분석 항목.
 * key는 백엔드가 쓸 항목 키와 같다. 2단계 API가 생기면 응답의 aspect 값을 이 목록으로 화면 이름에 붙인다.
 */
export const RATING_ASPECTS = [
  { key: 'gameplay', label: '게임플레이' },
  { key: 'story', label: '스토리' },
  { key: 'graphics', label: '그래픽' },
  { key: 'sound', label: '사운드' },
  { key: 'performance', label: '최적화·안정성' },
  { key: 'value', label: '가격 대비 가치' },
  { key: 'service', label: '운영·서비스' },
] as const

/** 성향형: 등급 없이 분포만 보여 준다 */
export const TENDENCY_ASPECTS = [
  { key: 'difficulty', label: '난이도' },
  { key: 'length', label: '플레이 분량' },
] as const

export type AspectKey = (typeof RATING_ASPECTS)[number]['key'] | (typeof TENDENCY_ASPECTS)[number]['key']
