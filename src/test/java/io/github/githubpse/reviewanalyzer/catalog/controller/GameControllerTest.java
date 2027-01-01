package io.github.githubpse.reviewanalyzer.catalog.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary.AspectScore;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameDetailResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameFeature;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameStatus;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameSummaryResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.PriceResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.ScreenshotResponse;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.service.GameQueryService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(GameController.class)
class GameControllerTest {

	@Autowired
	MockMvcTester mvc;

	@MockitoBean
	GameQueryService gameQueryService;

	PriceResponse price = new PriceResponse("KRW", 64800, 45360, 30, LocalDate.of(2026, 11, 15));

	@Test
	void 게임_목록을_공통_응답_형식으로_반환한다() {
		given(gameQueryService.getGames(true)).willReturn(List.of(
				new GameSummaryResponse(1L, 1245620L, GameStatus.READY, "ELDEN RING", "https://img", false,
						true, false, 8, "매우 긍정적", 1000, LocalDate.of(2022, 2, 25), 900, 100, List.of("액션", "RPG"), 94,
						62, 62, Instant.parse("2026-11-27T16:00:00Z"), price,
						new GameAspectSummary(List.of("story"), List.of(), Map.of(
								"story", new AspectScore(91.5, "VERY_POSITIVE", "NORMAL"),
								"sound", new AspectScore(100.0, null, "INSUFFICIENT")))),
				new GameSummaryResponse(2L, 999L, GameStatus.COLLECTING, null, null, null,
						null, null, null, null, null, null, null, null, List.of(), null, null, null, null, null, null)));

		assertThat(mvc.get().uri("/api/games"))
				.hasStatusOk()
				.bodyJson()
				.satisfies(json -> {
					json.assertThat().extractingPath("$.success").isEqualTo(true);
					json.assertThat().extractingPath("$.data[0].status").isEqualTo("READY");
					json.assertThat().extractingPath("$.data[0].reviewScoreLabel").isEqualTo("매우 긍정적");
					json.assertThat().extractingPath("$.data[0].price.finalPrice").isEqualTo(45360);
					json.assertThat().extractingPath("$.data[0].rank").isEqualTo(62);
					json.assertThat().extractingPath("$.data[0].releaseDate").isEqualTo("2022-02-25");
					json.assertThat().extractingPath("$.data[0].totalPositive").isEqualTo(900);
					json.assertThat().extractingPath("$.data[0].totalNegative").isEqualTo(100);
					json.assertThat().extractingPath("$.data[0].genres").isEqualTo(List.of("액션", "RPG"));
					json.assertThat().extractingPath("$.data[0].metacriticScore").isEqualTo(94);
					json.assertThat().extractingPath("$.data[1].genres").isEqualTo(List.of());
					json.assertThat().extractingPath("$.data[1].metacriticScore").isNull();
					json.assertThat().extractingPath("$.data[0].storeRank").isEqualTo(62);
					json.assertThat().extractingPath("$.data[0].storeRankedAt").isEqualTo("2026-11-27T16:00:00Z");
					json.assertThat().extractingPath("$.data[1].status").isEqualTo("COLLECTING");
					json.assertThat().extractingPath("$.data[1].name").isNull();
					json.assertThat().extractingPath("$.data[0].aspectSummary.strengths").isEqualTo(List.of("story"));
					json.assertThat().extractingPath("$.data[0].aspectSummary.weaknesses").isEqualTo(List.of());
					json.assertThat().extractingPath("$.data[0].aspectSummary.aspects.story.positiveRate").isEqualTo(91.5);
					json.assertThat().extractingPath("$.data[0].aspectSummary.aspects.story.label").isEqualTo("VERY_POSITIVE");
					json.assertThat().extractingPath("$.data[0].aspectSummary.aspects.story.confidence").isEqualTo("NORMAL");
					json.assertThat().extractingPath("$.data[0].aspectSummary.aspects.sound.label").isNull();
					json.assertThat().extractingPath("$.data[1].aspectSummary").isNull();
				});
	}

	@Test
	void 무료_포함은_기본값이_true이고_false로_끌_수_있다() {
		given(gameQueryService.getGames(false)).willReturn(List.of());

		assertThat(mvc.get().uri("/api/games?includeFree=false")).hasStatusOk();
		assertThat(mvc.get().uri("/api/games")).hasStatusOk();

		verify(gameQueryService).getGames(false);
		verify(gameQueryService).getGames(true);
	}

	@Test
	void 게임_상세를_반환한다() {
		given(gameQueryService.getGame(1L)).willReturn(new GameDetailResponse(1L, 1245620L, GameStatus.READY,
				"ELDEN RING", "설명", "https://img",
				List.of(new ScreenshotResponse("https://t/1", "https://f/1"), new ScreenshotResponse("https://t/2", "https://f/2")),
				"2022년 2월 25일", LocalDate.of(2022, 2, 25), false, false,
				true, false, List.of("액션", "RPG"), List.of("FromSoftware, Inc."), List.of(),
				List.of(GameFeature.SINGLE_PLAYER, GameFeature.CO_OP),
				8, "매우 긍정적", 900, 100, 1000, 94,
				Instant.parse("2026-11-15T00:00:00Z"), true, 62, 40,
				Instant.parse("2026-11-14T16:00:03Z"), "https://store.steampowered.com/app/1245620/", price,
				List.of(price)));

		assertThat(mvc.get().uri("/api/games/1"))
				.hasStatusOk()
				.bodyJson()
				.satisfies(json -> {
					json.assertThat().extractingPath("$.data.name").isEqualTo("ELDEN RING");
					json.assertThat().extractingPath("$.data.releaseDate").isEqualTo("2022-02-25");
					json.assertThat().extractingPath("$.data.screenshots").isEqualTo(List.of(
							Map.of("thumbnailUrl", "https://t/1", "fullUrl", "https://f/1"),
							Map.of("thumbnailUrl", "https://t/2", "fullUrl", "https://f/2")));
					json.assertThat().extractingPath("$.data.storeRank").isEqualTo(62);
					json.assertThat().extractingPath("$.data.ranked").isEqualTo(true);
					json.assertThat().extractingPath("$.data.genres").isEqualTo(List.of("액션", "RPG"));
					json.assertThat().extractingPath("$.data.metacriticScore").isEqualTo(94);
					json.assertThat().extractingPath("$.data.developers").isEqualTo(List.of("FromSoftware, Inc."));
					json.assertThat().extractingPath("$.data.publishers").isEqualTo(List.of());
					json.assertThat().extractingPath("$.data.features").isEqualTo(List.of("SINGLE_PLAYER", "CO_OP"));
					json.assertThat().extractingPath("$.data.paidRank").isEqualTo(40);
					json.assertThat().extractingPath("$.data.storeRankedAt").isEqualTo("2026-11-14T16:00:03Z");
					json.assertThat().extractingPath("$.data.priceHistory[0].collectedDate").isEqualTo("2026-11-15");
				});
	}

	@Test
	void 없는_게임이면_404_GAME_NOT_FOUND() {
		given(gameQueryService.getGame(99L)).willThrow(new GameNotFoundException(99L));

		assertThat(mvc.get().uri("/api/games/99"))
				.hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("GAME_NOT_FOUND");
	}

	@Test
	void id가_숫자가_아니면_400() {
		assertThat(mvc.get().uri("/api/games/abc"))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("INVALID_REQUEST");
	}

	@Test
	void 없는_경로면_500이_아니라_404() {
		assertThat(mvc.get().uri("/api/nothing-here"))
				.hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("NOT_FOUND");
	}

	@Test
	void 지원하지_않는_메서드면_405() {
		assertThat(mvc.post().uri("/api/games"))
				.hasStatus(HttpStatus.METHOD_NOT_ALLOWED)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("METHOD_NOT_ALLOWED");
	}

	@Test
	void 예상하지_못한_예외는_500으로_내부_메시지를_숨긴다() {
		given(gameQueryService.getGames(true)).willThrow(new IllegalStateException("db password=secret"));

		assertThat(mvc.get().uri("/api/games"))
				.hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
				.bodyJson()
				.extractingPath("$.message").isEqualTo("서버 오류가 발생했습니다.");
	}
}
