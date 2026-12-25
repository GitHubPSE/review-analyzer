package io.github.githubpse.reviewanalyzer.analysis.dto;

/** 리뷰 1건이 말한 항목 1개와 값 */
public interface ReviewAspectValue {

	Long getReviewId();

	String getAspect();

	String getValue();
}
