package io.github.githubpse.reviewanalyzer.collect.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.review.service.ReviewRetentionService;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 수집 실행. 시각은 steam.collect.cron (Asia/Seoul 기준).
 * 순서는 수집 → 보관 기간 정리 → 항목 분석.
 * 분석은 정리가 끝난 시각이 after-collect 창 안일 때만, 창이 끝날 때까지 돈다. 앞 단계가 실패해도 다음 단계는 돈다.
 * steam.collect.run-on-startup=true 면 기동 직후 같은 순서로 한 번 더 돈다(수동 수집).
 * 두 실행이 겹치면 나중 것은 건너뛴다. steam.collect.enabled=false 면 등록되지 않는다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "steam.collect.enabled", havingValue = "true")
public class CollectScheduler {

	private final CollectJob collectJob;
	private final ReviewRetentionService reviewRetentionService;
	private final AnalysisRunner analysisRunner;
	private final SteamProperties properties;
	private final ReentrantLock lock = new ReentrantLock();

	public CollectScheduler(CollectJob collectJob, ReviewRetentionService reviewRetentionService,
			AnalysisRunner analysisRunner, SteamProperties properties) {
		this.collectJob = collectJob;
		this.reviewRetentionService = reviewRetentionService;
		this.analysisRunner = analysisRunner;
		this.properties = properties;
	}

	@Scheduled(cron = "${steam.collect.cron}", zone = "Asia/Seoul")
	public void collect() {
		if (!lock.tryLock()) {
			log.warn("[collect] 이미 수집 중이라 이번 실행은 건너뜀");
			return;
		}
		try {
			runSteps();
		} finally {
			lock.unlock();
		}
	}

	@EventListener(ApplicationReadyEvent.class)
	public void collectOnStartup() {
		if (!properties.collect().runOnStartup()) {
			return;
		}
		log.info("[collect] 수동 수집 시작 TOP {}", properties.collect().topGames());
		Thread.ofPlatform().name("collect-manual").start(this::collect);
	}

	private void runSteps() {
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
