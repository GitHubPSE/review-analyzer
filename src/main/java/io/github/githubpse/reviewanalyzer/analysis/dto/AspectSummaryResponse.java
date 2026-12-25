package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 게임 1개의 항목별 분석 집계. 현재 프롬프트 버전의 성공한 분석만 센다.
 * aspects 는 항목 키(gameplay 등) → 집계이고, 그 버전 규격의 항목을 화면 순서로 항상 모두 담는다.
 * analyzedKoreanCount·analyzedEnglishCount 는 analyzedReviewCount 를 리뷰 언어로 나눈 수다.
 * strengths·weaknesses 는 강점·약점 항목 키이고({@link AspectHighlights}), 없으면 빈 배열이다.
 * 분석이 없으면 분석 수 0, lastAnalyzedAt null, 모든 항목 0이다.
 */
public record AspectSummaryResponse(
		Long gameId,
		long analyzedReviewCount,
		long analyzedKoreanCount,
		long analyzedEnglishCount,
		Instant lastAnalyzedAt,
		List<String> strengths,
		List<String> weaknesses,
		Map<String, AspectStatResponse> aspects) {
}
