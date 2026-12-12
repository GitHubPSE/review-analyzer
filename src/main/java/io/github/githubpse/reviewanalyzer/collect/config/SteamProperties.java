package io.github.githubpse.reviewanalyzer.collect.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Steam 수집 설정. 기본값은 application.yml 의 steam.* 에 있다.
 *
 * @param requestInterval Steam 요청 사이 최소 간격 (appdetails 는 비공식 API라 요청 제한을 고려한다)
 * @param block           차단으로 보이는 응답(429·403 등)을 받았을 때 기다렸다 다시 시도하는 기준
 */
@ConfigurationProperties("steam")
public record SteamProperties(
		String storeBaseUrl,
		String apiBaseUrl,
		Duration connectTimeout,
		Duration readTimeout,
		Duration requestInterval,
		Block block,
		Collect collect) {

	/**
	 * 차단 응답 처리. 버티기보다 물러서기를 우선한다.
	 *
	 * @param backoff       Retry-After 가 없을 때 다시 시도하기 전 대기 시간(차례대로). 개수가 곧 재시도 횟수다
	 * @param retryAfterMax Retry-After 가 이보다 길면 기다리지 않고 그날 수집을 멈춘다
	 */
	public record Block(List<Duration> backoff, Duration retryAfterMax) {

		public Block {
			if (backoff == null || backoff.isEmpty()) {
				throw new IllegalArgumentException("steam.block.backoff 는 하나 이상이어야 합니다");
			}
			backoff = List.copyOf(backoff);
			for (Duration wait : backoff) {
				if (wait.isNegative() || wait.isZero()) {
					throw new IllegalArgumentException("steam.block.backoff 는 0보다 커야 합니다: " + wait);
				}
			}
			if (retryAfterMax == null || retryAfterMax.isNegative() || retryAfterMax.isZero()) {
				throw new IllegalArgumentException("steam.block.retry-after-max 는 0보다 커야 합니다: " + retryAfterMax);
			}
		}
	}

	/**
	 * @param cron           수집 실행 시각 (Asia/Seoul 기준). "-" 면 예약하지 않는다
	 * @param runOnStartup   true 면 기동이 끝난 뒤 수집 → 보관 정리를 한 번 실행한다(수동 수집)
	 * @param topGames       Steam 상점 한국 "최고 인기" 순위에서 정보·가격·리뷰를 전부 수집할 유료 게임 수
	 * @param freeMaxRank    무료 게임은 전체 순위 이 위 안에 있을 때만 순위를 기록하고 리뷰를 수집한다
	 * @param maxRank        순위는 이 위까지만 본다. 유료 게임이 topGames 개 차지 않아도 여기서 멈춘다
	 * @param pageSize       순위 페이지 1번에 받는 개수
	 * @param excludedAppIds Steam 이 type=game 으로 분류하지만 게임이 아닌 앱(예: Wallpaper Engine).
	 *                       수집하지 않고 TOP 자리도 세지 않는다. 이미 수집한 데이터는 남는다
	 * @param excludedContentDescriptors appdetails content_descriptors.ids 에 이 중 하나라도 있으면 수집하지 않고
	 *                       순위 번호도 차지하지 않는다(3 = 성인 전용 성적 콘텐츠). 비우면 이 필터는 꺼진다
	 */
	public record Collect(boolean enabled, String cron, boolean runOnStartup, int topGames, int freeMaxRank,
			int maxRank, int pageSize, Set<Long> excludedAppIds, Set<Integer> excludedContentDescriptors,
			Review review) {

		public Collect {
			if (topGames < 1) {
				throw new IllegalArgumentException("steam.collect.top-games 는 1 이상이어야 합니다: " + topGames);
			}
			if (freeMaxRank < 0) {
				throw new IllegalArgumentException("steam.collect.free-max-rank 는 0 이상이어야 합니다: " + freeMaxRank);
			}
			// 유료 topGames 개는 적어도 topGames 위까지 봐야 찬다
			if (maxRank < topGames || maxRank < freeMaxRank) {
				throw new IllegalArgumentException("steam.collect.max-rank 는 top-games(" + topGames + "), free-max-rank("
						+ freeMaxRank + ") 이상이어야 합니다: " + maxRank);
			}
			if (pageSize < 1) {
				throw new IllegalArgumentException("steam.collect.page-size 는 1 이상이어야 합니다: " + pageSize);
			}
			excludedAppIds = excludedAppIds == null ? Set.of() : Set.copyOf(excludedAppIds);
			excludedContentDescriptors = excludedContentDescriptors == null
					? Set.of() : Set.copyOf(excludedContentDescriptors);
		}
	}

	/**
	 * 리뷰 수집·보관 설정.
	 * 리뷰는 언어마다 "도움이 됨 순"만 받는다(최신순은 받지 않는다).
	 *
	 * @param languages           수집할 리뷰 언어 (Steam API 언어 코드)
	 * @param helpfulCount        언어별 "도움이 됨 순" 목표 수(품질 기준을 통과한 수). 넘는 통과분은 버린다
	 * @param maxPagesPerLanguage 한 번 수집에서 언어마다 받을 최대 페이지 수(100건씩). 요청 폭주를 막는 안전장치
	 * @param helpfulDayRange     "도움이 됨 순" 대상 기간(일). 1 이상, retentionDays 이하
	 * @param helpfulIntervalDays "도움이 됨 순" 수집 주기(일). 처음 등록된 게임은 주기와 상관없이 수집한다
	 * @param retentionDays       보관 기간(일). 작성일이 이보다 오래된 리뷰는 수집 뒤 정리 단계에서 지운다
	 * @param quality             저장하지 않을 리뷰(플레이 시간 짧음, 너무 짧음, 같은 글자 반복) 기준
	 */
	public record Review(
			List<String> languages,
			int helpfulCount,
			int maxPagesPerLanguage,
			int helpfulDayRange,
			int helpfulIntervalDays,
			int retentionDays,
			Quality quality) {

		public Review {
			languages = List.copyOf(languages);
			if (helpfulCount < 1) {
				throw new IllegalArgumentException("steam.collect.review.helpful-count 는 1 이상이어야 합니다: " + helpfulCount);
			}
			if (maxPagesPerLanguage < 1) {
				throw new IllegalArgumentException(
						"steam.collect.review.max-pages-per-language 는 1 이상이어야 합니다: " + maxPagesPerLanguage);
			}
			if (retentionDays < 1) {
				throw new IllegalArgumentException("steam.collect.review.retention-days 는 1 이상이어야 합니다: " + retentionDays);
			}
			// 보관 기간보다 넓은 범위를 받으면 받자마자 지우고 다음 주기에 다시 받는다
			if (helpfulDayRange < 1 || helpfulDayRange > retentionDays) {
				throw new IllegalArgumentException("steam.collect.review.helpful-day-range 는 1 이상, retention-days("
						+ retentionDays + ") 이하여야 합니다: " + helpfulDayRange);
			}
			if (quality == null) {
				throw new IllegalArgumentException("steam.collect.review.quality 설정이 필요합니다");
			}
			for (String language : languages) {
				if (!quality.minLength().containsKey(language)) {
					throw new IllegalArgumentException(
							"steam.collect.review.quality.min-length." + language + " 설정이 필요합니다");
				}
			}
		}
	}

	/**
	 * 저장하지 않을 리뷰 기준. 길이는 BBCode 태그와 안 보이는 문자를 지우고 앞뒤 공백만 자른 뒤 센다.
	 *
	 * @param minLength          언어별 최소 길이(문자 수). 이보다 짧으면 저장하지 않는다
	 * @param minPlaytimeMinutes 작성 시점 최소 플레이 시간(분). 이보다 짧거나 값이 없으면 저장하지 않는다
	 */
	public record Quality(Map<String, Integer> minLength, int minPlaytimeMinutes) {

		public Quality {
			minLength = minLength == null ? Map.of() : Map.copyOf(minLength);
			minLength.forEach((language, length) -> {
				if (length < 0) {
					throw new IllegalArgumentException(
							"steam.collect.review.quality.min-length." + language + " 는 0 이상이어야 합니다: " + length);
				}
			});
			if (minPlaytimeMinutes < 0) {
				throw new IllegalArgumentException(
						"steam.collect.review.quality.min-playtime-minutes 는 0 이상이어야 합니다: " + minPlaytimeMinutes);
			}
		}
	}
}
