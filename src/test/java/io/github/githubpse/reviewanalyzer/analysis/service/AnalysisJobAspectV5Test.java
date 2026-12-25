package io.github.githubpse.reviewanalyzer.analysis.service;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.allStoryPositive;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.chatResponse;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.v5Result;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import io.github.githubpse.reviewanalyzer.analysis.client.OllamaClient;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 실제 규격 그대로 지금 버전 aspect-v4, 다음 버전 aspect-v5 로 기동되고, v5 답의 x 는 DB 에 남지 않으며
 * 8개 항목이 모두 x 인 리뷰도 성공으로 저장되는지 확인한다.
 */
@SpringBootTest(properties = {
		"steam.collect.enabled=false",
		"analysis.enabled=false",
		"analysis.next-prompt-version=aspect-v5"
})
@Import(TestcontainersConfiguration.class)
class AnalysisJobAspectV5Test {

	static final Instant NOW = Instant.parse("2026-12-25T17:00:00Z");

	@TestBean
	Clock clock;

	static Clock clock() {
		return Clock.fixed(NOW, ZoneOffset.UTC);
	}

	@MockitoBean
	OllamaClient ollamaClient;

	@Autowired
	AnalysisVersions versions;

	@Autowired
	AnalysisJob analysisJob;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Test
	void v4_다음에_v5를_분석하고_x는_저장하지_않는다() {
		Game game = Game.register(500L);
		game.rankInStore(1, NOW);
		gameRepository.save(game);
		reviewRepository.saveAll(List.of(review(game, "v5-1", 10), review(game, "v5-2", 0)));
		jdbcTemplate.update("update review set in_box = true");
		String v5Prompt = versions.next().orElseThrow().systemPrompt();
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation ->
				v5Prompt.equals(invocation.getArgument(0))
						? chatResponse("{\"results\":[" + v5Result(1, Map.of("fun", "p", "service", "n")) + ","
								+ v5Result(2, Map.of()) + "]}")
						: allStoryPositive(2));

		AnalysisJob.Run run = analysisJob.run("수집 뒤", NOW.plusSeconds(3600), Integer.MAX_VALUE);

		assertThat(versions.current().name()).isEqualTo("aspect-v4");
		assertThat(run.current().succeeded()).isEqualTo(2);
		assertThat(run.next().orElseThrow().result().succeeded()).isEqualTo(2);
		assertThat(run.next().orElseThrow().switchable()).isTrue();
		assertThat(jdbcTemplate.queryForList("""
				SELECT r.steam_review_id || ' ' || a.status || ' ' || COALESCE(s.aspect || '=' || s.value, '없음')
				FROM review_analysis a JOIN review r ON r.id = a.review_id LEFT JOIN review_aspect s ON s.analysis_id = a.id
				WHERE a.prompt_version = 'aspect-v5'
				""", String.class)).containsExactlyInAnyOrder("v5-1 SUCCESS fun=positive", "v5-1 SUCCESS service=negative",
				"v5-2 SUCCESS 없음");
	}

	private static Review review(Game game, String id, int votesUp) {
		return Review.of(game, id, "koreana", true, id, 60, votesUp, NOW.minusSeconds(86400), null, NOW);
	}
}
