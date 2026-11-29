/**
 * 백엔드 응답 타입. 각 타입 옆에 대응하는 Java DTO를 적어 둔다.
 * 백엔드에 OpenAPI 문서가 없어 직접 작성한다. DTO를 바꾸면 여기도 함께 바꾼다.
 *
 * 수집 중(COLLECTING)인 게임은 아직 받지 못한 필드가 null이다.
 */

/** 성공 응답 공통 형식. global.common.ApiResponse */
export interface ApiSuccess<T> {
  success: true
  data: T
}

/** 에러 응답. global.common.ErrorResponse (success 필드가 없다) */
export interface ApiErrorBody {
  code: string
  message: string
}

/** catalog.dto.GameStatus */
export type GameStatus = 'COLLECTING' | 'READY'

/** catalog.dto.PriceResponse. 금액은 원 단위 */
export interface Price {
  currency: string
  initialPrice: number
  finalPrice: number
  discountPercent: number
  /** 수집일(KST), yyyy-MM-dd */
  collectedDate: string
}

/** catalog.dto.GameSummaryResponse */
export interface GameSummary {
  id: number
  steamAppId: number
  status: GameStatus
  name: string | null
  headerImageUrl: string | null
  free: boolean | null
  koreanTextSupported: boolean | null
  koreanVoiceSupported: boolean | null
  /** 0~9, Steam 리뷰 요약 점수(전체 언어 기준) */
  reviewScore: number | null
  reviewScoreLabel: string | null
  totalReviews: number | null
  /** 목록 안 순위(1위부터, 무료·비게임 등을 뺀 순서). 화면에는 이 값을 보여 준다. 현재 TOP 밖이면 null */
  rank: number | null
  /** Steam 최고 동시접속자 차트(전 세계) 원래 순위. 뺀 앱 때문에 번호가 건너뛴다 */
  chartRank: number | null
  /** 차트의 최고 동시접속자 수 */
  chartPeakPlayers: number | null
  /** 순위를 반영한 시각(ISO, UTC). 목록 제목 옆 "기준 날짜" */
  chartRankedAt: string | null
  /** 무료 게임이거나 가격 이력이 없으면 null */
  price: Price | null
}

/** catalog.dto.GameDetailResponse */
export interface GameDetail {
  id: number
  steamAppId: number
  status: GameStatus
  name: string | null
  shortDescription: string | null
  headerImageUrl: string | null
  /** Steam의 한국어 출시일 문자열(예: "2022년 2월 25일") */
  releaseDateText: string | null
  /** releaseDateText를 파싱한 값, yyyy-MM-dd. 파싱 실패 시 null */
  releaseDate: string | null
  comingSoon: boolean | null
  free: boolean | null
  koreanTextSupported: boolean | null
  koreanVoiceSupported: boolean | null
  reviewScore: number | null
  reviewScoreLabel: string | null
  totalPositive: number | null
  totalNegative: number | null
  totalReviews: number | null
  /** ISO-8601 시각(UTC) */
  lastSyncedAt: string | null
  /** 목록 안 순위(1위부터, 무료·비게임 등을 뺀 순서). 화면에는 이 값을 보여 준다. 현재 TOP 밖이면 null */
  rank: number | null
  /** Steam 최고 동시접속자 차트(전 세계) 원래 순위. 뺀 앱 때문에 번호가 건너뛴다 */
  chartRank: number | null
  /** 차트의 최고 동시접속자 수 */
  chartPeakPlayers: number | null
  storeUrl: string
  price: Price | null
  /** 최근 90일 일별 가격, 날짜 오름차순. 무료 게임이면 비어 있다 */
  priceHistory: Price[]
}

/** review.dto.ReviewResponse. 한국어 리뷰만 온다 */
export interface Review {
  id: number
  positive: boolean
  /** 원문 전체. Steam BBCode가 그대로 들어 있다. 말줄임은 화면에서 한다 */
  content: string
  /** 작성 시점 플레이 시간(시간, 내림) */
  playtimeHours: number | null
  votesUp: number
  /** ISO-8601 시각(UTC) */
  writtenAt: string
}

/**
 * review.dto.ReviewPageResponse. 키셋(커서) 페이지네이션, 전체 개수는 주지 않는다.
 * nextCursor는 해석하지 않고 다음 요청에 그대로 넘긴다. null이면 마지막 페이지다
 */
export interface ReviewPage {
  reviews: Review[]
  nextCursor: string | null
  steamReviewsUrl: string
}
