package io.github.githubpse.reviewanalyzer.analysis.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 2단계 LLM 항목 분석 설정. 기본값은 application.yml 의 analysis.* 에 있다.
 * 잘못된 값은 기동할 때 막는다.
 *
 * @param enabled        false 면 정기 분석(수집 뒤)을 실행하지 않는다
 * @param baseUrl        Ollama 주소. 운영은 앱 컨테이너에서 호스트의 Ollama 로 host.docker.internal:11434
 * @param model          Ollama 모델 이름. review_analysis.model_name 에 남는다
 * @param promptVersion  프롬프트 버전. 같은 버전으로 분석한 리뷰는 다시 분석하지 않는다. 프롬프트를 바꾸면 올린다
 * @param connectTimeout Ollama 연결 제한 시간
 * @param requestTimeout 요청 1회 응답 제한 시간. 상한이 지나도 진행 중인 요청은 이 시간 안에 끝난다
 * @param numCtx         컨텍스트 길이(토큰). 요청마다 바뀌면 Ollama 가 모델을 다시 올리므로 고정한다
 * @param keepAlive      분석하는 동안 모델을 메모리에 남겨 둘 시간
 * @param batchSize      한 요청에 묶는 리뷰 최대 수
 * @param batchMaxChars  한 요청에 묶는 리뷰 본문 글자 수 합계 상한(컨텍스트를 넘지 않게)
 * @param reviewMaxChars 리뷰 1건에서 보내는 최대 글자 수(BBCode 를 지운 뒤 앞부분)
 * @param maxRunDuration 한 번 실행의 안전 상한. 남은 리뷰가 있어도 이 시간이 지나면 새 요청을 보내지 않는다.
 *                       분석은 수집 스케줄러 스레드에서 돌아서, 다음 날 01:00 을 넘기면 그날 수집이 건너뛰어진다.
 *                       최대 22시간은 수집·정리가 2시간 안에 끝난다는 가정이라 기본 16시간처럼 여유를 둔다
 * @param maxReviewsPerRun 정기 분석 한 번에 분석할 최대 리뷰 수. 넘으면 다음 날 이어서 한다(시험 실행은 manual 을 따른다)
 * @param failureStop    실행 중 실패율이 높으면 멈추는 기준(모델·프롬프트가 망가졌을 때 실패만 쌓이지 않게)
 * @param manual         시험 실행(분석만 한 번)
 * @param oldVersions    예전 프롬프트 버전 분석 삭제. 기본은 꺼짐
 */
@ConfigurationProperties("analysis")
public record AnalysisProperties(
		boolean enabled,
		String baseUrl,
		String model,
		String promptVersion,
		Duration connectTimeout,
		Duration requestTimeout,
		int numCtx,
		String keepAlive,
		int batchSize,
		int batchMaxChars,
		int reviewMaxChars,
		Duration maxRunDuration,
		int maxReviewsPerRun,
		FailureStop failureStop,
		Manual manual,
		OldVersions oldVersions) {

	static final Duration MAX_RUN_DURATION_LIMIT = Duration.ofHours(22);

	public AnalysisProperties {
		require(baseUrl != null && !baseUrl.isBlank(), "analysis.base-url 이 필요합니다");
		require(model != null && !model.isBlank(), "analysis.model 이 필요합니다");
		require(promptVersion != null && !promptVersion.isBlank(), "analysis.prompt-version 이 필요합니다");
		require(numCtx >= 2048, "analysis.num-ctx 는 2048 이상이어야 합니다: " + numCtx);
		require(batchSize >= 1, "analysis.batch-size 는 1 이상이어야 합니다: " + batchSize);
		require(reviewMaxChars >= 1, "analysis.review-max-chars 는 1 이상이어야 합니다: " + reviewMaxChars);
		require(batchMaxChars >= reviewMaxChars, "analysis.batch-max-chars(" + batchMaxChars
				+ ") 는 review-max-chars(" + reviewMaxChars + ") 이상이어야 합니다");
		require(requestTimeout != null && requestTimeout.isPositive(), "analysis.request-timeout 이 필요합니다");
		require(maxRunDuration != null && maxRunDuration.isPositive()
				&& maxRunDuration.compareTo(MAX_RUN_DURATION_LIMIT) <= 0,
				"analysis.max-run-duration 는 0보다 크고 22시간 이하여야 합니다(다음 날 01:00 수집과 겹치지 않게): " + maxRunDuration);
		require(maxReviewsPerRun >= 1, "analysis.max-reviews-per-run 는 1 이상이어야 합니다: " + maxReviewsPerRun);
		failureStop = failureStop == null ? new FailureStop(200, 20) : failureStop;
		manual = manual == null ? new Manual(false, 100) : manual;
		oldVersions = oldVersions == null ? new OldVersions(false, false, 5) : oldVersions;
	}

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new IllegalArgumentException(message);
		}
	}

	/**
	 * 실패율 중단. 이번 실행에서 최근 recentReviews 건의 실패율(실패 / (성공 + 실패))이 maxRate% 를 넘으면
	 * 지금 묶음까지만 하고 멈춘다. 실행 전체 누적이 아니라 최근 결과로 보므로, 성공이 많이 쌓인 뒤 망가져도 빨리 멈춘다.
	 * 운영 환경변수로는 받지 않는다(기본값만 쓴다).
	 *
	 * @param recentReviews 실패율을 계산하는 최근 처리 건수. 이만큼 처리하기 전에는 판단하지 않는다(초반 몇 건으로 멈추지 않게)
	 * @param maxRate       실패율 상한(%)
	 */
	public record FailureStop(int recentReviews, double maxRate) {

		public FailureStop {
			require(recentReviews >= 1, "analysis.failure-stop.recent-reviews 는 1 이상이어야 합니다: " + recentReviews);
			require(maxRate >= 0 && maxRate <= 100, "analysis.failure-stop.max-rate 는 0~100 이어야 합니다: " + maxRate);
		}

		/** 최근 처리 결과(최대 recentReviews 건)로 멈춰야 하는지. recentReviews 건이 차기 전에는 멈추지 않는다 */
		public boolean shouldStop(int recentSucceeded, int recentFailed) {
			int processed = recentSucceeded + recentFailed;
			return processed >= recentReviews && recentFailed * 100.0 / processed > maxRate;
		}
	}

	/**
	 * 시험 실행. 운영 서버에서 처리 속도와 결과를 볼 때, 앱을 한 번 더 띄우면서 runOnStartup 을 켠다.
	 * 기동이 끝나면 한 번만 돌고, enabled 를 보지 않고 maxReviews 건까지만 분석한다. 다른 분석이 돌고 있으면 건너뛴다.
	 *
	 * @param runOnStartup true 면 기동 직후 한 번 분석한다
	 * @param maxReviews   한 번에 분석할 최대 리뷰 수
	 */
	public record Manual(boolean runOnStartup, int maxReviews) {
		public Manual {
			require(maxReviews >= 1, "analysis.manual.max-reviews 는 1 이상이어야 합니다: " + maxReviews);
		}
	}

	/**
	 * 예전 프롬프트 버전 분석 삭제. 현재 버전 분석이 다 끝났을 때만 지운다:
	 * 현재 버전 미분석 0건, 성공 1건 이상, 실패율(실패 / (성공 + 실패)) maxFailureRate% 이하.
	 * review_aspect 는 ON DELETE CASCADE 로 함께 지워진다.
	 *
	 * @param autoDelete      true 면 분석 실행이 끝날 때마다 조건을 보고 지운다. 기본 false
	 * @param deleteOnStartup true 면 기동 직후 한 번 조건을 보고 지운다(수동 실행). 기본 false
	 * @param maxFailureRate  현재 버전 실패율 상한(%). 기본 5
	 */
	public record OldVersions(boolean autoDelete, boolean deleteOnStartup, double maxFailureRate) {

		public OldVersions {
			require(maxFailureRate >= 0 && maxFailureRate <= 100,
					"analysis.old-versions.max-failure-rate 는 0~100 이어야 합니다: " + maxFailureRate);
		}
	}
}
