package io.github.githubpse.reviewanalyzer.analysis.scheduler;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.versions;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.config.ManualAnalysisMode;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.global.notify.OpsNotifier;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.mock.env.MockEnvironment;

/**
 * 수동 분석은 --analysis-manual 로 띄운 앱에서만 시작하고, 끝나면 알림을 한 번 보내고 앱을 닫는다.
 * 평소 설정(인수 없음)으로 켜면 시작하지 않는다.
 */
class AnalysisSchedulerTest {

	static final Instant AT = Instant.parse("2026-12-27T05:05:00Z");   // KST 12-27 14:05

	AnalysisRunner runner = mock(AnalysisRunner.class);
	OpsNotifier notifier = mock(OpsNotifier.class);
	ConfigurableApplicationContext context = mock(ConfigurableApplicationContext.class);
	AnalysisProperties properties = properties("aspect-v4", "aspect-test", null);

	@Test
	void 평소_설정으로_켜면_수동_분석이_시작되지_않는다() {
		scheduler().runManualOnStartup();

		then(runner).shouldHaveNoInteractions();
		then(context).shouldHaveNoInteractions();
	}

	@Test
	void 수동_분석이_끝나면_결과를_한_번_알리고_앱을_닫는다() {
		given(runner.runManual(OptionalInt.empty())).willReturn(
				new AnalysisJob.Result(5_012, 8, 0, AnalysisJob.StopReason.DONE, Duration.ofHours(41).plusMinutes(10)));

		scheduler("--analysis-manual").runManual();

		then(notifier).should().manualAnalysis(
				"✅ 수동 분석 다 끝남 12-27 14:05 · aspect-test · 성공 5,012 · 실패 8(0.2%) · 남음 0 · 소요 41h 10m");
		then(context).should().close();
	}

	@Test
	void 수동_분석이_실패율로_멈추거나_예외가_나도_알리고_앱을_닫는다() {
		given(runner.runManual(OptionalInt.of(300))).willReturn(
				new AnalysisJob.Result(150, 50, 4_000, AnalysisJob.StopReason.FAILURE_RATE, Duration.ofMinutes(30)));
		scheduler("--analysis-manual=300").runManual();

		given(runner.runManual(any())).willThrow(new IllegalStateException("내부"));
		scheduler("--analysis-manual").runManual();

		ArgumentCaptor<String> messages = ArgumentCaptor.forClass(String.class);
		then(notifier).should(org.mockito.Mockito.times(2)).manualAnalysis(messages.capture());
		assertThat(messages.getAllValues()).containsExactly(
				"❌ 수동 분석 실패율 12-27 14:05 · aspect-test · 성공 150 · 실패 50(25%) · 남음 4,000 · 소요 0h 30m",
				"❌ 수동 분석 실패 12-27 14:05 · aspect-test 예상하지 못한 오류로 중단 (IllegalStateException)");
		then(context).should(org.mockito.Mockito.times(2)).close();
	}

	private AnalysisScheduler scheduler(String... args) {
		return new AnalysisScheduler(runner, properties, versions(properties),
				new ManualAnalysisMode(new DefaultApplicationArguments(args), new MockEnvironment()), notifier, context,
				Clock.fixed(AT, ZoneOffset.UTC));
	}
}
