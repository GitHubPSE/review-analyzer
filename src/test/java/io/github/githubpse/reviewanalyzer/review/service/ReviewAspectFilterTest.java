package io.github.githubpse.reviewanalyzer.review.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.analysis.service.AspectSummaryQueryService;
import io.github.githubpse.reviewanalyzer.analysis.service.ReviewAspectQueryService;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewListSort;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewPageResponse;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewResponse;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidReviewAspectException;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 리뷰 목록의 분석 항목 조건과 리뷰마다 붙는 항목. 화면에 보이는 버전은 aspect-v4 이고 aspect-v5 는 뒤에서 분석 중이다.
 * 같은 리뷰에 두 버전 결과가 반대로 있어도 보이는 버전만 쓰는지, 거른 목록도 커서로 빠짐없이 이어지는지 본다.
 */
@RepositoryTest
@Import({ReviewQueryService.class, ReviewAspectQueryService.class, ReviewAspectFilterTest.Config.class})
class ReviewAspectFilterTest {

	static final String V4 = "aspect-v4";
	static final String V5 = "aspect-v5";
	static final Instant WRITTEN = Instant.parse("2026-11-01T00:00:00Z");

	@TestConfiguration
	static class Config {
		@Bean
		AnalysisVersions analysisVersions() {
			return AnalysisFixtures.versions(AnalysisFixtures.properties(V4, V5, null));
		}
	}

	@Autowired
	ReviewQueryService service;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	ReviewAnalysisRepository analysisRepository;

	@Autowired
	EntityManager em;

	Game game;

	@BeforeEach
	void setUp() {
		game = gameRepository.save(Game.register(999_501L));
		// 추천 수는 a 가 가장 크고, 작성 시각은 a 가 가장 오래됐다. c·d 는 추천 수와 작성 시각이 같다
		Review a = review("a", "koreana", 60, 1);
		Review b = review("b", "koreana", 50, 2);
		Review c = review("c", "koreana", 40, 3);
		Review d = review("d", "koreana", 40, 3);
		Review e = review("e", "koreana", 30, 5);
		Review failed = review("failed", "koreana", 20, 6);
		Review none = review("none", "koreana", 10, 7);
		Review english = review("english", "english", 999, 8);
		Review out = review("out", "koreana", 999, 9);

		success(a, V4, Map.of("performance", "negative", "service", "negative", "difficulty", "hard"));
		success(b, V4, Map.of("performance", "positive"));
		success(c, V4, Map.of("performance", "negative"));
		success(d, V4, Map.of("performance", "negative", "story", "positive"));
		success(e, V4, Map.of());                                    // 말한 항목 없음
		analysisRepository.save(ReviewAnalysis.failed(failed, "m", V4, "형식 오류", WRITTEN));
		success(english, V4, Map.of("performance", "negative"));
		success(out, V4, Map.of("performance", "negative"));

		// 다음 버전 결과는 지금 버전과 일부러 다르게 둔다
		success(a, V5, Map.of("performance", "positive", "fun", "positive"));
		success(b, V5, Map.of("performance", "negative", "fun", "negative"));
		success(e, V5, Map.of("performance", "negative", "sound", "negative"));
		success(failed, V5, Map.of("performance", "negative"));
		success(none, V5, Map.of("performance", "negative", "fun", "positive"));

		reviewRepository.updateBox(game.getId(),
				List.of(a, b, c, d, e, failed, none, english).stream().map(Review::getId).toArray(Long[]::new));
		em.flush();
		em.clear();
	}

	@Test
	void 조건이_없으면_박스_안_한국어_리뷰_전부를_주고_항목을_붙인다() {
		ReviewPageResponse page = service.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, null, 20);

		assertThat(page.reviews()).extracting(ReviewResponse::content)
				.containsExactly("a", "b", "d", "c", "e", "failed", "none");
		assertThat(aspectsOf(page, "a")).containsExactly(Map.entry("performance", "negative"),
				Map.entry("service", "negative"), Map.entry("difficulty", "hard"));   // 화면 항목 순서
		// 말한 항목 없음, 분석 실패, 지금 버전 분석 없음은 빈 객체다. 셋 다 다음 버전 결과는 있다
		assertThat(aspectsOf(page, "e")).isEmpty();
		assertThat(aspectsOf(page, "failed")).isEmpty();
		assertThat(aspectsOf(page, "none")).isEmpty();
	}

	@Test
	void 항목으로_거른_목록의_건수는_집계의_한국어_언급_수와_같다() {
		var summary = new AspectSummaryQueryService(gameRepository, analysisRepository,
				AnalysisFixtures.versions(AnalysisFixtures.properties(V4, V5, null))).getSummary(game.getId());

		for (String aspect : List.of("performance", "service", "story", "sound")) {
			RatingAspectStat stat = (RatingAspectStat) summary.aspects().get(aspect);
			assertThat(contents(service, ReviewListSort.HELPFUL, aspect, null)).hasSize(stat.koreanMentionCount());
		}
		// 영어 리뷰 1건은 합계에만 든다
		RatingAspectStat performance = (RatingAspectStat) summary.aspects().get("performance");
		assertThat(performance.mentionCount()).isEqualTo(5);
		assertThat(performance.koreanMentionCount()).isEqualTo(4);
	}

	@Test
	void 항목만_주면_값과_상관없이_그_항목을_말한_리뷰_전부다() {
		assertThat(contents(service, ReviewListSort.HELPFUL, "performance", null)).containsExactly("a", "b", "d", "c");
		assertThat(contents(service, ReviewListSort.RECENT, "performance", null)).containsExactly("d", "c", "b", "a");
		assertThat(contents(service, ReviewListSort.HELPFUL, "story", null)).containsExactly("d");
	}

	@Test
	void 항목과_값을_주면_그_값으로_말한_리뷰만이고_박스_밖과_영어_리뷰는_빠진다() {
		assertThat(contents(service, ReviewListSort.HELPFUL, "performance", "negative")).containsExactly("a", "d", "c");
		assertThat(contents(service, ReviewListSort.RECENT, "performance", "negative")).containsExactly("d", "c", "a");
		assertThat(contents(service, ReviewListSort.HELPFUL, "difficulty", "hard")).containsExactly("a");
	}

	@Test
	void 같은_리뷰에_다음_버전_결과가_있어도_거르기와_항목에_지금_버전만_쓴다() {
		// b·e·failed·none 은 v5 에서만 performance=negative, a 는 v5 에서만 positive 다
		ReviewPageResponse negative = service.getReviews(game.getId(), ReviewListSort.HELPFUL, "performance", "negative",
				null, 20);
		assertThat(negative.reviews()).extracting(ReviewResponse::content).containsExactly("a", "d", "c");
		assertThat(aspectsOf(negative, "a")).containsEntry("performance", "negative").doesNotContainKey("fun");

		ReviewPageResponse positive = service.getReviews(game.getId(), ReviewListSort.HELPFUL, "performance", "positive",
				null, 20);
		assertThat(positive.reviews()).extracting(ReviewResponse::content).containsExactly("b");
		assertThat(aspectsOf(positive, "b")).containsExactly(Map.entry("performance", "positive"));

		// sound 는 e 의 v5 결과에만 있다
		assertThat(contents(service, ReviewListSort.HELPFUL, "sound", null)).isEmpty();
	}

	@Test
	void 보이는_버전을_v5로_바꾸면_재미로_거르고_난이도는_고를_수_없다() {
		ReviewQueryService v5 = serviceFor(V5);

		assertThat(contents(v5, ReviewListSort.HELPFUL, "fun", null)).containsExactly("a", "b", "none");
		assertThat(contents(v5, ReviewListSort.HELPFUL, "fun", "positive")).containsExactly("a", "none");
		assertThat(contents(v5, ReviewListSort.HELPFUL, "performance", "negative"))
				.containsExactly("b", "e", "failed", "none");
		assertThat(aspectsOf(v5.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, null, 20), "a"))
				.containsExactly(Map.entry("fun", "positive"), Map.entry("performance", "positive"));
		assertThatThrownBy(() -> contents(v5, ReviewListSort.HELPFUL, "difficulty", null))
				.isInstanceOf(InvalidReviewAspectException.class);
	}

	@ParameterizedTest
	@EnumSource(ReviewListSort.class)
	void 거른_목록도_커서로_이어_받으면_중복도_누락도_없다(ReviewListSort sort) {
		List<String> whole = contents(service, sort, "performance", null);
		assertThat(whole).hasSize(4);

		// 1건씩 받으면 추천 수·작성 시각이 같은 c·d 사이가 페이지 경계가 된다
		for (int size = 1; size <= 4; size++) {
			assertThat(readAll(sort, "performance", null, size)).isEqualTo(whole);
		}
		assertThat(readAll(sort, "performance", "negative", 1))
				.isEqualTo(contents(service, sort, "performance", "negative"));
	}

	@Test
	void 맞는_리뷰가_없으면_빈_목록이고_다음_커서도_없다() {
		ReviewPageResponse page = service.getReviews(game.getId(), ReviewListSort.RECENT, "graphics", "positive", null, 20);

		assertThat(page.reviews()).isEmpty();
		assertThat(page.nextCursor()).isNull();
	}

	@ParameterizedTest
	@CsvSource(nullValues = "-", value = {
			"-, negative",            // 값만
			"unknown, -",             // 모르는 항목
			"fun, -",                 // 다음 버전에만 있는 항목
			"PERFORMANCE, -",         // 대소문자
			"performance, hard",      // 그 항목에 없는 값
			"performance, mixed",
			"difficulty, positive",
			"'', -",                  // 빈 값
			"performance, ''",
			"-, ''",
	})
	void 맞지_않는_조건은_InvalidReviewAspectException(String aspect, String value) {
		assertThatThrownBy(() -> contents(service, ReviewListSort.RECENT, aspect, value))
				.isInstanceOf(InvalidReviewAspectException.class);
	}

	@Test
	void 항목은_페이지_크기와_상관없이_쿼리_한_번으로_읽는다() {
		// 게임 1번, 리뷰 목록 1번, 항목 1번
		assertThat(queryCount(1)).isEqualTo(3);
		assertThat(queryCount(3)).isEqualTo(3);
		assertThat(queryCount(20)).isEqualTo(3);
	}

	private long queryCount(int size) {
		em.clear();
		Statistics statistics = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
		statistics.setStatisticsEnabled(true);
		try {
			statistics.clear();
			ReviewPageResponse page = service.getReviews(game.getId(), ReviewListSort.HELPFUL, null, null, null, size);
			assertThat(page.reviews()).hasSize(Math.min(size, 7));
			return statistics.getPrepareStatementCount();
		} finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	private ReviewQueryService serviceFor(String version) {
		AnalysisVersions versions = AnalysisFixtures.versions(AnalysisFixtures.properties(version, null, null));
		return new ReviewQueryService(gameRepository, reviewRepository,
				new ReviewAspectQueryService(analysisRepository, versions));
	}

	private List<String> contents(ReviewQueryService target, ReviewListSort sort, String aspect, String value) {
		return target.getReviews(game.getId(), sort, aspect, value, null, 20).reviews().stream()
				.map(ReviewResponse::content).toList();
	}

	private List<String> readAll(ReviewListSort sort, String aspect, String value, int size) {
		List<String> all = new ArrayList<>();
		String cursor = null;
		do {
			ReviewPageResponse page = service.getReviews(game.getId(), sort, aspect, value, cursor, size);
			page.reviews().forEach(r -> all.add(r.content()));
			cursor = page.nextCursor();
		} while (cursor != null);
		return all;
	}

	private static Map<String, String> aspectsOf(ReviewPageResponse page, String content) {
		return page.reviews().stream().filter(r -> r.content().equals(content)).findFirst().orElseThrow().aspects();
	}

	/** 본문에 이름을 넣어 순서를 확인하기 쉽게 한다 */
	private Review review(String name, String language, int votesUp, int day) {
		return reviewRepository.save(Review.of(game, "aspect-filter-" + name, language, true, name, 60, votesUp,
				WRITTEN.plusSeconds(86_400L * day), null, WRITTEN));
	}

	private void success(Review review, String version, Map<String, String> aspects) {
		analysisRepository.save(ReviewAnalysis.success(review, "m", version, aspects, WRITTEN));
	}
}
