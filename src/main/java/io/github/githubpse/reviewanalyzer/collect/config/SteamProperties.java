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
 */
@ConfigurationProperties("steam")
public record SteamProperties(
		String storeBaseUrl,
		String apiBaseUrl,
		Duration connectTimeout,
		Duration readTimeout,
		Duration requestInterval,
		Collect collect) {

	/**
	 * @param cron           수집 실행 시각 (Asia/Seoul 기준). "-" 면 예약하지 않는다
	 * @param runOnStartup   true 면 기동이 끝난 뒤 수집 → 보관 정리를 한 번 실행한다(수동 수집)
	 * @param topGames       Steam 최고 동시접속자 차트에서 정보·가격·리뷰를 전부 수집할 게임 수(비게임 앱 제외).
	 *                       차트가 100개만 주므로 비게임 앱을 빼면 이 값을 다 채우지 못할 수 있다
	 * @param excludedAppIds Steam 이 type=game 으로 분류하지만 게임이 아닌 앱(예: Wallpaper Engine).
	 *                       수집하지 않고 TOP 자리도 세지 않는다. 이미 수집한 데이터는 남는다
	 */
	public record Collect(boolean enabled, String cron, boolean runOnStartup, int topGames, Set<Long> excludedAppIds, Review review) {

		public Collect {
			if (topGames < 1) {
				throw new IllegalArgumentException("steam.collect.top-games 는 1 이상이어야 합니다: " + topGames);
			}
			excludedAppIds = excludedAppIds == null ? Set.of() : Set.copyOf(excludedAppIds);
		}
	}

	/**
	 * 리뷰 수집·보관 설정.
	 * 리뷰는 언어마다 "도움이 됨 순"만 받는다(최신순은 받지 않는다).
	 *
	 * @param languages           수집할 리뷰 언어 (Steam API 언어 코드)
	 * @param helpfulCount        언어별 "도움이 됨 순" 상한
	 * @param helpfulDayRange     "도움이 됨 순" 대상 기간(일). 1 이상, retentionDays 이하
	 * @param helpfulIntervalDays "도움이 됨 순" 수집 주기(일). 처음 등록된 게임은 주기와 상관없이 수집한다
	 * @param retentionDays       보관 기간(일). 작성일이 이보다 오래된 리뷰는 수집 뒤 정리 단계에서 지운다
	 * @param quality             저장하지 않을 리뷰(너무 짧음, 반복 문자, 그림 문자) 기준
	 */
	public record Review(
			List<String> languages,
			int helpfulCount,
			int helpfulDayRange,
			int helpfulIntervalDays,
			int retentionDays,
			Quality quality) {

		public Review {
			languages = List.copyOf(languages);
			if (helpfulCount < 1) {
				throw new IllegalArgumentException("steam.collect.review.helpful-count 는 1 이상이어야 합니다: " + helpfulCount);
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
	 * 저장하지 않을 리뷰 기준. 길이는 BBCode·공백을 지우고 같은 글자 반복을 1자로 접은 뒤 센다.
	 *
	 * @param minLength      언어별 최소 길이(문자 수). 이보다 짧으면 저장하지 않는다
	 * @param minLetterRatio 정리한 글자 중 문자(한글·영문 등)의 최소 비율(0~1). 점자·기호로 그린 그림 리뷰를 거른다
	 * @param minVotesUp     최소 "도움이 됨" 수. 0 이면 보지 않는다
	 */
	public record Quality(Map<String, Integer> minLength, double minLetterRatio, int minVotesUp) {

		public Quality {
			minLength = minLength == null ? Map.of() : Map.copyOf(minLength);
			minLength.forEach((language, length) -> {
				if (length < 0) {
					throw new IllegalArgumentException(
							"steam.collect.review.quality.min-length." + language + " 는 0 이상이어야 합니다: " + length);
				}
			});
			if (minLetterRatio < 0 || minLetterRatio > 1) {
				throw new IllegalArgumentException(
						"steam.collect.review.quality.min-letter-ratio 는 0~1 이어야 합니다: " + minLetterRatio);
			}
			if (minVotesUp < 0) {
				throw new IllegalArgumentException(
						"steam.collect.review.quality.min-votes-up 은 0 이상이어야 합니다: " + minVotesUp);
			}
		}
	}
}
