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
 * @param ioRetryWait     I/O 오류(시간 초과·연결 끊김 등)가 나면 이만큼 쉬고 한 번만 다시 시도한다
 * @param block           차단으로 보이는 응답(429·403 등)을 받았을 때 기다렸다 다시 시도하는 기준
 */
@ConfigurationProperties("steam")
public record SteamProperties(
		String storeBaseUrl,
		String apiBaseUrl,
		Duration connectTimeout,
		Duration readTimeout,
		Duration requestInterval,
		Duration ioRetryWait,
		Block block,
		Collect collect) {

	public SteamProperties {
		if (ioRetryWait == null || ioRetryWait.isNegative()) {
			throw new IllegalArgumentException("steam.io-retry-wait 는 0 이상이어야 합니다: " + ioRetryWait);
		}
	}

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
	 * 리뷰 수집·보관 설정. 게임마다 리뷰 박스(도움이 됨 순 칸 + 최신순 칸)를 채운다.
	 * 각 칸은 languages 의 앞 언어부터 채우고 모자라면 다음 언어로 채운다.
	 *
	 * @param languages           수집할 리뷰 언어(Steam API 언어 코드). 앞에 둔 언어부터 칸을 채운다
	 * @param helpfulSlot         도움이 됨 순 칸 크기. 다른 칸이 모자라면 남는 자리를 이 칸으로 채운다
	 * @param recentSlot          최신순 칸 크기. 다른 칸이 모자라면 남는 자리를 이 칸으로 채운다
	 * @param recentDailyCap      이미 있는 게임의 최신순 하루 최대 수(품질 기준 통과 수, 언어 합계). 첫날은 상한 없이 칸까지
	 * @param maxPagesPerLanguage 한 번 수집에서 정렬·언어마다 받을 최대 페이지 수(100건씩). 요청 폭주를 막는 안전장치
	 * @param helpfulDayRange     "도움이 됨 순" 대상 기간(일)
	 * @param helpfulIntervalDays "도움이 됨 순" 수집 주기(일)
	 * @param helpfulWeekdaySplit true 면 도움이 됨 순을 게임마다 정해진 요일(게임 id % 7)에만 받아 하루 요청량을 고르게 한다
	 * @param fillAllToday        true 면 이번 실행은 요일·주기·하루 상한을 무시하고 모든 게임의 박스를 채운다(배포 첫날 수동 수집용)
	 * @param retentionDays       박스 밖 리뷰를 수집하고 이 일수가 지나면 정리 단계에서 지운다. 박스 안 리뷰는 지우지 않는다
	 * @param quality             저장하지 않을 리뷰(플레이 시간 짧음, 너무 짧음, 같은 글자 반복) 기준
	 */
	public record Review(
			List<String> languages,
			int helpfulSlot,
			int recentSlot,
			int recentDailyCap,
			int maxPagesPerLanguage,
			int helpfulDayRange,
			int helpfulIntervalDays,
			boolean helpfulWeekdaySplit,
			boolean fillAllToday,
			int retentionDays,
			Quality quality) {

		public Review {
			languages = List.copyOf(languages);
			positive("helpful-slot", helpfulSlot);
			positive("recent-slot", recentSlot);
			positive("recent-daily-cap", recentDailyCap);
			positive("max-pages-per-language", maxPagesPerLanguage);
			positive("helpful-day-range", helpfulDayRange);
			positive("helpful-interval-days", helpfulIntervalDays);
			positive("retention-days", retentionDays);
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

		/** 박스 전체 크기(두 칸 합) */
		public int boxSize() {
			return helpfulSlot + recentSlot;
		}

		private static void positive(String key, int value) {
			if (value < 1) {
				throw new IllegalArgumentException("steam.collect.review." + key + " 는 1 이상이어야 합니다: " + value);
			}
		}
	}

	/**
	 * 저장하지 않을 리뷰 기준. 길이는 BBCode 태그와 안 보이는 문자를 지우고 앞뒤 공백만 자른 뒤 센다.
	 *
	 * @param minLength            언어별 최소 길이(문자 수). 이보다 짧으면 저장하지 않는다
	 * @param minPlaytimeMinutes   작성 시점 최소 플레이 시간(분). 이보다 짧거나 값이 없으면 저장하지 않는다
	 * @param noPlaytimeSkipRatio  게임에서 작성 시점 플레이 시간이 없는 리뷰가 이 비율 이상이면 그 게임만 플레이 시간 검사를 생략한다
	 *                             (통합 런처로 실행돼 Steam 이 플레이 시간을 기록하지 않는 게임)
	 * @param noPlaytimeMinSample  위 비율을 볼 최소 리뷰 수. 그날 받은 리뷰가 이보다 적으면 이미 저장된 리뷰로 본다
	 */
	public record Quality(Map<String, Integer> minLength, int minPlaytimeMinutes, double noPlaytimeSkipRatio,
			int noPlaytimeMinSample) {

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
			if (!(noPlaytimeSkipRatio > 0 && noPlaytimeSkipRatio <= 1)) {
				throw new IllegalArgumentException(
						"steam.collect.review.quality.no-playtime-skip-ratio 는 0 보다 크고 1 이하여야 합니다: " + noPlaytimeSkipRatio);
			}
			if (noPlaytimeMinSample < 1) {
				throw new IllegalArgumentException(
						"steam.collect.review.quality.no-playtime-min-sample 는 1 이상이어야 합니다: " + noPlaytimeMinSample);
			}
		}
	}
}
