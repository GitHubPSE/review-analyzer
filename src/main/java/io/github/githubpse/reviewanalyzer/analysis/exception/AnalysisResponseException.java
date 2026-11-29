package io.github.githubpse.reviewanalyzer.analysis.exception;

/**
 * LLM 응답이 약속한 형식이 아니다(JSON 오류, 번호 누락·중복, 정해지지 않은 값, 출력 길이 초과 등).
 * 묶음을 반으로 나눠 다시 요청하고, 1건까지 나눠도 실패하면 그 리뷰를 FAILED 로 기록한다.
 */
public class AnalysisResponseException extends RuntimeException {

	public AnalysisResponseException(String message) {
		super(message);
	}

	public AnalysisResponseException(String message, Throwable cause) {
		super(message, cause);
	}
}
