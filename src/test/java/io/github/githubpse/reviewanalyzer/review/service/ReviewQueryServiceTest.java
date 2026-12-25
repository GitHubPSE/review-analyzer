package io.github.githubpse.reviewanalyzer.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.service.ReviewAspectQueryService;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewListSort;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewPageResponse;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewResponse;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 리뷰 목록: 박스 안 한국어만, 최신순(기본)·도움이 됨 순, 정렬별 v2 커서로 이어 받기.
 * 같은 작성 시각(마이크로초까지)인 리뷰가 페이지 경계에 걸려도 빠지거나 겹치지 않는지 본다.
 */
@RepositoryTest
@Import({ReviewQueryService.class, ReviewAspectQueryService.class, ReviewQueryServiceTest.Config.class})
class ReviewQueryServiceTest {

	@TestConfiguration
	static class Config {
		@Bean
		AnalysisVersions analysisVersions() {
			return AnalysisFixtures.versions(AnalysisFixtures.properties("aspect-v4", null, null));
		}
	}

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
		// 박스 안 한국어 5건(추천 수 동점, 작성 시각 동점 포함) + 박스 밖 한국어 1건 + 박스 안 영어 1건
		List<Review> inBox = Stream.of(
				review("ko-a", "koreana", 100, "2026-11-01T00:00:00.000001Z"),
				review("ko-b", "koreana", 5, "2026-11-03T00:00:00.000003Z"),
				review("ko-c", "koreana", 5, "2026-11-03T00:00:00.000003Z"),
				review("ko-d", "koreana", 5, "2026-11-02T00:00:00Z"),
				review("ko-e", "koreana", 0, "2026-11-05T00:00:00Z"),
				review("en-a", "english", 999, "2026-11-07T00:00:00Z"))
				.map(reviewRepository::save)
				.toList();
		reviewRepository.save(review("ko-out", "koreana", 999, "2026-11-06T00:00:00Z"));
		reviewRepository.updateBox(game.getId(), inBox.stream().map(Review::getId).toArray(Long[]::new));
		em.flush();
		em.clear();
	}

	@Test
	void 최신순은_박스_안_한국어만_작성_시각_최신순으로_주고_같으면_id_큰_순이다() {
		ReviewPageResponse page = service.getReviews(game.getId(), ReviewListSort.RECENT, null, null, null, 20);

		assertThat(page.reviews()).extracting(ReviewResponse::content)
				.containsExactly("ko-e", "ko-c", "ko-b", "ko-d", "ko-a");
		assertThat(page.nextCursor()).isNull();
		assertThat(page.steamReviewsUrl()).isEqualTo("https://steamcommunity.com/app/999401/reviews/");
	}

	@Test
	void 도움이_됨_순은_박스_안_한국어만_추천_많은_순으로_주고_같으면_id_큰_순이다() {
		ReviewPageResponse page = service.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, null, 20);

		assertThat(page.reviews()).extracting(ReviewResponse::content)
				.containsExactly("ko-a", "ko-d", "ko-c", "ko-b", "ko-e");
	}

	@Test
	void 최신순_커서로_이어_받으면_같은_작성_시각이_경계에_걸려도_중복도_누락도_없다() {
		// 2건씩: [ko-e, ko-c] 다음 커서는 ko-c(ko-b 와 작성 시각이 마이크로초까지 같다)
		assertThat(readAll(ReviewListSort.RECENT, 2)).containsExactly("ko-e", "ko-c", "ko-b", "ko-d", "ko-a");
	}

	@Test
	void 도움이_됨_순_커서로_이어_받으면_중복도_누락도_없다() {
		assertThat(readAll(ReviewListSort.HELPFUL, 2)).containsExactly("ko-a", "ko-d", "ko-c", "ko-b", "ko-e");
	}

	@Test
	void 마지막_페이지가_꽉_차면_다음_커서는_없다() {
		ReviewPageResponse first = service.getReviews(game.getId(), ReviewListSort.RECENT, null, null, null, 3);
		ReviewPageResponse last = service.getReviews(game.getId(), ReviewListSort.RECENT, null, null, first.nextCursor(), 2);

		assertThat(first.nextCursor()).isNotNull();
		assertThat(last.reviews()).hasSize(2);
		assertThat(last.nextCursor()).isNull();
	}

	@Test
	void 첫_페이지를_받은_뒤_박스에_새_리뷰가_들어와도_다음_페이지가_밀리지_않는다() {
		ReviewPageResponse first = service.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, null, 2);
		Review added = reviewRepository.saveAndFlush(review("ko-new", "koreana", 50, "2026-11-04T00:00:00Z"));
		List<Long> box = new ArrayList<>(em.createQuery("select r.id from Review r where r.inBox = true", Long.class)
				.getResultList());
		box.add(added.getId());
		reviewRepository.updateBox(game.getId(), box.toArray(Long[]::new));   // 이미 본 구간에 끼어드는 리뷰

		ReviewPageResponse second = service.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, first.nextCursor(), 2);

		assertThat(first.reviews()).extracting(ReviewResponse::content).containsExactly("ko-a", "ko-d");
		assertThat(second.reviews()).extracting(ReviewResponse::content).containsExactly("ko-c", "ko-b");
	}

	@Test
	void 박스가_빈_게임은_빈_목록이다() {
		// 순위 밖으로 밀려난 게임은 박스를 비운다
		reviewRepository.clearBox(List.of(game.getId()));
		em.clear();

		ReviewPageResponse page = service.getReviews(game.getId(), ReviewListSort.RECENT, null, null, null, 20);

		assertThat(page.reviews()).isEmpty();
		assertThat(page.nextCursor()).isNull();
	}

	@Test
	void 정렬이_다른_커서면_InvalidCursorException() {
		String recentCursor = service.getReviews(game.getId(), ReviewListSort.RECENT, null, null, null, 2).nextCursor();

		assertThatThrownBy(() -> service.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, recentCursor, 2))
				.isInstanceOf(InvalidCursorException.class);
	}

	@Test
	void 예전_v1_커서면_InvalidCursorException() {
		String v1 = Base64.getUrlEncoder().withoutPadding().encodeToString("v1:5:42".getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> service.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, v1, 20))
				.isInstanceOf(InvalidCursorException.class);
	}

	@Test
	void 잘못된_커서면_InvalidCursorException() {
		assertThatThrownBy(() -> service.getReviews(game.getId(), ReviewListSort.RECENT, null, null, "not-a-cursor", 20))
				.isInstanceOf(InvalidCursorException.class);
	}

	@Test
	void 없는_게임이면_GameNotFoundException() {
		assertThatThrownBy(() -> service.getReviews(-1L, ReviewListSort.RECENT, null, null, null, 20))
				.isInstanceOf(GameNotFoundException.class);
	}

	@Test
	void 비게임_앱이면_GameNotFoundException() {
		Game dlc = Game.register(999_402L);
		dlc.updateAppType("dlc");
		gameRepository.saveAndFlush(dlc);

		assertThatThrownBy(() -> service.getReviews(dlc.getId(), ReviewListSort.RECENT, null, null, null, 20))
				.isInstanceOf(GameNotFoundException.class);
	}

	private List<String> readAll(ReviewListSort sort, int size) {
		List<String> all = new ArrayList<>();
		String cursor = null;
		do {
			ReviewPageResponse page = service.getReviews(game.getId(), sort, null, null, cursor, size);
			page.reviews().forEach(r -> all.add(r.content()));
			cursor = page.nextCursor();
		} while (cursor != null);
		return all;
	}

	/** 본문에 id 를 넣어 순서를 확인하기 쉽게 한다 */
	private Review review(String id, String language, int votesUp, String writtenAt) {
		return Review.of(game, id, language, true, id, 60, votesUp,
				Instant.parse(writtenAt), null, Instant.parse("2026-11-14T00:00:00Z"));
	}
}
