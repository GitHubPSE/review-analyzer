package io.github.githubpse.reviewanalyzer.collect.service;

/** 게임 1개 수집 결과. 실패는 예외로 전달된다. */
public enum CollectOutcome {

	/** 유료 게임 정보·가격·리뷰 수집 완료. 유료 한 자리를 차지한다 */
	COLLECTED,
	/** 전체 순위 free-max-rank 위 안의 무료 게임 정보·리뷰 수집 완료(가격은 없음). 유료 자리는 세지 않는다 */
	COLLECTED_FREE,
	/** COLLECTED 와 같지만 도움이 됨 순 차례에 Steam 이 리뷰를 0건 돌려줬다. 수집 완료로 기록하지 않아 다음 날 다시 시도한다 */
	COLLECTED_NO_REVIEWS,
	/** COLLECTED_FREE 와 같지만 도움이 됨 순 리뷰가 0건이었다. 다음 날 다시 시도한다 */
	COLLECTED_FREE_NO_REVIEWS,
	/** TOP N 밖 게임의 정보·가격만 수집 완료(리뷰는 받지 않음) */
	DETAILS_ONLY,
	/** 게임이 아니라(소프트웨어, DLC 등) 앱 종류만 기록하고 정보·가격·리뷰는 건너뜀. 다음 실행부터 대상에서 빠진다. */
	SKIPPED_NOT_GAME,
	/** 전체 순위 free-max-rank 위 밖의 무료 게임. 정보만 저장하고 리뷰는 받지 않으며 순위를 기록하지 않는다 */
	SKIPPED_FREE,
	/** 한국 상점 가격이 없는 유료 게임(출시 전, 묶음으로만 판매, 판매 중단 등). 정보만 저장하고 순위를 기록하지 않는다. 매일 다시 확인한다 */
	SKIPPED_NO_PRICE,
	/** 한국 상점에서 볼 수 없는 앱(appdetails success=false). 그날은 건너뛰고 DB 에 표시하지 않는다 */
	NOT_AVAILABLE
}
