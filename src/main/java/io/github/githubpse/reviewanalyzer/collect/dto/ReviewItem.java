package io.github.githubpse.reviewanalyzer.collect.dto;

import java.time.Instant;

/**
 * 저장할 리뷰 한 건. 작성자 정보(author.steamid 등)는 의도적으로 필드를 두지 않는다.
 * playtimeAtReview 는 author 객체 안에 있지만 개인 식별 정보가 아니라서 이 값만 꺼낸다.
 * updatedAt 은 Steam 의 마지막 수정 시각(timestamp_updated)으로, 저장된 값과 다르면 수정된 리뷰로 본다.
 */
public record ReviewItem(
		String steamReviewId,
		String language,
		boolean positive,
		String content,
		Integer playtimeAtReview,
		int votesUp,
		Instant writtenAt,
		Instant updatedAt) {
}
