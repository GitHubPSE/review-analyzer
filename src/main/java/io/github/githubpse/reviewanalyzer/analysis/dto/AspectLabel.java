package io.github.githubpse.reviewanalyzer.analysis.dto;

/**
 * 평가형 항목의 라벨. 단계 이름은 Steam 사용자 평가를 따르지만 경계값은 이 서비스의 기준이다.
 * n 은 긍정 + 부정(mixed 제외), rate 는 n 중 긍정 비율(%, 소수 1자리로 반올림한 값)이다.
 *
 * <pre>
 * 긍정 비율     n 10~49            n 50~499         n 500+
 * 95% 이상     POSITIVE           VERY_POSITIVE    OVERWHELMINGLY_POSITIVE
 * 80% 이상     POSITIVE           VERY_POSITIVE    VERY_POSITIVE
 * 70% 이상     MOSTLY_POSITIVE
 * 40% 이상     MIXED
 * 20% 이상     MOSTLY_NEGATIVE
 * 20% 미만     NEGATIVE           VERY_NEGATIVE    OVERWHELMINGLY_NEGATIVE
 * </pre>
 * n 이 10 미만이면 라벨을 붙이지 않는다(null).
 */
public enum AspectLabel {

	OVERWHELMINGLY_POSITIVE,
	VERY_POSITIVE,
	POSITIVE,
	MOSTLY_POSITIVE,
	MIXED,
	MOSTLY_NEGATIVE,
	NEGATIVE,
	VERY_NEGATIVE,
	OVERWHELMINGLY_NEGATIVE;

	/** 라벨을 붙이는 최소 개수 */
	public static final int MIN_COUNT = 10;
	static final int MANY = 50;
	static final int VERY_MANY = 500;

	/**
	 * @param count n(긍정 + 부정)
	 * @param rate  n 중 긍정 비율(%, 소수 1자리로 반올림한 값)
	 */
	public static AspectLabel of(int count, double rate) {
		if (count < MIN_COUNT) {
			return null;
		}
		if (rate >= 95 && count >= VERY_MANY) {
			return OVERWHELMINGLY_POSITIVE;
		}
		if (rate >= 80) {
			return count >= MANY ? VERY_POSITIVE : POSITIVE;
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
		if (count >= VERY_MANY) {
			return OVERWHELMINGLY_NEGATIVE;
		}
		return count >= MANY ? VERY_NEGATIVE : NEGATIVE;
	}
}
