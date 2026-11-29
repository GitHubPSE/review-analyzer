package io.github.githubpse.reviewanalyzer.global.exception;

/** 의도된 실패(없는 리소스 등). GlobalExceptionHandler 가 ErrorCode 의 상태 코드로 응답한다. */
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	public BusinessException(ErrorCode errorCode) {
		this(errorCode, errorCode.defaultMessage());
	}

	public BusinessException(ErrorCode errorCode, String message) {
		super(message);
		this.errorCode = errorCode;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}
}
