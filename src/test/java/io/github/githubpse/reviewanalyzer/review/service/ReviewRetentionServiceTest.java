package io.github.githubpse.reviewanalyzer.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReviewRetentionServiceTest {

	static final Instant NOW = Instant.parse("2026-11-14T16:00:00Z");

	ReviewRepository reviewRepository = mock(ReviewRepository.class);

	@Test
	void 보관_기간보다_오래된_리뷰를_지운다() {
		given(reviewRepository.deleteWrittenBefore(any())).willReturn(7);
		ReviewRetentionService service = service(365);

		int deleted = service.deleteExpired();

		assertThat(deleted).isEqualTo(7);
		then(reviewRepository).should().deleteWrittenBefore(NOW.minus(Duration.ofDays(365)));
	}

	@Test
	void 보관_기간은_설정값을_따른다() {
		service(30).deleteExpired();

		then(reviewRepository).should().deleteWrittenBefore(Instant.parse("2026-10-15T16:00:00Z"));
	}

	private ReviewRetentionService service(int retentionDays) {
		SteamProperties.Review review = new SteamProperties.Review(List.of("koreana"), 50, 10, retentionDays, 7,
				retentionDays, new SteamProperties.Quality(Map.of("koreana", 15), 30));
		SteamProperties properties = new SteamProperties("https://store", "https://api", Duration.ofSeconds(5),
				Duration.ofSeconds(10), Duration.ZERO,
				new SteamProperties.Block(List.of(Duration.ofSeconds(5)), Duration.ofSeconds(60)), new SteamProperties.Collect(true, "-", false, 50, 100, 300, 50, Set.of(), Set.of(), review));
		return new ReviewRetentionService(reviewRepository, properties, Clock.fixed(NOW, ZoneOffset.UTC));
	}
}
