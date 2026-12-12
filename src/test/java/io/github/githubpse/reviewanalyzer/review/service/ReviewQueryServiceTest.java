package io.github.githubpse.reviewanalyzer.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewPageResponse;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewResponse;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

@RepositoryTest
@Import(ReviewQueryService.class)
class ReviewQueryServiceTest {

	@Autowired
	ReviewQueryService service;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	EntityManager em;

	Game game;

	@BeforeEach
	void setUp() {
		game = gameRepository.save(Game.register(999_401L));
		// 한국어 5건(추천 수 동점 포함) + 영어 1건
		reviewRepository.save(review("ko-a", "koreana", 100));
		reviewRepository.save(review("ko-b", "koreana", 5));
		reviewRepository.save(review("ko-c", "koreana", 5));
		reviewRepository.save(review("ko-d", "koreana", 5));
		reviewRepository.save(review("ko-e", "koreana", 0));
		reviewRepository.save(review("en-a", "english", 999));
		em.flush();
		em.clear();
	}

	@Test
	void 한국어_리뷰만_도움이_됨_많은_순으로_주고_동점이면_id_큰_순이다() {
		ReviewPageResponse page = service.getReviews(game.getId(), null, 20);

		assertThat(page.reviews()).extracting(ReviewResponse::content)
				.containsExactly("ko-a", "ko-d", "ko-c", "ko-b", "ko-e");
		assertThat(page.nextCursor()).isNull();
		assertThat(page.steamReviewsUrl()).isEqualTo("https://steamcommunity.com/app/999401/reviews/");
	}

	@Test
	void 커서로_이어_받으면_중복도_누락도_없다() {
		List<String> all = new ArrayList<>();
		String cursor = null;
		int pages = 0;
		do {
			ReviewPageResponse page = service.getReviews(game.getId(), cursor, 2);
			page.reviews().forEach(r -> all.add(r.content()));
			cursor = page.nextCursor();
			pages++;
		} while (cursor != null);

		assertThat(all).containsExactly("ko-a", "ko-d", "ko-c", "ko-b", "ko-e");
		assertThat(pages).isEqualTo(3);
	}

	@Test
	void 마지막_페이지가_꽉_차면_다음_커서는_없다() {
		ReviewPageResponse first = service.getReviews(game.getId(), null, 3);
		ReviewPageResponse last = service.getReviews(game.getId(), first.nextCursor(), 2);

		assertThat(first.nextCursor()).isNotNull();
		assertThat(last.reviews()).hasSize(2);
		assertThat(last.nextCursor()).isNull();
	}

	@Test
	void 첫_페이지를_받은_뒤_새_리뷰가_저장돼도_다음_페이지가_밀리지_않는다() {
		ReviewPageResponse first = service.getReviews(game.getId(), null, 2);
		reviewRepository.saveAndFlush(review("ko-new", "koreana", 50));   // 이미 본 구간에 끼어드는 리뷰

		ReviewPageResponse second = service.getReviews(game.getId(), first.nextCursor(), 2);

		assertThat(first.reviews()).extracting(ReviewResponse::content).containsExactly("ko-a", "ko-d");
		assertThat(second.reviews()).extracting(ReviewResponse::content).containsExactly("ko-c", "ko-b");
	}

	@Test
	void 잘못된_커서면_InvalidCursorException() {
		assertThatThrownBy(() -> service.getReviews(game.getId(), "not-a-cursor", 20))
				.isInstanceOf(InvalidCursorException.class);
	}

	@Test
	void 없는_게임이면_GameNotFoundException() {
		assertThatThrownBy(() -> service.getReviews(-1L, null, 20))
				.isInstanceOf(GameNotFoundException.class);
	}

	@Test
	void 비게임_앱이면_GameNotFoundException() {
		Game dlc = Game.register(999_402L);
		dlc.updateAppType("dlc");
		gameRepository.saveAndFlush(dlc);

		assertThatThrownBy(() -> service.getReviews(dlc.getId(), null, 20))
				.isInstanceOf(GameNotFoundException.class);
	}

	/** 본문에 id 를 넣어 순서를 확인하기 쉽게 한다 */
	private Review review(String id, String language, int votesUp) {
		return Review.of(game, id, language, true, id, 60, votesUp,
				Instant.parse("2026-11-01T00:00:00Z"), null, Instant.parse("2026-11-14T00:00:00Z"));
	}
}
