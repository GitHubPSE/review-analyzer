package io.github.githubpse.reviewanalyzer.analysis.service;

import java.time.Duration;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.allStoryPositive;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.chatResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mockingDetails;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import io.github.githubpse.reviewanalyzer.analysis.client.OllamaClient;
import io.github.githubpse.reviewanalyzer.analysis.config.ManualAnalysisMode;
import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 실제 Ollama 없이 대상 선정 → 묶음 → 저장 흐름을 검증한다. 묶음 크기는 2건이다.
 * 게임 A(TOP 1위)와 B(TOP 밖)에 리뷰가 있고, 상위 게임·도움이 됨 많은 리뷰부터 분석해야 한다.
 */
@SpringBootTest(properties = {
		"steam.collect.enabled=false",
		"analysis.enabled=false",
		"analysis.batch-size=2",
		// 설정·환경변수 쪽에 같은 이름을 넣어도 수동 분석은 켜지지 않아야 한다(실행 인수만 본다)
		"analysis-manual=500"
})
@Import(TestcontainersConfiguration.class)
class AnalysisJobTest {

	static final Instant NOW = Instant.parse("2026-11-29T17:00:00Z");
	static final Instant LATER = NOW.plusSeconds(3600);

	@TestBean
	Clock clock;

	static Clock clock() {
		return Clock.fixed(NOW, ZoneOffset.UTC);
	}

	@MockitoBean
	OllamaClient ollamaClient;

	@Autowired
	AnalysisJob analysisJob;

	@Autowired
	ManualAnalysisMode manualMode;

	@Autowired
	ReviewAnalysisRepository analysisRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	/** 요청 순서대로 받은 리뷰 묶음(사용자 메시지) */
	List<String> requests = new ArrayList<>();

	@BeforeEach
	void setUp() {
		analysisRepository.deleteAllInBatch();
		reviewRepository.deleteAllInBatch();
		gameRepository.deleteAllInBatch();

		Game top = Game.register(100L);
		top.rankInStore(1, NOW);
		Game outside = Game.register(200L);
		gameRepository.saveAll(List.of(outside, top));
		reviewRepository.saveAll(List.of(
				review(outside, "B-votes-90", 90),
				review(top, "A-votes-5", 5),
				review(top, "A-votes-50", 50),
				review(top, "A-votes-20", 20)));
		jdbcTemplate.update("update review set in_box = true");   // 분석은 박스 안 리뷰만 한다

		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			String message = invocation.getArgument(1);
			requests.add(message);
			return allStoryPositive(message.split("Review \\d+:").length - 1);
		});
	}

	@Test
	void TOP_순위가_높은_게임의_도움이_됨_많은_리뷰부터_묶어서_분석한다() {
		AnalysisJob.Run run = analysisJob.run("테스트", LATER, Integer.MAX_VALUE);
		AnalysisJob.Result result = run.current();

		assertThat(run.next()).isEmpty();   // 다음 버전을 설정하지 않으면 지금 버전만 돈다

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(4, 0, 0, AnalysisJob.StopReason.DONE, Duration.ZERO));
		assertThat(requests).containsExactly(
				"Review 1:\nA-votes-50\n\nReview 2:\nA-votes-20",
				"Review 1:\nA-votes-5\n\nReview 2:\nB-votes-90");
		assertThat(jdbcTemplate.queryForList("""
				SELECT r.content, a.status, a.model_name, a.prompt_version, s.aspect, s.value
				FROM review_analysis a JOIN review r ON r.id = a.review_id
				JOIN review_aspect s ON s.analysis_id = a.id
				WHERE r.content = 'A-votes-50'
				""")).containsExactly(Map.of("content", "A-votes-50", "status", "SUCCESS", "model_name", "qwen3.5:27b",
				"prompt_version", "aspect-v4", "aspect", "story", "value", "positive"));
	}

	@Test
	void 새_게임을_먼저_하고_그다음_새_리뷰와_수정된_리뷰를_도움순으로_받은_리뷰보다_먼저_한다() {
		// TOP 게임은 이미 분석이 있어 새 게임이 아니다. 순위 밖 게임 B 는 분석이 0건인 새 게임
		analyzed("A-votes-50");
		jdbcTemplate.update("update review set recent_fetched = true where steam_review_id = 'A-votes-5'");

		analysisJob.run("테스트", LATER, Integer.MAX_VALUE);

		// ① B(새 게임) ② A-votes-5(최신순으로 받음) ③ A-votes-20(도움이 됨 순으로만 받음)
		assertThat(requests).containsExactly(
				"Review 1:\nB-votes-90\n\nReview 2:\nA-votes-5",
				"Review 1:\nA-votes-20");
	}

	@Test
	void Steam_에서_수정된_리뷰는_새_리뷰와_같은_순위다() {
		analyzed("A-votes-50");
		analyzed("B-votes-90");
		jdbcTemplate.update("update review set steam_updated_at = written_at + interval '1 day'"
				+ " where steam_review_id = 'A-votes-5'");

		analysisJob.run("테스트", LATER, Integer.MAX_VALUE);

		assertThat(requests).containsExactly("Review 1:\nA-votes-5\n\nReview 2:\nA-votes-20");
	}

	@Test
	void 박스_밖_리뷰는_분석하지_않고_남은_수에도_세지_않는다() {
		jdbcTemplate.update("update review set in_box = false where steam_review_id = 'A-votes-50'");

		AnalysisJob.Result result = analysisJob.run("테스트", LATER, Integer.MAX_VALUE).current();

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(3, 0, 0, AnalysisJob.StopReason.DONE, Duration.ZERO));
		assertThat(String.join("", requests)).doesNotContain("A-votes-50");
	}

	@Test
	void 이미_분석한_리뷰는_다시_분석하지_않는다() {
		analysisJob.run("첫 실행", LATER, Integer.MAX_VALUE);
		requests.clear();

		AnalysisJob.Result again = analysisJob.run("두번째", LATER, Integer.MAX_VALUE).current();

		assertThat(again.succeeded()).isZero();
		assertThat(requests).isEmpty();
		assertThat(analysisRepository.count()).isEqualTo(4);
	}

	@Test
	void 프롬프트_버전이_바뀌면_다시_분석_대상이다() {
		analysisJob.run("첫 실행", LATER, Integer.MAX_VALUE);

		assertThat(analysisRepository.countPending("aspect-v4")).isZero();
		assertThat(analysisRepository.countPending("aspect-v5")).isEqualTo(4);
	}

	@Test
	void 설정으로는_수동_분석_앱이_되지_않는다() {
		assertThat(manualMode.active()).isFalse();
	}

	@Test
	void 수동_분석은_마감과_건수_상한_없이_남은_리뷰_0건까지_한다() {
		AnalysisJob.Result result = analysisJob.runManual("수동 실행", AnalysisJob.NO_DEADLINE, Integer.MAX_VALUE);

		assertThat(result.stopReason()).isEqualTo(AnalysisJob.StopReason.DONE);
		assertThat(result.succeeded()).isEqualTo(4);
		assertThat(result.remaining()).isZero();
	}

	@Test
	void 최대_건수까지만_분석한다() {
		AnalysisJob.Result result = analysisJob.runManual("시험 실행", LATER, 3);

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(3, 0, 1, AnalysisJob.StopReason.LIMIT, Duration.ZERO));
		assertThat(requests).hasSize(2);   // 3건을 읽어 2건 + 1건
	}

	@Test
	void 마감이_지났으면_분석하지_않고_남겨_둔다() {
		AnalysisJob.Result result = analysisJob.run("늦은 실행", NOW, Integer.MAX_VALUE).current();

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(0, 0, 4, AnalysisJob.StopReason.DEADLINE, Duration.ZERO));
		assertThat(mockingDetails(ollamaClient).getInvocations()).isEmpty();
	}

	@Test
	void Ollama에_요청할_수_없으면_멈추고_실패로_기록하지_않는다() {
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt()))
				.willThrow(new OllamaUnavailableException("연결 거부", null));

		AnalysisJob.Result result = analysisJob.run("테스트", LATER, Integer.MAX_VALUE).current();

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(0, 0, 4, AnalysisJob.StopReason.ERROR, Duration.ZERO));
		assertThat(analysisRepository.count()).isZero();
	}

	@Test
	void 한_건만_보내도_형식이_어긋나는_리뷰는_FAILED로_기록하고_집계_대상에서_뺀다() {
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			String message = invocation.getArgument(1);
			return message.contains("A-votes-20") ? chatResponse("not json")
					: allStoryPositive(message.split("Review \\d+:").length - 1);
		});

		AnalysisJob.Result result = analysisJob.run("테스트", LATER, Integer.MAX_VALUE).current();

		assertThat(result).usingRecursiveComparison().ignoringFields("elapsed")
				.isEqualTo(new AnalysisJob.Result(3, 1, 0, AnalysisJob.StopReason.DONE, Duration.ZERO));
		assertThat(jdbcTemplate.queryForObject("""
				SELECT a.status FROM review_analysis a JOIN review r ON r.id = a.review_id WHERE r.content = 'A-votes-20'
				""", String.class)).isEqualTo("FAILED");
	}

	@Test
	void 리뷰를_지우면_분석_결과와_항목도_함께_지워진다() {
		analysisJob.run("테스트", LATER, Integer.MAX_VALUE);

		// 보관 기간 정리와 같은 SQL DELETE
		jdbcTemplate.update("DELETE FROM review WHERE written_at < ?", java.sql.Timestamp.from(NOW));

		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM review_analysis", Long.class)).isZero();
		assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM review_aspect", Long.class)).isZero();
	}

	/** 이 버전으로 이미 분석한 리뷰로 만든다 */
	private void analyzed(String steamReviewId) {
		jdbcTemplate.update("insert into review_analysis (review_id, model_name, prompt_version, status, analyzed_at)"
				+ " select id, 'test', 'aspect-v4', 'SUCCESS', now() from review where steam_review_id = ?", steamReviewId);
	}

	private static Review review(Game game, String content, int votesUp) {
		return Review.of(game, content, "koreana", true, content, 60, votesUp, NOW.minusSeconds(86400), null, NOW);
	}
}
