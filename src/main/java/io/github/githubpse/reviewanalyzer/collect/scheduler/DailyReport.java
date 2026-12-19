package io.github.githubpse.reviewanalyzer.collect.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import java.time.Instant;
import java.util.Optional;

/**
 * 수집 → 정리 → 분석 한 바퀴의 결과(매일 요약 알림용). 단계마다 값 또는 예외 종류 중 하나가 있다.
 *
 * @param manual    기동 직후 수동 수집이면 true
 * @param startedAt 한 바퀴를 시작한 시각
 * @param analysis  분석이 꺼져 있으면 빈 Optional 이 값으로 들어 있다
 */
record DailyReport(boolean manual, Instant startedAt, Step<CollectJob.Result> collect, Step<Integer> retention,
		Step<Optional<AnalysisJob.Result>> analysis) {

	/** 한 단계의 결과. 예외로 끝났으면 value 는 null 이고 error 에 예외 클래스 이름이 있다 */
	record Step<T>(T value, String error) {

		static <T> Step<T> ok(T value) {
			return new Step<>(value, null);
		}

		static <T> Step<T> failed(Exception e) {
			return new Step<>(null, e.getClass().getSimpleName());
		}

		boolean isFailed() {
			return error != null;
		}
	}
}
