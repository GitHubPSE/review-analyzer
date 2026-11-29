package io.github.githubpse.reviewanalyzer.analysis.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties.Window;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import java.time.ZoneId;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

/**
 * 분석 예약. after-collect 창은 수집 스케줄러가 이어서 부르므로 여기서 예약하지 않는다.
 * 나머지 창은 start 시각(Asia/Seoul)에 시작한다. 시험 실행(analysis.manual.run-on-startup)은 기동 직후 한 번 돈다.
 */
@Slf4j
@Component
public class AnalysisScheduler implements SchedulingConfigurer {

	private static final ZoneId KST = ZoneId.of("Asia/Seoul");

	private final AnalysisRunner runner;
	private final AnalysisProperties properties;

	public AnalysisScheduler(AnalysisRunner runner, AnalysisProperties properties) {
		this.runner = runner;
		this.properties = properties;
	}

	@Override
	public void configureTasks(ScheduledTaskRegistrar registrar) {
		if (properties.enabled()) {
			for (Window window : properties.windows()) {
				if (window.afterCollect()) {
					continue;
				}
				String cron = "0 %d %d * * *".formatted(window.start().getMinute(), window.start().getHour());
				registrar.addCronTask(new CronTask(
						() -> runSafely(() -> runner.runWindow(window)), new CronTrigger(cron, KST)));
			}
			log.info("[analysis] 분석 창 {} (백업 {}부터 {}분 제외)", properties.windows(), properties.backupTime(),
					properties.backupDuration().toMinutes());
		}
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

	private static void runSafely(Runnable task) {
		try {
			task.run();
		} catch (Exception e) {
			log.error("[analysis] 예상하지 못한 오류로 중단", e);
		}
	}
}
