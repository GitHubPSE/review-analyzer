package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.time.Duration;

/**
 * Ollama 응답의 처리량. 묶음 크기·컨텍스트를 정할 때 로그로 본다.
 * promptTokens 는 이번 요청에서 새로 처리한 입력 토큰 수다(앞 요청과 같은 앞부분은 Ollama 가 다시 처리하지 않으면 빠진다).
 */
public record OllamaUsage(int promptTokens, Duration promptDuration, int outputTokens, Duration outputDuration) {

	public static final OllamaUsage ZERO = new OllamaUsage(0, Duration.ZERO, 0, Duration.ZERO);

	public OllamaUsage plus(OllamaUsage other) {
		return new OllamaUsage(promptTokens + other.promptTokens, promptDuration.plus(other.promptDuration),
				outputTokens + other.outputTokens, outputDuration.plus(other.outputDuration));
	}

	public double promptTokensPerSecond() {
		return perSecond(promptTokens, promptDuration);
	}

	public double outputTokensPerSecond() {
		return perSecond(outputTokens, outputDuration);
	}

	private static double perSecond(int tokens, Duration duration) {
		return duration.isZero() ? 0 : tokens * 1_000_000_000.0 / duration.toNanos();
	}
}
