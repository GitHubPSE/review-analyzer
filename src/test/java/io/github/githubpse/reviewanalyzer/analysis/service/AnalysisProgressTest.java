package io.github.githubpse.reviewanalyzer.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** 분석 진행 줄: 500건 경계를 넘을 때마다 한 번, 예상끝은 지금까지의 평균 속도로 계산한다. */
class AnalysisProgressTest {

	/** 한국 05:00 */
	static final Instant START = Instant.parse("2026-12-16T20:00:00Z");

	@Test
	void 경계를_넘은_첫_묶음에서만_한_줄을_찍는다() {
		AnalysisProgress progress = new AnalysisProgress(10_000, START);

		assertThat(progress.update(480, START.plusSeconds(60))).isEmpty();
		assertThat(progress.update(500, START.plusSeconds(600))).isPresent();
		assertThat(progress.update(520, START.plusSeconds(620))).isEmpty();
		assertThat(progress.update(1_000, START.plusSeconds(1_200))).isPresent();
	}

	@Test
	void 처리_수와_비율_남은_수_예상끝을_찍는다() {
		AnalysisProgress progress = new AnalysisProgress(10_000, START);

		// 1시간에 3,000건 → 남은 7,000건은 2시간 20분 → 06:00 + 2:20
		assertThat(progress.update(3_000, START.plus(Duration.ofHours(1))))
				.hasValue("[analysis] 진행 3,000/10,000 (30%) 남음=7,000 예상끝=08:20");
	}

	@Test
	void 예상끝이_다음_날이면_날짜를_붙인다() {
		AnalysisProgress progress = new AnalysisProgress(10_000, START);

		// 12-17 15:00 에 500건(10시간) → 남은 9,500건은 190시간 뒤
		assertThat(progress.update(500, START.plus(Duration.ofHours(10))).orElseThrow()).endsWith("예상끝=12-25 13:00");
	}

	@Test
	void 처리할_리뷰가_없으면_찍지_않는다() {
		assertThat(new AnalysisProgress(0, START).update(500, START.plusSeconds(60))).isEmpty();
	}
}
