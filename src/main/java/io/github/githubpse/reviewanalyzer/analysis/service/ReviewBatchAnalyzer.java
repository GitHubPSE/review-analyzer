package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.client.OllamaClient;
import io.github.githubpse.reviewanalyzer.analysis.dto.OllamaUsage;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.exception.AnalysisResponseException;
import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import io.github.githubpse.reviewanalyzer.analysis.parser.AspectResponseParser;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersion;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AspectPrompt;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 리뷰 묶음 하나를 주어진 프롬프트 버전으로 분석해 저장한다. 지시문·스키마·응답 검사·저장 버전은 모두 그 버전 하나에서 나온다.
 *
 * <ul>
 *   <li>응답 형식이 어긋나면(AnalysisResponseException) 묶음을 반으로 나눠 다시 요청한다.
 *       1건까지 나눠도 실패하면 그 리뷰만 FAILED 로 기록한다.</li>
 *   <li>Ollama 에 요청할 수 없으면(OllamaUnavailableException) 기록하지 않고 그대로 던진다. 이번 분석을 멈춘다.</li>
 *   <li>요청마다 마감 시각을 확인한다. 지났으면 남은 리뷰를 기록하지 않고 멈춘다(다음 날 다시 분석).</li>
 * </ul>
 * 요청 1회가 성공할 때마다 바로 저장하므로, 중간에 멈춰도 끝난 결과는 남는다.
 */
@Slf4j
@Component
public class ReviewBatchAnalyzer {

	/** 묶음마다 더하는 출력 토큰 여유(바깥 괄호 등). 결과 1건의 상한은 답 형식마다 다르다 */
	private static final int TOKENS_OVERHEAD = 32;

	private final OllamaClient ollamaClient;
	private final AspectPrompt prompt;
	private final AspectResponseParser parser;
	private final AnalysisWriter writer;
	private final Clock clock;

	public ReviewBatchAnalyzer(OllamaClient ollamaClient, AspectPrompt prompt, AspectResponseParser parser,
			AnalysisWriter writer, Clock clock) {
		this.ollamaClient = ollamaClient;
		this.prompt = prompt;
		this.parser = parser;
		this.writer = writer;
		this.clock = clock;
	}

	/**
	 * @param version  분석할 프롬프트 버전
	 * @param deadline 이 시각이 지나면 새 요청을 보내지 않는다
	 * @throws OllamaUnavailableException Ollama 에 요청할 수 없음
	 */
	public Outcome analyze(AnalysisVersion version, List<? extends PendingReview> batch, Instant deadline) {
		Outcome outcome = new Outcome();
		analyze(version, batch, deadline, outcome);
		return outcome;
	}

	private void analyze(AnalysisVersion version, List<? extends PendingReview> batch, Instant deadline,
			Outcome outcome) {
		if (outcome.stoppedByDeadline || !clock.instant().isBefore(deadline)) {
			outcome.stoppedByDeadline = true;
			return;
		}
		try {
			int maxTokens = batch.size() * version.spec().answerFormat().tokensPerReview() + TOKENS_OVERHEAD;
			String body = ollamaClient.chat(version.systemPrompt(), prompt.userMessage(batch),
					prompt.schema(version.spec(), batch.size()), maxTokens);
			outcome.requests++;
			AspectResponseParser.Parsed parsed = parser.parse(body, batch.size(), version.spec());
			outcome.usage = outcome.usage.plus(parsed.usage());
			parsed.ignoredMixed().forEach((aspect, count) -> outcome.ignoredMixed.merge(aspect, count, Integer::sum));
			Map<Long, Map<String, String>> results = new LinkedHashMap<>();
			for (int i = 0; i < batch.size(); i++) {
				results.put(batch.get(i).getId(), parsed.aspects().get(i));
			}
			writer.saveSuccess(version, results);
			outcome.succeeded += batch.size();
		} catch (AnalysisResponseException e) {
			if (batch.size() == 1) {
				long reviewId = batch.getFirst().getId();
				log.warn("[analysis] 리뷰 분석 실패 reviewId={} 사유={}", reviewId, e.getMessage());
				writer.saveFailed(version, reviewId, e.getMessage());
				outcome.failed++;
				return;
			}
			log.info("[analysis] 묶음 {}건 응답 형식 오류, 반으로 나눠 다시 요청 사유={}", batch.size(), e.getMessage());
			outcome.splits++;
			int half = batch.size() / 2;
			analyze(version, batch.subList(0, half), deadline, outcome);
			analyze(version, batch.subList(half, batch.size()), deadline, outcome);
		}
	}

	/** 묶음 하나의 처리 결과 */
	public static final class Outcome {
		int succeeded;
		int failed;
		int requests;
		int splits;
		boolean stoppedByDeadline;
		OllamaUsage usage = OllamaUsage.ZERO;
		final Map<String, Integer> ignoredMixed = new TreeMap<>();

		public int succeeded() {
			return succeeded;
		}

		public int failed() {
			return failed;
		}

		public int requests() {
			return requests;
		}

		public int splits() {
			return splits;
		}

		public boolean stoppedByDeadline() {
			return stoppedByDeadline;
		}

		public OllamaUsage usage() {
			return usage;
		}

		/** 평가형에 mixed 가 와서 버린 항목 수(항목 키 → 건수) */
		public Map<String, Integer> ignoredMixed() {
			return ignoredMixed;
		}
	}
}
