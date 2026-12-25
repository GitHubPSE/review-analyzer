package io.github.githubpse.reviewanalyzer.analysis.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.config.ManualAnalysisMode;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.scheduler.OpsMessages;
import io.github.githubpse.reviewanalyzer.global.notify.OpsNotifier;
import java.time.Clock;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 기동 직후 한 번 도는 분석 작업. 정기 분석은 수집 스케줄러가 수집·정리 뒤에 이어서 부르므로 여기서 예약하지 않는다.
 *
 * <ul>
 *   <li>수동 분석: --analysis-manual 로 띄운 앱에서만 돈다({@link ManualAnalysisMode}). 끝나거나 멈추면 운영 알림을 한 번
 *       보내고 앱을 닫는다(한 번만 쓰는 컨테이너가 끝나게).</li>
 *   <li>예전 버전 삭제(analysis.old-versions.delete-on-startup).</li>
 * </ul>
 */
@Slf4j
@Component
public class AnalysisScheduler {

	private final AnalysisRunner runner;
	private final AnalysisProperties properties;
	private final AnalysisVersions versions;
	private final ManualAnalysisMode manualMode;
	private final OpsNotifier notifier;
	private final ConfigurableApplicationContext context;
	private final Clock clock;

	public AnalysisScheduler(AnalysisRunner runner, AnalysisProperties properties, AnalysisVersions versions,
			ManualAnalysisMode manualMode, OpsNotifier notifier, ConfigurableApplicationContext context, Clock clock) {
		this.runner = runner;
		this.properties = properties;
		this.versions = versions;
		this.manualMode = manualMode;
		this.notifier = notifier;
		this.context = context;
		this.clock = clock;
	}

	/** 수동 분석 앱이면 기동이 끝난 뒤 별도 스레드에서 분석하고, 끝나면 앱을 닫는다 */
	@EventListener(ApplicationReadyEvent.class)
	public void runManualOnStartup() {
		if (!manualMode.active()) {
			return;
		}
		log.info("[analysis] 수동 실행 시작 프롬프트={} 최대={}", versions.manualTarget().name(),
				manualMode.maxReviews().isPresent() ? manualMode.maxReviews().getAsInt() + "건" : "남은 리뷰 0건까지");
		Thread.ofPlatform().name("analysis-manual").start(this::runManual);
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

	void runManual() {
		String version = versions.manualTarget().name();
		try {
			AnalysisJob.Result result = runner.runManual(manualMode.maxReviews());
			notifySafely(() -> OpsMessages.manualAnalysis(clock.instant(), version, result));
		} catch (Exception e) {
			log.error("[analysis] 예상하지 못한 오류로 중단", e);
			notifySafely(() -> OpsMessages.manualAnalysisError(clock.instant(), version, e));
		} finally {
			log.info("[analysis] 수동 실행 끝, 앱을 닫음");
			context.close();
		}
	}

	/** 문구 만들기나 알림 구현이 예외를 던져도 앱을 닫는 단계는 돌게 여기서 막는다 */
	private void notifySafely(Supplier<String> message) {
		try {
			notifier.manualAnalysis(message.get());
		} catch (RuntimeException e) {
			log.warn("[notify] 알림 호출 실패 종류={}", e.getClass().getSimpleName());
		}
	}

	private static void runSafely(Runnable task) {
		try {
			task.run();
		} catch (Exception e) {
			log.error("[analysis] 예상하지 못한 오류로 중단", e);
		}
	}
}
