package io.github.githubpse.reviewanalyzer.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.analysis.service.GameAspectQueryService;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameSummaryResponse;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameTagRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * 목록 요청의 SQL 수가 게임 수와 상관없이 같은지(장르와 항목별 평가를 게임마다 읽지 않는지) 검증한다.
 * JPA 쿼리와 JdbcClient 쿼리를 함께 세려고 DataSource 가 주는 연결을 감싸 SQL 준비 횟수를 센다.
 */
@RepositoryTest
@Import({GameQueryService.class, GameTagRepository.class, GameAspectQueryService.class, GameListQueryCountTest.Config.class})
class GameListQueryCountTest {

	static final AtomicInteger STATEMENTS = new AtomicInteger();
	static final String VERSION = "aspect-v5";
	static final Instant NOW = Instant.parse("2026-11-14T23:00:00Z");

	@TestConfiguration
	static class Config {
		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}

		@Bean
		AnalysisVersions analysisVersions() {
			return AnalysisFixtures.versions(AnalysisFixtures.properties(VERSION, null, null));
		}

		@Bean
		static BeanPostProcessor countingDataSource() {
			return new BeanPostProcessor() {
				@Override
				public Object postProcessAfterInitialization(Object bean, String beanName) {
					return bean instanceof DataSource dataSource && !(bean instanceof CountingDataSource)
							? new CountingDataSource(dataSource) : bean;
				}
			};
		}
	}

	/** 연결의 prepareStatement·createStatement·prepareCall 호출을 센다 */
	static class CountingDataSource extends DelegatingDataSource {
		CountingDataSource(DataSource target) {
			super(target);
		}

		@Override
		public Connection getConnection() throws SQLException {
			return counting(super.getConnection());
		}

		@Override
		public Connection getConnection(String username, String password) throws SQLException {
			return counting(super.getConnection(username, password));
		}

		private static Connection counting(Connection target) {
			return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[] {Connection.class},
					(proxy, method, args) -> {
						String name = method.getName();
						if (name.equals("prepareStatement") || name.equals("createStatement") || name.equals("prepareCall")) {
							STATEMENTS.incrementAndGet();
						}
						try {
							return method.invoke(target, args);
						} catch (InvocationTargetException e) {
							throw e.getCause();
						}
					});
		}
	}

	@Autowired
	GameQueryService service;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	GamePriceHistoryRepository priceHistoryRepository;

	@Autowired
	GameTagRepository gameTagRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	ReviewAnalysisRepository analysisRepository;

	@Autowired
	EntityManager em;

	@Test
	void 게임이_늘어도_목록_요청의_SQL_수는_같다() {
		addGame(997_001L, 1);
		int oneGame = statementsOf(true);

		addGame(997_002L, 2);
		addGame(997_003L, 3);
		int threeGames = statementsOf(true);

		assertThat(oneGame).isPositive();
		assertThat(threeGames).isEqualTo(oneGame);
		assertThat(statementsOf(false)).isEqualTo(oneGame);
	}

	private int statementsOf(boolean includeFree) {
		em.flush();
		em.clear();
		STATEMENTS.set(0);
		List<GameSummaryResponse> games = service.getGames(includeFree);
		assertThat(games).allSatisfy(g -> {
			assertThat(g.genres()).isNotEmpty();
			assertThat(g.aspectSummary()).isNotNull();
		});
		return STATEMENTS.get();
	}

	private void addGame(long steamAppId, int rank) {
		Game game = Game.register(steamAppId);
		game.updateDetails("Game " + steamAppId, "설명", "https://img", true, false, null, null, false, false);
		game.updateReviewSummary(8, 900, 100, 1000);
		game.markSynced(NOW);
		game.rankInStore(rank, NOW);
		gameRepository.save(game);
		priceHistoryRepository.save(GamePriceHistory.of(game, "KRW", 1000000L, 1000000L, 0, LocalDate.of(2026, 11, 15)));
		gameTagRepository.replaceGenres(game.getId(), Map.of(1, "액션", 3, "RPG"));
		Review review = reviewRepository.save(Review.of(game, "list-count-" + steamAppId, "koreana", true, "리뷰", 60, 0,
				NOW, null, NOW));
		analysisRepository.save(ReviewAnalysis.success(review, "m", VERSION, Map.of("fun", "positive"), NOW));
		em.flush();
		em.createNativeQuery("UPDATE review SET in_box = true").executeUpdate();
	}
}
