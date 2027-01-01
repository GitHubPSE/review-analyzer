package io.github.githubpse.reviewanalyzer.analysis.dto;

/** 게임·항목·값별 리뷰 수 (GROUP BY 결과 1행) */
public interface GameAspectValueCount {

	Long getGameId();

	String getAspect();

	String getValue();

	long getCount();
}
