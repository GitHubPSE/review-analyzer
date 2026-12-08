package io.github.githubpse.reviewanalyzer.analysis.exception;

/**
 * Ollama 에 요청할 수 없다(연결 실패, 제한 시간 초과, HTTP 오류 등). 리뷰 탓이 아니므로 FAILED 로 기록하지 않고
 * 이번 분석을 멈춘다. 남은 리뷰는 다음 실행에서 다시 분석한다.
 */
public class OllamaUnavailableException extends RuntimeException {

	public OllamaUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}
}
