package io.github.githubpse.reviewanalyzer.collect.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** 플레이 시간 검사 생략 판정: 90% 경계, 표본 50건 경계, 그날 받은 수가 적을 때 저장된 리뷰로 보는지 확인한다. */
class PlaytimeCheckTest {

	static final long GAME = 7L;

	ReviewRepository reviewRepository = mock(ReviewRepository.class);
	GameCollectService service = service();

	@Test
	void 받은_리뷰_중_플레이_시간이_없는_비율이_90퍼센트_이상이면_생략한다() {
		assertThat(service.playtimeCheck(GAME, stats(50, 45))).isEqualTo(
				new GameCollectService.PlaytimeCheck(true, "45/50(받은리뷰)"));
		assertThat(service.playtimeCheck(GAME, stats(50, 44)).skip()).isFalse();
	}

	@Test
	void 그날_받은_수가_50건_미만이면_저장된_리뷰_비율로_본다() {
		given(reviewRepository.countByGameId(GAME)).willReturn(500L);
		given(reviewRepository.countByGameIdAndPlaytimeAtReviewIsNull(GAME)).willReturn(480L);

		assertThat(service.playtimeCheck(GAME, stats(49, 49))).isEqualTo(
				new GameCollectService.PlaytimeCheck(true, "480/500(저장리뷰)"));
	}

	@Test
	void 저장된_리뷰도_50건_미만이면_생략하지_않는다() {
		given(reviewRepository.countByGameId(GAME)).willReturn(49L);
		given(reviewRepository.countByGameIdAndPlaytimeAtReviewIsNull(GAME)).willReturn(49L);

		assertThat(service.playtimeCheck(GAME, stats(10, 10))).isEqualTo(
				new GameCollectService.PlaytimeCheck(false, "표본부족"));
	}

	@Test
	void 플레이_시간이_있는_보통_게임은_저장된_리뷰로도_생략하지_않는다() {
		given(reviewRepository.countByGameId(GAME)).willReturn(500L);
		given(reviewRepository.countByGameIdAndPlaytimeAtReviewIsNull(GAME)).willReturn(0L);

		assertThat(service.playtimeCheck(GAME, stats(3, 3)).skip()).isFalse();
	}

	private static ReviewQualityStats stats(int received, int noPlaytime) {
		ReviewQualityStats stats = new ReviewQualityStats();
		for (int i = 0; i < received; i++) {
			stats.count(i < noPlaytime ? Optional.of(ReviewRejectReason.NO_PLAYTIME) : Optional.empty());
		}
		return stats;
	}

	private GameCollectService service() {
		SteamProperties.Quality quality = new SteamProperties.Quality(Map.of("koreana", 15, "english", 30), 30, 0.9, 50);
		SteamProperties.Review review = new SteamProperties.Review(List.of("koreana", "english"), 250, 250, 100, 10,
				365, 7, true, false, 365, quality);
		SteamProperties properties = new SteamProperties("https://store", "https://api", Duration.ofSeconds(5),
				Duration.ofSeconds(10), Duration.ZERO, Duration.ofSeconds(5),
				new SteamProperties.Block(List.of(Duration.ofSeconds(5)), Duration.ofSeconds(60)),
				new SteamProperties.Collect(true, "-", false, 50, 100, 300, 50, Set.of(), Set.of(), review));
		return new GameCollectService(null, null, null, null, null, reviewRepository, properties, Clock.systemUTC());
	}
}
