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
			Map.of("koreana", 15, "english", 30), 0.3, 0);

	@Test
	void 기본_설정은_통과한다() {
		assertThatCode(() -> review(365, 365, QUALITY)).doesNotThrowAnyException();
	}

	@Test
	void 도움이_됨_순_기간이_보관_기간보다_길면_실패한다() {
		assertThatThrownBy(() -> review(400, 365, QUALITY))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("helpful-day-range");
	}

	@Test
	void 도움이_됨_순_전체_기간_0은_허용하지_않는다() {
		assertThatThrownBy(() -> review(0, 365, QUALITY))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("helpful-day-range");
	}

	@Test
	void 수집_언어의_최소_길이가_없으면_실패한다() {
		SteamProperties.Quality koreanOnly = new SteamProperties.Quality(Map.of("koreana", 15), 0.3, 0);

		assertThatThrownBy(() -> review(365, 365, koreanOnly))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("min-length.english");
	}

	@Test
	void 문자_비율이_0에서_1_사이가_아니면_실패한다() {
		assertThatThrownBy(() -> new SteamProperties.Quality(Map.of(), 1.5, 0))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("min-letter-ratio");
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
		return new SteamProperties.Review(List.of("english", "koreana"), 50, helpfulDayRange, 7, retentionDays, quality);
	}
}
