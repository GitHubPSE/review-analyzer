package io.github.githubpse.reviewanalyzer.review.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;

@RepositoryTest
class ReviewRepositoryTest {

	@Autowired
	GameRepository gameRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	EntityManager em;

	Game game;

	@BeforeEach
	void setUp() {
		game = gameRepository.saveAndFlush(Game.register(999_201L));
	}

	@Test
	void 리뷰를_저장하고_최신_작성순으로_조회한다() {
		reviewRepository.save(review("r-1", Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.save(review("r-2", Instant.parse("2026-11-03T00:00:00Z")));
		reviewRepository.save(review("r-3", Instant.parse("2026-11-02T00:00:00Z")));
		reviewRepository.flush();
		em.clear();

		Slice<Review> slice = reviewRepository.findByGameIdOrderByWrittenAtDesc(game.getId(), PageRequest.of(0, 2));

		assertThat(slice.getContent()).extracting(Review::getSteamReviewId).containsExactly("r-2", "r-3");
		assertThat(slice.hasNext()).isTrue();
		Review latest = slice.getContent().get(0);
		assertThat(latest.getWrittenAt()).isEqualTo(Instant.parse("2026-11-03T00:00:00Z"));
		assertThat(latest.getPositive()).isTrue();
		assertThat(latest.getLanguage()).isEqualTo("koreana");
	}

	@Test
	void steamReviewId가_중복되면_예외가_발생한다() {
		reviewRepository.saveAndFlush(review("dup-1", Instant.parse("2026-11-01T00:00:00Z")));

		assertThatThrownBy(() -> reviewRepository.saveAndFlush(review("dup-1", Instant.parse("2026-11-02T00:00:00Z"))))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 리뷰_목록_키셋은_박스_안_해당_언어만_정렬별로_이어_준다() {
		Review ko1 = reviewRepository.save(review("ko-1", "koreana", 5, Instant.parse("2026-11-01T00:00:00.000002Z")));
		Review ko2 = reviewRepository.save(review("ko-2", "koreana", 50, Instant.parse("2026-11-01T00:00:00.000002Z")));
		Review ko3 = reviewRepository.save(review("ko-3", "koreana", 50, Instant.parse("2026-11-01T00:00:00.000001Z")));
		Review en = reviewRepository.save(review("en-1", "english", 999, Instant.parse("2026-11-04T00:00:00Z")));
		reviewRepository.save(review("ko-out", "koreana", 999, Instant.parse("2026-11-05T00:00:00Z")));
		reviewRepository.flush();
		reviewRepository.updateBox(game.getId(), new Long[] {ko1.getId(), ko2.getId(), ko3.getId(), en.getId()});
		em.clear();

		List<Review> recent = reviewRepository.findBoxRecentFirst(game.getId(), "koreana", null, null, null, 1);
		List<Review> recentNext = reviewRepository.findBoxRecentAfter(game.getId(), "koreana",
				recent.getLast().getWrittenAt(), recent.getLast().getId(), null, null, null, 5);
		List<Review> helpful = reviewRepository.findBoxHelpfulFirst(game.getId(), "koreana", null, null, null, 2);
		List<Review> helpfulNext = reviewRepository.findBoxHelpfulAfter(game.getId(), "koreana",
				helpful.getLast().getVotesUp(), helpful.getLast().getId(), null, null, null, 5);

		// 작성 시각은 마이크로초까지 비교한다(ko-1·ko-2 동점은 id 큰 순)
		assertThat(recent).extracting(Review::getId).containsExactly(ko2.getId());
		assertThat(recentNext).extracting(Review::getId).containsExactly(ko1.getId(), ko3.getId());
		assertThat(helpful).extracting(Review::getId).containsExactly(ko3.getId(), ko2.getId());
		assertThat(helpfulNext).extracting(Review::getId).containsExactly(ko1.getId());
	}

	@Test
	void 박스_밖이면서_수집일이_기준보다_오래된_리뷰만_지운다() {
		Instant cutoff = Instant.parse("2025-11-14T00:00:00Z");
		Review oldOut = reviewRepository.save(collected("old-out", cutoff.minusSeconds(1)));
		Review oldIn = reviewRepository.save(collected("old-in", cutoff.minusSeconds(1)));
		reviewRepository.save(collected("edge-out", cutoff));
		reviewRepository.save(collected("new-out", Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.flush();
		reviewRepository.updateBox(game.getId(), new Long[] {oldIn.getId()});

		int deleted = reviewRepository.deleteOutOfBoxCollectedBefore(cutoff);
		em.clear();

		assertThat(deleted).isEqualTo(1);
		assertThat(reviewRepository.findById(oldOut.getId())).isEmpty();
		assertThat(reviewRepository.findAll()).extracting(Review::getSteamReviewId)
				.containsExactlyInAnyOrder("old-in", "edge-out", "new-out");
	}

	@Test
	void 박스를_바꾸면_ids_밖은_박스_밖이_되고_순위에서_빠지면_모두_밖이_된다() {
		Review a = reviewRepository.save(review("a", "koreana", 1, Instant.parse("2026-11-01T00:00:00Z")));
		Review b = reviewRepository.save(review("b", "koreana", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.flush();

		reviewRepository.updateBox(game.getId(), new Long[] {a.getId(), b.getId()});
		reviewRepository.updateBox(game.getId(), new Long[] {b.getId()});
		assertThat(reviewRepository.findById(a.getId()).orElseThrow().isInBox()).isFalse();
		assertThat(reviewRepository.findById(b.getId()).orElseThrow().isInBox()).isTrue();

		reviewRepository.clearBox(List.of(game.getId()));
		em.clear();   // clearBox 는 영속성 컨텍스트를 비우지 않는다
		assertThat(reviewRepository.findById(b.getId()).orElseThrow().isInBox()).isFalse();
	}

	@Test
	void 최신순_기준_시각은_최신순으로_받은_리뷰만_언어별로_본다() {
		Review helpful = review("helpful", "koreana", 1, Instant.parse("2026-11-10T00:00:00Z"));
		Review recentKo = review("recent-ko", "koreana", 1, Instant.parse("2026-11-05T00:00:00Z"));
		recentKo.markRecentFetched();
		Review recentEn = review("recent-en", "english", 1, Instant.parse("2026-11-08T00:00:00Z"));
		recentEn.markRecentFetched();
		reviewRepository.saveAll(List.of(helpful, recentKo, recentEn));
		reviewRepository.flush();

		assertThat(reviewRepository.findNewestRecentWrittenAt(game.getId(), "koreana"))
				.isEqualTo(Instant.parse("2026-11-05T00:00:00Z"));
		assertThat(reviewRepository.findNewestRecentWrittenAt(game.getId(), "english"))
				.isEqualTo(Instant.parse("2026-11-08T00:00:00Z"));
	}

	@Test
	void 도움이_됨_순_순위가_있는_리뷰만_고른다() {
		Review ranked = review("ranked", "koreana", 1, Instant.parse("2026-11-10T00:00:00Z"));
		ranked.rankInHelpful(1);
		Review recent = review("recent", "koreana", 1, Instant.parse("2026-11-05T00:00:00Z"));
		recent.markRecentFetched();
		reviewRepository.saveAll(List.of(ranked, recent));
		reviewRepository.flush();

		assertThat(reviewRepository.findHelpfulRankedSteamReviewIds(game.getId())).containsExactly("ranked");
	}

	@Test
	void 게임_언어별_리뷰_수의_최댓값을_센다() {
		Game other = gameRepository.saveAndFlush(Game.register(999_202L));
		reviewRepository.save(review("ko-1", "koreana", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.save(review("ko-2", "koreana", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.save(review("en-1", "english", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.save(Review.of(other, "o-1", "koreana", true, "리뷰", 60, 1,
				Instant.parse("2026-11-01T00:00:00Z"), null, Instant.parse("2026-11-14T00:00:00Z")));
		reviewRepository.flush();

		assertThat(reviewRepository.findMaxCountPerGameAndLanguage()).isEqualTo(2);
	}

	private Review review(String steamReviewId, String language, int votesUp, Instant writtenAt) {
		return Review.of(game, steamReviewId, language, true, "리뷰", 60, votesUp,
				writtenAt, null, Instant.parse("2026-11-14T00:00:00Z"));
	}

	private Review collected(String steamReviewId, Instant collectedAt) {
		return Review.of(game, steamReviewId, "koreana", true, "리뷰", 60, 1,
				Instant.parse("2025-01-01T00:00:00Z"), null, collectedAt);
	}

	private Review review(String steamReviewId, Instant writtenAt) {
		return Review.of(game, steamReviewId, "koreana", true, "재밌어요", 120, 3,
				writtenAt, null, Instant.parse("2026-11-14T00:00:00Z"));
	}
}
