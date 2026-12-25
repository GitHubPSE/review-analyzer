package io.github.githubpse.reviewanalyzer.analysis.dto;

/** 항목·값별 리뷰 수 (GROUP BY 결과 1행) */
public interface AspectValueCount {

	String getAspect();

	String getValue();

	long getCount();

	/** getCount 중 한국어 리뷰 수 */
	long getKoreanCount();
}
