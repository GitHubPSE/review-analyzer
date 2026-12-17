package io.github.githubpse.reviewanalyzer.review.dto;

import io.github.githubpse.reviewanalyzer.review.exception.InvalidReviewSortException;
import java.util.Arrays;

/**
 * 리뷰 목록 정렬. 요청 파라미터 sort 와 커서에 쓰는 값은 소문자 이름(recent, helpful)이다.
 * RECENT: 작성 시각 최신순(같으면 id 큰 순). HELPFUL: 도움이 됨 많은 순(같으면 id 큰 순).
 */
public enum ReviewListSort {

	RECENT("recent"),
	HELPFUL("helpful");

	private final String value;

	ReviewListSort(String value) {
		this.value = value;
	}

	public String value() {
		return value;
	}

	/** @throws InvalidReviewSortException recent·helpful 이 아니면 */
	public static ReviewListSort from(String value) {
		return Arrays.stream(values())
				.filter(sort -> sort.value.equals(value))
				.findFirst()
				.orElseThrow(InvalidReviewSortException::new);
	}
}
