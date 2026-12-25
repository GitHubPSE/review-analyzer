package io.github.githubpse.reviewanalyzer.review.exception;

import io.github.githubpse.reviewanalyzer.global.exception.BusinessException;
import io.github.githubpse.reviewanalyzer.global.exception.ErrorCode;

/** 리뷰 목록의 항목 조건(aspect, value)이 화면에 보이는 분석 버전에 없는 값이거나, value 만 있다. */
public class InvalidReviewAspectException extends BusinessException {

	public InvalidReviewAspectException() {
		super(ErrorCode.INVALID_REQUEST);
	}
}
