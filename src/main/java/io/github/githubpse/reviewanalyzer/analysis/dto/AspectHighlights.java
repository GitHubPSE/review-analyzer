package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 게임의 강점과 약점(항목 키). 평가형 항목 중 점수가 일반({@link AspectConfidence#NORMAL})인 것만 후보로 삼아
 * 라벨이 긍정 쪽이면 강점, 부정 쪽이면 약점으로 최대 {@value #MAX_COUNT}개씩 고른다. 없으면 빈 목록이다.
 *
 * @param strengths  긍정 비율이 높은 순
 * @param weaknesses 긍정 비율이 낮은 순
 */
public record AspectHighlights(List<String> strengths, List<String> weaknesses) {

	public static final int MAX_COUNT = 2;

	private static final Comparator<Candidate> BY_RATE = Comparator.comparingDouble(c -> c.stat().positiveRate());
	private static final Comparator<Candidate> BY_MENTION_DESC =
			Comparator.comparingInt((Candidate c) -> c.stat().mentionCount()).reversed();

	/**
	 * 비율이 같으면 언급이 많은 항목이 먼저고, 그것도 같으면 넘겨받은 순서를 따른다.
	 *
	 * @param aspects 항목 키 → 집계. 화면에 보이는 순서여야 한다
	 */
	public static AspectHighlights of(Map<String, AspectStatResponse> aspects) {
		return new AspectHighlights(
				pick(aspects, AspectLabel::isPositiveSide, BY_RATE.reversed().thenComparing(BY_MENTION_DESC)),
				pick(aspects, AspectLabel::isNegativeSide, BY_RATE.thenComparing(BY_MENTION_DESC)));
	}

	private static List<String> pick(Map<String, AspectStatResponse> aspects, Predicate<AspectLabel> side,
			Comparator<Candidate> order) {
		return aspects.entrySet().stream()
				.filter(entry -> entry.getValue() instanceof RatingAspectStat)
				.map(entry -> new Candidate(entry.getKey(), (RatingAspectStat) entry.getValue()))
				.filter(c -> c.stat().confidence() == AspectConfidence.NORMAL && side.test(c.stat().label()))
				.sorted(order)
				.limit(MAX_COUNT)
				.map(Candidate::key)
				.toList();
	}

	private record Candidate(String key, RatingAspectStat stat) {
	}
}
