package io.github.githubpse.reviewanalyzer.collect.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.review.service.ReviewRetentionService;
import io.github.githubpse.reviewanalyzer.collect.service.CollectLock;
import io.github.githubpse.reviewanalyzer.global.lock.AdvisoryLock;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 수집 실행. 시각은 steam.collect.cron (Asia/Seoul 기준).
 * 순서는 수집 → 보관 기간 정리 → 항목 분석.
 * 분석은 남은 리뷰가 없을 때까지(최대 analysis.max-run-duration) 돈다. 앞 단계가 실패해도 다음 단계는 돈다.
 * steam.collect.run-on-startup=true 면 기동 직후 같은 순서로 한 번 더 돈다(수동 수집).
 * 수집·보관 정리는 수집 잠금(DB advisory lock)을 잡은 뒤에만 한다. 다른 실행(수동 수집 컨테이너 포함)이 잡고 있으면 건너뛴다.
 * 분석은 수집 잠금을 푼 뒤 분석 잠금으로 따로 막는다. steam.collect.enabled=false 면 등록되지 않는다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "steam.collect.enabled", havingValue = "true")
public class CollectScheduler {

	private final CollectJob collectJob;
	private final ReviewRetentionService reviewRetentionService;
	private final AnalysisRunner analysisRunner;
	private final SteamProperties properties;
	private final CollectLock lock;

	public CollectScheduler(CollectJob collectJob, ReviewRetentionService reviewRetentionService,
			AnalysisRunner analysisRunner, SteamProperties properties, CollectLock lock) {
		this.collectJob = collectJob;
		this.reviewRetentionService = reviewRetentionService;
		this.analysisRunner = analysisRunner;
		this.properties = properties;
		this.lock = lock;
	}

	@Scheduled(cron = "${steam.collect.cron}", zone = "Asia/Seoul")
	public void collect() {
		Optional<AdvisoryLock.Held> held;
		try {
			held = lock.tryAcquire();
		} catch (Exception e) {
			log.error("[collect] 잠금 확인 실패로 이번 실행은 건너뜀 사유={}", e.getMessage(), e);
			return;
		}
		if (held.isEmpty()) {
			log.warn("[collect] 다른 수집이 실행 중이라 이번 실행은 건너뜀(수동 수집 포함)");
			return;
		}
		try (AdvisoryLock.Held ignored = held.get()) {
			collectAndClean();
		}
		try {
			analysisRunner.runAfterCollect();
		} catch (Exception e) {
			log.error("[analysis] 예상하지 못한 오류로 중단", e);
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

	private void collectAndClean() {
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
	}
}
