package io.github.githubpse.reviewanalyzer.analysis.dto;

/** 아직 분석하지 않은 리뷰. 분석 요청에 필요한 값만 읽는다 */
public interface PendingReview {

	Long getId();

	String getContent();
}
