package io.github.githubpse.reviewanalyzer.analysis.service;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.allStoryPositive;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.chatResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.client.OllamaClient;
import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpecs;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 다음 버전(aspect-test)을 설정했을 때 정기 분석이 한 잠금 안에서 지금 버전(aspect-v4) → 다음 버전 순서로 돌고,
 * 건수 상한을 두 버전이 나눠 쓰며, 지금 버전이 멈추면 다음 버전은 돌지 않는지 확인한다.
 * 박스 안 리뷰 4건, 묶음 크기 2건. 예전 버전 자동 삭제를 켜 두어도 다음 버전이 있으면 지우지 않아야 한다.
 */
@SpringBootTest(properties = {
		"steam.collect.enabled=false",
		"analysis.enabled=false",
		"analysis.batch-size=2",
		"analysis.next-prompt-version=aspect-test",
		"analysis.old-versions.auto-delete=true"
})
@Import(TestcontainersConfiguration.class)
class AnalysisJobNextVersionTest {

	static final Instant NOW = Instant.parse("2026-12-25T17:00:00Z");
	static final Instant LATER = NOW.plusSeconds(3600);

	@TestBean
	Clock clock;

	static Clock clock() {
		return Clock.fixed(NOW, ZoneOffset.UTC);
	}

	@TestBean
	AnalysisSpecs analysisSpecs;

	static AnalysisSpecs analysisSpecs() {
		return AnalysisFixtures.specs();
	}

	@MockitoBean
	OllamaClient ollamaClient;

	@Autowired
	AnalysisJob analysisJob;

	@Autowired
	ReviewAnalysisRepository analysisRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	AnalysisLock analysisLock;

	/** 요청 순서대로 받은 지시문의 버전(v4 또는 test) */
	List<String> requestedVersions = new ArrayList<>();

	@BeforeEach
	void setUp() {
		analysisRepository.deleteAllInBatch();
		reviewRepository.deleteAllInBatch();
		gameRepository.deleteAllInBatch();

		Game game = Game.register(300L);
		game.rankInStore(1, NOW);
		gameRepository.save(game);
		reviewRepository.saveAll(List.of(review(game, "r-1"), review(game, "r-2"), review(game, "r-3"),
				review(game, "r-4")));
		jdbcTemplate.update("update review set in_box = true");
		// 예전 버전(aspect-v3) 분석 1건. 자동 삭제가 켜져 있어도 다음 버전이 있으면 남아야 한다
		jdbcTemplate.update("insert into review_analysis (review_id, model_name, prompt_version, status, analyzed_at)"
				+ " select id, 'test', 'aspect-v3', 'SUCCESS', now() from review where steam_review_id = 'r-1'");

		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			String system = invocation.getArgument(0);
			String message = invocation.getArgument(1);
			requestedVersions.add(system.startsWith("Test prompt") ? "test" : "v4");
			return allStoryPositive(message.split("Review \\d+:").length - 1);
		});
	}

	@Test
	void 지금_버전을_다_끝낸_뒤_다음_버전을_분석하고_둘_다_저장한다() {
		AnalysisJob.Run run = analysisJob.run("수집 뒤", LATER, Integer.MAX_VALUE);

		assertThat(requestedVersions).containsExactly("v4", "v4", "test", "test");
		assertThat(run.current().succeeded()).isEqualTo(4);
		assertThat(run.current().stopReason()).isEqualTo(AnalysisJob.StopReason.DONE);
		AnalysisJob.NextRun next = run.next().orElseThrow();
		assertThat(next.version()).isEqualTo("aspect-test");
		assertThat(next.ran()).hasValueSatisfying(result -> {
			assertThat(result.succeeded()).isEqualTo(4);
			assertThat(result.stopReason()).isEqualTo(AnalysisJob.StopReason.DONE);
		});
		assertThat(next.total().pending()).isZero();
		assertThat(next.switchable()).isTrue();
		assertThat(count("aspect-v4")).isEqualTo(4);
		assertThat(count("aspect-test")).isEqualTo(4);
		assertThat(count("aspect-v3")).isEqualTo(1);   // 다음 버전이 있으면 자동 삭제도 하지 않는다
	}

	@Test
	void 건수_상한은_두_버전_합계이고_지금_버전이_먼저_쓴다() {
		AnalysisJob.Run run = analysisJob.run("수집 뒤", LATER, 6);

		assertThat(run.current().succeeded()).isEqualTo(4);
		AnalysisJob.Result next = run.next().flatMap(AnalysisJob.NextRun::ran).orElseThrow();
		assertThat(next.succeeded()).isEqualTo(2);
		assertThat(next.stopReason()).isEqualTo(AnalysisJob.StopReason.LIMIT);
		assertThat(run.next().get().total().pending()).isEqualTo(2);
		assertThat(run.next().get().switchable()).isFalse();
	}

	@Test
	void 지금_버전이_상한을_다_쓰면_다음_버전은_그날_돌지_않는다() {
		AnalysisJob.Run run = analysisJob.run("수집 뒤", LATER, 4);

		assertThat(run.current().stopReason()).isEqualTo(AnalysisJob.StopReason.LIMIT);
		AnalysisJob.NextRun next = run.next().orElseThrow();
		assertThat(next.ran()).isEmpty();
		assertThat(next.notRunReason()).isEqualTo("지금 버전 건수");
		assertThat(next.total().pending()).isEqualTo(4);
		assertThat(requestedVersions).containsOnly("v4");
		assertThat(count("aspect-test")).isZero();
	}

	@Test
	void 지금_버전이_오류로_멈추면_다음_버전은_돌지_않는다() {
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt()))
				.willThrow(new OllamaUnavailableException("연결 거부", null));

		AnalysisJob.Run run = analysisJob.run("수집 뒤", LATER, Integer.MAX_VALUE);

		assertThat(run.current().stopReason()).isEqualTo(AnalysisJob.StopReason.ERROR);
		assertThat(run.next().orElseThrow().ran()).isEmpty();
		assertThat(run.next().get().notRunReason()).isEqualTo("지금 버전 오류");
		assertThat(analysisRepository.count()).isEqualTo(1);   // 예전 버전 1건만
	}

	@Test
	void 마감이_지났으면_두_버전_모두_분석하지_않는다() {
		AnalysisJob.Run run = analysisJob.run("수집 뒤", NOW, Integer.MAX_VALUE);

		assertThat(run.current().stopReason()).isEqualTo(AnalysisJob.StopReason.DEADLINE);
		assertThat(run.next().orElseThrow().notRunReason()).isEqualTo("지금 버전 상한");
		assertThat(requestedVersions).isEmpty();
	}

	@Test
	void 건수를_정한_수동_분석은_다음_버전만_그만큼_분석한다() {
		AnalysisJob.Result result = analysisJob.runManual("수동 실행", AnalysisJob.NO_DEADLINE, 3);

		assertThat(result.succeeded()).isEqualTo(3);
		assertThat(requestedVersions).containsOnly("test");
		assertThat(count("aspect-v4")).isZero();
		assertThat(count("aspect-test")).isEqualTo(3);
	}

	@Test
	void 수동_분석은_도는_동안_박스에_새로_든_리뷰도_이어서_하고_남음_0에서_끝난다() {
		Review late = reviewRepository.save(review(gameRepository.findAll().getFirst(), "r-late"));   // 아직 박스 밖
		AtomicBoolean collected = new AtomicBoolean();
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			if (collected.compareAndSet(false, true)) {   // 첫 요청 중에 수집이 돌아 새 리뷰가 박스에 든다
				jdbcTemplate.update("update review set in_box = true where id = ?", late.getId());
			}
			String message = invocation.getArgument(1);
			return allStoryPositive(message.split("Review \\d+:").length - 1);
		});

		AnalysisJob.Result result = analysisJob.runManual("수동 실행", AnalysisJob.NO_DEADLINE, Integer.MAX_VALUE);

		assertThat(result.stopReason()).isEqualTo(AnalysisJob.StopReason.DONE);
		assertThat(result.succeeded()).isEqualTo(5);
		assertThat(result.remaining()).isZero();
	}

	@Test
	void 계속_실패하는_리뷰는_FAILED로_한_번_기록하고_다시_시도하지_않아_수동_분석이_끝난다() {
		AtomicInteger r2Requests = new AtomicInteger();
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			String message = invocation.getArgument(1);
			if (message.contains("r-2")) {
				r2Requests.incrementAndGet();
				return chatResponse("not json");   // r-2 가 든 요청은 항상 형식이 깨진다
			}
			return allStoryPositive(message.split("Review \\d+:").length - 1);
		});

		AnalysisJob.Result result = analysisJob.runManual("수동 실행", AnalysisJob.NO_DEADLINE, Integer.MAX_VALUE);

		assertThat(result.stopReason()).isEqualTo(AnalysisJob.StopReason.DONE);
		assertThat(result.succeeded()).isEqualTo(3);
		assertThat(result.failed()).isEqualTo(1);
		assertThat(result.remaining()).isZero();   // FAILED 행도 분석한 것으로 친다
		assertThat(r2Requests).hasValue(2);        // 2건 묶음 1번 + 나눠서 1건 1번

		AnalysisJob.Result again = analysisJob.runManual("수동 실행", AnalysisJob.NO_DEADLINE, Integer.MAX_VALUE);

		assertThat(again.succeeded() + again.failed()).isZero();   // 다시 띄워도 그 리뷰를 다시 요청하지 않는다
		assertThat(r2Requests).hasValue(2);
	}

	@Test
	void 수동_분석이_잠금을_잡고_있으면_정기_분석은_건너뛰고_다음_버전_남은_수를_남긴다() {
		try (AnalysisLock.Held ignored = analysisLock.tryAcquire().orElseThrow()) {
			AnalysisJob.Run run = analysisJob.run("수집 뒤", LATER, Integer.MAX_VALUE);

			assertThat(run.current().stopReason()).isEqualTo(AnalysisJob.StopReason.SKIPPED);
			AnalysisJob.NextRun next = run.next().orElseThrow();
			assertThat(next.ran()).isEmpty();
			assertThat(next.notRunReason()).isEqualTo("다른 분석 실행 중");
			assertThat(next.total().pending()).isEqualTo(4);
		}
		assertThat(requestedVersions).isEmpty();
	}

	@Test
	void 다음_버전이_있으면_수동_삭제도_하지_않는다() {
		analysisJob.run("수집 뒤", LATER, Integer.MAX_VALUE);

		assertThat(analysisJob.deleteOldVersions("수동")).hasValueSatisfying(result -> {
			assertThat(result.deleted()).isZero();
			assertThat(result.skipReason()).isEqualTo("다음 버전 aspect-test 분석 중");
		});
		assertThat(count("aspect-v3")).isEqualTo(1);
	}

	private long count(String version) {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM review_analysis WHERE prompt_version = ?", Long.class,
				version);
	}

	private static Review review(Game game, String id) {
		return Review.of(game, id, "koreana", true, id, 60, 0, NOW.minusSeconds(86400), null, NOW);
	}
}
