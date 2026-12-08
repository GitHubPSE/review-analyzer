package io.github.githubpse.reviewanalyzer.analysis.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 기동 직후 한 번 도는 분석 작업. 정기 분석은 수집 스케줄러가 수집·정리 뒤에 이어서 부르므로 여기서 예약하지 않는다.
 * 시험 실행(analysis.manual.run-on-startup)과 예전 버전 삭제(analysis.old-versions.delete-on-startup)를 맡는다.
 */
@Slf4j
@Component
public class AnalysisScheduler {

	private final AnalysisRunner runner;
	private final AnalysisProperties properties;

	public AnalysisScheduler(AnalysisRunner runner, AnalysisProperties properties) {
		this.runner = runner;
		this.properties = properties;
	}

	/** 기동이 끝나면 시험 실행을 한 번 한다. 요청 처리를 막지 않도록 별도 스레드에서 돈다 */
	@EventListener(ApplicationReadyEvent.class)
	public void runManualOnStartup() {
		if (!properties.manual().runOnStartup()) {
			return;
		}
		log.info("[analysis] 시험 실행 최대={}건", properties.manual().maxReviews());
		Thread.ofPlatform().name("analysis-manual").start(() -> runSafely(runner::runManual));
	}

	/** 기동이 끝나면 예전 버전 삭제를 한 번 시도한다(수동 실행). 조건은 OldVersionCleaner 가 본다 */
	@EventListener(ApplicationReadyEvent.class)
	public void deleteOldVersionsOnStartup() {
		if (!properties.oldVersions().deleteOnStartup()) {
			return;
		}
		log.info("[analysis] 예전 버전 삭제(수동) 시작 현재={}", properties.promptVersion());
		Thread.ofPlatform().name("analysis-old-versions").start(() -> runSafely(runner::deleteOldVersions));
	}

	private static void runSafely(Runnable task) {
		try {
			task.run();
		} catch (Exception e) {
			log.error("[analysis] 예상하지 못한 오류로 중단", e);
		}
	}
}
