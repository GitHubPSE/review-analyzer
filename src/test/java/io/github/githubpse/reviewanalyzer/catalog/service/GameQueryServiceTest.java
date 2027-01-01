package io.github.githubpse.reviewanalyzer.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameDetailResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameFeature;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameStatus;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameSummaryResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.PriceResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.ScreenshotResponse;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.entity.Screenshot;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameTagRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@RepositoryTest
@Import({GameQueryService.class, GameTagRepository.class, GameQueryServiceTest.FixedClock.class})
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

	/** 항목 분석은 다른 패키지가 구현한다. 기본은 분석 없음(빈 결과) */
	@MockitoBean
	GameAspectReader gameAspectReader;

	@Autowired
	GameQueryService service;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	GamePriceHistoryRepository priceHistoryRepository;

	@Autowired
	EntityManager em;

	@Autowired
	GameTagRepository gameTagRepository;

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
	void 목록은_출시일_추천_수_장르_메타크리틱_점수를_함께_준다() {
		Game elden = ranked(readyGame(999_371L, "Elden", false), 1);
		elden.updateDetails("Elden", "설명", "https://img", true, false, "2022년 2월 25일", LocalDate.of(2022, 2, 25), false, false);
		elden.updateCredits(List.of("FromSoftware, Inc."), List.of("Bandai Namco"), 94);
		Game plain = ranked(readyGame(999_372L, "Plain", false), 2);
		gameRepository.save(elden);
		gameTagRepository.replaceGenres(elden.getId(), new LinkedHashMap<>(Map.of(3, "RPG", 1, "액션")));
		flushAndClear();

		List<GameSummaryResponse> games = service.getGames(true).stream()
				.filter(g -> Set.of(999_371L, 999_372L).contains(g.steamAppId()))
				.toList();

		GameSummaryResponse first = games.get(0);
		assertThat(first.releaseDate()).isEqualTo(LocalDate.of(2022, 2, 25));
		assertThat(first.totalPositive()).isEqualTo(900);
		assertThat(first.totalNegative()).isEqualTo(100);
		// Steam 장르 번호 순(1 액션, 3 RPG)
		assertThat(first.genres()).containsExactly("액션", "RPG");
		assertThat(first.metacriticScore()).isEqualTo(94);
		assertThat(games.get(1).id()).isEqualTo(plain.getId());
		assertThat(games.get(1).genres()).isEmpty();
		assertThat(games.get(1).metacriticScore()).isNull();
	}

	@Test
	void 상세는_장르_개발사_배급사_메타크리틱_플레이_방식을_준다() {
		Game elden = ranked(credited(999_381L), 1);
		flushAndClear();

		GameDetailResponse detail = service.getGame(elden.getId());

		assertThat(detail.genres()).containsExactly("액션", "RPG");   // Steam 장르 번호 순, 목록과 같다
		assertThat(detail.developers()).containsExactly("FromSoftware, Inc.");
		assertThat(detail.publishers()).containsExactly("FromSoftware, Inc.", "Bandai Namco");
		assertThat(detail.metacriticScore()).isEqualTo(94);
		assertThat(detail.features()).containsExactly(GameFeature.SINGLE_PLAYER, GameFeature.CO_OP);
	}

	@Test
	void 장르_개발사_카테고리가_없는_게임은_빈_배열이고_메타크리틱은_null이다() {
		Game plain = ranked(readyGame(999_382L, "Plain", false), 1);
		Game free = ranked(readyGame(999_383L, "Plain Free", true), 2);
		flushAndClear();

		for (Game game : List.of(plain, free)) {
			GameDetailResponse detail = service.getGame(game.getId());
			assertThat(detail.genres()).isEmpty();
			assertThat(detail.developers()).isEmpty();
			assertThat(detail.publishers()).isEmpty();
			assertThat(detail.features()).isEmpty();
			assertThat(detail.metacriticScore()).isNull();
		}
	}

	@Test
	void 순위_밖_게임도_장르_개발사_배급사_플레이_방식은_주고_메타크리틱은_숨긴다() {
		Game dropped = credited(999_384L);
		flushAndClear();

		GameDetailResponse detail = service.getGame(dropped.getId());

		assertThat(detail.ranked()).isFalse();
		assertThat(detail.genres()).containsExactly("액션", "RPG");
		assertThat(detail.developers()).containsExactly("FromSoftware, Inc.");
		assertThat(detail.publishers()).containsExactly("FromSoftware, Inc.", "Bandai Namco");
		assertThat(detail.features()).containsExactly(GameFeature.SINGLE_PLAYER, GameFeature.CO_OP);
		assertThat(detail.metacriticScore()).isNull();
	}

	@Test
	void 상세는_스크린샷을_저장된_순서대로_준다() {
		Game game = ranked(withScreenshots(999_391L), 1);
		flushAndClear();

		assertThat(service.getGame(game.getId()).screenshots()).containsExactly(
				new ScreenshotResponse("https://t/2", "https://f/2"), new ScreenshotResponse("https://t/1", "https://f/1"));
	}

	@Test
	void 스크린샷을_아직_수집하지_않았거나_없으면_빈_배열이다() {
		Game notYet = ranked(readyGame(999_392L, "Not Yet", false), 1);
		Game none = ranked(readyGame(999_393L, "None", false), 2);
		none.updateScreenshots(List.of());
		flushAndClear();

		assertThat(gameRepository.findById(notYet.getId()).orElseThrow().getScreenshots()).isNull();
		assertThat(gameRepository.findById(none.getId()).orElseThrow().getScreenshots()).isEmpty();
		assertThat(service.getGame(notYet.getId()).screenshots()).isEmpty();
		assertThat(service.getGame(none.getId()).screenshots()).isEmpty();
	}

	@Test
	void 순위_밖_게임은_저장된_스크린샷이_있어도_빈_배열이다() {
		Game dropped = withScreenshots(999_394L);
		flushAndClear();

		GameDetailResponse detail = service.getGame(dropped.getId());

		assertThat(detail.ranked()).isFalse();
		assertThat(detail.screenshots()).isEmpty();
	}

	@Test
	void 상세는_상점_순위와_순위_시각을_준다() {
		Game game = ranked(readyGame(999_307L, "Second", false), 9);
		flushAndClear();

		GameDetailResponse detail = service.getGame(game.getId());

		assertThat(detail.ranked()).isTrue();
		assertThat(detail.storeRank()).isEqualTo(9);
		assertThat(detail.storeRankedAt()).isEqualTo(NOW);
	}

	@Test
	void 유료_순위는_순위에_든_유료_게임_중_내_순위_이하인_수이고_목록_유료_순위와_같다() {
		gameRepository.findRanked().forEach(Game::dropFromStoreRanking);   // 다른 테스트가 남긴 순위와 섞이지 않게
		ranked(readyGame(999_361L, "Free First", true), 1);
		Game paid = ranked(readyGame(999_362L, "Paid", false), 2);
		ranked(gameRepository.save(Game.register(999_363L)), 3);   // 수집 전(무료 여부 모름) = 유료로 센다
		Game middle = ranked(readyGame(999_364L, "Middle", false), 4);
		Game free = ranked(readyGame(999_365L, "Free Later", true), 5);
		readyGame(999_366L, "Dropped", false);   // 순위 밖: 세지 않는다
		flushAndClear();

		assertThat(service.getGame(paid.getId()).paidRank()).isEqualTo(1);
		assertThat(service.getGame(middle.getId()).paidRank()).isEqualTo(3);
		assertThat(service.getGame(free.getId()).paidRank()).isNull();
		assertThat(service.getGame(free.getId()).storeRank()).isEqualTo(5);
		// 목록(유료만)의 화면 순위와 같은 번호다
		GameSummaryResponse listed = service.getGames(false).stream()
				.filter(g -> g.id().equals(middle.getId())).findFirst().orElseThrow();
		assertThat(listed.rank()).isEqualTo(3);
	}

	@Test
	void 순위_밖_게임_상세는_바뀌지_않는_정보만_주고_순위_가격_평가는_숨긴다() {
		Game dropped = ranked(readyGame(999_305L, "Hollow Knight", false), 3);
		priceHistoryRepository.save(GamePriceHistory.of(dropped, "KRW", 1650000L, 1650000L, 0, LocalDate.of(2026, 11, 15)));
		dropped.dropFromStoreRanking();
		gameRepository.save(dropped);
		flushAndClear();

		GameDetailResponse detail = service.getGame(dropped.getId());

		assertThat(detail.ranked()).isFalse();
		assertThat(detail.name()).isEqualTo("Hollow Knight");
		assertThat(detail.shortDescription()).isEqualTo("설명");
		assertThat(detail.headerImageUrl()).isEqualTo("https://img");
		assertThat(detail.free()).isFalse();
		assertThat(detail.koreanTextSupported()).isTrue();
		assertThat(detail.storeUrl()).isEqualTo("https://store.steampowered.com/app/999305/");
		assertThat(detail.storeRank()).isNull();
		assertThat(detail.paidRank()).isNull();
		assertThat(detail.price()).isNull();
		assertThat(detail.priceHistory()).isEmpty();
		assertThat(detail.reviewScore()).isNull();
		assertThat(detail.reviewScoreLabel()).isNull();
		assertThat(detail.totalPositive()).isNull();
		assertThat(detail.totalNegative()).isNull();
		assertThat(detail.totalReviews()).isNull();
		// 마지막으로 순위에 든 시각은 남긴다
		assertThat(detail.storeRankedAt()).isEqualTo(NOW);
	}

	@Test
	void 상세는_최근_90일_가격_추이와_최근_가격을_KST_날짜_기준으로_준다() {
		Game game = ranked(readyGame(999_311L, "ELDEN RING", false), 1);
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
		Game game = ranked(readyGame(999_312L, "Old", false), 1);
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

	/** 장르·개발사·배급사·메타크리틱·카테고리가 모두 있는 게임(순위 밖) */
	private Game credited(long steamAppId) {
		Game game = readyGame(steamAppId, "Elden", false);
		game.updateCredits(List.of("FromSoftware, Inc."), List.of("FromSoftware, Inc.", "Bandai Namco"), 94);
		gameRepository.saveAndFlush(game);
		gameTagRepository.replaceGenres(game.getId(), Map.of(3, "RPG", 1, "액션"));
		gameTagRepository.replaceCategories(game.getId(), Map.of(38, "온라인 협동", 2, "싱글 플레이어", 24, "공유 및 분할 화면"));
		return game;
	}

	private Game withScreenshots(long steamAppId) {
		Game game = readyGame(steamAppId, "Shots", false);
		game.updateScreenshots(List.of(new Screenshot("https://t/2", "https://f/2"), new Screenshot("https://t/1", "https://f/1")));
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
