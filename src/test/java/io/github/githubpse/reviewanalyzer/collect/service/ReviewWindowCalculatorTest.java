package io.github.githubpse.reviewanalyzer.collect.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.review.dto.WindowCandidate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** 창문 고르기: 칸마다 한국어 먼저, 겹치면 한 번, 남는 자리는 도움이 됨 순 → 최신순 순서로 채우는지 확인한다. */
class ReviewWindowCalculatorTest {

	static final List<String> LANGUAGES = List.of("koreana", "english");
	static final Instant BASE = Instant.parse("2026-11-01T00:00:00Z");

	long nextId = 1;

	@Test
	void 한국어_도움이_됨_순이_칸보다_많으면_한국어로만_채운다() {
		List<WindowCandidate> all = new ArrayList<>(helpful("koreana", 400));
		all.addAll(helpful("english", 100));

		Set<Long> window = ReviewWindowCalculator.select(all, LANGUAGES, 250, 250);

		// 최신순이 없어 남는 250 자리도 도움이 됨 순 다음 순위(한국어 251~400 → 영어)로 채운다
		assertThat(window).hasSize(500);
		assertThat(languagesOf(all, window)).containsEntry("koreana", 400L).containsEntry("english", 100L);
	}

	@Test
	void 한국어가_모자라면_도움이_됨_순_칸을_영어로_채운다() {
		List<WindowCandidate> all = new ArrayList<>(helpful("koreana", 100));
		all.addAll(helpful("english", 300));
		all.addAll(recent("koreana", 250));

		Set<Long> window = ReviewWindowCalculator.select(all, LANGUAGES, 250, 250);

		assertThat(window).hasSize(500);
		assertThat(languagesOf(all, window)).containsEntry("koreana", 350L).containsEntry("english", 150L);
	}

	@Test
	void 최신순이_모자라면_도움이_됨_순_다음_순위로_채운다() {
		List<WindowCandidate> helpful = helpful("koreana", 400);
		List<WindowCandidate> all = new ArrayList<>(helpful);
		all.addAll(recent("koreana", 30));

		Set<Long> window = ReviewWindowCalculator.select(all, LANGUAGES, 250, 250);

		assertThat(window).hasSize(430);
	}

	@Test
	void 두_칸에_모두_걸린_리뷰는_한_번만_세고_남는_자리를_채운다() {
		WindowCandidate both = new WindowCandidate(nextId++, "koreana", 1, true, BASE.plusSeconds(1000));
		List<WindowCandidate> all = new ArrayList<>(List.of(both));
		all.addAll(helpful("koreana", 2));   // 순위 1, 2 (both 와 같은 1위가 하나 더 있어도 정렬만 영향)
		all.addAll(recent("koreana", 3));

		Set<Long> window = ReviewWindowCalculator.select(all, LANGUAGES, 2, 2);

		assertThat(window).hasSize(4).contains(both.id());
	}

	@Test
	void 전체가_창문보다_적으면_있는_만큼만_고른다() {
		List<WindowCandidate> all = new ArrayList<>(helpful("koreana", 3));
		all.addAll(recent("english", 2));

		assertThat(ReviewWindowCalculator.select(all, LANGUAGES, 250, 250)).hasSize(5);
		assertThat(ReviewWindowCalculator.select(List.of(), LANGUAGES, 250, 250)).isEmpty();
	}

	@Test
	void 최신순_칸은_새로_쓴_리뷰부터_고르고_밀려난_리뷰는_빠진다() {
		List<WindowCandidate> recent = recent("koreana", 5);   // 뒤로 갈수록 최신

		Set<Long> window = ReviewWindowCalculator.select(recent, LANGUAGES, 1, 2);

		// 도움 칸 후보가 없어 3자리 모두 최신순: 최신 3건
		assertThat(window).containsExactlyInAnyOrder(recent.get(4).id(), recent.get(3).id(), recent.get(2).id());
	}

	private List<WindowCandidate> helpful(String language, int count) {
		return LongStream.rangeClosed(1, count)
				.mapToObj(rank -> new WindowCandidate(nextId++, language, (int) rank, false, BASE))
				.toList();
	}

	private List<WindowCandidate> recent(String language, int count) {
		return LongStream.rangeClosed(1, count)
				.mapToObj(i -> new WindowCandidate(nextId++, language, null, true, BASE.plusSeconds(i)))
				.toList();
	}

	private static java.util.Map<String, Long> languagesOf(List<WindowCandidate> all, Set<Long> window) {
		return all.stream().filter(c -> window.contains(c.id()))
				.collect(Collectors.groupingBy(WindowCandidate::language, Collectors.counting()));
	}
}
