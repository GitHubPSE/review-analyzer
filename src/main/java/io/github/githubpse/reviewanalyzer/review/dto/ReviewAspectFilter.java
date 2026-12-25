package io.github.githubpse.reviewanalyzer.review.dto;

/**
 * 리뷰 목록의 분석 항목 조건. 이 버전의 성공한 분석에서 이 항목을 말한 리뷰만 고른다.
 *
 * @param promptVersion 화면에 보이는 분석 버전. 조건이 없으면 null
 * @param aspect        항목 키(performance 등). null 이면 거르지 않는다
 * @param value         저장 값(negative 등). null 이면 값과 상관없이 그 항목을 말한 리뷰 전부
 */
public record ReviewAspectFilter(String promptVersion, String aspect, String value) {

	/** 거르지 않음 */
	public static final ReviewAspectFilter NONE = new ReviewAspectFilter(null, null, null);
}
