package io.github.githubpse.reviewanalyzer.collect.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.githubpse.reviewanalyzer.analysis.config.ManualAnalysisMode;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob;
import io.github.githubpse.reviewanalyzer.analysis.service.VersionCompletion;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.collect.service.CollectLock;
import io.github.githubpse.reviewanalyzer.collect.service.ReviewQualityStats;
import io.github.githubpse.reviewanalyzer.global.lock.AdvisoryLock;
import io.github.githubpse.reviewanalyzer.global.notify.OpsNotifier;
import io.github.githubpse.reviewanalyzer.review.service.ReviewRetentionService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.env.MockEnvironment;

/**
 * 수동 수집(run-on-startup)과 수집 잠금으로 겹침을 막는지(잠금 자체는 AdvisoryLock 테스트가 실제 DB 로 확인),
 * 한 바퀴가 끝나면 요약 1통, 사람이 손대야 하는 실패는 즉시 알림을 보내고 알림이 실패해도 다음 단계가 도는지 확인한다.
 */
class CollectSchedulerTest {

	CollectJob collectJob = mock(CollectJob.class);
	ReviewRetentionService retention = mock(ReviewRetentionService.class);
	AnalysisRunner analysisRunner = mock(AnalysisRunner.class);
	CollectLock lock = mock(CollectLock.class);
	OpsNotifier notifier = mock(OpsNotifier.class);
	/** 상시 앱: 실행 인수 없음 */
	ManualAnalysisMode manualMode = new ManualAnalysisMode(new DefaultApplicationArguments(), new MockEnvironment());
	/** 2026-12-19 01:00 KST */
	Clock clock = Clock.fixed(Instant.parse("2026-12-18T16:00:00Z"), ZoneOffset.UTC);

	@BeforeEach
	void freeLock() {
		given(lock.tryAcquire()).willAnswer(invocation -> Optional.of(mock(AdvisoryLock.Held.class)));
		given(collectJob.run()).willReturn(collectResult(false));
		given(retention.deleteExpired()).willReturn(3);
		given(analysisRunner.runAfterCollect()).willReturn(Optional.of(analysisResult(AnalysisJob.StopReason.DONE)));
	}

	@Test
	void 기본값이면_기동해도_수집하지_않는다() {
		scheduler(false).collectOnStartup();

		verifyNoInteractions(collectJob, retention, analysisRunner);
	}

	@Test
	void 수동_분석_앱에서는_정기_수집과_기동_직후_수집이_돌지_않는다() {
		manualMode = new ManualAnalysisMode(new DefaultApplicationArguments("--analysis-manual"), new MockEnvironment());

		scheduler(true).collect();
		scheduler(true).collectOnStartup();

		verifyNoInteractions(collectJob, retention, analysisRunner, notifier, lock);
	}

	@Test
	void run_on_startup이면_기동_직후_수집_정리를_한_번_돌린다() {
		scheduler(true).collectOnStartup();

		verify(collectJob, timeout(2000)).run();
		verify(retention, timeout(2000)).deleteExpired();
		verify(analysisRunner, timeout(2000)).runAfterCollect();
	}

	@Test
	void 다른_실행이_수집_잠금을_쥐고_있으면_아무것도_하지_않고_건너뛴다() {
		given(lock.tryAcquire()).willReturn(Optional.empty());

		scheduler(false).collect();

		verifyNoInteractions(collectJob, retention, analysisRunner);
	}

	@Test
	void 잠금_확인이_실패하면_이번_실행은_건너뛴다() {
		given(lock.tryAcquire()).willThrow(new IllegalStateException("[collect] 잠금을 확인하지 못했습니다"));

		scheduler(false).collect();

		verifyNoInteractions(collectJob, retention, analysisRunner);
	}

	@Test
	void 수집_잠금은_수집과_정리가_끝나면_풀고_분석은_그_뒤에_돈다() {
		AdvisoryLock.Held held = mock(AdvisoryLock.Held.class);
		given(lock.tryAcquire()).willReturn(Optional.of(held));

		scheduler(false).collect();

		InOrder order = inOrder(collectJob, retention, held, analysisRunner);
		order.verify(collectJob).run();
		order.verify(retention).deleteExpired();
		order.verify(held).close();
		order.verify(analysisRunner).runAfterCollect();
	}

	// ---- 운영 알림 ----

	@Test
	void 정상_한_바퀴면_분석까지_끝난_뒤_요약_1통만_보낸다() {
		scheduler(false).collect();

		InOrder order = inOrder(analysisRunner, notifier);
		order.verify(analysisRunner).runAfterCollect();
		order.verify(notifier).dailySummary(anyString());
		verify(notifier, never()).failure(anyString());
		assertThat(summary()).startsWith("✅ 일일 요약 12-19 (정기)\n").contains("분석: 다 끝남");
	}

	@Test
	void 분석이_꺼져_있으면_정리_뒤에_요약을_보낸다() {
		given(analysisRunner.runAfterCollect()).willReturn(Optional.empty());

		scheduler(false).collect();

		InOrder order = inOrder(retention, notifier);
		order.verify(retention).deleteExpired();
		order.verify(notifier).dailySummary(anyString());
		assertThat(summary()).endsWith("정리: 삭제 3건\n분석: 꺼짐");
	}

	@Test
	void 수동_수집도_요약을_보내고_제목에_수동_수집을_붙인다() {
		scheduler(true).collectOnStartup();

		verify(notifier, timeout(2000)).dailySummary(anyString());
		assertThat(summary()).startsWith("✅ 일일 요약 12-19 (수동 수집)");
	}

	@Test
	void 수집_중_예외면_즉시_알리고_정리와_분석을_이어서_돌린_뒤_요약에도_남긴다() {
		given(collectJob.run()).willThrow(new IllegalStateException("내부 경로 /secret"));

		scheduler(false).collect();

		assertThat(failures()).containsExactly("❌ 수집 실패 12-19 01:00 · 예상하지 못한 오류로 중단 (IllegalStateException)");
		verify(retention).deleteExpired();
		verify(analysisRunner).runAfterCollect();
		assertThat(summary()).startsWith("❌").contains("수집: 실패(IllegalStateException)").doesNotContain("/secret");
	}

	@Test
	void 고른_게임이_너무_적어_순위를_그대로_두면_즉시_알리고_요약에도_남긴다() {
		given(collectJob.run()).willReturn(new CollectJob.Result(0, 120, 0, false, 0, 0, 0, Duration.ofMinutes(5), true,
				Optional.of(new CollectJob.KeptRanking(3, 125)), new ReviewQualityStats()));

		scheduler(false).collect();

		assertThat(failures()).containsExactly(
				"❌ 순위 유지 12-19 01:00 · 고른 게임이 3개뿐이라 순위를 바꾸지 않음 (마지막 순위 125개로 운영)");
		assertThat(summary()).startsWith("⚠️").contains("\n⚠ 고른 게임이 너무 적어 순위를 바꾸지 않음\n");
	}

	@Test
	void 차단으로_수집이_멈추면_즉시_알리고_요약에도_남긴다() {
		given(collectJob.run()).willReturn(collectResult(true));

		scheduler(false).collect();

		assertThat(failures()).containsExactly("❌ 수집 중단 12-19 01:00 · 차단 응답이 계속돼 오늘 수집을 멈춤 (기존 데이터로 운영)");
		assertThat(summary()).startsWith("❌").contains("⛔ 차단이 계속돼 오늘 수집 중단");
	}

	@Test
	void 보관_정리가_실패하면_즉시_알리고_분석은_돈다() {
		given(retention.deleteExpired()).willThrow(new DataAccessResourceFailureException("db"));

		scheduler(false).collect();

		assertThat(failures()).containsExactly(
				"❌ 보관 정리 실패 12-19 01:00 · 오래된 리뷰를 지우지 못함 (DataAccessResourceFailureException)");
		verify(analysisRunner).runAfterCollect();
		assertThat(summary()).contains("정리: 실패(DataAccessResourceFailureException)");
	}

	@Test
	void 분석이_실패율로_멈추면_즉시_알리고_요약에도_남긴다() {
		given(analysisRunner.runAfterCollect()).willReturn(Optional.of(analysisResult(AnalysisJob.StopReason.FAILURE_RATE)));

		scheduler(false).collect();

		assertThat(failures()).containsExactly("❌ 분석 중단 12-19 01:00 · 최근 실패율이 기준을 넘어 멈춤 (성공 10 · 실패 2)");
		assertThat(summary()).startsWith("❌").contains("분석: 실패율");
	}

	@Test
	void Ollama_요청이_실패해_분석이_멈추면_즉시_알린다() {
		given(analysisRunner.runAfterCollect()).willReturn(Optional.of(analysisResult(AnalysisJob.StopReason.ERROR)));

		scheduler(false).collect();

		assertThat(failures()).containsExactly("❌ 분석 중단 12-19 01:00 · Ollama 요청이 실패해 멈춤");
		assertThat(summary()).startsWith("❌");
	}

	@Test
	void 다음_버전이_실패율로_멈추면_버전을_붙여_즉시_알린다() {
		AnalysisJob.NextRun next = new AnalysisJob.NextRun("aspect-test",
				new AnalysisJob.Result(3, 7, 100, AnalysisJob.StopReason.FAILURE_RATE, Duration.ofMinutes(5)), null,
				new VersionCompletion(100, 3, 7), false);
		given(analysisRunner.runAfterCollect()).willReturn(Optional.of(new AnalysisJob.Run(
				new AnalysisJob.Result(10, 0, 0, AnalysisJob.StopReason.DONE, Duration.ofMinutes(30)), Optional.of(next))));

		scheduler(false).collect();

		assertThat(failures()).containsExactly(
				"❌ 다음 버전 분석 중단 12-19 01:00 · aspect-test 최근 실패율이 기준을 넘어 멈춤 (성공 3 · 실패 7)");
		assertThat(summary()).startsWith("❌").contains("다음 버전 aspect-test: 실패율");
	}

	@Test
	void 분석_중_예외면_즉시_알리고_요약에도_남긴다() {
		given(analysisRunner.runAfterCollect()).willThrow(new NullPointerException());

		scheduler(false).collect();

		assertThat(failures()).containsExactly("❌ 분석 실패 12-19 01:00 · 예상하지 못한 오류로 중단 (NullPointerException)");
		assertThat(summary()).contains("분석: 실패(NullPointerException)");
	}

	@Test
	void 잠금_확인이_실패하면_즉시_알림만_보내고_요약은_보내지_않는다() {
		given(lock.tryAcquire()).willThrow(new IllegalStateException("[collect] 잠금을 확인하지 못했습니다"));

		scheduler(false).collect();

		assertThat(failures()).containsExactly(
				"❌ 수집 건너뜀 12-19 01:00 · 잠금 확인 실패로 이번 실행을 건너뜀 (IllegalStateException)");
		verify(notifier, never()).dailySummary(anyString());
	}

	@Test
	void 다른_수집이_돌고_있으면_알림을_보내지_않는다() {
		given(lock.tryAcquire()).willReturn(Optional.empty());

		scheduler(false).collect();

		verifyNoInteractions(notifier);
	}

	@Test
	void 알림_구현이_예외를_던져도_정리와_분석이_이어서_돈다() {
		given(collectJob.run()).willThrow(new IllegalStateException());
		willThrow(new IllegalStateException("알림 실패")).given(notifier).failure(anyString());
		willThrow(new IllegalStateException("알림 실패")).given(notifier).dailySummary(anyString());

		scheduler(false).collect();

		verify(retention).deleteExpired();
		verify(analysisRunner).runAfterCollect();
		verify(notifier, times(1)).dailySummary(anyString());
	}

	private String summary() {
		ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
		verify(notifier, times(1)).dailySummary(message.capture());
		return message.getValue();
	}

	private List<String> failures() {
		ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
		verify(notifier, atLeast(0)).failure(message.capture());
		return message.getAllValues();
	}

	private static CollectJob.Result collectResult(boolean blocked) {
		return new CollectJob.Result(10, 1, 0, blocked, 0, 2, blocked ? 9 : 0, Duration.ofMinutes(5), true,
				Optional.empty(), new ReviewQualityStats());
	}

	private static AnalysisJob.Run analysisResult(AnalysisJob.StopReason stop) {
		return new AnalysisJob.Run(new AnalysisJob.Result(10, 2, 5, stop, Duration.ofMinutes(30)), Optional.empty());
	}

	private CollectScheduler scheduler(boolean runOnStartup) {
		SteamProperties properties = mock(SteamProperties.class);
		SteamProperties.Collect collect = mock(SteamProperties.Collect.class);
		given(properties.collect()).willReturn(collect);
		given(collect.runOnStartup()).willReturn(runOnStartup);
		given(collect.topGames()).willReturn(10);
		return new CollectScheduler(collectJob, retention, analysisRunner, properties, lock, notifier, manualMode, clock);
	}
}
