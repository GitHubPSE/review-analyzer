package io.github.githubpse.reviewanalyzer.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameDetailResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameStatus;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameSummaryResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.PriceResponse;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

@RepositoryTest
@Import({GameQueryService.class, GameQueryServiceTest.FixedClock.class})
class GameQueryServiceTest {

	/** 2026-11-15 08:00 KST (UTC 로는 11-14). 가격 기간은 KST 날짜 기준이어야 한다. */
	static final Instant NOW = Instant.parse("2026-11-14T23:00:00Z");

	@TestConfiguration
	static class FixedClock {
		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}

	@Autowired
	GameQueryService service;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	GamePriceHistoryRepository priceHistoryRepository;

	@Autowired
	EntityManager em;

	@Test
	void 유료만_보는_목록은_순위에_든_유료_게임을_상점_순위순으로_보여주고_1부터_다시_매긴다() {
		Game collecting = gameRepository.save(ranked(Game.register(999_301L), 5));
		Game zelda = ranked(readyGame(999_302L, "Zelda", false), 3);
		Game apex = ranked(readyGame(999_303L, "apex", false), 1);
		readyGame(999_304L, "Dropped", false);   // 순위 밖: 목록에서 빠진다
		ranked(readyGame(999_308L, "Free", true), 2);   // 무료: 유료만 보는 목록에서 빠진다
		priceHistoryRepository.save(GamePriceHistory.of(zelda, "KRW", 6480000L, 3240000L, 50, LocalDate.of(2026, 11, 14)));
		priceHistoryRepository.save(GamePriceHistory.of(zelda, "KRW", 6480000L, 6480000L, 0, LocalDate.of(2026, 11, 15)));
		flushAndClear();

		List<GameSummaryResponse> games = service.getGames(false).stream()
				.filter(g -> Set.of(999_301L, 999_302L, 999_303L, 999_304L, 999_308L).contains(g.steamAppId()))
				.toList();

		assertThat(games).extracting(GameSummaryResponse::name).containsExactly("apex", "Zelda", null);
		assertThat(games).extracting(GameSummaryResponse::storeRank).containsExactly(1, 3, 5);
		// 화면 순위는 상점 순위의 빈 번호(2, 4)를 건너뛰지 않고 1위부터 센다
		assertThat(games).extracting(GameSummaryResponse::rank).containsExactly(1, 2, 3);
		assertThat(games.get(2).status()).isEqualTo(GameStatus.COLLECTING);
		assertThat(games.get(2).id()).isEqualTo(collecting.getId());
		assertThat(games.get(1).price().finalPrice()).isEqualTo(64800);
		assertThat(games.get(1).price().collectedDate()).isEqualTo(LocalDate.of(2026, 11, 15));
		assertThat(games.get(0).price()).isNull();
		assertThat(apex.getId()).isEqualTo(games.get(0).id());
	}

	@Test
	void 무료_포함_목록은_상점_순위_100위_안의_유료와_무료를_보여주고_상점_순위를_그대로_쓴다() {
		ranked(readyGame(999_351L, "Paid", false), 4);
		ranked(readyGame(999_352L, "Free", true), 2);
		ranked(readyGame(999_353L, "Paid Beyond", false), 120);   // 유료 TOP 안이지만 상점 순위 100위 밖
		flushAndClear();

		List<GameSummaryResponse> games = service.getGames(true).stream()
				.filter(g -> Set.of(999_351L, 999_352L, 999_353L).contains(g.steamAppId()))
				.toList();

		assertThat(games).extracting(GameSummaryResponse::name).containsExactly("Free", "Paid");
		assertThat(games).extracting(GameSummaryResponse::rank).containsExactly(2, 4);
		assertThat(games).extracting(GameSummaryResponse::storeRank).containsExactly(2, 4);
		assertThat(service.getGames(false)).extracting(GameSummaryResponse::steamAppId)
				.contains(999_351L, 999_353L).doesNotContain(999_352L);
	}

	@Test
	void 상세는_상점_순위를_준다() {
		Game game = ranked(readyGame(999_307L, "Second", false), 9);
		flushAndClear();

		assertThat(service.getGame(game.getId()).storeRank()).isEqualTo(9);
	}

	@Test
	void 순위_밖으로_밀려난_게임도_상세는_볼_수_있고_순위는_null이다() {
		Game dropped = readyGame(999_305L, "Hollow Knight", false);
		flushAndClear();

		GameDetailResponse detail = service.getGame(dropped.getId());

		assertThat(detail.name()).isEqualTo("Hollow Knight");
		assertThat(detail.storeRank()).isNull();
	}

	@Test
	void 상세는_최근_90일_가격_추이와_최근_가격을_KST_날짜_기준으로_준다() {
		Game game = readyGame(999_311L, "ELDEN RING", false);
		// KST 오늘 2026-11-15 → 90일 범위 시작은 2026-08-18
		priceHistoryRepository.save(GamePriceHistory.of(game, "KRW", 6480000L, 6480000L, 0, LocalDate.of(2026, 8, 17)));
		priceHistoryRepository.save(GamePriceHistory.of(game, "KRW", 6480000L, 6480000L, 0, LocalDate.of(2026, 8, 18)));
		priceHistoryRepository.save(GamePriceHistory.of(game, "KRW", 6480000L, 4536000L, 30, LocalDate.of(2026, 11, 15)));
		flushAndClear();

		GameDetailResponse detail = service.getGame(game.getId());

		assertThat(detail.priceHistory()).extracting(PriceResponse::collectedDate)
				.containsExactly(LocalDate.of(2026, 8, 18), LocalDate.of(2026, 11, 15));
		assertThat(detail.price().finalPrice()).isEqualTo(45360);
		assertThat(detail.status()).isEqualTo(GameStatus.READY);
		assertThat(detail.reviewScoreLabel()).isEqualTo("매우 긍정적");
		assertThat(detail.storeUrl()).isEqualTo("https://store.steampowered.com/app/999311/");
	}

	@Test
	void 최근_가격은_90일이_지난_값이라도_마지막_수집값을_준다() {
		Game game = readyGame(999_312L, "Old", false);
		priceHistoryRepository.save(GamePriceHistory.of(game, "KRW", 1000000L, 1000000L, 0, LocalDate.of(2026, 1, 1)));
		flushAndClear();

		GameDetailResponse detail = service.getGame(game.getId());

		assertThat(detail.priceHistory()).isEmpty();
		assertThat(detail.price().finalPrice()).isEqualTo(10000);
	}

	@Test
	void 무료_게임은_예전_가격_이력이_있어도_가격을_보여주지_않는다() {
		Game game = ranked(readyGame(999_321L, "Free Now", true), 1);
		priceHistoryRepository.save(GamePriceHistory.of(game, "KRW", 1000000L, 1000000L, 0, LocalDate.of(2026, 11, 15)));
		flushAndClear();

		GameDetailResponse detail = service.getGame(game.getId());
		GameSummaryResponse summary = service.getGames(true).stream()
				.filter(g -> g.id().equals(game.getId())).findFirst().orElseThrow();

		assertThat(detail.price()).isNull();
		assertThat(detail.priceHistory()).isEmpty();
		assertThat(summary.price()).isNull();
	}

	@Test
	void 수집_중인_게임도_상세를_반환한다() {
		Game game = gameRepository.saveAndFlush(Game.register(999_331L));
		em.clear();

		GameDetailResponse detail = service.getGame(game.getId());

		assertThat(detail.status()).isEqualTo(GameStatus.COLLECTING);
		assertThat(detail.name()).isNull();
		assertThat(detail.price()).isNull();
		assertThat(detail.reviewScoreLabel()).isNull();
	}

	@Test
	void 비게임_앱은_목록에서_빠지고_상세는_404() {
		Game dlc = Game.register(999_341L);
		dlc.updateAppType("dlc");
		gameRepository.save(dlc);
		flushAndClear();

		assertThat(service.getGames(true)).extracting(GameSummaryResponse::steamAppId).doesNotContain(999_341L);
		assertThat(service.getGames(false)).extracting(GameSummaryResponse::steamAppId).doesNotContain(999_341L);
		assertThatThrownBy(() -> service.getGame(dlc.getId())).isInstanceOf(GameNotFoundException.class);
	}

	@Test
	void 없는_게임이면_GameNotFoundException() {
		assertThatThrownBy(() -> service.getGame(-1L)).isInstanceOf(GameNotFoundException.class);
	}

	private Game readyGame(long steamAppId, String name, boolean free) {
		Game game = Game.register(steamAppId);
		game.updateDetails(name, "설명", "https://img", true, false, null, null, false, free);
		game.updateReviewSummary(8, 900, 100, 1000);
		game.markSynced(Instant.parse("2026-11-14T16:00:00Z"));
		return gameRepository.save(game);
	}

	private Game ranked(Game game, int rank) {
		game.rankInStore(rank, NOW);
		return gameRepository.save(game);
	}

	private void flushAndClear() {
		em.flush();
		em.clear();
	}
}
