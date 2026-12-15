package io.github.githubpse.reviewanalyzer.collect.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.review.dto.BoxCandidate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** 박스 고르기: 칸마다 한국어 먼저, 겹치면 한 번, 남는 자리는 도움이 됨 순 → 최신순 순서로 채우는지 확인한다. */
class ReviewBoxCalculatorTest {

	static final List<String> LANGUAGES = List.of("koreana", "english");
	static final Instant BASE = Instant.parse("2026-11-01T00:00:00Z");

	long nextId = 1;

	@Test
	void 한국어_도움이_됨_순이_칸보다_많으면_한국어로만_채운다() {
		List<BoxCandidate> all = new ArrayList<>(helpful("koreana", 400));
		all.addAll(helpful("english", 100));

		Set<Long> box = ReviewBoxCalculator.select(all, LANGUAGES, 250, 250);

		// 최신순이 없어 남는 250 자리도 도움이 됨 순 다음 순위(한국어 251~400 → 영어)로 채운다
		assertThat(box).hasSize(500);
		assertThat(languagesOf(all, box)).containsEntry("koreana", 400L).containsEntry("english", 100L);
	}

	@Test
	void 한국어가_모자라면_도움이_됨_순_칸을_영어로_채운다() {
		List<BoxCandidate> all = new ArrayList<>(helpful("koreana", 100));
		all.addAll(helpful("english", 300));
		all.addAll(recent("koreana", 250));

		Set<Long> box = ReviewBoxCalculator.select(all, LANGUAGES, 250, 250);

		assertThat(box).hasSize(500);
		assertThat(languagesOf(all, box)).containsEntry("koreana", 350L).containsEntry("english", 150L);
	}

	@Test
	void 최신순이_모자라면_도움이_됨_순_다음_순위로_채운다() {
		List<BoxCandidate> helpful = helpful("koreana", 400);
		List<BoxCandidate> all = new ArrayList<>(helpful);
		all.addAll(recent("koreana", 30));

		Set<Long> box = ReviewBoxCalculator.select(all, LANGUAGES, 250, 250);

		assertThat(box).hasSize(430);
	}

	@Test
	void 두_칸에_모두_걸린_리뷰는_한_번만_세고_남는_자리를_채운다() {
		BoxCandidate both = new BoxCandidate(nextId++, "koreana", 1, true, BASE.plusSeconds(1000));
		List<BoxCandidate> all = new ArrayList<>(List.of(both));
		all.addAll(helpful("koreana", 2));   // 순위 1, 2 (both 와 같은 1위가 하나 더 있어도 정렬만 영향)
		all.addAll(recent("koreana", 3));

		Set<Long> box = ReviewBoxCalculator.select(all, LANGUAGES, 2, 2);

		assertThat(box).hasSize(4).contains(both.id());
	}

	@Test
	void 전체가_박스보다_적으면_있는_만큼만_고른다() {
		List<BoxCandidate> all = new ArrayList<>(helpful("koreana", 3));
		all.addAll(recent("english", 2));

		assertThat(ReviewBoxCalculator.select(all, LANGUAGES, 250, 250)).hasSize(5);
		assertThat(ReviewBoxCalculator.select(List.of(), LANGUAGES, 250, 250)).isEmpty();
	}

	@Test
	void 최신순_칸은_새로_쓴_리뷰부터_고르고_밀려난_리뷰는_빠진다() {
		List<BoxCandidate> recent = recent("koreana", 5);   // 뒤로 갈수록 최신

		Set<Long> box = ReviewBoxCalculator.select(recent, LANGUAGES, 1, 2);

		// 도움 칸 후보가 없어 3자리 모두 최신순: 최신 3건
		assertThat(box).containsExactlyInAnyOrder(recent.get(4).id(), recent.get(3).id(), recent.get(2).id());
	}

	private List<BoxCandidate> helpful(String language, int count) {
		return LongStream.rangeClosed(1, count)
				.mapToObj(rank -> new BoxCandidate(nextId++, language, (int) rank, false, BASE))
				.toList();
	}

	private List<BoxCandidate> recent(String language, int count) {
		return LongStream.rangeClosed(1, count)
				.mapToObj(i -> new BoxCandidate(nextId++, language, null, true, BASE.plusSeconds(i)))
				.toList();
	}

	private static java.util.Map<String, Long> languagesOf(List<BoxCandidate> all, Set<Long> box) {
		return all.stream().filter(c -> box.contains(c.id()))
				.collect(Collectors.groupingBy(BoxCandidate::language, Collectors.counting()));
	}
}
