package io.github.githubpse.reviewanalyzer.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectConfidence;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectSummaryResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.dto.ScaleAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** 현재 프롬프트 버전(aspect-v4)의 성공한 분석만, 이 게임 것만 센다. 다음 버전(aspect-test) 분석은 세지 않는다 */
@RepositoryTest
@Import({AspectSummaryQueryService.class, AspectSummaryQueryServiceTest.Config.class})
class AspectSummaryQueryServiceTest {

	static final String VERSION = "aspect-v4";
	static final String NEXT = "aspect-test";
	static final Instant FIRST = Instant.parse("2026-11-30T16:30:00Z");
	static final Instant LAST = Instant.parse("2026-11-30T18:10:00Z");

	@TestConfiguration
	static class Config {
		@Bean
		AnalysisVersions analysisVersions() {
			return AnalysisFixtures.versions(AnalysisFixtures.properties(VERSION, NEXT, null));
		}
	}

	@Autowired
	AspectSummaryQueryService service;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	ReviewAnalysisRepository analysisRepository;

	@Autowired
	EntityManager em;

	Game game;
	Game other;
	int seq;

	@BeforeEach
	void setUp() {
		game = gameRepository.save(Game.register(999_601L));
		other = gameRepository.save(Game.register(999_602L));

		success(game, Map.of("gameplay", "positive", "difficulty", "hard"), FIRST);
		success(game, Map.of("gameplay", "negative", "story", "mixed"), LAST);
		success(game, Map.of("gameplay", "positive"), FIRST);
		success(game, Map.of(), FIRST);   // 아무 항목도 언급하지 않은 리뷰도 분석 수에 든다

		// 세지 않는 것: 실패, 다른 버전, 다른 게임
		analysisRepository.save(ReviewAnalysis.failed(review(game), "m", VERSION, "형식 오류", LAST.plusSeconds(60)));
		// 운영의 v3 데이터처럼 mixed 값이 남은 예전 버전 행
		analysisRepository.save(ReviewAnalysis.success(review(game), "m", "aspect-v3",
				Map.of("gameplay", "negative", "story", "mixed", "service", "mixed"), LAST.plusSeconds(60)));
		success(other, Map.of("gameplay", "negative"), LAST.plusSeconds(60));
		em.flush();
		em.createNativeQuery("UPDATE review SET in_box = true").executeUpdate();   // 점수는 박스 안 리뷰만으로 낸다
		em.clear();
	}

	@Test
	void 박스_밖_리뷰의_분석은_세지_않는다() {
		success(game, Map.of("gameplay", "negative"), LAST.plusSeconds(120));   // 새로 저장한 리뷰는 박스 밖
		em.flush();
		em.clear();

		AspectSummaryResponse summary = service.getSummary(game.getId());

		assertThat(summary.analyzedReviewCount()).isEqualTo(4);
		assertThat(summary.lastAnalyzedAt()).isEqualTo(LAST);
		assertThat(summary.aspects().get("gameplay").mentionCount()).isEqualTo(3);
	}

	@Test
	void 순위_밖으로_밀려나_박스가_빈_게임은_오류_없이_빈_결과다() {
		game.dropFromStoreRanking();
		gameRepository.save(game);
		em.createNativeQuery("UPDATE review SET in_box = false WHERE game_id = :gameId")
				.setParameter("gameId", game.getId()).executeUpdate();   // 순위 밖 게임은 박스를 비운다
		em.flush();
		em.clear();

		AspectSummaryResponse summary = service.getSummary(game.getId());

		assertThat(summary.analyzedReviewCount()).isZero();
		assertThat(summary.lastAnalyzedAt()).isNull();
		assertThat(summary.strengths()).isEmpty();
		assertThat(summary.weaknesses()).isEmpty();
		assertThat(summary.aspects().values()).allSatisfy(stat -> assertThat(stat.mentionCount()).isZero());
	}

	@Test
	void 현재_버전의_성공한_분석만_이_게임_것만_센다() {
		AspectSummaryResponse summary = service.getSummary(game.getId());

		assertThat(summary.gameId()).isEqualTo(game.getId());
		assertThat(summary.analyzedReviewCount()).isEqualTo(4);
		assertThat(summary.lastAnalyzedAt()).isEqualTo(LAST);

		RatingAspectStat gameplay = (RatingAspectStat) summary.aspects().get("gameplay");
		assertThat(gameplay.mentionCount()).isEqualTo(3);
		assertThat(gameplay.mentionRate()).isEqualTo(75.0);
		assertThat(gameplay.positiveCount()).isEqualTo(2);
		assertThat(gameplay.negativeCount()).isEqualTo(1);
		assertThat(gameplay.positiveRate()).isEqualTo(66.7);
		assertThat(gameplay.label()).isNull();

		// 현재 버전에 남은 mixed 1건만 센다. v3 의 story·service mixed 는 쿼리에서 빠진다
		RatingAspectStat story = (RatingAspectStat) summary.aspects().get("story");
		assertThat(story.mixedCount()).isEqualTo(1);
		assertThat(((RatingAspectStat) summary.aspects().get("service")).mentionCount()).isZero();

		ScaleAspectStat difficulty = (ScaleAspectStat) summary.aspects().get("difficulty");
		assertThat(difficulty.counts()).containsExactly(
				Map.entry("easy", 0), Map.entry("normal", 0), Map.entry("hard", 1));
	}

	@Test
	void 항목_9개를_정해진_순서와_모양으로_항상_담는다() {
		AspectSummaryResponse summary = service.getSummary(game.getId());

		assertThat(summary.aspects().keySet())
				.containsExactly("gameplay", "story", "graphics", "sound", "performance", "value", "service", "difficulty",
						"length");
		assertThat(summary.aspects().get("service")).isEqualTo(new RatingAspectStat(0, 0, 0.0, 0, 0, 0, 0.0,
				null, AspectConfidence.INSUFFICIENT));
		assertThat(summary.aspects().get("length")).isInstanceOf(ScaleAspectStat.class);
	}

	@Test
	void 분석이_없으면_전부_0이고_마지막_분석_시각은_null() {
		Game fresh = gameRepository.save(Game.register(999_603L));

		AspectSummaryResponse summary = service.getSummary(fresh.getId());

		assertThat(summary.analyzedReviewCount()).isZero();
		assertThat(summary.lastAnalyzedAt()).isNull();
		assertThat(summary.aspects()).hasSize(9);
		assertThat(summary.aspects().values()).allSatisfy(stat -> assertThat(stat.mentionCount()).isZero());
	}

	@Test
	void 다음_버전_분석이_함께_있어도_지금_버전만_센다() {
		nextVersionAnalyses();

		AspectSummaryResponse summary = service.getSummary(game.getId());

		assertThat(summary.analyzedReviewCount()).isEqualTo(4);
		assertThat(summary.lastAnalyzedAt()).isEqualTo(LAST);
		assertThat(summary.aspects()).hasSize(9);
		assertThat(summary.aspects().get("gameplay").mentionCount()).isEqualTo(3);
	}

	@Test
	void 설정을_다음_버전으로_바꾸면_그_버전만_그_규격의_항목_순서대로_센다() {
		nextVersionAnalyses();
		AspectSummaryQueryService switched = new AspectSummaryQueryService(gameRepository, analysisRepository,
				AnalysisFixtures.versions(AnalysisFixtures.properties(NEXT, null, null)));

		AspectSummaryResponse summary = switched.getSummary(game.getId());

		assertThat(summary.analyzedReviewCount()).isEqualTo(2);
		assertThat(summary.lastAnalyzedAt()).isEqualTo(LAST.plusSeconds(300));
		assertThat(summary.aspects().keySet()).containsExactly("story", "gameplay");
		assertThat(summary.aspects().get("story").mentionCount()).isEqualTo(2);
		assertThat(summary.aspects().get("gameplay").mentionCount()).isZero();
	}

	@Test
	void v5로_바꾸면_8개_항목을_화면_순서대로_준다() {
		Review review = review(game);
		em.flush();
		em.createNativeQuery("UPDATE review SET in_box = true WHERE id = :id").setParameter("id", review.getId())
				.executeUpdate();
		analysisRepository.save(ReviewAnalysis.success(review, "m", "aspect-v5",
				Map.of("fun", "positive", "service", "negative"), LAST));
		em.flush();
		em.clear();
		AspectSummaryQueryService v5 = new AspectSummaryQueryService(gameRepository, analysisRepository,
				AnalysisFixtures.versions(AnalysisFixtures.properties("aspect-v5", null, null)));

		AspectSummaryResponse summary = v5.getSummary(game.getId());

		assertThat(summary.analyzedReviewCount()).isEqualTo(1);
		assertThat(summary.aspects().keySet()).containsExactly("fun", "gameplay", "story", "graphics", "sound",
				"performance", "value", "service");
		assertThat(summary.aspects().values()).allSatisfy(stat -> assertThat(stat).isInstanceOf(RatingAspectStat.class));
		assertThat(((RatingAspectStat) summary.aspects().get("fun")).positiveCount()).isEqualTo(1);
		assertThat(((RatingAspectStat) summary.aspects().get("service")).negativeCount()).isEqualTo(1);
	}

	@Test
	void 분석_수와_항목_언급_수를_한국어와_영어로_나눠_준다() {
		Game fresh = gameRepository.save(Game.register(999_605L));
		save(fresh, "koreana", 3, VERSION, Map.of("gameplay", "positive"));
		save(fresh, "koreana", 2, VERSION, Map.of("gameplay", "negative", "story", "positive"));
		save(fresh, "english", 4, VERSION, Map.of("gameplay", "positive"));
		save(fresh, "english", 1, VERSION, Map.of());   // 말한 항목이 없어도 분석 수에 든다
		boxAll(fresh);

		AspectSummaryResponse summary = service.getSummary(fresh.getId());

		assertThat(summary.analyzedKoreanCount()).isEqualTo(5);
		assertThat(summary.analyzedEnglishCount()).isEqualTo(5);
		assertThat(summary.analyzedKoreanCount() + summary.analyzedEnglishCount())
				.isEqualTo(summary.analyzedReviewCount());
		RatingAspectStat gameplay = (RatingAspectStat) summary.aspects().get("gameplay");
		assertThat(gameplay.mentionCount()).isEqualTo(9);
		assertThat(gameplay.koreanMentionCount()).isEqualTo(5);
		assertThat(((RatingAspectStat) summary.aspects().get("story")).koreanMentionCount()).isEqualTo(2);
		assertThat(((RatingAspectStat) summary.aspects().get("sound")).koreanMentionCount()).isZero();
	}

	@Test
	void 강점과_약점은_보이는_버전만으로_고르고_설정을_바꾸면_그_버전으로_고른다() {
		Game fresh = gameRepository.save(Game.register(999_606L));
		save(fresh, "english", 50, VERSION, Map.of("story", "positive", "performance", "negative"));
		save(fresh, "koreana", 49, VERSION, Map.of("sound", "positive"));   // 49건은 참고용이라 빠진다
		// 다음 버전 결과는 반대로 둔다. 섞이면 스토리와 최적화가 50%가 되고 재미가 강점에 든다
		save(fresh, "koreana", 50, "aspect-v5",
				Map.of("story", "negative", "performance", "positive", "sound", "positive", "fun", "positive"));
		boxAll(fresh);

		AspectSummaryResponse summary = service.getSummary(fresh.getId());

		assertThat(summary.strengths()).containsExactly("story");
		assertThat(summary.weaknesses()).containsExactly("performance");
		assertThat(summary.analyzedKoreanCount()).isEqualTo(49);
		assertThat(summary.analyzedEnglishCount()).isEqualTo(50);
		RatingAspectStat sound = (RatingAspectStat) summary.aspects().get("sound");
		assertThat(sound.confidence()).isEqualTo(AspectConfidence.REFERENCE);
		assertThat(sound.koreanMentionCount()).isEqualTo(49);

		AspectSummaryResponse v5 = new AspectSummaryQueryService(gameRepository, analysisRepository,
				AnalysisFixtures.versions(AnalysisFixtures.properties("aspect-v5", null, null))).getSummary(fresh.getId());
		// 네 항목 모두 100%나 0%, 50건이라 화면 순서로 두 개
		assertThat(v5.strengths()).containsExactly("fun", "sound");
		assertThat(v5.weaknesses()).containsExactly("story");
	}

	@Test
	void 없는_게임이면_GameNotFoundException() {
		assertThatThrownBy(() -> service.getSummary(-1L)).isInstanceOf(GameNotFoundException.class);
	}

	@Test
	void 비게임_앱이면_GameNotFoundException() {
		Game tool = Game.register(999_604L);
		tool.updateAppType("dlc");
		gameRepository.save(tool);

		assertThatThrownBy(() -> service.getSummary(tool.getId())).isInstanceOf(GameNotFoundException.class);
	}

	/** 다음 버전(aspect-test) 분석 2건: 박스 안 리뷰에 story=positive */
	private void nextVersionAnalyses() {
		for (int i = 0; i < 2; i++) {
			Review review = review(game);
			em.flush();
			em.createNativeQuery("UPDATE review SET in_box = true WHERE id = :id").setParameter("id", review.getId())
					.executeUpdate();
			analysisRepository.save(ReviewAnalysis.success(review, "m", NEXT, Map.of("story", "positive"),
					LAST.plusSeconds(300)));
		}
		em.flush();
		em.clear();
	}

	private void success(Game target, Map<String, String> aspects, Instant analyzedAt) {
		analysisRepository.save(ReviewAnalysis.success(review(target), "m", VERSION, aspects, analyzedAt));
	}

	private void save(Game target, String language, int count, String version, Map<String, String> aspects) {
		for (int i = 0; i < count; i++) {
			analysisRepository.save(ReviewAnalysis.success(review(target, language), "m", version, aspects, LAST));
		}
	}

	private void boxAll(Game target) {
		em.flush();
		em.createNativeQuery("UPDATE review SET in_box = true WHERE game_id = :gameId")
				.setParameter("gameId", target.getId()).executeUpdate();
		em.clear();
	}

	private Review review(Game target) {
		return review(target, "koreana");
	}

	private Review review(Game target, String language) {
		String id = "aspect-summary-" + (++seq);
		return reviewRepository.save(Review.of(target, id, language, true, id, 60, 0,
				Instant.parse("2026-11-01T00:00:00Z"), null, Instant.parse("2026-11-30T16:00:00Z")));
	}
}
