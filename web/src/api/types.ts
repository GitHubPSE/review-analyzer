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
  /** 출시일 yyyy-MM-dd(상세와 같음). 목록은 연도만 보여 준다 */
  releaseDate: string | null
  totalPositive: number | null
  totalNegative: number | null
  /** Steam 장르 이름(Steam 장르 번호 순). 없으면 빈 배열 */
  genres: string[]
  /** 메타크리틱 점수. 없으면 null */
  metacriticScore: number | null
  /** 화면에 보여 줄 순위. 무료 포함 목록이면 storeRank 와 같고, 유료만 보는 목록이면 1부터 다시 매긴다 */
  rank: number | null
  /** Steam 상점(한국) "최고 인기" 순위를 게임만 센 번호(1부터 빈칸 없음). 제외 앱·비게임 등은 번호를 차지하지 않는다 */
  storeRank: number | null
  /** 순위를 반영한 시각(ISO, UTC). 목록 제목 옆 "기준 시각" */
  storeRankedAt: string | null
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
  /**
   * false 면 오늘 수집 대상 순위 밖이다. 바뀌지 않는 정보(이름·소개·이미지·출시일·무료·한국어 지원·상점 링크)만 오고
   * 순위·가격·가격 추이·Steam 평가는 null 이나 빈 값이다
   */
  ranked: boolean
  /** Steam 상점(한국) "최고 인기" 순위(무료 포함). 순위 밖이면 null */
  storeRank: number | null
  /** 유료 게임만 센 순위(목록에서 유료만 볼 때의 화면 순위와 같다). 무료 게임이나 순위 밖이면 null */
  paidRank: number | null
  /** 순위 기준 시각(ISO, UTC). 순위를 받기 시작한 시각이고, 순위 밖이면 마지막으로 순위에 든 시각 */
  storeRankedAt: string | null
  storeUrl: string
  price: Price | null
  /** 최근 90일 일별 가격, 날짜 오름차순. 무료 게임이면 비어 있다 */
  priceHistory: Price[]
}

/** 리뷰 목록 정렬. recent: 최신순(기본), helpful: 도움이 됨 순 */
export type ReviewSort = 'recent' | 'helpful'

/** review.dto.ReviewResponse. 박스 안(항목별 분석에 쓰는) 한국어 리뷰만 온다 */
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
 * nextCursor는 해석하지 않고 같은 정렬의 다음 요청에 그대로 넘긴다(정렬마다 커서가 다르다). null이면 마지막 페이지다
 */
export interface ReviewPage {
  reviews: Review[]
  nextCursor: string | null
  steamReviewsUrl: string
}

/** 평가형 분석 항목 키. analysis.dto.Aspect 의 RATING */
export type RatingAspectKey = 'gameplay' | 'story' | 'graphics' | 'sound' | 'performance' | 'value' | 'service'

/** 성향형 분석 항목 키(난이도·분량). analysis.dto.Aspect 의 DIFFICULTY, LENGTH */
export type ScaleAspectKey = 'difficulty' | 'length'

/** analysis.dto.AspectLabel. Steam 평가 단계 이름을 따르지만 경계는 서비스 기준이다 */
export type AspectLabel =
  | 'OVERWHELMINGLY_POSITIVE'
  | 'VERY_POSITIVE'
  | 'POSITIVE'
  | 'MOSTLY_POSITIVE'
  | 'MIXED'
  | 'MOSTLY_NEGATIVE'
  | 'NEGATIVE'
  | 'VERY_NEGATIVE'
  | 'OVERWHELMINGLY_NEGATIVE'

/** analysis.dto.RatingAspectStat. 비율은 %(소수 1자리) */
export interface RatingAspectStat {
  mentionCount: number
  /** 분석된 리뷰 중 이 항목을 언급한 비율 */
  mentionRate: number
  positiveCount: number
  negativeCount: number
  /** aspect-v4부터 0. 화면에서는 쓰지 않는다 */
  mixedCount: number
  /** 긍정 / (긍정 + 부정). 둘 다 0이면 0 */
  positiveRate: number
  /** 긍정 + 부정이 10건 미만이면 null */
  label: AspectLabel | null
}

/** analysis.dto.ScaleAspectStat. 비율은 %(소수 1자리) */
export interface ScaleAspectStat {
  mentionCount: number
  mentionRate: number
  /** 값별 리뷰 수. 난이도는 easy/normal/hard, 분량은 short/medium/long */
  counts: Record<string, number>
  /** 가장 많은 값. 언급 10건 미만이거나 1위가 동점이면 null */
  topValue: string | null
  /** 언급 중 topValue 의 비율. topValue 가 null 이면 null */
  topRate: number | null
}

/** analysis.dto.AspectSummaryResponse. 현재 프롬프트 버전의 성공한 분석만 집계한다 */
export interface AspectSummary {
  gameId: number
  analyzedReviewCount: number
  /** ISO 시각(UTC). 분석이 없으면 null */
  lastAnalyzedAt: string | null
  /** 9개 항목이 항상 모두 있다 */
  aspects: Record<RatingAspectKey, RatingAspectStat> & Record<ScaleAspectKey, ScaleAspectStat>
}
