package io.github.githubpse.reviewanalyzer.collect.exception;

/**
 * 차단으로 보이는 응답(429, 403, 200인데 본문이 HTML·빈 값·null)이 정해진 재시도 뒤에도 계속되거나,
 * Retry-After 가 상한보다 긴 경우. 게임 하나의 실패가 아니라서 수집 Job 은 그날 남은 요청을 보내지 않고 멈춘다.
 */
public class SteamBlockedException extends RuntimeException {

	public SteamBlockedException(String message) {
		super(message);
	}
}
