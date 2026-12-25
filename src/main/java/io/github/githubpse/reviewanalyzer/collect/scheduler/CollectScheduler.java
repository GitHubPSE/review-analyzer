package io.github.githubpse.reviewanalyzer.collect.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.config.ManualAnalysisMode;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisRunner;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.collect.service.CollectLock;
import io.github.githubpse.reviewanalyzer.global.lock.AdvisoryLock;
import io.github.githubpse.reviewanalyzer.global.notify.OpsNotifier;
import io.github.githubpse.reviewanalyzer.review.service.ReviewRetentionService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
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
 * 한 바퀴가 끝나면 운영 알림으로 요약 1통을 보내고, 사람이 손대야 하는 실패는 그 자리에서 바로 보낸다.
 * 알림이 실패해도 다음 단계는 돈다.
 * 수동 분석 앱(--analysis-manual)에서는 정기·기동 직후 실행 모두 돌지 않는다. 정기 일정은 상시 앱에서만 돈다.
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
	private final OpsNotifier notifier;
	private final ManualAnalysisMode manualMode;
	private final Clock clock;

	public CollectScheduler(CollectJob collectJob, ReviewRetentionService reviewRetentionService,
			AnalysisRunner analysisRunner, SteamProperties properties, CollectLock lock, OpsNotifier notifier,
			ManualAnalysisMode manualMode, Clock clock) {
		this.collectJob = collectJob;
		this.reviewRetentionService = reviewRetentionService;
		this.analysisRunner = analysisRunner;
		this.properties = properties;
		this.lock = lock;
		this.notifier = notifier;
		this.manualMode = manualMode;
		this.clock = clock;
	}

	@Scheduled(cron = "${steam.collect.cron}", zone = "Asia/Seoul")
	public void collect() {
		if (manualMode.active()) {
			log.info("[collect] 수동 분석 앱이라 정기 수집을 건너뜀(정기 일정은 상시 앱이 맡음)");
			return;
		}
		run(false);
	}

	@EventListener(ApplicationReadyEvent.class)
	public void collectOnStartup() {
		if (!properties.collect().runOnStartup() || manualMode.active()) {
			return;
		}
		log.info("[collect] 수동 수집 시작 TOP {}", properties.collect().topGames());
		Thread.ofPlatform().name("collect-manual").start(() -> run(true));
	}

	private void run(boolean manual) {
		Instant startedAt = clock.instant();
		Optional<AdvisoryLock.Held> held;
		try {
			held = lock.tryAcquire();
		} catch (Exception e) {
			log.error("[collect] 잠금 확인 실패로 이번 실행은 건너뜀 사유={}", e.getMessage(), e);
			notify(notifier::failure, () -> OpsMessages.lockFailed(clock.instant(), e));
			return;
		}
		if (held.isEmpty()) {
			log.warn("[collect] 다른 수집이 실행 중이라 이번 실행은 건너뜀(수동 수집 포함)");
			return;
		}
		DailyReport.Step<CollectJob.Result> collected;
		DailyReport.Step<Integer> cleaned;
		try (AdvisoryLock.Held ignored = held.get()) {
			collected = runCollect();
			cleaned = runRetention();
		}
		DailyReport.Step<Optional<AnalysisJob.Run>> analyzed = runAnalysis();
		notify(notifier::dailySummary,
				() -> OpsMessages.dailySummary(new DailyReport(manual, startedAt, collected, cleaned, analyzed)));
	}

	private DailyReport.Step<CollectJob.Result> runCollect() {
		try {
			CollectJob.Result result = collectJob.run();
			if (result.blocked()) {
				notify(notifier::failure, () -> OpsMessages.blocked(clock.instant()));
			}
			result.keptRanking().ifPresent(kept ->
					notify(notifier::failure, () -> OpsMessages.rankingKept(clock.instant(), kept)));
			return DailyReport.Step.ok(result);
		} catch (Exception e) {
			// 수집이 중간에 멈춰도 정리는 따로 돌린다(서로 데이터를 기다리지 않는다)
			log.error("[collect] 예상하지 못한 오류로 중단", e);
			notify(notifier::failure, () -> OpsMessages.collectError(clock.instant(), e));
			return DailyReport.Step.failed(e);
		}
	}

	private DailyReport.Step<Integer> runRetention() {
		try {
			return DailyReport.Step.ok(reviewRetentionService.deleteExpired());
		} catch (Exception e) {
			log.error("[retention] 실패", e);
			notify(notifier::failure, () -> OpsMessages.retentionError(clock.instant(), e));
			return DailyReport.Step.failed(e);
		}
	}

	private DailyReport.Step<Optional<AnalysisJob.Run>> runAnalysis() {
		try {
			Optional<AnalysisJob.Run> result = analysisRunner.runAfterCollect();
			result.ifPresent(run -> {
				AnalysisJob.Result r = run.current();
				if (r.stopReason() == AnalysisJob.StopReason.FAILURE_RATE) {
					notify(notifier::failure, () -> OpsMessages.analysisFailureRate(clock.instant(), r));
				} else if (r.stopReason() == AnalysisJob.StopReason.ERROR) {
					notify(notifier::failure, () -> OpsMessages.analysisOllamaError(clock.instant()));
				}
				run.next().ifPresent(next -> next.ran().ifPresent(n -> {
					if (n.stopReason() == AnalysisJob.StopReason.FAILURE_RATE) {
						notify(notifier::failure,
								() -> OpsMessages.nextAnalysisFailureRate(clock.instant(), next.version(), n));
					} else if (n.stopReason() == AnalysisJob.StopReason.ERROR) {
						notify(notifier::failure, () -> OpsMessages.nextAnalysisOllamaError(clock.instant(), next.version()));
					}
				}));
			});
			return DailyReport.Step.ok(result);
		} catch (Exception e) {
			log.error("[analysis] 예상하지 못한 오류로 중단", e);
			notify(notifier::failure, () -> OpsMessages.analysisError(clock.instant(), e));
			return DailyReport.Step.failed(e);
		}
	}

	/** 문구 만들기나 알림 구현이 예외를 던져도 다음 단계가 돌게 여기서 한 번 더 막는다 */
	private static void notify(Consumer<String> send, Supplier<String> message) {
		try {
			send.accept(message.get());
		} catch (RuntimeException e) {
			log.warn("[notify] 알림 호출 실패 종류={}", e.getClass().getSimpleName());
		}
	}
}
