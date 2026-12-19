package io.github.githubpse.reviewanalyzer.analysis.service;

import java.time.Duration;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.MAX_RUN;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 정기 분석과 시험 실행의 마감이 시작 시각 + 실행 상한(16시간)인지, 정기 분석이 실행당 건수 상한을 지키는지 확인한다.
 * 고정 종료 시각은 없다.
 */
@ExtendWith(OutputCaptureExtension.class)
class AnalysisRunnerTest {

	static final Instant NOW = Instant.parse("2026-11-29T16:07:00Z");   // KST 11-30 01:07

	AnalysisJob job = mock(AnalysisJob.class);

	@Test
	void 수집_뒤_분석은_시작_시각에서_16시간_뒤까지_실행당_상한만큼_분석한다() {
		given(job.run(eq("수집 뒤"), any(), anyInt()))
				.willReturn(new AnalysisJob.Result(4, 0, 0, AnalysisJob.StopReason.DONE, Duration.ZERO));

		runner(true).runAfterCollect();

		then(job).should().run(eq("수집 뒤"), eq(Instant.parse("2026-11-30T08:07:00Z")), eq(10_000));
	}

	@Test
	void 정기_분석이_실행당_상한을_채우면_도달_로그를_남긴다(CapturedOutput output) {
		given(job.run(eq("수집 뒤"), any(), anyInt()))
				.willReturn(new AnalysisJob.Result(10_000, 0, 1_234, AnalysisJob.StopReason.LIMIT, Duration.ZERO));

		runner(true).runAfterCollect();

		assertThat(output).contains("[analysis] 실행 상한 도달 상한=10000건 남음=1234건");
	}

	@Test
	void 꺼져_있으면_수집_뒤에도_분석하지_않는다() {
		runner(false).runAfterCollect();

		then(job).shouldHaveNoInteractions();
	}

	@Test
	void 시험_실행은_꺼져_있어도_최대_건수까지만_돌고_상한은_같다() {
		runner(false).runManual();

		then(job).should().run(eq("시험 실행"), eq(NOW.plus(MAX_RUN)), eq(100));
	}

	private AnalysisRunner runner(boolean enabled) {
		return new AnalysisRunner(job, properties(enabled, 20, 10000, 3000, MAX_RUN, null, null),
				Clock.fixed(NOW, ZoneOffset.UTC));
	}
}
