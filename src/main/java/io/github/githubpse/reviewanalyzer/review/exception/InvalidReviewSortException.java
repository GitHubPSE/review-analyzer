package io.github.githubpse.reviewanalyzer.review.exception;

import io.github.githubpse.reviewanalyzer.global.exception.BusinessException;
import io.github.githubpse.reviewanalyzer.global.exception.ErrorCode;

/** 리뷰 목록 정렬(sort) 값이 recent·helpful 이 아니다. */
public class InvalidReviewSortException extends BusinessException {

	public InvalidReviewSortException() {
		super(ErrorCode.INVALID_REQUEST);
	}
}
