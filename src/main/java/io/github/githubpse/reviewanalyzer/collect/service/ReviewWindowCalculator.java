package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.review.dto.WindowCandidate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 게임 하나의 리뷰 창문(도움이 됨 순 칸 + 최신순 칸)을 고른다. DB 와 상관없는 순수 계산이다.
 *
 * <ol>
 *   <li>도움이 됨 순 후보(helpfulRank 있음)를 언어 순서 → 순위 순으로 helpfulSlot 개까지 고른다.</li>
 *   <li>최신순 후보(recentFetched)를 언어 순서 → 작성 시각 최근 순으로 recentSlot 개까지 고른다.
 *       두 칸에 모두 걸린 리뷰는 1개로 센다.</li>
 *   <li>합이 창문 크기보다 작으면 남는 자리를 도움이 됨 순 다음 순위 → 최신순 다음 순서로 채운다.</li>
 * </ol>
 * 후보가 모자라면 있는 만큼만 고른다.
 */
public final class ReviewWindowCalculator {

	private ReviewWindowCalculator() {
	}

	/** 창문에 넣을 리뷰 id */
	public static Set<Long> select(List<WindowCandidate> candidates, List<String> languages, int helpfulSlot, int recentSlot) {
		Comparator<WindowCandidate> byLanguage = Comparator.comparingInt(c -> languageOrder(languages, c.language()));
		List<WindowCandidate> helpful = candidates.stream()
				.filter(c -> c.helpfulRank() != null)
				.sorted(byLanguage.thenComparing(WindowCandidate::helpfulRank))
				.toList();
		List<WindowCandidate> recent = candidates.stream()
				.filter(WindowCandidate::recentFetched)
				.sorted(byLanguage.thenComparing(WindowCandidate::writtenAt, Comparator.reverseOrder())
						.thenComparing(WindowCandidate::id, Comparator.reverseOrder()))
				.toList();

		Set<Long> selected = new LinkedHashSet<>();
		int helpfulTaken = Math.min(helpfulSlot, helpful.size());
		int recentTaken = Math.min(recentSlot, recent.size());
		helpful.subList(0, helpfulTaken).forEach(c -> selected.add(c.id()));
		recent.subList(0, recentTaken).forEach(c -> selected.add(c.id()));

		int windowSize = helpfulSlot + recentSlot;
		List<WindowCandidate> rest = new ArrayList<>(helpful.subList(helpfulTaken, helpful.size()));
		rest.addAll(recent.subList(recentTaken, recent.size()));
		for (WindowCandidate c : rest) {
			if (selected.size() >= windowSize) {
				break;
			}
			selected.add(c.id());
		}
		return selected;
	}

	/** 설정 언어 순서. 설정에 없는 언어는 맨 뒤 */
	private static int languageOrder(List<String> languages, String language) {
		int index = languages.indexOf(language);
		return index < 0 ? languages.size() : index;
	}
}
