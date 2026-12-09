package io.github.githubpse.reviewanalyzer.collect.client;

/**
 * GetAppReviews 의 purchase_type 값. 보내지 않으면 Steam 구매(0)만 센다.
 *
 * <p>무료 게임은 구매 기록이 없어 리뷰가 전부 Steam 외로 분류되므로, Steam 구매만 받으면 0건이 된다.
 * 상점 화면의 숫자와 같은 기준이 되게 무료 게임은 전체, 유료 게임은 Steam 구매로 요청한다(키 등록 리뷰 제외).
 */
public enum ReviewPurchaseType {

	/** Steam 에서 구매한 사용자의 리뷰만. 유료 게임 */
	STEAM(0),
	/** 전체(Steam 외 포함). 무료 게임 */
	ALL(1);

	private final int value;

	ReviewPurchaseType(int value) {
		this.value = value;
	}

	public int value() {
		return value;
	}

	/** 그날 받은 게임 정보의 무료 여부로 고른다 */
	public static ReviewPurchaseType of(boolean free) {
		return free ? ALL : STEAM;
	}
}
