package io.github.githubpse.reviewanalyzer.collect.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 기동할 때 잘못된 리뷰 수집·보관 설정을 막는다. */
class SteamPropertiesTest {

	static final SteamProperties.Quality QUALITY = new SteamProperties.Quality(
			Map.of("koreana", 15, "english", 30), 30, 0.9, 50);

	@Test
	void 기본_설정은_통과한다() {
		assertThatCode(() -> review(365, 365, QUALITY)).doesNotThrowAnyException();
	}

	@Test
	void 도움이_됨_순_기간이_보관_기간보다_길어도_된다() {
		// 창문 안 리뷰는 지우지 않고 보관 기간은 수집일 기준이라 두 값은 서로 묶이지 않는다
		assertThatCode(() -> review(400, 365, QUALITY)).doesNotThrowAnyException();
	}

	@Test
	void 도움이_됨_순_전체_기간_0은_허용하지_않는다() {
		assertThatThrownBy(() -> review(0, 365, QUALITY))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("helpful-day-range");
	}

	@Test
	void 칸_크기와_하루_상한은_1_이상이어야_한다() {
		assertThatThrownBy(() -> new SteamProperties.Review(List.of("koreana", "english"), 0, 250, 100, 10, 365, 7,
				true, false, 365, QUALITY)).hasMessageContaining("helpful-slot");
		assertThatThrownBy(() -> new SteamProperties.Review(List.of("koreana", "english"), 250, 250, 0, 10, 365, 7,
				true, false, 365, QUALITY)).hasMessageContaining("recent-daily-cap");
	}

	@Test
	void 수집_언어의_최소_길이가_없으면_실패한다() {
		SteamProperties.Quality koreanOnly = new SteamProperties.Quality(Map.of("koreana", 15), 30, 0.9, 50);

		assertThatThrownBy(() -> review(365, 365, koreanOnly))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("min-length.english");
	}

	@Test
	void 최소_플레이_시간이_음수면_실패한다() {
		assertThatCode(() -> new SteamProperties.Quality(Map.of(), 0, 0.9, 50)).doesNotThrowAnyException();
		assertThatThrownBy(() -> new SteamProperties.Quality(Map.of(), -1, 0.9, 50))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("min-playtime-minutes");
	}

	@Test
	void 언어별_페이지_상한은_1_이상이어야_한다() {
		assertThatThrownBy(() -> new SteamProperties.Review(List.of("koreana", "english"), 250, 250, 100, 0, 365, 7, true, false, 365, QUALITY))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("max-pages-per-language");
	}

	@Test
	void 차단_대기는_하나_이상이고_0보다_커야_한다() {
		assertThatCode(() -> new SteamProperties.Block(List.of(Duration.ofSeconds(5)), Duration.ofSeconds(60)))
				.doesNotThrowAnyException();
		assertThatThrownBy(() -> new SteamProperties.Block(List.of(), Duration.ofSeconds(60)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("steam.block.backoff");
		assertThatThrownBy(() -> new SteamProperties.Block(List.of(Duration.ZERO), Duration.ofSeconds(60)))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("steam.block.backoff");
		assertThatThrownBy(() -> new SteamProperties.Block(List.of(Duration.ofSeconds(5)), Duration.ZERO))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("steam.block.retry-after-max");
	}

	private static SteamProperties.Review review(int helpfulDayRange, int retentionDays, SteamProperties.Quality quality) {
		return new SteamProperties.Review(List.of("koreana", "english"), 250, 250, 100, 10, helpfulDayRange, 7, true, false,
				retentionDays, quality);
	}
}
