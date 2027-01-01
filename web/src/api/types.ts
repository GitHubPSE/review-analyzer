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

/** catalog.dto.GameAspectSummary.AspectScore. 값과 기준은 상세의 RatingAspectStat 과 같다 */
export interface GameAspectScore {
  positiveRate: number
  /** 긍정 + 부정이 30건 미만이면 null */
  label: AspectLabel | null
  confidence: AspectConfidence
}

/** catalog.dto.GameAspectSummary. 목록에 보여 줄 항목별 평가(AI 리뷰 분석) */
export interface GameAspectSummary {
  /** 강점·약점 항목 키, 최대 2개씩(앞이 더 뚜렷한 항목). 없으면 빈 배열 */
  strengths: RatingAspectKey[]
  weaknesses: RatingAspectKey[]
  aspects: Partial<Record<RatingAspectKey, GameAspectScore>>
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
  /** 평가할 분석이 하나도 없으면 null. 웹이 API보다 먼저 배포된 동안 없을 수 있다 */
  aspectSummary?: GameAspectSummary | null
}

/** catalog.dto.GameFeature. Steam 카테고리 중 화면에 보여 줄 플레이 방식 */
export type GameFeature = 'SINGLE_PLAYER' | 'MULTI_PLAYER' | 'CO_OP' | 'CONTROLLER'

/** catalog.dto.ScreenshotResponse. Steam 상점 스크린샷 1장. 그림은 Steam 주소에서 바로 받는다 */
export interface Screenshot {
  /** 작은 그림(600x338) */
  thumbnailUrl: string
  /** 큰 그림(1920x1080). 화면 가득 띄울 때만 받는다 */
  fullUrl: string
}

/**
 * catalog.dto.GameDetailResponse.
 * 물음표가 붙은 필드는 웹이 API보다 먼저 배포된 동안 없을 수 있다
 */
export interface GameDetail {
  id: number
  steamAppId: number
  status: GameStatus
  name: string | null
  shortDescription: string | null
  headerImageUrl: string | null
  /** 스크린샷 최대 5장, 상점에 나오는 순서. 아직 받지 못했거나 순위 밖이면 빈 배열 */
  screenshots?: Screenshot[]
  /** Steam의 한국어 출시일 문자열(예: "2022년 2월 25일") */
  releaseDateText: string | null
  /** releaseDateText를 파싱한 값, yyyy-MM-dd. 파싱 실패 시 null */
  releaseDate: string | null
  comingSoon: boolean | null
  free: boolean | null
  koreanTextSupported: boolean | null
  koreanVoiceSupported: boolean | null
  /** Steam 장르 이름(목록과 같음). 없으면 빈 배열 */
  genres?: string[]
  /** 개발사. 회사 이름 안에 쉼표가 있을 수 있다. 없으면 빈 배열 */
  developers?: string[]
  publishers?: string[]
  /** 싱글 → 멀티 → 협동 → 컨트롤러 순. 없으면 빈 배열 */
  features?: GameFeature[]
  reviewScore: number | null
  reviewScoreLabel: string | null
  totalPositive: number | null
  totalNegative: number | null
  totalReviews: number | null
  /** 메타크리틱 점수. 없거나 순위 밖이면 null */
  metacriticScore?: number | null
  /** ISO-8601 시각(UTC) */
  lastSyncedAt: string | null
  /**
   * false 면 오늘 수집 대상 순위 밖이다. 바뀌지 않는 정보(이름·소개·이미지·출시일·무료·한국어 지원·장르·개발사·배급사·플레이 방식·
   * 상점 링크)만 오고 순위·가격·가격 추이·Steam 평가·메타크리틱 점수는 null 이나 빈 값이다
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

/** 평가형 항목의 값 */
export type AspectValue = 'positive' | 'negative'

/** 리뷰 목록을 거르는 분석 항목. value 가 없으면 그 항목을 말한 리뷰 전부 */
export interface ReviewAspectFilter {
  aspect: RatingAspectKey
  value?: AspectValue
}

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
  /**
   * 이 리뷰가 말한 분석 항목 → 값. 분석이 없거나 말한 항목이 없으면 빈 객체.
   * 웹이 API보다 먼저 배포된 동안 없을 수 있다
   */
  aspects?: Partial<Record<RatingAspectKey, AspectValue>> & {
    difficulty?: 'easy' | 'normal' | 'hard'
    length?: 'short' | 'medium' | 'long'
  }
}

/**
 * review.dto.ReviewPageResponse. 키셋(커서) 페이지네이션, 전체 개수는 주지 않는다.
 * nextCursor는 해석하지 않고 같은 정렬·같은 항목 조건의 다음 요청에만 그대로 넘긴다. null이면 마지막 페이지다
 */
export interface ReviewPage {
  reviews: Review[]
  nextCursor: string | null
  steamReviewsUrl: string
}

/** 평가형 분석 항목 키. analysis.dto.Aspect 의 RATING */
export type RatingAspectKey =
  | 'fun'
  | 'gameplay'
  | 'story'
  | 'graphics'
  | 'sound'
  | 'performance'
  | 'value'
  | 'service'

/**
 * analysis.dto.AspectLabel. Steam 평가 단계 이름을 따르지만 긍정 비율만으로 정한다(개수로 나누지 않음).
 * 웹과 API 의 배포 시점이 달라 여기 없는 값이 올 수도 있다. 화면은 그때 배지만 비운다
 */
export type AspectLabel =
  | 'OVERWHELMINGLY_POSITIVE'
  | 'VERY_POSITIVE'
  | 'MOSTLY_POSITIVE'
  | 'MIXED'
  | 'MOSTLY_NEGATIVE'
  | 'VERY_NEGATIVE'
  | 'OVERWHELMINGLY_NEGATIVE'

/** analysis.dto.AspectConfidence. 긍정 + 부정 30건 미만 / 30~49건("참고용") / 50건 이상 */
export type AspectConfidence = 'INSUFFICIENT' | 'REFERENCE' | 'NORMAL'

/** analysis.dto.RatingAspectStat. 비율은 %(소수 1자리). 물음표 필드는 예전 API에 없다 */
export interface RatingAspectStat {
  /** 한국어 + 영어 */
  mentionCount: number
  /** mentionCount 중 한국어. 이 항목으로 거른 리뷰 목록의 건수와 같다 */
  koreanMentionCount?: number
  /** 분석된 리뷰 중 이 항목을 언급한 비율 */
  mentionRate: number
  positiveCount: number
  negativeCount: number
  /** aspect-v4부터 0. 화면에서는 쓰지 않는다 */
  mixedCount: number
  /** 긍정 / (긍정 + 부정). 둘 다 0이면 0 */
  positiveRate: number
  /** 긍정 + 부정이 30건 미만이면 null */
  label: AspectLabel | null
  confidence?: AspectConfidence
}

/** analysis.dto.AspectSummaryResponse. 현재 프롬프트 버전의 성공한 분석만 집계한다. 물음표 필드는 예전 API에 없다 */
export interface AspectSummary {
  gameId: number
  analyzedReviewCount: number
  /** analyzedReviewCount 를 리뷰 언어로 나눈 수 */
  analyzedKoreanCount?: number
  analyzedEnglishCount?: number
  /** ISO 시각(UTC). 분석이 없으면 null */
  lastAnalyzedAt: string | null
  /** 강점·약점 항목 키, 최대 2개씩(앞이 더 뚜렷한 항목). 50건 이상인 항목만 들어가고 없으면 빈 배열 */
  strengths?: RatingAspectKey[]
  weaknesses?: RatingAspectKey[]
  /**
   * 항목 키 → 집계. 화면은 평가형만 읽고 모르는 키(aspect-v4 의 난이도·분량 difficulty·length)는 무시한다.
   * 분석 버전에 따라 항목이 달라 평가형 키도 없을 수 있다(aspect-v4 에는 fun 이 없다)
   */
  aspects: Partial<Record<RatingAspectKey, RatingAspectStat>>
}
