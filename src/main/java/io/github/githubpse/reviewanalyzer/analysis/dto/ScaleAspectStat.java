package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 난이도·분량 집계. counts 는 값 키를 모두 정해진 순서로 담는다(언급 0이면 0).
 * topValue 는 가장 많은 값, topRate 는 언급 중 그 값의 비율. 언급이 10건 미만이거나 1위가 동점이면 둘 다 null.
 */
public record ScaleAspectStat(
		int mentionCount,
		double mentionRate,
		Map<String, Integer> counts,
		String topValue,
		Double topRate) implements AspectStatResponse {

	/**
	 * @param values 이 항목의 저장 값 목록(순서 유지)
	 * @param counts 저장 값 → 리뷰 수. 없는 값은 0으로 본다
	 */
	public static ScaleAspectStat of(List<String> values, Map<String, Integer> counts, long analyzedReviewCount) {
		Map<String, Integer> ordered = new LinkedHashMap<>();
		values.forEach(value -> ordered.put(value, counts.getOrDefault(value, 0)));
		int mention = ordered.values().stream().mapToInt(Integer::intValue).sum();

		String topValue = null;
		Double topRate = null;
		if (mention >= AspectLabel.MIN_COUNT) {
			int max = Collections.max(ordered.values());
			List<String> leaders = ordered.entrySet().stream()
					.filter(entry -> entry.getValue() == max)
					.map(Map.Entry::getKey)
					.toList();
			if (leaders.size() == 1) {
				topValue = leaders.getFirst();
				topRate = AspectStatResponse.percent(max, mention);
			}
		}
		return new ScaleAspectStat(mention, AspectStatResponse.percent(mention, analyzedReviewCount),
				Collections.unmodifiableMap(ordered), topValue, topRate);
	}
}
