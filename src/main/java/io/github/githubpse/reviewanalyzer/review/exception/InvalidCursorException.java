package io.github.githubpse.reviewanalyzer.review.exception;

import io.github.githubpse.reviewanalyzer.global.exception.BusinessException;
import io.github.githubpse.reviewanalyzer.global.exception.ErrorCode;

/** 리뷰 목록 커서를 해석할 수 없다(형식 오류, 다른 버전의 커서 등). */
public class InvalidCursorException extends BusinessException {

	public InvalidCursorException() {
		super(ErrorCode.INVALID_CURSOR);
	}
}
