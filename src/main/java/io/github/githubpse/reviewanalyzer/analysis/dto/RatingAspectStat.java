package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.util.Map;

/**
 * 평가형 항목 집계. positiveRate 는 긍정 / (긍정 + 부정)이고 mixed 는 mixedCount 로만 센다.
 * 긍정 + 부정이 0이면 positiveRate 는 0, label 은 긍정 + 부정이 30 미만이면 null.
 * confidence 도 긍정 + 부정으로 정한다. koreanMentionCount 는 mentionCount 중 한국어 리뷰 수로, 이 항목으로 거른 리뷰 목록의 건수와 같다.
 * aspect-v4 부터 평가형에 mixed 가 없어 mixedCount 는 0이다(응답 형식을 유지하려고 필드는 남긴다).
 */
public record RatingAspectStat(
		int mentionCount,
		int koreanMentionCount,
		double mentionRate,
		int positiveCount,
		int negativeCount,
		int mixedCount,
		double positiveRate,
		AspectLabel label,
		AspectConfidence confidence) implements AspectStatResponse {

	/**
	 * @param counts             저장 값(positive 등) → 리뷰 수(한국어 + 영어). 없는 값은 0으로 본다
	 * @param koreanMentionCount 이 항목을 언급한 한국어 리뷰 수
	 */
	public static RatingAspectStat of(Map<String, Integer> counts, int koreanMentionCount, long analyzedReviewCount) {
		int positive = counts.getOrDefault("positive", 0);
		int negative = counts.getOrDefault("negative", 0);
		int mixed = counts.getOrDefault("mixed", 0);
		int mention = positive + negative + mixed;
		int rated = positive + negative;
		double positiveRate = AspectStatResponse.percent(positive, rated);
		return new RatingAspectStat(mention, koreanMentionCount, AspectStatResponse.percent(mention, analyzedReviewCount),
				positive, negative, mixed, positiveRate, AspectLabel.of(rated, positiveRate),
				AspectConfidence.of(rated));
	}
}
