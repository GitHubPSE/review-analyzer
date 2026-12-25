package io.github.githubpse.reviewanalyzer.review.dto;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReviewResponseTest {

	@Test
	void 긴_리뷰도_원문_전체를_그대로_내보낸다() {
		String content = "[b]추천[/b] " + "가".repeat(5000);

		ReviewResponse response = ReviewResponse.from(review(content, 125), Map.of());

		assertThat(response.content()).isEqualTo(content);
		assertThat(response.playtimeHours()).isEqualTo(2);
	}

	@Test
	void 플레이_시간이_없으면_null() {
		assertThat(ReviewResponse.from(review("재밌어요", null), Map.of()).playtimeHours()).isNull();
	}

	private Review review(String content, Integer playtimeMinutes) {
		return Review.of(Game.register(1L), "r-1", "koreana", true, content, playtimeMinutes, 3,
				Instant.parse("2026-11-14T00:00:00Z"), null, Instant.parse("2026-11-15T00:00:00Z"));
	}
}
