package io.github.githubpse.reviewanalyzer.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** 현재 버전(aspect-v4) 분석이 다 끝났을 때만 예전 버전을 지운다. 실패율 상한은 5% */
@RepositoryTest
@Import({OldVersionCleaner.class, OldVersionCleanerTest.Config.class})
class OldVersionCleanerTest {

	static final Instant AT = Instant.parse("2026-12-05T17:00:00Z");

	@TestConfiguration
	static class Config {
		@Bean
		AnalysisProperties analysisProperties() {
			return AnalysisFixtures.properties(20, 10000, 3000);
		}

		@Bean
		AnalysisVersions analysisVersions(AnalysisProperties properties) {
			return AnalysisFixtures.versions(properties);
		}
	}

	@Autowired
	OldVersionCleaner cleaner;

	@Autowired
	ReviewAnalysisRepository analysisRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	GamePriceHistoryRepository priceHistoryRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	EntityManager em;

	List<Review> reviews = new ArrayList<>();

	@BeforeEach
	void setUp() {
		// 미분석 수는 전체 리뷰 기준이라, 다른 테스트가 남긴 데이터를 이 트랜잭션 안에서 비운다(끝나면 롤백)
		analysisRepository.deleteAllInBatch();
		reviewRepository.deleteAllInBatch();
		priceHistoryRepository.deleteAllInBatch();
		gameRepository.deleteAllInBatch();

		Game game = gameRepository.save(Game.register(999_701L));
		for (int i = 0; i < 20; i++) {
			String id = "cleaner-" + i;
			reviews.add(reviewRepository.save(Review.of(game, id, "koreana", true, id, 60, 0, AT, null, AT)));
		}
		reviewRepository.flush();
		jdbcTemplate.update("update review set in_box = true");   // 미분석 수는 박스 안 리뷰 기준
		// 예전 버전: 모든 리뷰에 v3 분석 + 항목
		reviews.forEach(review -> analysisRepository.save(
				ReviewAnalysis.success(review, "m", "aspect-v3", Map.of("story", "mixed"), AT)));
	}

	@Test
	void 현재_버전이_다_끝나고_실패율이_5퍼센트_이하면_예전_버전과_항목을_지운다() {
		// v4: 19건 성공 + 1건 실패 = 실패율 5.0%
		for (int i = 0; i < 19; i++) {
			analysisRepository.save(ReviewAnalysis.success(reviews.get(i), "m", "aspect-v4", Map.of("story", "positive"), AT));
		}
		analysisRepository.save(ReviewAnalysis.failed(reviews.get(19), "m", "aspect-v4", "형식 오류", AT));
		em.flush();

		OldVersionCleaner.Result result = cleaner.deleteIfComplete("테스트");

		assertThat(result).isEqualTo(new OldVersionCleaner.Result(20, null));
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = 'aspect-v3'")).isZero();
		assertThat(count("SELECT COUNT(*) FROM review_aspect WHERE value = 'mixed'")).isZero();   // CASCADE
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = 'aspect-v4'")).isEqualTo(20);
		assertThat(count("SELECT COUNT(*) FROM review_aspect")).isEqualTo(19);
	}

	@Test
	void 미분석_리뷰가_남아_있으면_지우지_않는다() {
		for (int i = 0; i < 19; i++) {
			analysisRepository.save(ReviewAnalysis.success(reviews.get(i), "m", "aspect-v4", Map.of(), AT));
		}
		em.flush();

		OldVersionCleaner.Result result = cleaner.deleteIfComplete("테스트");

		assertThat(result.deleted()).isZero();
		assertThat(result.skipReason()).contains("미분석 1건");
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = 'aspect-v3'")).isEqualTo(20);
	}

	@Test
	void 실패율이_5퍼센트를_넘으면_지우지_않는다() {
		// 18건 성공 + 2건 실패 = 10%
		for (int i = 0; i < 18; i++) {
			analysisRepository.save(ReviewAnalysis.success(reviews.get(i), "m", "aspect-v4", Map.of(), AT));
		}
		analysisRepository.save(ReviewAnalysis.failed(reviews.get(18), "m", "aspect-v4", "형식 오류", AT));
		analysisRepository.save(ReviewAnalysis.failed(reviews.get(19), "m", "aspect-v4", "형식 오류", AT));
		em.flush();

		OldVersionCleaner.Result result = cleaner.deleteIfComplete("테스트");

		assertThat(result.deleted()).isZero();
		assertThat(result.skipReason()).contains("실패율 10.0%");
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = 'aspect-v3'")).isEqualTo(20);
	}

	@Test
	void 현재_버전_성공이_0건이면_지우지_않는다() {
		// 미분석은 0건이지만 전부 실패
		reviews.forEach(review -> analysisRepository.save(
				ReviewAnalysis.failed(review, "m", "aspect-v4", "형식 오류", AT)));
		em.flush();

		OldVersionCleaner.Result result = cleaner.deleteIfComplete("테스트");

		assertThat(result.skipReason()).contains("성공 0건");
	}

	@Test
	void 다음_버전이_설정돼_있으면_조건이_맞아도_지우지_않는다() {
		reviews.forEach(review -> analysisRepository.save(
				ReviewAnalysis.success(review, "m", "aspect-v4", Map.of(), AT)));
		reviews.subList(0, 5).forEach(review -> analysisRepository.save(
				ReviewAnalysis.success(review, "m", "aspect-test", Map.of(), AT)));
		em.flush();
		AnalysisProperties withNextProperties = AnalysisFixtures.properties("aspect-v4", "aspect-test", null);
		OldVersionCleaner withNext = new OldVersionCleaner(analysisRepository,
				AnalysisFixtures.versions(withNextProperties), withNextProperties);

		OldVersionCleaner.Result result = withNext.deleteIfComplete("수동");

		assertThat(result).isEqualTo(new OldVersionCleaner.Result(0, "다음 버전 aspect-test 분석 중"));
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = 'aspect-test'")).isEqualTo(5);
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = 'aspect-v3'")).isEqualTo(20);
	}

	@Test
	void 다음_버전으로_전환한_뒤에는_그_버전을_남기고_예전_버전만_지운다() {
		reviews.forEach(review -> analysisRepository.save(
				ReviewAnalysis.success(review, "m", "aspect-v4", Map.of(), AT)));
		reviews.forEach(review -> analysisRepository.save(
				ReviewAnalysis.success(review, "m", "aspect-test", Map.of(), AT)));
		em.flush();
		AnalysisProperties switchedProperties = AnalysisFixtures.properties("aspect-test", null, null);
		OldVersionCleaner switched = new OldVersionCleaner(analysisRepository,
				AnalysisFixtures.versions(switchedProperties), switchedProperties);

		OldVersionCleaner.Result result = switched.deleteIfComplete("수동");

		assertThat(result).isEqualTo(new OldVersionCleaner.Result(40, null));
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = 'aspect-test'")).isEqualTo(20);
		assertThat(count("SELECT COUNT(*) FROM review_analysis WHERE prompt_version <> 'aspect-test'")).isZero();
	}

	@Test
	void 예전_버전의_mixed_행을_엔티티로_읽어도_예외가_나지_않는다() {
		// review_aspect.value 는 문자열 맵이라 Aspect enum 과 상관없이 읽힌다
		em.flush();
		em.clear();

		assertThat(analysisRepository.findAll())
				.hasSize(20)
				.allSatisfy(analysis -> assertThat(analysis.getAspects()).containsEntry("story", "mixed"));
	}

	private long count(String sql) {
		return jdbcTemplate.queryForObject(sql, Long.class);
	}
}
