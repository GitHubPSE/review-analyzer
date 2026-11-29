package io.github.githubpse.reviewanalyzer.collect.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.review.service.ReviewRetentionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 수집 실행. 시각은 steam.collect.cron (Asia/Seoul 기준).
 * 순서는 수집 → 보관 기간 정리 → 항목 분석.
 * 분석은 정리가 끝난 시각이 after-collect 창 안일 때만, 창이 끝날 때까지 돈다. 앞 단계가 실패해도 다음 단계는 돈다.
 * steam.collect.enabled=false 면 등록되지 않는다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "steam.collect.enabled", havingValue = "true")
public class CollectScheduler {

	private final CollectJob collectJob;
	private final ReviewRetentionService reviewRetentionService;
	private final AnalysisRunner analysisRunner;

	public CollectScheduler(CollectJob collectJob, ReviewRetentionService reviewRetentionService,
			AnalysisRunner analysisRunner) {
		this.collectJob = collectJob;
		this.reviewRetentionService = reviewRetentionService;
		this.analysisRunner = analysisRunner;
	}

	@Scheduled(cron = "${steam.collect.cron}", zone = "Asia/Seoul")
	public void collect() {
		try {
			collectJob.run();
		} catch (Exception e) {
			// 수집이 중간에 멈춰도 정리는 따로 돌린다(서로 데이터를 기다리지 않는다)
			log.error("[collect] 예상하지 못한 오류로 중단", e);
		}
		try {
			reviewRetentionService.deleteExpired();
		} catch (Exception e) {
			log.error("[retention] 실패", e);
		}
		try {
			analysisRunner.runAfterCollect();
		} catch (Exception e) {
			log.error("[analysis] 예상하지 못한 오류로 중단", e);
		}
	}
}
