package io.github.githubpse.reviewanalyzer.collect.service;

/**
 * 게임 1개 수집 결과와 리뷰 수집 통계. CollectJob 이 게임별 값을 더해 완료 요약에 쓴다.
 *
 * @param outcome     결과 종류(순위 기록·건너뜀 판단에 쓴다)
 * @param quality     받은 리뷰 수와 품질 기준 이유별 제외 수. 리뷰를 받지 않았으면 0
 * @param pageCapped  언어 하나라도 페이지 상한 때문에 멈췄으면 true
 * @param detail      수집에 성공했을 때 성공 줄에 쓸 내용("appId=… name=… …"). CollectJob 이 진행률을 붙여 찍는다.
 *                    건너뛴 결과면 null
 */
public record GameCollectResult(CollectOutcome outcome, ReviewQualityStats quality, boolean pageCapped, String detail) {

	/** 리뷰를 받지 않은 결과(건너뜀 등) */
	static GameCollectResult of(CollectOutcome outcome) {
		return new GameCollectResult(outcome, new ReviewQualityStats(), false, null);
	}
}
