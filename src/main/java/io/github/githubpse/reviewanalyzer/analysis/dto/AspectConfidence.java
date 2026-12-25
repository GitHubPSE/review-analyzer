package io.github.githubpse.reviewanalyzer.analysis.dto;

/**
 * 평가형 항목 점수를 얼마나 믿을 수 있는지. 라벨과 같은 개수(긍정 + 부정)로만 정하고, 화면은 이 값대로 보여 준다.
 */
public enum AspectConfidence {

	/** 30건 미만. 라벨도 붙지 않는다 */
	INSUFFICIENT,
	/** 30~49건. 라벨은 붙지만 참고용이고, 강점·약점으로 뽑지 않는다 */
	REFERENCE,
	/** 50건 이상 */
	NORMAL;

	/** 참고용이 아닌 일반 점수로 보는 최소 개수 */
	public static final int NORMAL_MIN_COUNT = 50;

	/** @param count 긍정 + 부정 */
	public static AspectConfidence of(int count) {
		if (count < AspectLabel.MIN_COUNT) {
			return INSUFFICIENT;
		}
		return count < NORMAL_MIN_COUNT ? REFERENCE : NORMAL;
	}
}
