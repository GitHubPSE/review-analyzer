package io.github.githubpse.reviewanalyzer.analysis.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectStatResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectSummaryResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.dto.ScaleAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.service.AspectSummaryQueryService;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(AspectSummaryController.class)
class AspectSummaryControllerTest {

	@Autowired
	MockMvcTester mvc;

	@MockitoBean
	AspectSummaryQueryService service;

	@Test
	void 평가형과_난이도_분량은_응답_모양이_다르다() {
		Map<String, AspectStatResponse> aspects = new LinkedHashMap<>();
		aspects.put("gameplay", RatingAspectStat.of(Map.of("positive", 34, "negative", 8, "mixed", 10), 31, 98));
		aspects.put("difficulty", ScaleAspectStat.of(List.of("easy", "normal", "hard"),
				Map.of("easy", 6, "normal", 3, "hard", 30), 98));
		given(service.getSummary(1L)).willReturn(
				new AspectSummaryResponse(1L, 98, 60, 38, Instant.parse("2026-11-30T17:20:00Z"),
						List.of("story"), List.of("performance", "service"), aspects));

		assertThat(mvc.get().uri("/api/games/1/aspects"))
				.hasStatusOk()
				.bodyJson()
				.satisfies(json -> {
					json.assertThat().extractingPath("$.success").isEqualTo(true);
					json.assertThat().extractingPath("$.data.gameId").isEqualTo(1);
					json.assertThat().extractingPath("$.data.analyzedReviewCount").isEqualTo(98);
					json.assertThat().extractingPath("$.data.analyzedKoreanCount").isEqualTo(60);
					json.assertThat().extractingPath("$.data.analyzedEnglishCount").isEqualTo(38);
					json.assertThat().extractingPath("$.data.strengths").isEqualTo(List.of("story"));
					json.assertThat().extractingPath("$.data.weaknesses").isEqualTo(List.of("performance", "service"));
					json.assertThat().extractingPath("$.data.lastAnalyzedAt").isEqualTo("2026-11-30T17:20:00Z");

					json.assertThat().extractingPath("$.data.aspects.gameplay.mentionCount").isEqualTo(52);
					json.assertThat().extractingPath("$.data.aspects.gameplay.koreanMentionCount").isEqualTo(31);
					json.assertThat().extractingPath("$.data.aspects.gameplay.confidence").isEqualTo("REFERENCE");
					json.assertThat().extractingPath("$.data.aspects.gameplay.mentionRate").isEqualTo(53.1);
					json.assertThat().extractingPath("$.data.aspects.gameplay.mixedCount").isEqualTo(10);
					json.assertThat().extractingPath("$.data.aspects.gameplay.positiveRate").isEqualTo(81.0);
					json.assertThat().extractingPath("$.data.aspects.gameplay.label")
							.isEqualTo(AspectLabel.VERY_POSITIVE.name());
					json.assertThat().doesNotHavePath("$.data.aspects.gameplay.counts");

					json.assertThat().extractingPath("$.data.aspects.difficulty.counts.hard").isEqualTo(30);
					json.assertThat().extractingPath("$.data.aspects.difficulty.topValue").isEqualTo("hard");
					json.assertThat().extractingPath("$.data.aspects.difficulty.topRate").isEqualTo(76.9);
					json.assertThat().doesNotHavePath("$.data.aspects.difficulty.label");
					json.assertThat().doesNotHavePath("$.data.aspects.difficulty.confidence");
					json.assertThat().doesNotHavePath("$.data.aspects.difficulty.positiveRate");
				});
	}

	@Test
	void 분석이_없으면_마지막_분석_시각과_라벨이_null로_나간다() {
		given(service.getSummary(2L)).willReturn(new AspectSummaryResponse(2L, 0, 0, 0, null, List.of(), List.of(),
				Map.of("gameplay", RatingAspectStat.of(Map.of(), 0, 0))));

		assertThat(mvc.get().uri("/api/games/2/aspects"))
				.hasStatusOk()
				.bodyJson()
				.satisfies(json -> {
					json.assertThat().extractingPath("$.data.lastAnalyzedAt").isNull();
					json.assertThat().extractingPath("$.data.aspects.gameplay.label").isNull();
					json.assertThat().extractingPath("$.data.strengths").isEqualTo(List.of());
					json.assertThat().extractingPath("$.data.weaknesses").isEqualTo(List.of());
					json.assertThat().extractingPath("$.data.aspects.gameplay.positiveRate").isEqualTo(0.0);
				});
	}

	@Test
	void 없는_게임이면_404_GAME_NOT_FOUND() {
		given(service.getSummary(999L)).willThrow(new GameNotFoundException(999L));

		assertThat(mvc.get().uri("/api/games/999/aspects"))
				.hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("GAME_NOT_FOUND");
	}
}
