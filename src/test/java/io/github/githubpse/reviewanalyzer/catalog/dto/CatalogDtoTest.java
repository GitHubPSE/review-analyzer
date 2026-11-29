package io.github.githubpse.reviewanalyzer.catalog.dto;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CatalogDtoTest {

	@Test
	void 가격은_Steam_원본_단위를_원_단위로_바꾼다() {
		Game game = Game.register(1L);
		GamePriceHistory history = GamePriceHistory.of(game, "KRW", 6480000L, 4536000L, 30, LocalDate.of(2026, 11, 15));

		PriceResponse price = PriceResponse.from(history);

		assertThat(price.initialPrice()).isEqualTo(64800);
		assertThat(price.finalPrice()).isEqualTo(45360);
		assertThat(price.discountPercent()).isEqualTo(30);
		assertThat(price.currency()).isEqualTo("KRW");
	}

	@Test
	void 평가_점수를_Steam_한국어_문구로_바꾼다() {
		assertThat(ReviewScoreLabel.labelOf(9)).isEqualTo("압도적으로 긍정적");
		assertThat(ReviewScoreLabel.labelOf(8)).isEqualTo("매우 긍정적");
		assertThat(ReviewScoreLabel.labelOf(5)).isEqualTo("복합적");
		assertThat(ReviewScoreLabel.labelOf(1)).isEqualTo("압도적으로 부정적");
		assertThat(ReviewScoreLabel.labelOf(0)).isEqualTo("사용자 평가 없음");
		assertThat(ReviewScoreLabel.labelOf(null)).isNull();
		assertThat(ReviewScoreLabel.labelOf(42)).isNull();
	}

	@Test
	void 수집이_한_번도_모두_성공하지_않았으면_COLLECTING() {
		Game game = Game.register(1L);
		assertThat(GameStatus.of(game)).isEqualTo(GameStatus.COLLECTING);

		game.markSynced(Instant.parse("2026-11-15T00:00:00Z"));
		assertThat(GameStatus.of(game)).isEqualTo(GameStatus.READY);
	}
}
