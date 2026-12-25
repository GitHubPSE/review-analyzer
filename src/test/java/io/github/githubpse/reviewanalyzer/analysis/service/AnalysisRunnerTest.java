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
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 정기 분석의 마감이 시작 시각 + 실행 상한(16시간)이고 실행당 건수 상한을 지키는지, 수동 분석은 마감과 건수 상한 없이
 * (건수를 적었으면 그만큼) 도는지 확인한다.
 * 고정 종료 시각은 없다.
 */
@ExtendWith(OutputCaptureExtension.class)
class AnalysisRunnerTest {

	static final Instant NOW = Instant.parse("2026-11-29T16:07:00Z");   // KST 11-30 01:07

	AnalysisJob job = mock(AnalysisJob.class);

	@Test
	void 수집_뒤_분석은_시작_시각에서_16시간_뒤까지_실행당_상한만큼_분석한다() {
		given(job.run(eq("수집 뒤"), any(), anyInt()))
				.willReturn(run(new AnalysisJob.Result(4, 0, 0, AnalysisJob.StopReason.DONE, Duration.ZERO)));

		runner(true).runAfterCollect();

		then(job).should().run(eq("수집 뒤"), eq(Instant.parse("2026-11-30T08:07:00Z")), eq(10_000));
	}

	@Test
	void 정기_분석이_실행당_상한을_채우면_도달_로그를_남긴다(CapturedOutput output) {
		given(job.run(eq("수집 뒤"), any(), anyInt()))
				.willReturn(run(new AnalysisJob.Result(10_000, 0, 1_234, AnalysisJob.StopReason.LIMIT, Duration.ZERO)));

		runner(true).runAfterCollect();

		assertThat(output).contains("[analysis] 실행 상한 도달 상한=10000건 남음=1234건");
	}

	@Test
	void 꺼져_있으면_수집_뒤에도_분석하지_않는다() {
		runner(false).runAfterCollect();

		then(job).shouldHaveNoInteractions();
	}

	@Test
	void 수동_분석은_꺼져_있어도_돌고_건수를_안_적으면_마감과_건수_상한이_없다() {
		runner(false).runManual(OptionalInt.empty());

		then(job).should().runManual(eq("수동 실행"), eq(AnalysisJob.NO_DEADLINE), eq(Integer.MAX_VALUE));
	}

	@Test
	void 수동_분석에_건수를_적으면_그만큼만_한다() {
		runner(true).runManual(OptionalInt.of(500));

		then(job).should().runManual(eq("수동 실행"), eq(AnalysisJob.NO_DEADLINE), eq(500));
	}

	private static AnalysisJob.Run run(AnalysisJob.Result current) {
		return new AnalysisJob.Run(current, java.util.Optional.empty());
	}

	private AnalysisRunner runner(boolean enabled) {
		return new AnalysisRunner(job, properties(enabled, 20, 10000, 3000, MAX_RUN, null, null),
				Clock.fixed(NOW, ZoneOffset.UTC));
	}
}
