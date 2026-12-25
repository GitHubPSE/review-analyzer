package io.github.githubpse.reviewanalyzer.review.service;

import io.github.githubpse.reviewanalyzer.review.dto.ReviewAspectFilter;
import java.util.Collection;
import java.util.Map;

/**
 * 리뷰 목록이 분석 결과를 읽는 통로. 분석 패키지가 구현한다.
 * 분석이 이미 리뷰를 참조하므로, 리뷰 쪽에는 인터페이스만 두어 두 패키지가 서로를 참조하지 않게 한다.
 * 두 메서드 모두 화면에 보이는 버전의 분석만 쓴다.
 */
public interface ReviewAspectReader {

	/**
	 * 요청 값을 확인해 거르기 조건으로 바꾼다. 둘 다 null 이면 {@link ReviewAspectFilter#NONE}.
	 *
	 * @throws io.github.githubpse.reviewanalyzer.review.exception.InvalidReviewAspectException
	 *         value 만 있거나, 화면에 보이는 버전에 없는 항목이거나, 그 항목에 없는 값이면
	 */
	ReviewAspectFilter filterOf(String aspect, String value);

	/**
	 * 리뷰들이 말한 항목을 쿼리 한 번으로 읽는다.
	 *
	 * @return 리뷰 id → (항목 키 → 값, 화면 항목 순서). 분석이 없거나 실패했거나 말한 항목이 없는 리뷰는 들어 있지 않다
	 */
	Map<Long, Map<String, String>> findAspects(Collection<Long> reviewIds);
}
