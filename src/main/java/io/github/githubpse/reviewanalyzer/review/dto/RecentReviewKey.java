package io.github.githubpse.reviewanalyzer.review.dto;

import java.time.Instant;

/** 최신순으로 받은 리뷰의 식별 정보. 첫날 창문을 저장 전에 미리 계산할 때 쓴다 */
public record RecentReviewKey(String steamReviewId, String language, Instant writtenAt) {
}
