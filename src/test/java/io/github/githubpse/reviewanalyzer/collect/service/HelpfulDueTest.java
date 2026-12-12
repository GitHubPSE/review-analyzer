package io.github.githubpse.reviewanalyzer.collect.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 도움이 됨 순 차례: 주기(7일)와 게임 id % 7 요일 나누기, 첫날·0건·처음은 바로 받는지 확인한다. */
class HelpfulDueTest {

	/** 2026-11-16 은 월요일(요일 값 1) */
	static final LocalDate MONDAY = LocalDate.of(2026, 11, 16);

	@Test
	void 요일_나누기를_켜면_주기가_지나고_정해진_요일일_때만_받는다() {
		Game game = game(8L, MONDAY.minusDays(7));   // 8 % 7 = 1 = 월요일

		assertThat(GameCollectService.isHelpfulDue(game, MONDAY, false, config(true, false))).isTrue();
		assertThat(GameCollectService.isHelpfulDue(game, MONDAY.plusDays(1), false, config(true, false))).isFalse();
	}

	@Test
	void 엿새째에는_요일이_맞아도_받지_않는다() {
		Game game = game(8L, MONDAY.minusDays(6));

		assertThat(GameCollectService.isHelpfulDue(game, MONDAY, false, config(true, false))).isFalse();
	}

	@Test
	void 요일_나누기를_끄면_주기만_본다() {
		Game game = game(9L, MONDAY.minusDays(7));

		assertThat(GameCollectService.isHelpfulDue(game, MONDAY, false, config(false, false))).isTrue();
	}

	@Test
	void 첫날_처음_지난번_0건이면_요일과_주기에_상관없이_받는다() {
		Game synced = game(9L, MONDAY.minusDays(1));
		assertThat(GameCollectService.isHelpfulDue(synced, MONDAY, true, config(true, false))).isTrue();

		assertThat(GameCollectService.isHelpfulDue(game(9L, null), MONDAY, false, config(true, false))).isTrue();

		synced.markHelpfulReviewsEmpty(Instant.parse("2026-11-15T15:00:00Z"));
		assertThat(GameCollectService.isHelpfulDue(synced, MONDAY, false, config(true, false))).isTrue();
	}

	private static Game game(long id, LocalDate syncedDate) {
		Game game = Game.register(1000L + id);
		ReflectionTestUtils.setField(game, "id", id);
		if (syncedDate != null) {
			// KST 자정 + 1시간
			game.markHelpfulReviewsSynced(syncedDate.atStartOfDay(java.time.ZoneId.of("Asia/Seoul")).plusHours(1).toInstant());
		}
		return game;
	}

	private static SteamProperties.Review config(boolean weekdaySplit, boolean fillAllToday) {
		return new SteamProperties.Review(List.of("koreana", "english"), 250, 250, 100, 10, 365, 7, weekdaySplit,
				fillAllToday, 365, new SteamProperties.Quality(Map.of("koreana", 15, "english", 30), 30, 0.9, 50));
	}
}
