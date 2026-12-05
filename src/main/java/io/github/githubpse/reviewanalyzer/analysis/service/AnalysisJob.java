package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.dto.OllamaUsage;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AspectPrompt;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 아직 분석하지 않은 리뷰를 묶음으로 분석한다. 마감 시각까지, 또는 maxReviews 건까지 돈다.
 *
 * <p>묶음은 batch-size 건, 본문 글자 수 합계 batch-max-chars 자 중 먼저 닿는 쪽까지다(1건은 항상 들어간다).
 * 두 실행이 겹치면(예: 시험 실행 중 창 시작) 나중 것은 건너뛴다.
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
	private final Clock clock;
	private final ReentrantLock lock = new ReentrantLock();

	public AnalysisJob(ReviewAnalysisRepository analysisRepository, ReviewBatchAnalyzer analyzer, AspectPrompt prompt,
			OldVersionCleaner oldVersionCleaner, AnalysisProperties properties, Clock clock) {
		this.analysisRepository = analysisRepository;
		this.analyzer = analyzer;
		this.prompt = prompt;
		this.oldVersionCleaner = oldVersionCleaner;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * @param trigger    로그에 남길 실행 이유(수집 뒤, 예약 창, 시험 실행)
	 * @param deadline   이 시각이 지나면 새 요청을 보내지 않는다
	 * @param maxReviews 이번 실행에서 분석할 최대 리뷰 수
	 */
	public Result run(String trigger, Instant deadline, int maxReviews) {
		if (!lock.tryLock()) {
			log.warn("[analysis] 이미 실행 중이라 건너뜀 실행={}", trigger);
			return Result.skipped();
		}
		try {
			Result result = doRun(trigger, deadline, maxReviews);
			if (properties.oldVersions().autoDelete() && result.stopReason() != StopReason.ERROR) {
				oldVersionCleaner.deleteIfComplete("자동");
			}
			return result;
		} finally {
			lock.unlock();
		}
	}

	/**
	 * 예전 프롬프트 버전 분석 삭제(수동 실행). 분석 중이면 건너뛴다. 조건은 OldVersionCleaner 가 본다.
	 *
	 * @return 건너뛰었으면 비어 있다
	 */
	public Optional<OldVersionCleaner.Result> deleteOldVersions(String trigger) {
		if (!lock.tryLock()) {
			log.warn("[analysis] 분석 중이라 예전 버전 삭제를 건너뜀 실행={}", trigger);
			return Optional.empty();
		}
		try {
			return Optional.of(oldVersionCleaner.deleteIfComplete(trigger));
		} finally {
			lock.unlock();
		}
	}

	private Result doRun(String trigger, Instant deadline, int maxReviews) {
		long startedAt = System.nanoTime();
		String version = properties.promptVersion();
		log.info("[analysis] 시작 실행={} 마감={} 모델={} 프롬프트={} 남은리뷰={}건", trigger, deadline,
				properties.model(), version, analysisRepository.countPending(version));

		int succeeded = 0;
		int failed = 0;
		int requests = 0;
		OllamaUsage usage = OllamaUsage.ZERO;
		Map<String, Integer> ignoredMixed = new TreeMap<>();
		StopReason stop = StopReason.DONE;
		loop:
		while (succeeded + failed < maxReviews) {
			List<PendingReview> pending = analysisRepository.findPending(version,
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
				if (outcome.stoppedByDeadline()) {
					stop = StopReason.DEADLINE;
					break loop;
				}
			}
		}
		if (stop == StopReason.DONE && succeeded + failed >= maxReviews) {
			stop = StopReason.LIMIT;
		}

		long remaining = analysisRepository.countPending(version);
		log.info("[analysis] 완료 실행={} 성공={} 실패={} 남음={} 요청={}회 입력={}토큰({}/s) 출력={}토큰({}/s) 중단사유={} 소요={}s mixed 무시={}",
				trigger, succeeded, failed, remaining, requests, usage.promptTokens(),
				format(usage.promptTokensPerSecond()), usage.outputTokens(), format(usage.outputTokensPerSecond()),
				stop.label, Duration.ofNanos(System.nanoTime() - startedAt).toSeconds(), formatIgnored(ignoredMixed));
		return new Result(succeeded, failed, remaining, stop);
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
		log.info("[analysis] 묶음 {}건 성공={} 실패={} 요청={}회 나눔={}회 입력={}토큰({}/s) 출력={}토큰({}/s) 소요={}s mixed 무시={}",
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

	private static String format(double perSecond) {
		return String.format("%.1f", perSecond);
	}

	public enum StopReason {
		DONE("완료"), DEADLINE("시간"), LIMIT("건수"), ERROR("오류"), SKIPPED("실행중");

		private final String label;

		StopReason(String label) {
			this.label = label;
		}
	}

	public record Result(int succeeded, int failed, long remaining, StopReason stopReason) {

		static Result skipped() {
			return new Result(0, 0, -1, StopReason.SKIPPED);
		}
	}
}
