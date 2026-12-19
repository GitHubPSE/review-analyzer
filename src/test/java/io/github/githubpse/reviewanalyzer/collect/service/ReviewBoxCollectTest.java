package io.github.githubpse.reviewanalyzer.collect.service;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.collect.client.ReviewSort;
import io.github.githubpse.reviewanalyzer.collect.client.SteamClient;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

/**
 * 리뷰 박스(도움이 됨 순 칸 + 최신순 칸)를 날짜를 넘겨 가며 채우는 흐름을 확인한다.
 * 박스를 작게(도움 2 + 최신 3 = 5), 최신순 하루 상한을 2건으로 잡는다. 게임은 엘든 링 하나다.
 */
@SpringBootTest(properties = {
		"steam.collect.enabled=false",
		"steam.collect.top-games=1",
		"steam.collect.free-max-rank=1",
		"steam.collect.page-size=3",
		"steam.collect.max-rank=3",
		"steam.collect.excluded-app-ids=999777",
		"steam.request-interval=0s",
		"steam.collect.review.helpful-slot=2",
		"steam.collect.review.recent-slot=3",
		"steam.collect.review.recent-daily-cap=2",
		"steam.collect.review.helpful-weekday-split=false",
		"steam.collect.review.quality.min-length.koreana=5",
		"steam.collect.review.quality.min-length.english=10"
})
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class ReviewBoxCollectTest {

	static final long APP = 1245620L;
	static final Instant DAY1 = Instant.parse("2026-11-14T15:30:00Z");
	static final MovableClock CLOCK = new MovableClock();

	@TestBean
	Clock clock;

	static Clock clock() {
		return CLOCK;
	}

	@MockitoBean
	SteamClient steamClient;

	@Autowired
	CollectJob collectJob;

	@Autowired
	GameRepository gameRepository;

	@Autowired
	GamePriceHistoryRepository priceHistoryRepository;

	@Autowired
	ReviewRepository reviewRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		CLOCK.now = DAY1;
		reviewRepository.deleteAllInBatch();
		priceHistoryRepository.deleteAllInBatch();
		jdbcTemplate.update("DELETE FROM game_genre");
		jdbcTemplate.update("DELETE FROM game_category");
		gameRepository.deleteAllInBatch();
		gameRepository.save(Game.register(APP));
		givenStore(APP);
		given(steamClient.fetchAppDetails(APP)).willReturn(read("appdetails_1245620.json"));
		given(steamClient.fetchReviews(anyLong(), anyString(), any(), any(), anyString(), anyInt()))
				.willReturn(page("koreana", "*"));
		given(steamClient.fetchReviewSummary(anyLong(), any())).willReturn(read("review_summary_all.json"));
		given(steamClient.blockStats()).willReturn(new SteamClient.BlockStats(0, Duration.ZERO));
	}

	@Test
	void 새_게임은_첫날_상한_없이_박스를_채우고_다음날은_하루_상한까지만_새_리뷰를_받는다(CapturedOutput output) {
		givenDay1();

		collectJob.run();

		assertThat(box()).containsExactlyInAnyOrder("h1", "h2", "r3", "r2", "r1");

		// 둘째 날: 새 리뷰 3건 중 상한 2건(r5, r45)만 받고 r4x 는 건너뛴다
		nextDay();
		givenRecent("koreana", "*", "*", review("r5", 500), review("r45", 400), review("r4x", 350), review("r3", 300),
				review("r2", 200));

		collectJob.run();

		// 최신순 칸 3 = r5, r45, r3. 밀려난 r2·r1 은 DB 에 남고 박스 밖으로 나간다
		assertThat(box()).containsExactlyInAnyOrder("h1", "h2", "r5", "r45", "r3");
		assertThat(all()).containsKeys("r1", "r2").doesNotContainKey("r4x");
		assertThat(output).contains("[collect] 최신순 하루 상한 도달 appId=1245620 언어=koreana 상한=2건")
				.contains("최신순멈춤=koreana:하루상한,english:안받음");

		// 셋째 날: 기준 시각(r5, 500)보다 오래된 r45 에서 멈춘다. 건너뛴 r4x 는 다시 받지 않는다
		nextDay();
		givenRecent("koreana", "*", "*", review("r6", 600), review("r5", 500), review("r45", 400), review("r4x", 350));

		collectJob.run();

		assertThat(all()).hasSize(8).doesNotContainKey("r4x");   // h1 h2 r1 r2 r3 r45 r5 r6
		assertThat(box()).containsExactlyInAnyOrder("h1", "h2", "r6", "r5", "r45");
		assertThat(output).contains("최신순멈춤=koreana:가진리뷰,english:안받음");
	}

	@Test
	void 최신순은_기준_시각보다_오래된_리뷰를_만나면_가진리뷰로_멈춘다(CapturedOutput output) {
		givenDay1();
		collectJob.run();
		nextDay();
		// 기준 시각(r3, 300)과 같은 초에 쓴 새 리뷰 r4 도 받고, 더 오래된 r2 에서 멈춘다
		givenRecent("koreana", "*", "*", review("r7", 400), review("r4", 300), review("r2", 200), review("r0", 50));

		collectJob.run();

		assertThat(all()).containsKey("r4").doesNotContainKey("r0");
		assertThat(box()).containsExactlyInAnyOrder("h1", "h2", "r7", "r4", "r3");
		assertThat(output).contains("최신순멈춤=koreana:가진리뷰,english:안받음");
	}

	@Test
	void 한국어로_최신순_칸이_안_차면_영어로_채우고_차면_영어는_요청하지_않는다(CapturedOutput output) {
		givenHelpful("koreana", review("h1", 10), review("h2", 20));
		givenRecent("koreana", "*", "*", review("r3", 300));
		givenRecent("english", "*", "*", englishReview("e1", 250), englishReview("e2", 240), englishReview("e3", 230));

		collectJob.run();

		// 한국어 1건 → 남은 2칸을 영어로
		assertThat(box()).containsExactlyInAnyOrder("h1", "h2", "r3", "e1", "e2");
		assertThat(output).contains("최신순멈춤=koreana:끝,english:칸참");

		nextDay();
		givenRecent("koreana", "*", "*", review("r8", 500), review("r9", 400), review("r3", 300));

		collectJob.run();

		// 한국어 1 + 새 2 = 3 으로 칸이 차서 영어는 요청하지 않는다(영어 기준 시각도 그대로)
		verify(steamClient, times(1)).fetchReviews(eq(APP), eq("english"), eq(ReviewSort.RECENT), any(), anyString(),
				anyInt());
		assertThat(box()).containsExactlyInAnyOrder("h1", "h2", "r8", "r9", "r3");
		assertThat(output).contains("최신순멈춤=koreana:끝,english:안받음");
	}

	@Test
	void 첫날_최신순이_칸을_채우면_박스에_못_들어갈_도움이_됨_순_뒷순위는_저장하지_않는다() {
		givenHelpful("koreana", review("h1", 10), review("h2", 20), review("h3", 30), review("h4", 40), review("h5", 50));
		givenRecent("koreana", "*", "*", review("r3", 300), review("r2", 200), review("r1", 100));

		collectJob.run();

		// 박스 5 = 도움 2 + 최신 3. 도움순은 5건까지 받았지만 h3~h5 는 박스에 못 들어가 버린다
		assertThat(all()).containsOnlyKeys("h1", "h2", "r3", "r2", "r1");
		assertThat(box()).hasSize(5);
	}

	@Test
	void 첫날_두_칸에_겹친_리뷰만큼은_도움이_됨_순을_더_남긴다() {
		givenHelpful("koreana", review("h1", 10), review("h2", 20), review("r3", 300), review("h4", 40), review("h5", 50));
		givenRecent("koreana", "*", "*", review("r3", 300), review("r2", 200), review("r1", 100));

		collectJob.run();

		// r3 이 두 칸에 겹쳐 도움순을 3건(h1 h2 r3) 남기고, 박스는 5건이 다 찬다
		assertThat(all()).containsOnlyKeys("h1", "h2", "r3", "r2", "r1");
		assertThat(box()).hasSize(5);
	}

	@Test
	void 두_칸에_겹친_리뷰는_목표에_세지_않아_빈자리를_다른_리뷰로_채운다() {
		// 리뷰가 적은 새 게임: 도움이 됨 순 3건 중 2건(r3, r2)이 최신순에도 나온다
		givenHelpful("koreana", review("h1", 10), review("r3", 300), review("r2", 200));
		givenRecent("koreana", "*", "*", review("r3", 300), review("r2", 200), review("r1", 100), review("r0", 50),
				review("rm", 40));

		collectJob.run();

		// 겹친 r3·r2 를 최신순 목표(3)에 세면 박스가 4건(h1 r3 r2 r1)에서 멈춘다. 세지 않으니 r0 까지 채워 5건이 된다
		assertThat(box()).containsExactlyInAnyOrder("h1", "r3", "r2", "r1", "r0");
		// 최신순 목표는 도움순 수(3)로 잡아 겹침만큼 1건(rm)을 더 받지만, 박스 밖이라 저장하지 않는다
		assertThat(all()).containsOnlyKeys("h1", "r3", "r2", "r1", "r0");
	}

	@Test
	void 첫날_박스에_못_드는_최신순_리뷰도_저장하지_않는다() {
		// 도움순 5건 중 r3·r2 가 최신순에도 나와 최신순 목록이 목표(3)보다 많은 5건이 된다
		givenHelpful("koreana", review("h1", 10), review("r3", 300), review("r2", 200), review("h4", 40), review("h5", 50));
		givenRecent("koreana", "*", "*", review("r3", 300), review("r2", 200), review("r1", 100), review("r0", 50),
				review("rm", 40));

		collectJob.run();

		// 박스 5 = 도움 h1 r3 + 최신 r3 r2 r1 + 남는 자리 h4. r0·rm 은 박스 밖이라 저장하지 않는다
		assertThat(box()).containsExactlyInAnyOrder("h1", "r3", "r2", "r1", "h4");
		assertThat(all()).containsOnlyKeys("h1", "r3", "r2", "r1", "h4");
	}

	@Test
	void DB에_있는_도움순과_겹친_최신순은_한국어_칸에_세지_않아_영어로_채운다(CapturedOutput output) {
		// 첫날: r3 은 도움순·최신순 둘 다. 영어 리뷰는 아직 없어 박스는 3건(h1 r3 r2)
		givenHelpful("koreana", review("h1", 10), review("r3", 300));
		givenRecent("koreana", "*", "*", review("r3", 300), review("r2", 200));
		collectJob.run();
		assertThat(box()).containsExactlyInAnyOrder("h1", "r3", "r2");

		// 둘째 날: 한국어 새 리뷰 r5 1건, 영어 리뷰가 생겼다
		nextDay();
		givenRecent("koreana", "*", "*", review("r5", 500), review("r2", 200));
		givenRecent("english", "*", "*", englishReview("e1", 250), englishReview("e2", 240), englishReview("e3", 230));

		collectJob.run();

		// 최신순 칸 3 중 한국어는 겹침 r3 을 빼면 r5 r2 두 건이라 영어 1건을 받는다
		assertThat(box()).containsExactlyInAnyOrder("h1", "r3", "r5", "r2", "e1");
		assertThat(output).contains("최신순멈춤=koreana:가진리뷰,english:칸참");
	}

	@Test
	void DB에_있는_최신순과_겹친_도움순은_도움순_목표에_세지_않는다() {
		givenDay1();
		collectJob.run();

		// 8일 뒤 도움이 됨 순 차례: r3 이 도움순 2위로 올라왔다. 새 최신순 리뷰는 없다
		CLOCK.now = DAY1.plus(Duration.ofDays(8));
		givenHelpful("koreana", review("h1", 10), review("r3", 300), review("h2", 20), review("h3", 30));
		givenRecent("koreana", "*", "*", review("r2", 200));

		collectJob.run();

		// r3 은 이미 최신순 칸에 있어 도움순 목표(2)에 세지 않고 h2 까지 받는다
		assertThat(box()).containsExactlyInAnyOrder("h1", "r3", "h2", "r2", "r1");
	}

	@Test
	void 도움이_됨_순이_모자라면_남는_자리를_최신순으로_채운다() {
		givenHelpful("koreana", review("h1", 10));
		givenRecent("koreana", "*", "*", review("r4", 400), review("r3", 300), review("r2", 200), review("r1", 100),
				review("r0", 50));

		collectJob.run();

		// 도움 1건뿐이라 최신순 칸 목표는 5 - 1 = 4
		assertThat(box()).containsExactlyInAnyOrder("h1", "r4", "r3", "r2", "r1");
		assertThat(all()).doesNotContainKey("r0");
	}

	@Test
	void 수정된_리뷰는_본문을_덮어쓰고_예전_분석을_지우며_수정_시각을_모르던_리뷰는_값만_채운다() {
		givenDay1();
		collectJob.run();
		Map<String, Review> day1 = all();
		jdbcTemplate.update("update review set steam_updated_at = null where steam_review_id = 'h2'");
		insertAnalysis(day1.get("h1").getId());
		insertAnalysis(day1.get("h2").getId());
		insertAnalysis(day1.get("r3").getId());

		// 8일 뒤: 도움이 됨 순 차례. h1 은 고쳐졌고, h2 는 수정 시각을 몰랐으며, r3 는 도움이 됨 수만 늘었다
		CLOCK.now = DAY1.plus(Duration.ofDays(8));
		givenHelpful("koreana",
				review("h1", 10).replace("\"timestamp_updated\":10", "\"timestamp_updated\":900")
						.replace("보스 패턴 익히는 재미", "패치 후 훨씬 쾌적해요"),
				review("h2", 20).replace("보스 패턴 익히는 재미", "다른 본문이 와도 덮어쓰지 않음"));
		givenRecent("koreana", "*", "*", review("r3", 300).replace("\"votes_up\":1", "\"votes_up\":42"));

		collectJob.run();

		Map<String, Review> after = all();
		assertThat(after.get("h1").getContent()).isEqualTo("패치 후 훨씬 쾌적해요");
		assertThat(after.get("h1").getSteamUpdatedAt()).isEqualTo(Instant.ofEpochSecond(900));
		assertThat(after.get("h2").getContent()).isEqualTo("보스 패턴 익히는 재미");
		assertThat(after.get("h2").getSteamUpdatedAt()).isEqualTo(Instant.ofEpochSecond(20));
		assertThat(after.get("r3").getVotesUp()).isEqualTo(42);
		assertThat(after.get("h1").getCollectedAt()).isEqualTo(DAY1);
		assertThat(analyzedReviewIds()).containsExactlyInAnyOrder(day1.get("h2").getId(), day1.get("r3").getId());
	}

	@Test
	void 다시_받았는데_품질_기준에_걸린_기존_리뷰는_박스에서_뺀다() {
		givenDay1();
		collectJob.run();

		CLOCK.now = DAY1.plus(Duration.ofDays(8));
		givenHelpful("koreana", review("h1", 10), review("h2", 20)
				.replace("\"timestamp_updated\":20", "\"timestamp_updated\":800")
				.replace("보스 패턴 익히는 재미", "ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ"));

		collectJob.run();

		assertThat(box()).doesNotContain("h2").contains("h1");
		assertThat(all().get("h2").getHelpfulRank()).isNull();
	}

	@Test
	void 순위에서_빠지면_박스를_비우고_첫_페이지가_실패한_날은_박스를_그대로_둔다() {
		givenDay1();
		collectJob.run();

		nextDay();
		given(steamClient.fetchTopSellers(0, 3)).willThrow(new ResourceAccessException("Read timed out"));
		collectJob.run();
		assertThat(box()).hasSize(5);

		nextDay();
		givenStore(730L);
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_paid.json"));
		collectJob.run();
		assertThat(box()).isEmpty();
		assertThat(all()).hasSize(5);   // 리뷰는 보관 정리 전까지 남는다
	}

	@Test
	void 순위_밖에서_돌아온_날은_첫날처럼_상한_없이_박스를_다시_채운다(CapturedOutput output) {
		givenDay1();
		collectJob.run();
		nextDay();
		givenStore(730L);
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_paid.json"));
		collectJob.run();

		nextDay();
		givenStore(APP);
		givenRecent("koreana", "*", "*", review("r9", 900), review("r8", 800), review("r7", 700), review("r3", 300));
		collectJob.run();

		// 상한(2)보다 많은 3건을 받고, 도움이 됨 순은 주기 전이어도 다시 받는다
		assertThat(box()).containsExactlyInAnyOrder("h1", "h2", "r9", "r8", "r7");
		verify(steamClient, times(2)).fetchReviews(eq(APP), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(),
				anyInt());
	}

	@Test
	void 플레이_시간이_거의_없는_게임은_그_게임만_플레이_시간_검사를_생략하고_같은_응답으로_다시_거른다(CapturedOutput output) {
		// 통합 런처 게임처럼 60건 모두 playtime_at_review 가 없다. 그중 하나는 글자 수 미달
		String[] reviews = new String[60];
		for (int i = 0; i < 60; i++) {
			reviews[i] = noPlaytime("w" + i, i == 0 ? "ㅋㅋ" : "보스 패턴 익히는 재미", 1000 - i);
		}
		givenHelpful("koreana", reviews);

		collectJob.run();

		// 생략 판정 뒤 같은 응답으로 다시 걸러 박스 5건을 채운다. Steam 에는 한 번만 요청한다
		assertThat(box()).hasSize(5).doesNotContain("w0");
		assertThat(all().values()).allMatch(r -> r.getPlaytimeAtReview() == null);
		verify(steamClient, times(1)).fetchReviews(eq(APP), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(),
				anyInt());
		assertThat(output).contains("플레이검사생략=true 플레이시간없음=60/60(받은리뷰)")
				.contains("플레이없음=0(0%)").contains("글자수=1(2%)");
	}

	@Test
	void 보통_게임은_표본이_적으면_플레이_시간_검사를_그대로_한다(CapturedOutput output) {
		givenDay1();

		collectJob.run();

		assertThat(output).contains("플레이검사생략=false 플레이시간없음=표본부족");
	}

	// ---- 준비 ----

	/** 첫날 응답: 도움이 됨 순 h1·h2, 최신순 r3·r2·r1 */
	private void givenDay1() {
		givenHelpful("koreana", review("h1", 10), review("h2", 20));
		givenRecent("koreana", "*", "*", review("r3", 300), review("r2", 200), review("r1", 100));
	}

	private void nextDay() {
		CLOCK.now = CLOCK.now.plus(Duration.ofDays(1));
	}

	private void givenHelpful(String language, String... reviews) {
		given(steamClient.fetchReviews(eq(APP), eq(language), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt()))
				.willReturn(page(language, "*", reviews));
	}

	private void givenRecent(String language, String cursor, String nextCursor, String... reviews) {
		given(steamClient.fetchReviews(eq(APP), eq(language), eq(ReviewSort.RECENT), any(), eq(cursor), anyInt()))
				.willReturn(page(language, nextCursor, reviews));
	}

	/** 작성 시각(epoch 초)을 정한 한국어 리뷰. 수정 시각은 작성 시각과 같다 */
	private static String review(String id, long writtenAt) {
		return item(id, "koreana", "보스 패턴 익히는 재미", writtenAt);
	}

	/** 작성 시점 플레이 시간이 없는 리뷰(author 에 playtime_at_review 없음) */
	private static String noPlaytime(String id, String content, long writtenAt) {
		return item(id, "koreana", content, writtenAt).replace("\"playtime_at_review\":600", "\"playtime_forever\":0");
	}

	private static String englishReview(String id, long writtenAt) {
		return item(id, "english", "Learning boss patterns is fun", writtenAt);
	}

	private static String item(String id, String language, String content, long writtenAt) {
		return """
				{"recommendationid":"%s","author":{"playtime_at_review":600},"language":"%s","review":"%s",
				"timestamp_created":%d,"timestamp_updated":%d,"voted_up":true,"votes_up":1}"""
				.formatted(id, language, content, writtenAt, writtenAt);
	}

	private static String page(String language, String nextCursor, String... reviews) {
		return """
				{"response":{"query_summary":{"num_reviews":%d},"reviews":[%s],"cursor":"%s"}}"""
				.formatted(reviews.length, String.join(",", reviews), nextCursor);
	}

	private void givenStore(long... appIds) {
		StringBuilder rows = new StringBuilder();
		for (long appId : appIds) {
			rows.append("<a href=\\\"https://store/app/%d/\\\" data-ds-appid=\\\"%d\\\" class=\\\"search_result_row\\\"></a>"
					.formatted(appId, appId));
		}
		// 앞에서 예외로 정해 둔 응답도 바꿀 수 있게 willReturn().given() 형태로 쓴다
		willReturn("{\"success\":1,\"results_html\":\"%s\",\"total_count\":%d}".formatted(rows, appIds.length))
				.given(steamClient).fetchTopSellers(0, 3);
	}

	private void insertAnalysis(long reviewId) {
		jdbcTemplate.update("insert into review_analysis (review_id, model_name, prompt_version, status, analyzed_at)"
				+ " values (?, 'test', 'v-test', 'SUCCESS', ?)", reviewId, Timestamp.from(DAY1));
	}

	private List<Long> analyzedReviewIds() {
		return jdbcTemplate.queryForList("select review_id from review_analysis", Long.class);
	}

	private Map<String, Review> all() {
		return reviewRepository.findAll().stream().collect(Collectors.toMap(Review::getSteamReviewId, Function.identity()));
	}

	private List<String> box() {
		return reviewRepository.findAll().stream().filter(Review::isInBox).map(Review::getSteamReviewId).toList();
	}

	/** 테스트 안에서 날짜를 넘길 수 있는 시계 */
	static final class MovableClock extends Clock {

		volatile Instant now = DAY1;

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}
}
