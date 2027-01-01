package io.github.githubpse.reviewanalyzer.catalog.dto;

import java.util.List;
import java.util.Map;

/**
 * 목록에 보여 줄 게임 1개의 항목별 평가(AI 리뷰 분석). 값과 기준은 상세의 항목 집계와 같다.
 *
 * @param strengths  강점 항목 키, 없으면 빈 목록
 * @param weaknesses 약점 항목 키, 없으면 빈 목록
 * @param aspects    항목 키 → 점수. 평가형 항목을 화면 순서로 모두 담는다
 */
public record GameAspectSummary(List<String> strengths, List<String> weaknesses, Map<String, AspectScore> aspects) {

	/**
	 * 등급과 신뢰도 이름은 분석 패키지가 정한다. 이 패키지가 분석을 참조하지 않게 문자열로 받는다.
	 *
	 * @param positiveRate 긍정 비율(%, 소수 1자리)
	 * @param label        등급. 리뷰가 적으면 null
	 * @param confidence   점수를 얼마나 믿을 수 있는지
	 */
	public record AspectScore(double positiveRate, String label, String confidence) {
	}
}
