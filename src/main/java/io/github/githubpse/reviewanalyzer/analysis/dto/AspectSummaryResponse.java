package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.time.Instant;
import java.util.Map;

/**
 * 게임 1개의 항목별 분석 집계. 현재 프롬프트 버전의 성공한 분석만 센다.
 * aspects 는 항목 키(gameplay 등) → 집계이고, 9개 항목을 {@link Aspect} 순서로 항상 모두 담는다.
 * 분석이 없으면 analyzedReviewCount 0, lastAnalyzedAt null, 모든 항목 0이다.
 */
public record AspectSummaryResponse(
		Long gameId,
		long analyzedReviewCount,
		Instant lastAnalyzedAt,
		Map<String, AspectStatResponse> aspects) {
}
