package io.github.githubpse.reviewanalyzer.collect.service;

/**
 * 게임 1개 수집 결과와 리뷰 수집 통계. CollectJob 이 게임별 값을 더해 완료 요약에 쓴다.
 *
 * @param outcome     결과 종류(순위 기록·건너뜀 판단에 쓴다)
 * @param quality     받은 리뷰 수와 품질 기준 이유별 제외 수. 리뷰를 받지 않았으면 0
 * @param pageCapped  언어 하나라도 페이지 상한 때문에 멈췄으면 true
 */
public record GameCollectResult(CollectOutcome outcome, ReviewQualityStats quality, boolean pageCapped) {

	/** 리뷰를 받지 않은 결과(건너뜀 등) */
	static GameCollectResult of(CollectOutcome outcome) {
		return new GameCollectResult(outcome, new ReviewQualityStats(), false);
	}
}
