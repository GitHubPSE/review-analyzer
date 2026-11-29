package io.github.githubpse.reviewanalyzer.collect.service;

/** 게임 1개 수집 결과. 실패는 예외로 전달된다. */
public enum CollectOutcome {

	/** 정보·가격·리뷰 수집 완료 */
	COLLECTED,
	/** TOP N 밖 게임의 정보·가격만 수집 완료(리뷰는 받지 않음) */
	DETAILS_ONLY,
	/** 게임이 아니라(소프트웨어, DLC 등) 앱 종류만 기록하고 정보·가격·리뷰는 건너뜀. 다음 실행부터 대상에서 빠진다. */
	SKIPPED_NOT_GAME,
	/** 무료 게임. 정보만 저장하고 리뷰는 받지 않으며 TOP 자리를 세지 않는다. 무료 여부는 바뀔 수 있어 매일 다시 확인한다 */
	SKIPPED_FREE,
	/** 한국 상점 가격이 없는 유료 게임(출시 전, 묶음으로만 판매, 판매 중단 등). 정보만 저장하고 TOP 자리를 세지 않는다. 매일 다시 확인한다 */
	SKIPPED_NO_PRICE,
	/** 한국 상점에서 볼 수 없는 앱(appdetails success=false). 그날은 건너뛰고 DB 에 표시하지 않는다 */
	NOT_AVAILABLE
}
