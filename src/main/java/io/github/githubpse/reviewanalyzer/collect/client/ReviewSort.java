package io.github.githubpse.reviewanalyzer.collect.client;

/**
 * GetAppReviews 의 filter 값 (EUserReviewsAppReviewsFilter).
 */
public enum ReviewSort {

	/** 도움이 됨 순. day_range 안에서 고른다. */
	HELPFUL(0),
	/** 최신순. 리뷰 수집에는 쓰지 않고, 전체 언어 리뷰 요약 요청에만 쓴다. */
	RECENT(1);

	private final int filterValue;

	ReviewSort(int filterValue) {
		this.filterValue = filterValue;
	}

	public int filterValue() {
		return filterValue;
	}
}
