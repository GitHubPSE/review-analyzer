package io.github.githubpse.reviewanalyzer.analysis.service;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.MAX_RUN;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.review;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AspectPrompt;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** 최근 실패율이 기준을 넘으면 멈추고, 다른 실행이 잠금을 잡고 있으면 건너뛰며, 끝나면 잠금을 푸는지 확인한다 */
class AnalysisJobStopTest {

	static final Instant DEADLINE = Instant.parse("2026-11-30T08:00:00Z");

	ReviewAnalysisRepository repository = mock(ReviewAnalysisRepository.class);
	ReviewBatchAnalyzer analyzer = mock(ReviewBatchAnalyzer.class);

	/** 잠금이 비어 있어 바로 잡히는 AnalysisLock */
	static AnalysisLock freeLock() {
		AnalysisLock lock = mock(AnalysisLock.class);
		given(lock.tryAcquire()).willAnswer(invocation -> Optional.of(mock(AnalysisLock.Held.class)));
		return lock;
	}

	@Test
	void 최근_건수가_찬_뒤_실패율이_기준을_넘으면_지금_묶음까지만_하고_멈춘다() {
		// 묶음 2건, 기준 4건·20%: 두 번째 묶음 뒤 4건 중 4건 실패로 멈춘다(남은 리뷰는 계속 있음)
		List<PendingReview> pending = List.of(review(1, "a"), review(2, "b"), review(3, "c"), review(4, "d"),
				review(5, "e"), review(6, "f"));
		given(repository.findPending(anyString(), any(), anyInt())).willReturn(pending);
		given(repository.countPending(anyString())).willReturn(100L);
		given(analyzer.analyze(any(), anyList(), any())).willAnswer(invocation -> failed(invocation.<List<?>>getArgument(1).size()));

		AnalysisJob.Result result = job(new AnalysisProperties.FailureStop(4, 20), freeLock())
				.run("테스트", DEADLINE, Integer.MAX_VALUE).current();

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(0, 4, 100, AnalysisJob.StopReason.FAILURE_RATE, Duration.ZERO));
		then(analyzer).should(times(2)).analyze(any(), anyList(), any());
	}

	@Test
	void 성공이_많이_쌓인_뒤에도_최근_실패율이_기준을_넘으면_멈춘다() {
		// 최근 4건·40%: 성공 6건 뒤 실패 2건이면 누적 25%(8건 중 2건)지만 최근 4건 중 50%라 멈춘다
		given(repository.findPending(anyString(), any(), anyInt())).willReturn(List.of(review(1, "a"), review(2, "b")));
		given(repository.countPending(anyString())).willReturn(100L);
		AtomicInteger batches = new AtomicInteger();
		given(analyzer.analyze(any(), anyList(), any())).willAnswer(invocation ->
				batches.incrementAndGet() <= 3 ? succeeded(2) : failed(2));

		AnalysisJob.Result result = job(new AnalysisProperties.FailureStop(4, 40), freeLock())
				.run("테스트", DEADLINE, Integer.MAX_VALUE).current();

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(6, 2, 100, AnalysisJob.StopReason.FAILURE_RATE, Duration.ZERO));
		then(analyzer).should(times(4)).analyze(any(), anyList(), any());
	}

	@Test
	void 수동_분석도_마감과_건수_상한은_없지만_실패율이_기준을_넘으면_멈춘다() {
		given(repository.findPending(anyString(), any(), anyInt())).willReturn(List.of(review(1, "a"), review(2, "b")));
		given(repository.countPending(anyString())).willReturn(100L);
		given(analyzer.analyze(any(), anyList(), any())).willAnswer(invocation -> failed(invocation.<List<?>>getArgument(1).size()));

		AnalysisJob.Result result = job(new AnalysisProperties.FailureStop(4, 20), freeLock())
				.runManual("수동 실행", AnalysisJob.NO_DEADLINE, Integer.MAX_VALUE);

		assertThat(result.stopReason()).isEqualTo(AnalysisJob.StopReason.FAILURE_RATE);
		assertThat(result.failed()).isEqualTo(4);
	}

	@Test
	void 실패율로_멈추면_예전_버전_자동_삭제를_하지_않는다() {
		given(repository.findPending(anyString(), any(), anyInt())).willReturn(List.of(review(1, "a"), review(2, "b")));
		given(analyzer.analyze(any(), anyList(), any())).willAnswer(invocation -> failed(invocation.<List<?>>getArgument(1).size()));
		AnalysisProperties properties = AnalysisFixtures.properties(true, 2, 10000, 3000, MAX_RUN,
				new AnalysisProperties.FailureStop(2, 20), new AnalysisProperties.OldVersions(true, false, 5));
		OldVersionCleaner cleaner = mock(OldVersionCleaner.class);
		AnalysisJob job = new AnalysisJob(repository, analyzer, new AspectPrompt(properties),
				AnalysisFixtures.versions(properties), cleaner, properties, freeLock(), Clock.systemUTC());

		assertThat(job.run("수집 뒤", DEADLINE, Integer.MAX_VALUE).current().stopReason())
				.isEqualTo(AnalysisJob.StopReason.FAILURE_RATE);
		then(cleaner).should(never()).deleteIfComplete(anyString());
	}

	@Test
	void 다른_실행이_잠금을_잡고_있으면_분석하지_않고_건너뛴다() {
		AnalysisLock busy = mock(AnalysisLock.class);
		given(busy.tryAcquire()).willReturn(Optional.empty());

		AnalysisJob job = job(null, busy);

		assertThat(job.run("수집 뒤", DEADLINE, Integer.MAX_VALUE).current().stopReason()).isEqualTo(AnalysisJob.StopReason.SKIPPED);
		assertThat(job.deleteOldVersions("수동")).isEmpty();
		then(repository).shouldHaveNoInteractions();
	}

	@Test
	void 분석이_끝나면_잠금을_푼다() {
		AnalysisLock lock = mock(AnalysisLock.class);
		AnalysisLock.Held held = mock(AnalysisLock.Held.class);
		given(lock.tryAcquire()).willReturn(Optional.of(held));
		given(repository.findPending(anyString(), any(), anyInt())).willReturn(List.of());

		job(null, lock).run("수집 뒤", DEADLINE, Integer.MAX_VALUE);

		then(held).should().close();
		then(analyzer).should(never()).analyze(any(), anyList(), any());
	}

	@Test
	void 완료_로그는_실패율을_소수_한_자리로_소요_시간을_h_m_s로_쓴다() {
		assertThat(AnalysisJob.failureRate(0, 0)).isZero();
		assertThat(AnalysisJob.failureRate(159, 41)).isEqualTo(20.5);
		assertThat(AnalysisJob.formatElapsed(Duration.ofSeconds(3 * 3600 + 5 * 60 + 12))).isEqualTo("3h05m12s");
	}

	private AnalysisJob job(AnalysisProperties.FailureStop failureStop, AnalysisLock lock) {
		AnalysisProperties properties = AnalysisFixtures.properties(true, 2, 10000, 3000, MAX_RUN, failureStop, null);
		return new AnalysisJob(repository, analyzer, new AspectPrompt(properties), AnalysisFixtures.versions(properties),
				mock(OldVersionCleaner.class), properties, lock, Clock.systemUTC());
	}

	static ReviewBatchAnalyzer.Outcome succeeded(int count) {
		ReviewBatchAnalyzer.Outcome outcome = new ReviewBatchAnalyzer.Outcome();
		outcome.succeeded = count;
		outcome.requests = 1;
		return outcome;
	}

	static ReviewBatchAnalyzer.Outcome failed(int count) {
		ReviewBatchAnalyzer.Outcome outcome = new ReviewBatchAnalyzer.Outcome();
		outcome.failed = count;
		outcome.requests = count;
		return outcome;
	}
}
