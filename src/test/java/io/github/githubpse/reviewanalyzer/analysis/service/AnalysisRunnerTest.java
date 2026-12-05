package io.github.githubpse.reviewanalyzer.analysis.service;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties.Window;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** 시각은 KST. 테스트의 Instant 는 UTC 라서 9시간을 뺀 값이다 */
class AnalysisRunnerTest {

	/** 수집 뒤가 아닌 예약 창. 기본 설정에는 없어서 테스트에서 만든다 */
	static final Window SCHEDULED = new Window(LocalTime.of(4, 30), LocalTime.of(8, 0), false);

	AnalysisJob job = mock(AnalysisJob.class);

	@Test
	void 수집이_01시07분에_끝나면_06시까지_분석한다() {
		runner("2026-11-29T16:07:00Z").runAfterCollect();   // KST 11-30 01:07

		then(job).should().run(eq("수집 뒤"), eq(Instant.parse("2026-11-29T21:00:00Z")), eq(Integer.MAX_VALUE));
	}

	@Test
	void 수집이_06시_뒤에_끝나면_수집_뒤_분석은_건너뛴다() {
		runner("2026-11-29T21:05:00Z").runAfterCollect();   // KST 06:05

		then(job).shouldHaveNoInteractions();
	}

	@Test
	void 예약_창은_시작_시각부터_창_끝까지_분석한다() {
		runner("2026-11-29T19:30:00Z").runWindow(SCHEDULED);   // KST 04:30

		then(job).should().run(eq("04:30 창"), eq(Instant.parse("2026-11-29T23:00:00Z")), eq(Integer.MAX_VALUE));
	}

	@Test
	void 꺼져_있으면_창이_와도_분석하지_않는다() {
		AnalysisProperties base = properties(20, 10000, 3000);
		AnalysisProperties disabled = new AnalysisProperties(false, base.baseUrl(), base.model(), base.promptVersion(),
				base.connectTimeout(), base.requestTimeout(), base.numCtx(), base.keepAlive(), base.batchSize(),
				base.batchMaxChars(), base.reviewMaxChars(), base.windows(), base.backupTime(), base.backupDuration(),
				base.manual(), base.oldVersions());
		AnalysisRunner runner = new AnalysisRunner(job, disabled, clockAt("2026-11-29T16:07:00Z"));

		runner.runAfterCollect();
		runner.runWindow(SCHEDULED);

		then(job).shouldHaveNoInteractions();
	}

	@Test
	void 시험_실행은_창과_상관없이_최대_건수까지만_돈다() {
		runner("2026-11-29T06:00:00Z").runManual();   // KST 15:00, 창 밖

		then(job).should().run(eq("시험 실행"), any(), eq(100));
	}

	private AnalysisRunner runner(String instant) {
		return new AnalysisRunner(job, properties(20, 10000, 3000), clockAt(instant));
	}

	private static Clock clockAt(String instant) {
		return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
	}
}
