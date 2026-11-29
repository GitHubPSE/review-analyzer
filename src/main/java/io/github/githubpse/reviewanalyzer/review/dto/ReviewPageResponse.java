package io.github.githubpse.reviewanalyzer.review.dto;

import java.util.List;

/**
 * 리뷰 목록 한 페이지(키셋 페이지네이션). 전체 개수는 세지 않는다.
 * nextCursor 가 null 이면 마지막 페이지다.
 * 작성자 정보를 저장하지 않아 리뷰 1건 링크는 만들 수 없으므로, 게임의 Steam 리뷰 페이지 링크를 준다.
 */
public record ReviewPageResponse(
		List<ReviewResponse> reviews,
		String nextCursor,
		String steamReviewsUrl) {
}
