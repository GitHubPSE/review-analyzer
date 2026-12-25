package io.github.githubpse.reviewanalyzer.review.dto;

import io.github.githubpse.reviewanalyzer.review.entity.Review;
import java.time.Instant;
import java.util.Map;

/**
 * 리뷰 1건. 원문 전체(content)를 주고, 말줄임과 "더보기" 펼치기는 화면에서 한다.
 * aspects 는 화면에 보이는 버전의 분석에서 이 리뷰가 말한 항목이다(항목 키 → positive·negative 등). 분석이 없거나 실패했거나
 * 말한 항목이 없으면 빈 객체다.
 * BBCode 는 원문 그대로이고 화면에서 지운다. 작성자 정보는 저장하지 않으므로 없다.
 */
public record ReviewResponse(
		Long id,
		boolean positive,
		String content,
		Integer playtimeHours,
		int votesUp,
		Instant writtenAt,
		Map<String, String> aspects) {

	public static ReviewResponse from(Review review, Map<String, String> aspects) {
		Integer playtimeMinutes = review.getPlaytimeAtReview();
		return new ReviewResponse(
				review.getId(),
				review.getPositive(),
				review.getContent(),
				playtimeMinutes == null ? null : playtimeMinutes / 60,
				review.getVotesUp(),
				review.getWrittenAt(),
				aspects);
	}
}
