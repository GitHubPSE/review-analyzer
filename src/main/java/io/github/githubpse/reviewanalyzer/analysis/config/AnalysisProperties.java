package io.github.githubpse.reviewanalyzer.analysis.config;

import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 2단계 LLM 항목 분석 설정. 기본값은 application.yml 의 analysis.* 에 있다.
 * 시각은 전부 Asia/Seoul 기준이다. 잘못된 값은 기동할 때 막는다.
 *
 * @param enabled        false 면 분석을 실행하지 않는다(수집 뒤에도, 두 번째 창에도)
 * @param baseUrl        Ollama 주소. 운영은 앱 컨테이너에서 호스트의 Ollama 로 host.docker.internal:11434
 * @param model          Ollama 모델 이름. review_analysis.model_name 에 남는다
 * @param promptVersion  프롬프트 버전. 같은 버전으로 분석한 리뷰는 다시 분석하지 않는다. 프롬프트를 바꾸면 올린다
 * @param connectTimeout Ollama 연결 제한 시간
 * @param requestTimeout 요청 1회 응답 제한 시간. 창이 끝나도 진행 중인 요청은 이 시간 안에 끝난다
 * @param numCtx         컨텍스트 길이(토큰). 요청마다 바뀌면 Ollama 가 모델을 다시 올리므로 고정한다
 * @param keepAlive      분석하는 동안 모델을 메모리에 남겨 둘 시간
 * @param batchSize      한 요청에 묶는 리뷰 최대 수
 * @param batchMaxChars  한 요청에 묶는 리뷰 본문 글자 수 합계 상한(컨텍스트를 넘지 않게)
 * @param reviewMaxChars 리뷰 1건에서 보내는 최대 글자 수(BBCode 를 지운 뒤 앞부분)
 * @param windows        분석을 돌려도 되는 시간 창. 창이 끝나면 새 요청을 시작하지 않는다
 * @param backupTime     DB 백업 시각(compose.prod.yaml 의 BACKUP_TIME 과 같은 값)
 * @param backupDuration 백업에 걸리는 시간으로 잡는 여유. 이 구간과 창이 겹치면 기동에 실패한다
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
		List<Window> windows,
		LocalTime backupTime,
		Duration backupDuration,
		Manual manual,
		OldVersions oldVersions) {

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
		require(backupTime != null, "analysis.backup-time 이 필요합니다");
		require(backupDuration != null && !backupDuration.isNegative(), "analysis.backup-duration 이 필요합니다");
		windows = windows == null ? List.of() : List.copyOf(windows);
		manual = manual == null ? new Manual(false, 100) : manual;
		oldVersions = oldVersions == null ? new OldVersions(false, false, 5) : oldVersions;
		validateWindows(windows, requestTimeout, backupTime, backupDuration);
	}

	/**
	 * 창끼리 겹치지 않고, 어느 창도 백업 구간 [backupTime, backupTime + backupDuration) 과 겹치지 않아야 한다.
	 * 창이 끝난 뒤에도 진행 중인 요청이 requestTimeout 까지 이어질 수 있으므로 창 끝에 requestTimeout 을 더해 검사한다.
	 */
	private static void validateWindows(List<Window> windows, Duration requestTimeout, LocalTime backupTime,
			Duration backupDuration) {
		require(windows.stream().filter(Window::afterCollect).count() <= 1,
				"analysis.windows 중 after-collect 창은 하나만 둘 수 있습니다");
		int backupStart = minuteOfDay(backupTime);
		int backupEnd = backupStart + (int) backupDuration.toMinutes();
		int timeout = (int) Math.ceil(requestTimeout.toSeconds() / 60.0);
		for (int i = 0; i < windows.size(); i++) {
			Window window = windows.get(i);
			int start = minuteOfDay(window.start());
			int end = minuteOfDay(window.end()) + timeout;
			// 백업 구간이 자정을 넘는 경우(예: 23:50 + 30분)도 다음 날 같은 구간으로 함께 본다
			if (overlaps(start, end, backupStart, backupEnd) || overlaps(start, end, backupStart - 1440, backupEnd - 1440)
					|| overlaps(start, end, backupStart + 1440, backupEnd + 1440)) {
				throw new IllegalArgumentException("analysis.windows[" + i + "] " + window
						+ " 가 백업 구간(" + backupTime + "부터 " + backupDuration.toMinutes() + "분)과 겹칩니다."
						+ " 창이 끝난 뒤 진행 중인 요청이 최대 " + timeout + "분 더 이어질 수 있습니다");
			}
			for (int j = 0; j < i; j++) {
				Window other = windows.get(j);
				if (overlaps(start, minuteOfDay(window.end()), minuteOfDay(other.start()), minuteOfDay(other.end()))) {
					throw new IllegalArgumentException(
							"analysis.windows[" + j + "] " + other + " 와 [" + i + "] " + window + " 가 겹칩니다");
				}
			}
		}
	}

	private static boolean overlaps(int start1, int end1, int start2, int end2) {
		return start1 < end2 && start2 < end1;
	}

	private static int minuteOfDay(LocalTime time) {
		return time.getHour() * 60 + time.getMinute();
	}

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new IllegalArgumentException(message);
		}
	}

	/**
	 * 분석을 돌려도 되는 시간 창 [start, end). 자정을 넘기지 않는다.
	 *
	 * @param afterCollect true 면 이 창은 따로 시작하지 않고 수집·정리가 끝난 뒤 이어서 시작한다(수집 → 정리 → 분석).
	 *                     false 면 start 시각에 스케줄러가 시작한다
	 */
	public record Window(LocalTime start, LocalTime end, boolean afterCollect) {

		public Window {
			require(start != null && end != null, "analysis.windows 의 start, end 가 필요합니다");
			require(start.isBefore(end), "analysis.windows 의 start(" + start + ") 는 end(" + end
					+ ") 보다 앞이어야 합니다(자정을 넘기는 창은 둘로 나눕니다)");
		}

		public boolean contains(LocalTime time) {
			return !time.isBefore(start) && time.isBefore(end);
		}

		@Override
		public String toString() {
			return start + "~" + end + (afterCollect ? "(수집 뒤)" : "");
		}
	}

	/**
	 * 시험 실행. 운영 서버에서 처리 속도와 결과를 볼 때, 앱을 한 번 더 띄우면서 runOnStartup 을 켠다.
	 * 기동이 끝나면 한 번만 돌고, 시간 창과 enabled 를 보지 않고 maxReviews 건까지만 분석한다.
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
