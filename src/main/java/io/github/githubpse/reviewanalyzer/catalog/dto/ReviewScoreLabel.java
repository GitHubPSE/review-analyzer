package io.github.githubpse.reviewanalyzer.catalog.dto;

/**
 * Steam 리뷰 요약의 review_score(0~9)를 Steam 스토어와 같은 한국어 문구로 바꾼다.
 */
public enum ReviewScoreLabel {

	NO_REVIEWS(0, "사용자 평가 없음"),
	OVERWHELMINGLY_NEGATIVE(1, "압도적으로 부정적"),
	VERY_NEGATIVE(2, "매우 부정적"),
	NEGATIVE(3, "부정적"),
	MOSTLY_NEGATIVE(4, "대체로 부정적"),
	MIXED(5, "복합적"),
	MOSTLY_POSITIVE(6, "대체로 긍정적"),
	POSITIVE(7, "긍정적"),
	VERY_POSITIVE(8, "매우 긍정적"),
	OVERWHELMINGLY_POSITIVE(9, "압도적으로 긍정적");

	private final int score;
	private final String label;

	ReviewScoreLabel(int score, String label) {
		this.score = score;
		this.label = label;
	}

	/** 아직 수집 안 됐거나(null) 알 수 없는 점수면 null. */
	public static String labelOf(Integer score) {
		if (score == null) {
			return null;
		}
		for (ReviewScoreLabel value : values()) {
			if (value.score == score) {
				return value.label;
			}
		}
		return null;
	}
}
