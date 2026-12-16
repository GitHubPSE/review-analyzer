package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.global.common.LogTimes;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * 분석 진행 줄. 처리한 리뷰 수가 step 건을 넘을 때마다 한 줄을 만든다(묶음 단위로 늘어나므로 경계를 넘은 첫 묶음에서 찍는다).
 * 예상끝은 지금까지의 평균 속도로 남은 건수를 처리한다고 보고 계산한다.
 */
final class AnalysisProgress {

	static final int STEP = 500;

	private final long total;
	private final Instant startedAt;
	private long lastStep;

	/**
	 * @param total     이번 실행에서 처리할 리뷰 수(시작할 때 남은 리뷰와 실행 상한 중 작은 값)
	 * @param startedAt 실행 시작 시각
	 */
	AnalysisProgress(long total, Instant startedAt) {
		this.total = total;
		this.startedAt = startedAt;
	}

	/** 처리한 수(성공 + 실패)가 다음 경계를 넘었으면 진행 줄을 돌려준다 */
	Optional<String> update(long processed, Instant now) {
		long step = processed / STEP;
		if (step <= lastStep || total <= 0) {
			return Optional.empty();
		}
		lastStep = step;
		long remaining = Math.max(total - processed, 0);
		long percent = Math.min(processed * 100 / total, 100);
		Duration elapsed = Duration.between(startedAt, now);
		Instant eta = now.plus(elapsed.multipliedBy(remaining).dividedBy(processed));
		return Optional.of("[analysis] 진행 %,d/%,d (%d%%) 남음=%,d 예상끝=%s"
				.formatted(processed, total, percent, remaining, LogTimes.timeOrDate(eta, now)));
	}
}
