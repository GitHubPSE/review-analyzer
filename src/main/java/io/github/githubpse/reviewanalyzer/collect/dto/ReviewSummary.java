package io.github.githubpse.reviewanalyzer.collect.dto;

/** 전체 언어 기준 리뷰 요약 (languages[0]=all 요청의 query_summary). 스토어 표시값과 같은 기준. */
public record ReviewSummary(int reviewScore, int totalPositive, int totalNegative, int totalReviews) {
}
