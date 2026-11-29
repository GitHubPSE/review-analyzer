package io.github.githubpse.reviewanalyzer.collect.scheduler;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.review.service.ReviewRetentionService;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** 수동 수집(run-on-startup)과 겹침 방지를 확인한다 */
class CollectSchedulerTest {

	CollectJob collectJob = mock(CollectJob.class);
	ReviewRetentionService retention = mock(ReviewRetentionService.class);
	AnalysisRunner analysisRunner = mock(AnalysisRunner.class);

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
	void 수집_중에_다시_실행되면_건너뛴다() throws Exception {
		CountDownLatch started = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		willAnswer(invocation -> {
			started.countDown();
			release.await(2, TimeUnit.SECONDS);
			return null;
		}).given(collectJob).run();
		CollectScheduler scheduler = scheduler(true);

		Thread first = Thread.ofPlatform().start(scheduler::collect);
		started.await(2, TimeUnit.SECONDS);
		scheduler.collect();   // 첫 실행이 끝나기 전
		release.countDown();
		first.join(2000);

		verify(collectJob).run();   // 한 번만
	}

	private CollectScheduler scheduler(boolean runOnStartup) {
		SteamProperties properties = mock(SteamProperties.class);
		SteamProperties.Collect collect = mock(SteamProperties.Collect.class);
		given(properties.collect()).willReturn(collect);
		given(collect.runOnStartup()).willReturn(runOnStartup);
		given(collect.topGames()).willReturn(10);
		return new CollectScheduler(collectJob, retention, analysisRunner, properties);
	}
}
