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
	void 키셋_첫_페이지는_언어로_거르고_도움이_됨_많은_순_같으면_id_큰_순이다() {
		Review ko1 = reviewRepository.save(review("ko-1", "koreana", 5, Instant.parse("2026-11-01T00:00:00Z")));
		Review ko2 = reviewRepository.save(review("ko-2", "koreana", 50, Instant.parse("2026-11-02T00:00:00Z")));
		Review ko3 = reviewRepository.save(review("ko-3", "koreana", 50, Instant.parse("2026-11-03T00:00:00Z")));
		reviewRepository.save(review("en-1", "english", 999, Instant.parse("2026-11-04T00:00:00Z")));
		reviewRepository.flush();
		em.clear();

		List<Review> first = reviewRepository.findFirstKeysetPage(game.getId(), "koreana", 2);
		List<Review> next = reviewRepository.findKeysetPageAfter(game.getId(), "koreana",
				first.getLast().getVotesUp(), first.getLast().getId(), 2);

		assertThat(first).extracting(Review::getId).containsExactly(ko3.getId(), ko2.getId());
		assertThat(next).extracting(Review::getId).containsExactly(ko1.getId());
	}

	@Test
	void 작성일이_기준보다_오래된_리뷰만_지운다() {
		reviewRepository.save(review("old", "koreana", 1, Instant.parse("2025-11-13T23:59:59Z")));
		reviewRepository.save(review("edge", "koreana", 1, Instant.parse("2025-11-14T00:00:00Z")));
		reviewRepository.save(review("new", "english", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.flush();

		int deleted = reviewRepository.deleteWrittenBefore(Instant.parse("2025-11-14T00:00:00Z"));
		em.clear();

		assertThat(deleted).isEqualTo(1);
		assertThat(reviewRepository.findAll()).extracting(Review::getSteamReviewId)
				.containsExactlyInAnyOrder("edge", "new");
	}

	@Test
	void 게임_언어별_리뷰_수의_최댓값을_센다() {
		Game other = gameRepository.saveAndFlush(Game.register(999_202L));
		reviewRepository.save(review("ko-1", "koreana", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.save(review("ko-2", "koreana", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.save(review("en-1", "english", 1, Instant.parse("2026-11-01T00:00:00Z")));
		reviewRepository.save(Review.of(other, "o-1", "koreana", true, "리뷰", 60, 1,
				Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-11-14T00:00:00Z")));
		reviewRepository.flush();

		assertThat(reviewRepository.findMaxCountPerGameAndLanguage()).isEqualTo(2);
	}

	private Review review(String steamReviewId, String language, int votesUp, Instant writtenAt) {
		return Review.of(game, steamReviewId, language, true, "리뷰", 60, votesUp,
				writtenAt, Instant.parse("2026-11-14T00:00:00Z"));
	}

	private Review review(String steamReviewId, Instant writtenAt) {
		return Review.of(game, steamReviewId, "koreana", true, "재밌어요", 120, 3,
				writtenAt, Instant.parse("2026-11-14T00:00:00Z"));
	}
}
