package io.github.githubpse.reviewanalyzer.collect.exception;

/**
 * Steam 응답이 예상 형식과 다르거나 success=false 인 경우. 해당 게임만 건너뛴다.
 */
public class SteamResponseException extends RuntimeException {

	public SteamResponseException(String message) {
		super(message);
	}

	public SteamResponseException(String message, Throwable cause) {
		super(message, cause);
	}
}
