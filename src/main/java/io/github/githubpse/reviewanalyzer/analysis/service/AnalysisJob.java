package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.dto.OllamaUsage;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AspectPrompt;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.global.common.LogTimes;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 아직 분석하지 않은 리뷰를 묶음으로 분석한다. 남은 리뷰가 없을 때까지 돌고, 아래 경우에는 지금 묶음까지만 하고 멈춘다:
 * 마감 시각(실행 상한)이 지남, maxReviews 건을 채움(시험 실행), 실패율이 기준을 넘음, Ollama 에 요청할 수 없음.
 *
 * <p>묶음은 batch-size 건, 본문 글자 수 합계 batch-max-chars 자 중 먼저 닿는 쪽까지다(1건은 항상 들어간다).
 * 두 실행이 겹치면(다른 컨테이너의 시험 실행 포함) 나중 것은 건너뛴다({@link AnalysisLock}).
 */
@Slf4j
@Component
public class AnalysisJob {

	/** DB 에서 한 번에 읽는 대상 리뷰 수 */
	private static final int FETCH_SIZE = 200;

	private final ReviewAnalysisRepository analysisRepository;
	private final ReviewBatchAnalyzer analyzer;
	private final AspectPrompt prompt;
	private final OldVersionCleaner oldVersionCleaner;
	private final AnalysisProperties properties;
	private final AnalysisLock lock;
	private final Clock clock;

	public AnalysisJob(ReviewAnalysisRepository analysisRepository, ReviewBatchAnalyzer analyzer, AspectPrompt prompt,
			OldVersionCleaner oldVersionCleaner, AnalysisProperties properties, AnalysisLock lock, Clock clock) {
		this.analysisRepository = analysisRepository;
		this.analyzer = analyzer;
		this.prompt = prompt;
		this.oldVersionCleaner = oldVersionCleaner;
		this.properties = properties;
		this.lock = lock;
		this.clock = clock;
	}

	/**
	 * @param trigger    로그에 남길 실행 이유(수집 뒤, 시험 실행)
	 * @param deadline   이 시각이 지나면 새 요청을 보내지 않는다(실행 상한)
	 * @param maxReviews 이번 실행에서 분석할 최대 리뷰 수
	 */
	public Result run(String trigger, Instant deadline, int maxReviews) {
		Optional<AnalysisLock.Held> held = lock.tryAcquire();
		if (held.isEmpty()) {
			log.warn("[analysis] 다른 분석이 실행 중이라 건너뜀 실행={}", trigger);
			return Result.skipped();
		}
		try (AnalysisLock.Held ignored = held.get()) {
			Result result = doRun(trigger, deadline, maxReviews);
			if (properties.oldVersions().autoDelete() && result.stopReason() != StopReason.ERROR
					&& result.stopReason() != StopReason.FAILURE_RATE) {
				oldVersionCleaner.deleteIfComplete("자동");
			}
			return result;
		}
	}

	/**
	 * 예전 프롬프트 버전 분석 삭제(수동 실행). 분석 중이면 건너뛴다. 조건은 OldVersionCleaner 가 본다.
	 *
	 * @return 건너뛰었으면 비어 있다
	 */
	public Optional<OldVersionCleaner.Result> deleteOldVersions(String trigger) {
		Optional<AnalysisLock.Held> held = lock.tryAcquire();
		if (held.isEmpty()) {
			log.warn("[analysis] 분석 중이라 예전 버전 삭제를 건너뜀 실행={}", trigger);
			return Optional.empty();
		}
		try (AnalysisLock.Held ignored = held.get()) {
			return Optional.of(oldVersionCleaner.deleteIfComplete(trigger));
		}
	}

	private Result doRun(String trigger, Instant deadline, int maxReviews) {
		long startedAt = System.nanoTime();
		String version = properties.promptVersion();
		long pendingAtStart = analysisRepository.countPending(version);
		log.info("[analysis] 시작 실행={} 상한={} 마감={} 모델={} 프롬프트={} 남은리뷰={}건", trigger,
				formatElapsed(properties.maxRunDuration()), LogTimes.dateTime(deadline), properties.model(), version,
				pendingAtStart);
		AnalysisProgress progress = new AnalysisProgress(Math.min(pendingAtStart, maxReviews), clock.instant());

		int succeeded = 0;
		int failed = 0;
		int requests = 0;
		OllamaUsage usage = OllamaUsage.ZERO;
		Map<String, Integer> ignoredMixed = new TreeMap<>();
		RecentOutcomes recent = new RecentOutcomes(properties.failureStop().recentReviews());
		StopReason stop = StopReason.DONE;
		// 새 게임은 실행을 시작할 때 정한다(첫 묶음을 분석한 뒤에도 그 게임을 먼저 채우게)
		Long[] newGameIds = analysisRepository.findGamesWithoutAnalysis(version).toArray(Long[]::new);
		loop:
		while (succeeded + failed < maxReviews) {
			List<PendingReview> pending = analysisRepository.findPending(version, newGameIds,
					Math.min(FETCH_SIZE, maxReviews - succeeded - failed));
			if (pending.isEmpty()) {
				break;
			}
			for (List<PendingReview> batch : pack(pending)) {
				long batchStartedAt = System.nanoTime();
				ReviewBatchAnalyzer.Outcome outcome;
				try {
					outcome = analyzer.analyze(batch, deadline);
				} catch (OllamaUnavailableException e) {
					log.error("[analysis] Ollama 요청 실패로 중단 사유={}", e.getMessage());
					stop = StopReason.ERROR;
					break loop;
				}
				succeeded += outcome.succeeded();
				failed += outcome.failed();
				requests += outcome.requests();
				usage = usage.plus(outcome.usage());
				outcome.ignoredMixed().forEach((aspect, count) -> ignoredMixed.merge(aspect, count, Integer::sum));
				if (outcome.requests() > 0) {
					logBatch(batch.size(), outcome, Duration.ofNanos(System.nanoTime() - batchStartedAt));
				}
				progress.update(succeeded + failed, clock.instant()).ifPresent(log::info);
				if (outcome.stoppedByDeadline()) {
					stop = StopReason.DEADLINE;
					break loop;
				}
				recent.add(outcome.succeeded(), outcome.failed());
				if (properties.failureStop().shouldStop(recent.succeeded(), recent.failed())) {
					log.error("[analysis] 최근 실패율이 기준을 넘어 중단 최근성공={} 최근실패={} 기준={}% 최근={}건",
							recent.succeeded(), recent.failed(), properties.failureStop().maxRate(),
							properties.failureStop().recentReviews());
					stop = StopReason.FAILURE_RATE;
					break loop;
				}
			}
		}
		if (stop == StopReason.DONE && succeeded + failed >= maxReviews) {
			stop = StopReason.LIMIT;
		}

		long remaining = analysisRepository.countPending(version);
		Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
		log.info("[analysis] 완료 실행={} 끝난이유={} 성공={} 실패={} 실패율={}% 남음={} 요청={}회 입력={}토큰({}/s) 출력={}토큰({}/s) 소요={} mixed 무시={}",
				trigger, stop.label, succeeded, failed, format(failureRate(succeeded, failed)), remaining, requests,
				usage.promptTokens(), format(usage.promptTokensPerSecond()), usage.outputTokens(),
				format(usage.outputTokensPerSecond()), formatElapsed(elapsed), formatIgnored(ignoredMixed));
		return new Result(succeeded, failed, remaining, stop, elapsed);
	}

	/** 묶음 나누기: batch-size 건 또는 본문 글자 수 합계 batch-max-chars 자 중 먼저 닿는 쪽까지 */
	List<List<PendingReview>> pack(List<PendingReview> reviews) {
		List<List<PendingReview>> batches = new ArrayList<>();
		List<PendingReview> current = new ArrayList<>();
		int chars = 0;
		for (PendingReview review : reviews) {
			int length = prompt.cleanedLength(review);
			if (!current.isEmpty()
					&& (current.size() >= properties.batchSize() || chars + length > properties.batchMaxChars())) {
				batches.add(current);
				current = new ArrayList<>();
				chars = 0;
			}
			current.add(review);
			chars += length;
		}
		if (!current.isEmpty()) {
			batches.add(current);
		}
		return batches;
	}

	private void logBatch(int size, ReviewBatchAnalyzer.Outcome outcome, Duration elapsed) {
		OllamaUsage usage = outcome.usage();
		log.debug("[analysis] 묶음 {}건 성공={} 실패={} 요청={}회 나눔={}회 입력={}토큰({}/s) 출력={}토큰({}/s) 소요={}s mixed 무시={}",
				size, outcome.succeeded(), outcome.failed(), outcome.requests(), outcome.splits(),
				usage.promptTokens(), format(usage.promptTokensPerSecond()), usage.outputTokens(),
				format(usage.outputTokensPerSecond()), elapsed.toMillis() / 1000.0, formatIgnored(outcome.ignoredMixed()));
		// num_ctx 를 넘은 입력은 Ollama 가 오류 없이 앞부분을 잘라 버린다. 앞부분 재사용으로 숫자가 작게 나올 수 있어 참고용이다
		if (outcome.requests() > 0 && usage.promptTokens() / outcome.requests() > properties.numCtx() * 0.9) {
			log.warn("[analysis] 입력 토큰이 num-ctx({})에 가까움. batch-max-chars 를 줄이세요", properties.numCtx());
		}
	}

	/** 예: "3건 (service=2, story=1)", 없으면 "0건" */
	static String formatIgnored(Map<String, Integer> ignoredMixed) {
		int total = ignoredMixed.values().stream().mapToInt(Integer::intValue).sum();
		if (total == 0) {
			return "0건";
		}
		return total + "건 " + ignoredMixed.toString().replace('{', '(').replace('}', ')');
	}

	static double failureRate(int succeeded, int failed) {
		int processed = succeeded + failed;
		return processed == 0 ? 0 : failed * 100.0 / processed;
	}

	/** 예: "3h05m12s" */
	static String formatElapsed(Duration elapsed) {
		return "%dh%02dm%02ds".formatted(elapsed.toHours(), elapsed.toMinutesPart(), elapsed.toSecondsPart());
	}

	private static String format(double value) {
		return String.format("%.1f", value);
	}

	public enum StopReason {
		DONE("다 끝남"), DEADLINE("상한"), LIMIT("건수"), FAILURE_RATE("실패율"), ERROR("오류"), SKIPPED("실행 중");

		private final String label;

		StopReason(String label) {
			this.label = label;
		}

		/** 로그·알림에 쓰는 짧은 이름(다 끝남, 상한 등) */
		public String label() {
			return label;
		}
	}

	/** @param elapsed 분석 소요 시간(잠금을 못 잡아 건너뛰었으면 0) */
	public record Result(int succeeded, int failed, long remaining, StopReason stopReason, Duration elapsed) {

		static Result skipped() {
			return new Result(0, 0, -1, StopReason.SKIPPED, Duration.ZERO);
		}
	}
}
