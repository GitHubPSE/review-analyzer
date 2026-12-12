package io.github.githubpse.reviewanalyzer.review.dto;

import java.time.Instant;

/**
 * 리뷰 창문 계산에 필요한 리뷰 정보(도움이 됨 순 순위가 있거나 최신순으로 받은 리뷰).
 *
 * @param helpfulRank   마지막 도움이 됨 순 수집에서 통과한 순서. 없으면 null
 * @param recentFetched 최신순으로 받은 적 있음
 */
public record WindowCandidate(long id, String language, Integer helpfulRank, boolean recentFetched, Instant writtenAt) {
}
