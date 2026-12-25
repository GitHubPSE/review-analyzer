package io.github.githubpse.reviewanalyzer.analysis.dto;

/**
 * 평가형 항목의 라벨. 긍정 비율만으로 정한다. 단계 이름은 Steam 사용자 평가를 따르지만,
 * Steam 과 달리 리뷰 개수로 단계를 나누지 않는다(비율이 같으면 라벨도 같다).
 * n 은 긍정 + 부정(mixed 제외), rate 는 n 중 긍정 비율(%, 소수 1자리로 반올림한 값)이다.
 *
 * <pre>
 * 95% 이상            OVERWHELMINGLY_POSITIVE
 * 80% 이상            VERY_POSITIVE
 * 70% 이상            MOSTLY_POSITIVE
 * 40% 이상            MIXED
 * 20% 이상            MOSTLY_NEGATIVE
 * 5% 초과 20% 미만     VERY_NEGATIVE
 * 5% 이하             OVERWHELMINGLY_NEGATIVE
 * </pre>
 * n 이 30 미만이면 라벨을 붙이지 않는다(null). 적은 리뷰로도 100%가 압도적으로 긍정적이 되는 것을 막는다.
 */
public enum AspectLabel {

	OVERWHELMINGLY_POSITIVE,
	VERY_POSITIVE,
	MOSTLY_POSITIVE,
	MIXED,
	MOSTLY_NEGATIVE,
	VERY_NEGATIVE,
	OVERWHELMINGLY_NEGATIVE;

	/** 라벨을 붙이는 최소 개수 */
	public static final int MIN_COUNT = 30;

	/**
	 * @param count n(긍정 + 부정). 최소 개수를 넘는지만 본다
	 * @param rate  n 중 긍정 비율(%, 소수 1자리로 반올림한 값)
	 */
	public static AspectLabel of(int count, double rate) {
		if (count < MIN_COUNT) {
			return null;
		}
		if (rate >= 95) {
			return OVERWHELMINGLY_POSITIVE;
		}
		if (rate >= 80) {
			return VERY_POSITIVE;
		}
		if (rate >= 70) {
			return MOSTLY_POSITIVE;
		}
		if (rate >= 40) {
			return MIXED;
		}
		if (rate >= 20) {
			return MOSTLY_NEGATIVE;
		}
		if (rate > 5) {
			return VERY_NEGATIVE;
		}
		return OVERWHELMINGLY_NEGATIVE;
	}

	/** 대체로 긍정적 이상이면 true */
	public boolean isPositiveSide() {
		return this == OVERWHELMINGLY_POSITIVE || this == VERY_POSITIVE || this == MOSTLY_POSITIVE;
	}

	/** 대체로 부정적 이하이면 true */
	public boolean isNegativeSide() {
		return this == MOSTLY_NEGATIVE || this == VERY_NEGATIVE || this == OVERWHELMINGLY_NEGATIVE;
	}
}
