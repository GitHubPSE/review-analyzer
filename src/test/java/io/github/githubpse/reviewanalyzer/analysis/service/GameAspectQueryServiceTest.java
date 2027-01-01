package io.github.githubpse.reviewanalyzer.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectSummaryResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary.AspectScore;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.transaction.TestTransaction;

/** 목록의 항목별 평가가 상세 집계와 같은 값인지, 세지 않을 분석과 개수 경계를 지키는지 검증한다 */
@RepositoryTest
@Import({GameAspectQueryService.class, AspectSummaryQueryService.class, GameAspectQueryServiceTest.Config.class})
class GameAspectQueryServiceTest {

	static final String VERSION = "aspect-v5";
	static final Instant AT = Instant.parse("2026-11-30T16:30:00Z");

	@TestConfiguration
	static class Config {
		@Bean
		AnalysisVersions analysisVersions() {
			return AnalysisFixtures.versions(AnalysisFixtures.properties(VERSION, null, null));
		}
	}

	@Autowired
	GameAspectQueryService service;

	@Autowired
	AspectSummaryQueryService detailService;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	ReviewAnalysisRepository analysisRepository;

	@Autowired
	EntityManager em;

	Game game;
	int seq;

	@BeforeEach
	void setUp() {
		game = gameRepository.save(Game.register(998_001L));
	}

	@Test
	void 목록의_점수_등급_강점_약점이_상세와_같다() {
		Game other = gameRepository.save(Game.register(998_002L));
		// 비율이 같은 강점 후보(story·sound)는 언급이 많은 쪽이 먼저다
		analyze(game, 60, Map.of("sound", "positive", "service", "negative"));
		analyze(game, 70, Map.of("story", "positive", "gameplay", "positive"));
		analyze(game, 30, Map.of("gameplay", "negative", "performance", "positive"));
		analyze(game, 31, Map.of("performance", "negative", "value", "negative"));
		analyze(other, 55, Map.of("fun", "positive", "value", "negative"));
		boxAll();

		Map<Long, GameAspectSummary> summaries = service.findSummaries(List.of(game.getId(), other.getId()));

		assertThat(summaries).containsOnlyKeys(game.getId(), other.getId());
		summaries.forEach(this::assertSameAsDetail);
		assertThat(summaries.get(game.getId()).strengths()).containsExactly("story", "sound");
		assertThat(summaries.get(game.getId()).weaknesses()).containsExactly("service");
		assertThat(summaries.get(other.getId()).strengths()).containsExactly("fun");
	}

	@Test
	void 박스_밖_리뷰와_다른_버전과_실패한_분석은_세지_않는다() {
		analyze(game, 30, Map.of("story", "positive"));
		for (int i = 0; i < 30; i++) {
			analysisRepository.save(ReviewAnalysis.success(review(game), "m", "aspect-v4", Map.of("story", "negative"), AT));
			analysisRepository.save(ReviewAnalysis.failed(review(game), "m", VERSION, "형식 오류", AT));
		}
		boxAll();
		analyze(game, 30, Map.of("story", "negative", "sound", "negative"));   // 새로 저장한 리뷰는 박스 밖
		em.flush();
		em.clear();

		GameAspectSummary summary = summaryOf(game);

		assertThat(summary.aspects().get("story")).isEqualTo(new AspectScore(100.0, "OVERWHELMINGLY_POSITIVE", "REFERENCE"));
		assertThat(summary.aspects().get("sound")).isEqualTo(new AspectScore(0.0, null, "INSUFFICIENT"));
		assertSameAsDetail(game.getId(), summary);
	}

	@Test
	void 등급은_30건부터_강점은_50건부터_붙는다() {
		analyze(game, 29, Map.of("story", "positive", "graphics", "positive", "sound", "positive", "value", "positive"));
		analyze(game, 1, Map.of("graphics", "positive", "sound", "positive", "value", "positive"));
		analyze(game, 19, Map.of("sound", "positive", "value", "positive"));
		analyze(game, 1, Map.of("value", "positive"));
		boxAll();

		GameAspectSummary summary = summaryOf(game);

		assertThat(summary.aspects().get("story")).isEqualTo(new AspectScore(100.0, null, "INSUFFICIENT"));          // 29건
		assertThat(summary.aspects().get("graphics").confidence()).isEqualTo("REFERENCE");                            // 30건
		assertThat(summary.aspects().get("graphics").label()).isEqualTo("OVERWHELMINGLY_POSITIVE");
		assertThat(summary.aspects().get("sound").confidence()).isEqualTo("REFERENCE");                               // 49건
		assertThat(summary.aspects().get("value").confidence()).isEqualTo("NORMAL");                                  // 50건
		assertThat(summary.strengths()).containsExactly("value");
		assertSameAsDetail(game.getId(), summary);
	}

	@Test
	void 평가형_항목을_화면_순서로_모두_담는다() {
		analyze(game, 1, Map.of("service", "negative"));
		boxAll();

		assertThat(summaryOf(game).aspects().keySet()).containsExactly("fun", "gameplay", "story", "graphics", "sound",
				"performance", "value", "service");
		assertThat(summaryOf(game).strengths()).isEmpty();
		assertThat(summaryOf(game).weaknesses()).isEmpty();
	}

	@Test
	void 분석이_없거나_평가형_항목을_말한_분석이_없는_게임은_빠진다() {
		Game nothingSaid = gameRepository.save(Game.register(998_003L));
		Game difficultyOnly = gameRepository.save(Game.register(998_004L));
		analyze(nothingSaid, 3, Map.of());
		analysisRepository.save(ReviewAnalysis.success(review(difficultyOnly), "m", "aspect-v4",
				Map.of("difficulty", "hard"), AT));
		boxAll();
		List<Long> gameIds = List.of(game.getId(), nothingSaid.getId(), difficultyOnly.getId());

		assertThat(service.findSummaries(gameIds)).isEmpty();
		assertThat(new GameAspectQueryService(analysisRepository,
				AnalysisFixtures.versions(AnalysisFixtures.properties("aspect-v4", null, null))).findSummaries(gameIds))
				.isEmpty();
	}

	@Test
	void 집계는_병렬_실행을_끈_트랜잭션에서_돈다() {
		service.findSummaries(List.of(game.getId()));

		assertThat(parallelWorkers()).isEqualTo("0");
	}

	@Test
	void 병렬_실행_설정은_커밋한_뒤_같은_커넥션에_남지_않는다() {
		TestTransaction.end();   // 준비한 게임은 되돌리고, 아무것도 저장하지 않는 트랜잭션만 커밋한다
		TestTransaction.start();
		Object connection = connectionId();
		Object before = parallelWorkers();
		assertThat(before).isNotEqualTo("0");

		service.findSummaries(List.of(-1L));
		assertThat(parallelWorkers()).isEqualTo("0");
		TestTransaction.flagForCommit();
		TestTransaction.end();

		TestTransaction.start();
		assertThat(connectionId()).isEqualTo(connection);
		assertThat(parallelWorkers()).isEqualTo(before);
	}

	@Test
	void 게임_목록이_비면_쿼리를_보내지_않는다() {
		ReviewAnalysisRepository repository = mock(ReviewAnalysisRepository.class);
		GameAspectQueryService withMock = new GameAspectQueryService(repository,
				AnalysisFixtures.versions(AnalysisFixtures.properties(VERSION, null, null)));

		assertThat(withMock.findSummaries(List.of())).isEmpty();

		verifyNoInteractions(repository);
	}

	private Object parallelWorkers() {
		return em.createNativeQuery("SELECT current_setting('max_parallel_workers_per_gather')").getSingleResult();
	}

	private Object connectionId() {
		return em.createNativeQuery("SELECT pg_backend_pid()").getSingleResult();
	}

	private void assertSameAsDetail(Long gameId, GameAspectSummary summary) {
		AspectSummaryResponse detail = detailService.getSummary(gameId);
		assertThat(summary.strengths()).isEqualTo(detail.strengths());
		assertThat(summary.weaknesses()).isEqualTo(detail.weaknesses());
		assertThat(summary.aspects().keySet()).containsExactlyElementsOf(detail.aspects().keySet());
		summary.aspects().forEach((key, score) -> {
			RatingAspectStat stat = (RatingAspectStat) detail.aspects().get(key);
			assertThat(score).as(key).isEqualTo(new AspectScore(stat.positiveRate(),
					stat.label() == null ? null : stat.label().name(), stat.confidence().name()));
		});
	}

	private GameAspectSummary summaryOf(Game target) {
		return service.findSummaries(List.of(target.getId())).get(target.getId());
	}

	private void analyze(Game target, int count, Map<String, String> aspects) {
		for (int i = 0; i < count; i++) {
			analysisRepository.save(ReviewAnalysis.success(review(target), "m", VERSION, aspects, AT));
		}
	}

	private void boxAll() {
		em.flush();
		em.createNativeQuery("UPDATE review SET in_box = true").executeUpdate();
		em.clear();
	}

	private Review review(Game target) {
		String id = "game-aspect-" + (++seq);
		return reviewRepository.save(Review.of(target, id, seq % 2 == 0 ? "koreana" : "english", true, id, 60, 0,
				Instant.parse("2026-11-01T00:00:00Z"), null, Instant.parse("2026-11-30T16:00:00Z")));
	}
}
