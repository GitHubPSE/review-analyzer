package io.github.githubpse.reviewanalyzer.collect.scheduler;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.collect.service.CollectLock;
import io.github.githubpse.reviewanalyzer.global.lock.AdvisoryLock;
import io.github.githubpse.reviewanalyzer.review.service.ReviewRetentionService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/** 수동 수집(run-on-startup)과 수집 잠금으로 겹침을 막는지 확인한다(잠금 자체는 AdvisoryLock 테스트가 실제 DB 로 확인) */
class CollectSchedulerTest {

	CollectJob collectJob = mock(CollectJob.class);
	ReviewRetentionService retention = mock(ReviewRetentionService.class);
	AnalysisRunner analysisRunner = mock(AnalysisRunner.class);
	CollectLock lock = mock(CollectLock.class);

	@BeforeEach
	void freeLock() {
		given(lock.tryAcquire()).willAnswer(invocation -> Optional.of(mock(AdvisoryLock.Held.class)));
	}

	@Test
	void 기본값이면_기동해도_수집하지_않는다() {
		scheduler(false).collectOnStartup();

		verifyNoInteractions(collectJob, retention, analysisRunner);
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

	private CollectScheduler scheduler(boolean runOnStartup) {
		SteamProperties properties = mock(SteamProperties.class);
		SteamProperties.Collect collect = mock(SteamProperties.Collect.class);
		given(properties.collect()).willReturn(collect);
		given(collect.runOnStartup()).willReturn(runOnStartup);
		given(collect.topGames()).willReturn(10);
		return new CollectScheduler(collectJob, retention, analysisRunner, properties, lock);
	}
}
