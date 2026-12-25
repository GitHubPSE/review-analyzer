package io.github.githubpse.reviewanalyzer.collect.service;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.collect.client.ReviewPurchaseType;
import io.github.githubpse.reviewanalyzer.collect.client.ReviewSort;
import io.github.githubpse.reviewanalyzer.collect.client.SteamClient;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamBlockedException;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.ResourceAccessException;

/**
 * 실제 Steam 호출 없이 샘플 JSON 으로 수집 → 저장 흐름을 검증한다.
 * 기본 상점 순위는 [1245620 엘든 링, 730 CS2], 유료 TOP 게임 수는 2개다. 순위 동작은 아래쪽 테스트에서 따로 확인한다.
 * 순위 페이지는 3줄씩, 무료 게임은 2위 안만, 순위는 6위까지만 보도록 작게 잡는다.
 * 박스를 작게(도움이 됨 2 + 최신 2 = 4) 잡는다. 박스를 날짜별로 채우는 흐름은 ReviewBoxCollectTest 가 확인한다.
 * 리뷰 품질 기준은 짧은 샘플 문장이 통과하도록 낮춰 두고, 품질 기준 테스트에서는 걸러질 리뷰를 따로 준다.
 */
@SpringBootTest(properties = {
		"steam.collect.enabled=false",
		"steam.collect.top-games=2",
		"steam.collect.free-max-rank=2",
		"steam.collect.max-rank=6",
		"steam.collect.page-size=3",
		"steam.collect.excluded-app-ids=999777",   // application.yml 의 실제 제외 목록(431960)을 테스트 값으로 바꾼다
		"steam.request-interval=0s",
		"steam.collect.review.helpful-slot=2",
		"steam.collect.review.recent-slot=2",
		"steam.collect.review.helpful-weekday-split=false",
		"steam.collect.review.quality.min-length.koreana=5",
		"steam.collect.review.quality.min-length.english=10",
		"steam.collect.review.helpful-interval-days=7"
})
@Import(TestcontainersConfiguration.class)
class CollectJobTest {

	/** UTC 15:30 = KST 다음날 00:30. collected_date 는 KST 기준이어야 한다. */
	static final Instant NOW = Instant.parse("2026-11-14T15:30:00Z");
	static final LocalDate KST_TODAY = LocalDate.of(2026, 11, 15);

	@TestBean
	Clock clock;

	/** 순위 시각 테스트에서 수집 도중 시간이 흐르게 한다. 테스트마다 NOW 로 되돌린다 */
	static final MovableClock CLOCK = new MovableClock();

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
		CLOCK.set(NOW);
		reviewRepository.deleteAllInBatch();
		priceHistoryRepository.deleteAllInBatch();
		jdbcTemplate.update("DELETE FROM game_genre");
		jdbcTemplate.update("DELETE FROM game_category");
		gameRepository.deleteAllInBatch();
		gameRepository.saveAll(List.of(Game.register(1245620L), Game.register(730L)));

		// 기본값: 상점 순위 [엘든 링, CS2] + 리뷰 없음 + 전체 언어 요약. 테스트마다 필요한 응답만 덮어쓴다.
		givenStore(1245620L, 730L);
		given(steamClient.fetchReviews(anyLong(), anyString(), any(), any(), anyString(), anyInt()))
				.willReturn(read("reviews_empty.json"));
		given(steamClient.fetchReviewSummary(anyLong(), any())).willReturn(read("review_summary_all.json"));
		given(steamClient.blockStats()).willReturn(new SteamClient.BlockStats(0, Duration.ZERO));
	}

	@Test
	void 새_게임은_도움이_됨_순을_한국어부터_받고_박스가_모자라면_영어로_채운다() {
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 0, 0, false, 1);
		// 요약 알림에 쓰는 값: 완료 로그와 같은 값을 결과로도 돌려준다
		assertThat(result.free()).isZero();
		assertThat(result.blockResponses()).isZero();
		assertThat(result.rankingFromStore()).isTrue();
		assertThat(result.elapsed()).isNotNull();
		assertThat(result.quality().fetched()).isPositive();
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		List<Review> reviews = reviewsOf(eldenRing);

		// 박스 4(도움 2 + 최신 2) 중 최신순이 0건이라 도움이 됨 순으로 4건까지: 한국어 3건 전부 + 영어 1건
		assertThat(reviews).filteredOn(r -> r.getLanguage().equals("koreana"))
				.extracting(Review::getSteamReviewId)
				.containsExactlyInAnyOrder("900000003", "900000011", "900000012");
		assertThat(reviews).filteredOn(r -> r.getLanguage().equals("english"))
				.extracting(Review::getSteamReviewId)
				.containsExactly("800000011");
		assertThat(reviews).allMatch(Review::isInBox);
		// 요약 요청에 딸려 온 리뷰(700000001)는 저장하지 않는다. 새 게임은 최신순도 같은 날 받는다
		assertThat(reviews).extracting(Review::getSteamReviewId).doesNotContain("700000001", "800000012");
		verify(steamClient).fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.RECENT), any(), anyString(), anyInt());

		// 리뷰 요약은 전체 언어 기준
		assertThat(eldenRing.getReviewScore()).isEqualTo(8);
		assertThat(eldenRing.getTotalPositive()).isEqualTo(778687);
		assertThat(eldenRing.getTotalReviews()).isEqualTo(835684);
		assertThat(eldenRing.getLastSyncedAt()).isEqualTo(NOW);
		assertThat(eldenRing.getHelpfulReviewsSyncedAt()).isEqualTo(NOW);

		List<GamePriceHistory> prices = priceHistoryRepository.findByGameIdOrderByCollectedDateDesc(eldenRing.getId());
		assertThat(prices).singleElement().satisfies(price -> {
			assertThat(price.getCollectedDate()).isEqualTo(KST_TODAY);
			assertThat(price.getFinalPrice()).isEqualTo(3240000L);
		});
	}

	@Test
	void 도움이_됨_순은_주기가_지나지_않았으면_리뷰는_받지_않고_요약만_갱신한다() {
		givenEldenRing();
		givenCs2();
		setHelpfulSyncedAt(NOW.minus(Duration.ofDays(3)));

		assertCounts(collectJob.run(), 2, 0, 0, false, 1);

		verify(steamClient, never()).fetchReviews(eq(1245620L), anyString(), eq(ReviewSort.HELPFUL), any(), anyString(),
				anyInt());
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(reviewsOf(eldenRing)).isEmpty();
		assertThat(eldenRing.getTotalReviews()).isEqualTo(835684);
		assertThat(eldenRing.getLastSyncedAt()).isEqualTo(NOW);
		assertThat(eldenRing.getHelpfulReviewsSyncedAt()).isEqualTo(NOW.minus(Duration.ofDays(3)));
	}

	@Test
	void 도움이_됨_순은_주기가_지나면_다시_수집한다() {
		givenEldenRing();
		givenCs2();
		setHelpfulSyncedAt(NOW.minus(Duration.ofDays(7)));

		collectJob.run();

		// 샘플 응답은 다음 커서가 같은 응답을 다시 줘서 한국어는 2페이지까지 본다
		verify(steamClient, atLeastOnce()).fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.HELPFUL), any(),
				anyString(), anyInt());
		verify(steamClient).fetchReviews(eq(1245620L), eq("english"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt());
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getHelpfulReviewsSyncedAt()).isEqualTo(NOW);
	}

	@Test
	void 같은_날_다시_실행해도_가격과_리뷰가_중복_저장되지_않는다() {
		givenEldenRing();
		givenCs2();

		assertCounts(collectJob.run(), 2, 0, 0, false, 1);
		long reviewCount = reviewRepository.count();
		assertCounts(collectJob.run(), 2, 0, 0, false, 1);

		assertThat(priceHistoryRepository.count()).isEqualTo(2);   // 게임당 하루 1행
		assertThat(reviewRepository.count()).isEqualTo(reviewCount).isEqualTo(4);
	}

	@Test
	void 게임이_아닌_앱은_종류만_기록하고_정보_가격_리뷰는_저장하지_않는다() {
		givenEldenRing();
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_application.json"));

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 1, 1, 0, false, 0);
		Game app = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(app.getAppType()).isEqualTo("application");
		assertThat(app.isNonGame()).isTrue();
		assertThat(app.getName()).isNull();
		assertThat(app.getLastSyncedAt()).isNull();
		assertThat(app.getDevelopers()).isNull();
		assertThat(linkCount(app.getId())).isZero();   // 응답에 장르·카테고리가 있어도 저장하지 않는다
		assertThat(priceHistoryRepository.findByGameIdOrderByCollectedDateDesc(app.getId())).isEmpty();
		verify(steamClient, never()).fetchReviews(eq(730L), anyString(), any(), any(), anyString(), anyInt());
		verify(steamClient, never()).fetchReviewSummary(eq(730L), any());
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getAppType()).isEqualTo("game");
	}

	@Test
	void 게임_정보와_함께_개발사_배급사_메타크리틱_장르_카테고리를_저장한다() {
		givenEldenRing();
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_free.json"));

		collectJob.run();

		Game elden = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(elden.getDevelopers()).containsExactly("FromSoftware, Inc.");
		assertThat(elden.getPublishers()).containsExactly("FromSoftware, Inc.", "Bandai Namco Entertainment");
		assertThat(elden.getMetacriticScore()).isEqualTo(94);
		assertThat(genreNames(elden.getId())).containsExactly("액션", "RPG");
		assertThat(categoryIds(elden.getId())).containsExactly(1, 2, 22);
		Game cs2 = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(cs2.getMetacriticScore()).isNull();
		assertThat(categoryIds(cs2.getId())).containsExactly(1, 30, 51);   // 이름이 같아도 id 별로
	}

	@Test
	void 다시_수집하면_장르_연결과_이름을_응답에_맞추고_사라진_필드는_비운다() {
		givenEldenRing();
		collectJob.run();
		Long eldenId = gameRepository.findBySteamAppId(1245620L).orElseThrow().getId();

		CLOCK.set(NOW.plus(Duration.ofDays(1)));
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json")
				.replace("      \"publishers\": [\"FromSoftware, Inc.\", \"Bandai Namco Entertainment\"],\n", "")
				.replace("      \"metacritic\": {\"score\": 94, \"url\": \"https://www.metacritic.com/game/pc/elden-ring\"},\n", "")
				.replace("{\"id\": \"1\", \"description\": \"액션\"}, {\"id\": \"3\", \"description\": \"RPG\"}",
						"{\"id\": \"3\", \"description\": \"롤플레잉\"}, {\"id\": \"25\", \"description\": \"어드벤처\"}")
				.replaceAll("\"categories\": \\[.*\\],\n", ""));
		collectJob.run();

		Game elden = gameRepository.findById(eldenId).orElseThrow();
		assertThat(elden.getDevelopers()).containsExactly("FromSoftware, Inc.");
		assertThat(elden.getPublishers()).isNull();
		assertThat(elden.getMetacriticScore()).isNull();
		assertThat(genreNames(eldenId)).containsExactly("롤플레잉", "어드벤처");
		assertThat(categoryIds(eldenId)).isEmpty();
		// 아무 게임도 쓰지 않게 된 이름표는 남긴다
		assertThat(jdbcTemplate.queryForObject("SELECT name FROM genre WHERE id = 1", String.class)).isEqualTo("액션");
	}

	@Test
	void 스크린샷은_수집할_때마다_통째로_바뀌고_응답에서_없어지면_빈_배열로_저장한다() {
		assertThat(storedScreenshots()).isNull();   // 수집 전
		givenEldenRing();
		collectJob.run();
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getScreenshots())
				.extracting(s -> s.fullUrl().replaceAll(".*/ss_|\\..*", ""))
				.containsExactly("aaa1", "bbb2", "ccc3");

		CLOCK.set(NOW.plus(Duration.ofDays(1)));
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json")
				.replace("ss_aaa1", "ss_ddd4").replaceAll("(?m)^.*ss_(bbb2|ccc3).*\n", "").replace("t=1700000000\"},\n", "t=1700000000\"}\n"));
		collectJob.run();
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getScreenshots())
				.singleElement()
				.satisfies(s -> {
					assertThat(s.thumbnailUrl()).endsWith("/ss_ddd4.600x338.jpg?t=1700000000");
					assertThat(s.fullUrl()).endsWith("/ss_ddd4.1920x1080.jpg?t=1700000000");
				});

		CLOCK.set(NOW.plus(Duration.ofDays(2)));
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json")
				.replaceAll("(?s)\"screenshots\": \\[.*?\\],", ""));
		collectJob.run();
		assertThat(storedScreenshots()).isEqualTo("[]");
	}

	private String storedScreenshots() {
		return jdbcTemplate.queryForObject("SELECT screenshots::text FROM game WHERE steam_app_id = 1245620", String.class);
	}

	@Test
	void 비게임으로_판정된_앱은_다음_실행부터_Steam을_호출하지_않는다() {
		givenEldenRing();
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_application.json"));
		collectJob.run();

		CollectJob.Result second = collectJob.run();

		assertCounts(second, 1, 0, 0, false, 0);
		verify(steamClient, times(1)).fetchAppDetails(730L);
		verify(steamClient, times(2)).fetchAppDetails(1245620L);
	}

	@Test
	void 한_게임의_응답이_깨져도_나머지_게임은_저장된다() {
		givenEldenRing();
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_malformed.json"));

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 1, 0, 1, false, 0);
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(eldenRing.getName()).isEqualTo("ELDEN RING");
		assertThat(eldenRing.getKoreanTextSupported()).isTrue();
		assertThat(eldenRing.getKoreanVoiceSupported()).isFalse();
		assertThat(eldenRing.getReleaseDate()).isEqualTo(LocalDate.of(2022, 2, 24));
		assertThat(reviewsOf(eldenRing)).hasSize(4);

		Game cs2 = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(cs2.getName()).isNull();
		assertThat(cs2.getLastSyncedAt()).isNull();
		verify(steamClient, never()).fetchReviews(eq(730L), anyString(), any(), any(), anyString(), anyInt());
	}

	@Test
	void HTTP_오류가_나도_나머지_게임은_저장된다() {
		given(steamClient.fetchAppDetails(1245620L)).willThrow(new ResourceAccessException("Read timed out"));
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 1, 0, 1, false, 1);
		Game cs2 = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(cs2.getName()).isEqualTo("Counter-Strike 2");
		assertThat(cs2.getLastSyncedAt()).isEqualTo(NOW);
		assertThat(priceHistoryRepository.findByGameIdOrderByCollectedDateDesc(cs2.getId())).hasSize(1);
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getLastSyncedAt()).isNull();
	}

	// ---- 무료 게임 ----

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 순위_안_무료_게임은_리뷰까지_받고_순위를_기록하지만_유료_자리는_세지_않는다(CapturedOutput output) {
		givenStore(730L, 1245620L);
		givenCs2Free();
		givenEldenRing();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 0, 0, false, 1);
		Game cs2 = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(cs2.getFree()).isTrue();
		assertThat(cs2.getStoreRank()).isEqualTo(1);
		assertThat(cs2.getLastSyncedAt()).isEqualTo(NOW);
		assertThat(priceHistoryRepository.findByGameIdOrderByCollectedDateDesc(cs2.getId())).isEmpty();
		verify(steamClient).fetchReviews(eq(730L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt());
		verify(steamClient).fetchReviewSummary(eq(730L), any());
		assertThat(rankOf(1245620L)).isEqualTo(2);
		// 진행률: 무료 게임은 무료 수만 늘고 유료 목표 숫자는 그대로다
		assertThat(output).contains("[collect] [유료 0/2 · 무료 1] 성공 appId=730 ")
				.contains("[collect] [유료 1/2 · 무료 1] 성공 appId=1245620 ");
	}

	@Test
	void 무료_게임은_전체_유료_게임은_Steam_구매_기준으로_리뷰와_요약을_요청한다() {
		givenStore(730L, 1245620L);
		givenCs2Free();
		givenEldenRing();

		collectJob.run();

		// 무료 게임 리뷰는 전부 Steam 외로 분류돼 Steam 구매 기준이면 0건이 된다
		verify(steamClient).fetchReviews(eq(730L), eq("koreana"), eq(ReviewSort.HELPFUL), eq(ReviewPurchaseType.ALL),
				anyString(), anyInt());
		verify(steamClient).fetchReviewSummary(730L, ReviewPurchaseType.ALL);
		verify(steamClient, never()).fetchReviews(eq(730L), anyString(), any(), eq(ReviewPurchaseType.STEAM),
				anyString(), anyInt());
		verify(steamClient).fetchReviews(eq(1245620L), eq("english"), eq(ReviewSort.HELPFUL),
				eq(ReviewPurchaseType.STEAM), anyString(), anyInt());
		verify(steamClient).fetchReviewSummary(1245620L, ReviewPurchaseType.STEAM);
		verify(steamClient, never()).fetchReviewSummary(1245620L, ReviewPurchaseType.ALL);
	}

	@Test
	void 도움순_리뷰를_0건_받으면_수집_완료로_기록하지_않고_다음_실행에_다시_받는다() {
		givenEldenRing();
		givenCs2();   // 리뷰 응답은 기본값(0건)

		CollectJob.Result first = collectJob.run();

		assertThat(first.noReviews()).isEqualTo(1);
		Game cs2 = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(cs2.getHelpfulReviewsSyncedAt()).isNull();
		// 요약·동기화 시각·순위·유료 자리는 리뷰가 있는 게임과 같다
		assertThat(cs2.getLastSyncedAt()).isEqualTo(NOW);
		assertThat(cs2.getTotalReviews()).isNotNull();
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getHelpfulReviewsSyncedAt()).isEqualTo(NOW);

		collectJob.run();

		// 같은 날 다시 돌려도 0건이었던 게임은 다시 요청하고, 받은 게임은 주기 전이라 요청하지 않는다
		verify(steamClient, times(2)).fetchReviews(eq(730L), eq("english"), eq(ReviewSort.HELPFUL), any(),
				anyString(), anyInt());
		verify(steamClient, times(1)).fetchReviews(eq(1245620L), eq("english"), eq(ReviewSort.HELPFUL), any(),
				anyString(), anyInt());
	}

	@Test
	void is_free가_없으면_유료로_보고_Steam_구매_기준으로_요청한다() {
		givenEldenRing();
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_paid.json")
				.replace("\"is_free\": false,", ""));

		collectJob.run();

		verify(steamClient).fetchReviews(eq(730L), eq("english"), eq(ReviewSort.HELPFUL),
				eq(ReviewPurchaseType.STEAM), anyString(), anyInt());
		verify(steamClient).fetchReviewSummary(730L, ReviewPurchaseType.STEAM);
		verify(steamClient, never()).fetchReviewSummary(730L, ReviewPurchaseType.ALL);
	}

	@Test
	void 주기가_지나_다시_받을_차례에_0건이면_예전_수집_시각을_그대로_둔다() {
		givenEldenRing();
		givenCs2();
		// 엘든 링 리뷰도 0건으로 바꾼다
		givenReviews(1245620L, "koreana", ReviewSort.HELPFUL, "reviews_empty.json");
		givenReviews(1245620L, "english", ReviewSort.HELPFUL, "reviews_empty.json");
		setHelpfulSyncedAt(NOW.minus(Duration.ofDays(7)));

		CollectJob.Result result = collectJob.run();

		assertThat(result.noReviews()).isEqualTo(2);
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(eldenRing.getHelpfulReviewsSyncedAt()).isEqualTo(NOW.minus(Duration.ofDays(7)));
		assertThat(eldenRing.getLastSyncedAt()).isEqualTo(NOW);
	}

	@Test
	void 받은_리뷰가_품질_기준으로_모두_걸러져도_수집_완료로_기록한다() {
		givenEldenRing();
		givenCs2();
		given(steamClient.fetchReviews(eq(730L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt()))
				.willReturn(reviewsJson("koreana", "ko-junk", "ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ"));

		CollectJob.Result result = collectJob.run();

		// 다시 받아도 같은 리뷰가 걸러지므로 0건 재시도 대상이 아니다
		assertThat(result.noReviews()).isZero();
		Game cs2 = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(cs2.getHelpfulReviewsSyncedAt()).isEqualTo(NOW);
		assertThat(reviewsOf(cs2)).isEmpty();
	}

	@Test
	void 게임_번호_무료_범위_밖_무료_게임은_정보만_저장하고_번호를_차지하지_않으며_다음부터는_요청하지_않는다() {
		givenStore(1245620L, 570L, 730L, 1091500L);   // CS2 는 게임 번호 3번째 자리: 무료 범위(2위) 밖
		givenEldenRing();
		givenFreeGame(570L);
		givenCs2Free();
		givenPaidGame(1091500L);

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 3, 1, 0, false, 2);
		Game cs2 = gameRepository.findBySteamAppId(730L).orElseThrow();
		assertThat(cs2.getName()).isEqualTo("Counter-Strike 2");
		assertThat(cs2.getFree()).isTrue();
		assertThat(cs2.getStoreRank()).isNull();
		// 번호를 차지하지 않아 다음 유료 게임이 3위가 된다
		assertThat(rankOf(1091500L)).isEqualTo(3);
		verify(steamClient, never()).fetchReviews(eq(730L), anyString(), any(), any(), anyString(), anyInt());
		verify(steamClient, never()).fetchReviewSummary(eq(730L), any());

		collectJob.run();
		verify(steamClient, times(1)).fetchAppDetails(730L);
		assertThat(rankOf(1091500L)).isEqualTo(3);
	}

	@Test
	void 상점_줄_번호가_무료_범위를_넘어도_게임_번호가_범위_안이면_무료_게임을_넣는다() {
		givenStore(999777L, 431960L, 730L);   // 제외 앱·비게임 뒤 3번째 줄이지만 게임 번호는 1
		given(steamClient.fetchAppDetails(431960L)).willReturn(read("appdetails_431960_application.json"));
		givenCs2Free();

		collectJob.run();

		assertThat(rankOf(730L)).isEqualTo(1);
		verify(steamClient).fetchReviewSummary(730L, ReviewPurchaseType.ALL);
	}

	@Test
	void 한국_가격이_없는_게임은_출시_전이든_아니든_자리를_세지_않는다() {
		givenStore(1422450L, 1245620L, 730L);
		given(steamClient.fetchAppDetails(1422450L)).willReturn("""
				{"1422450":{"success":true,"data":{"type":"game","name":"Deadlock","steam_appid":1422450,
				"is_free":false,"release_date":{"coming_soon":true,"date":"발표 예정"}}}}
				""");
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 1, 0, false, 1);
		Game deadlock = gameRepository.findBySteamAppId(1422450L).orElseThrow();
		assertThat(deadlock.getName()).isEqualTo("Deadlock");
		assertThat(deadlock.getComingSoon()).isTrue();
		assertThat(deadlock.getStoreRank()).isNull();
		verify(steamClient, never()).fetchReviews(eq(1422450L), anyString(), any(), any(), anyString(), anyInt());
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
	}

	@Test
	void 리뷰_응답이_깨지면_해당_게임은_동기화_완료로_기록되지_않는다() {
		givenEldenRing();
		given(steamClient.fetchReviews(eq(1245620L), eq("english"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt()))
				.willReturn(read("reviews_malformed.json"));
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 1, 0, 1, false, 1);
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(eldenRing.getLastSyncedAt()).isNull();
		assertThat(eldenRing.getHelpfulReviewsSyncedAt()).isNull();
		assertThat(reviewRepository.count()).isZero();
	}

	// ---- 상점 순위 ----

	@Test
	void 상점_순서대로_비게임은_건너뛰고_유료_목표_수만큼_수집하고_순위를_기록한다() {
		givenStore(730L, 431960L, 1245620L, 570L);
		givenCs2();
		given(steamClient.fetchAppDetails(431960L)).willReturn(read("appdetails_431960_application.json"));
		givenEldenRing();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 1, 0, false, 1);
		assertThat(rankOf(730L)).isEqualTo(1);
		assertThat(rankOf(1245620L)).isEqualTo(2);
		Game software = gameRepository.findBySteamAppId(431960L).orElseThrow();
		assertThat(software.getAppType()).isEqualTo("application");
		assertThat(software.getStoreRank()).isNull();
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(eldenRing.getStoreRankedAt()).isEqualTo(NOW);
		// 목표 2개를 채웠으므로 4위는 수집하지 않는다
		assertThat(gameRepository.findBySteamAppId(570L)).isEmpty();
		verify(steamClient, never()).fetchAppDetails(570L);
	}

	@Test
	void 유료가_일찍_차도_순위는_최대_순위까지_모두_받은_뒤_수집한다() {
		givenStore(1245620L, 730L, 570L, 440L, 10L, 20L);
		givenEldenRing();
		givenCs2();

		collectJob.run();

		// 첫 페이지에서 유료 2개가 찼어도 둘째 페이지(4~6위)까지 받는다. 수집은 목표 수에서 멈춘다
		verify(steamClient).fetchTopSellers(0, 3);
		verify(steamClient).fetchTopSellers(3, 3);
		verify(steamClient, never()).fetchAppDetails(570L);
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 순위에_같은_앱이_또_나오면_먼저_나온_줄만_남긴다(CapturedOutput output) {
		// 페이지 사이에 순위가 바뀌어 엘든 링이 1위와 4위에 두 번 나온 경우
		givenStore(1245620L, 999777L, 431960L, 1245620L, 730L);
		given(steamClient.fetchAppDetails(431960L)).willReturn(read("appdetails_431960_application.json"));
		givenEldenRing();
		givenCs2();

		collectJob.run();

		verify(steamClient, times(1)).fetchAppDetails(1245620L);
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(output).contains("[collect] 순위 받기 완료 줄=5 중복=1");
	}

	@Test
	void 유료가_목표_수만큼_찰_때까지_다음_페이지를_받는다() {
		// 첫 페이지: 제외 앱, 비게임, 한국 상점에 없음 → 유료 0개라 둘째 페이지를 받는다
		givenStore(999777L, 431960L, 2357570L, 1245620L, 730L);
		given(steamClient.fetchAppDetails(431960L)).willReturn(read("appdetails_431960_application.json"));
		givenNotInKoreanStore(2357570L);
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 2, 0, false, 1);
		verify(steamClient).fetchTopSellers(3, 3);
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
	}

	@Test
	void 순위는_최대_순위까지만_보고_그_아래는_요청하지_않는다() {
		// 6위까지 제외 앱만 있으면 유료를 못 채워도 7위(셋째 페이지)는 요청하지 않는다
		givenStore(999777L, 999777L, 999777L, 999777L, 999777L, 999777L, 1245620L);
		givenEldenRing();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 0, 0, 0, false, 0);
		verify(steamClient, never()).fetchTopSellers(6, 3);
		verify(steamClient, never()).fetchAppDetails(1245620L);
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 중간_페이지가_실패하면_순위를_바꾸지_않고_마지막_순위로_수집한다(CapturedOutput output) {
		givenEldenRing();
		givenCs2();
		collectJob.run();   // 순위: 엘든 링 1위, CS2 2위
		Instant yesterday = NOW.minus(Duration.ofDays(1));
		jdbcTemplate.update("UPDATE game SET store_ranked_at = ?", Timestamp.from(yesterday));
		givenStore(570L, 431960L, 2357570L, 1245620L, 730L);
		given(steamClient.fetchTopSellers(3, 3)).willThrow(new ResourceAccessException("Read timed out"));

		CollectJob.Result second = collectJob.run();

		// 첫 페이지에 받은 게임은 등록·요청하지 않고, 마지막 순위의 두 게임만 수집한다
		assertThat(second.succeeded()).isEqualTo(2);
		assertThat(gameRepository.findBySteamAppId(570L)).isEmpty();
		assertThat(gameRepository.findBySteamAppId(431960L)).isEmpty();
		verify(steamClient, never()).fetchAppDetails(570L);
		// 순위와 순위 시각은 그대로다
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getStoreRankedAt()).isEqualTo(yesterday);
		assertThat(gameRepository.findBySteamAppId(730L).orElseThrow().getStoreRankedAt()).isEqualTo(yesterday);
		assertThat(output).contains("[collect] 상점 순위 4위부터 받기 실패, 마지막 순위로 수집");
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 짧은_페이지가_와도_요청한_개수만큼_옮겨_다음_페이지를_이어_받는다(CapturedOutput output) {
		givenStorePage(0, 6, 999777L, 1245620L);
		givenStorePage(3, 6, 730L, 999777L, 999777L);
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertThat(result.rankingFromStore()).isTrue();
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(output).contains("[collect] 상점 순위 짧은 페이지 시작=1위 받은줄=2 요청=3");
	}

	@Test
	void 전체_개수에_닿기_전에_빈_페이지가_오면_순위를_바꾸지_않고_마지막_순위로_수집한다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		givenStorePage(0, 6, 730L, 570L);
		givenStorePage(3, 6);

		CollectJob.Result second = collectJob.run();

		assertThat(second.rankingFromStore()).isFalse();
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		verify(steamClient, never()).fetchAppDetails(570L);
	}

	@Test
	void 마지막_페이지가_짧으면_정상으로_끝낸다() {
		givenStorePage(0, 4, 999777L, 999777L, 1245620L);
		givenStorePage(3, 4, 730L);
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertThat(result.rankingFromStore()).isTrue();
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		verify(steamClient, never()).fetchTopSellers(6, 3);
	}

	@Test
	void 앱_번호가_하나도_없는_페이지가_오면_순위와_박스를_그대로_둔다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		long boxed = boxedCount();
		given(steamClient.fetchTopSellers(0, 3)).willReturn("{\"success\":1,\"results_html\":\"%s\",\"total_count\":3900}"
				.formatted("<a class=\\\"search_result_row\\\"></a>".repeat(3)));

		CollectJob.Result second = collectJob.run();

		assertThat(second.rankingFromStore()).isFalse();
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(boxedCount()).isEqualTo(boxed).isPositive();
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 고른_게임이_마지막_순위의_절반도_안_되면_순위와_박스를_그대로_둔다(CapturedOutput output) {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		long boxed = boxedCount();
		givenNotInKoreanStore(1245620L);
		givenNotInKoreanStore(730L);

		CollectJob.Result second = collectJob.run();

		assertThat(second.keptRanking()).contains(new CollectJob.KeptRanking(0, 2));
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(boxedCount()).isEqualTo(boxed).isPositive();
		assertThat(output).contains("[collect] 고른 게임이 너무 적어 순위를 바꾸지 않음 고른게임=0개 마지막순위=2개 목표=2개");
	}

	@Test
	void 순위_게임이_모두_비게임으로_와도_수집_전_순위_수와_비교해_순위를_유지했다고_알린다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		long boxed = boxedCount();
		for (long appId : new long[] {1245620L, 730L}) {
			given(steamClient.fetchAppDetails(appId)).willReturn(
					"{\"%d\":{\"success\":true,\"data\":{\"type\":\"dlc\",\"name\":\"이상한 응답\"}}}".formatted(appId));
		}

		CollectJob.Result second = collectJob.run();

		assertThat(second.keptRanking()).contains(new CollectJob.KeptRanking(0, 2));
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(boxedCount()).isEqualTo(boxed).isPositive();
	}

	@Test
	void 고른_게임이_딱_절반이면_순위를_바꾼다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		givenNotInKoreanStore(1245620L);

		CollectJob.Result second = collectJob.run();

		assertThat(second.keptRanking()).isEmpty();
		assertThat(rankOf(1245620L)).isNull();
		assertThat(rankOf(730L)).isEqualTo(1);
	}

	@Test
	void 마지막_순위가_수집_목표보다_훨씬_많으면_목표와_비교해_순위를_바꾼다() {
		// 목표를 줄인 날: 어제 순위 6개, 목표 2개, 오늘 고른 게임 2개(6의 절반 미만)
		givenEldenRing();
		givenCs2();
		for (int i = 1; i <= 6; i++) {
			jdbcTemplate.update("INSERT INTO game (steam_app_id, app_type, store_rank) VALUES (?, 'game', ?)", 5000 + i, i);
		}

		CollectJob.Result result = collectJob.run();

		assertThat(result.keptRanking()).isEmpty();
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(rankOf(5001L)).isNull();
	}

	@Test
	void 리뷰_하나에_NUL_문자가_있어도_그_게임의_리뷰를_저장한다() {
		givenEldenRing();
		givenCs2();
		given(steamClient.fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt()))
				.willReturn(reviewsJson("koreana", "1", "정말 재미있는 게임 추천", "2", "가나다라마바사 \\u0000아자차카"));

		CollectJob.Result result = collectJob.run();

		assertThat(result.failed()).isZero();
		assertThat(reviewsOf(gameRepository.findBySteamAppId(1245620L).orElseThrow()))
				.extracting(Review::getContent)
				.contains("정말 재미있는 게임 추천", "가나다라마바사 아자차카");
	}

	@Test
	void 수집_중간에_인터럽트되면_순위를_바꾸지_않는다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();   // 순위: 엘든 링 1위, CS2 2위
		Instant yesterday = NOW.minus(Duration.ofDays(1));
		jdbcTemplate.update("UPDATE game SET store_ranked_at = ?", Timestamp.from(yesterday));
		givenStore(730L, 1245620L);
		given(steamClient.fetchAppDetails(730L)).willAnswer(invocation -> {
			Thread.currentThread().interrupt();
			return read("appdetails_730_paid.json");
		});

		try {
			collectJob.run();
		} finally {
			Thread.interrupted();   // 다른 테스트로 인터럽트 표시가 번지지 않게 지운다
		}

		// 끝까지 수집했다면 CS2 1위, 엘든 링 2위가 됐을 것이다. 중간에 멈춘 결과로 덮지 않는다
		verify(steamClient, times(1)).fetchAppDetails(1245620L);
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getStoreRankedAt()).isEqualTo(yesterday);
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 수집에_실패한_게임도_자리를_차지해서_다음_순위를_끌어오지_않는다(CapturedOutput output) {
		givenStore(1245620L, 730L, 570L);
		given(steamClient.fetchAppDetails(1245620L)).willThrow(new ResourceAccessException("Read timed out"));
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 1, 0, 1, false, 1);
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		verify(steamClient, never()).fetchAppDetails(570L);
		assertThat(output).contains("[collect] [유료 1/2 · 무료 0] 실패 appId=1245620 ")
				.contains("[collect] [유료 2/2 · 무료 0] 성공 appId=730 ");
	}

	@Test
	void 순위_시각은_순위를_받기_시작한_시각이다() {
		givenEldenRing();
		givenCs2();
		// 순위를 받은 뒤 수집하는 동안 25분이 흐른다
		given(steamClient.fetchAppDetails(1245620L)).willAnswer(invocation -> {
			CLOCK.set(NOW.plus(Duration.ofMinutes(25)));
			return read("appdetails_1245620.json");
		});

		collectJob.run();

		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getStoreRankedAt()).isEqualTo(NOW);
		assertThat(gameRepository.findBySteamAppId(730L).orElseThrow().getStoreRankedAt()).isEqualTo(NOW);
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 순위를_받는_중_인터럽트되면_받기_실패_없이_인터럽트_한_줄만_남기고_순위를_바꾸지_않는다(CapturedOutput output) {
		givenEldenRing();
		givenCs2();
		collectJob.run();   // 순위: 엘든 링 1위, CS2 2위
		givenStore(730L, 1245620L, 570L, 440L);
		given(steamClient.fetchTopSellers(3, 3)).willAnswer(invocation -> {
			Thread.currentThread().interrupt();
			throw new ResourceAccessException("I/O error: Request was interrupted");
		});

		try {
			collectJob.run();
		} finally {
			Thread.interrupted();
		}

		assertThat(output).contains("[collect] 인터럽트로 중단").doesNotContain("받기 실패");
		assertThat(output.toString().split("\\[collect\\] 인터럽트로 중단", -1)).hasSize(2);   // 한 줄만
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		verify(steamClient, times(1)).fetchAppDetails(730L);   // 첫 실행의 1번뿐
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 게임을_받는_중_인터럽트되면_실패_줄_없이_인터럽트_한_줄만_남긴다(CapturedOutput output) {
		given(steamClient.fetchAppDetails(1245620L)).willAnswer(invocation -> {
			Thread.currentThread().interrupt();
			throw new ResourceAccessException("I/O error: Request was interrupted");
		});

		CollectJob.Result result;
		try {
			result = collectJob.run();
		} finally {
			Thread.interrupted();
		}

		assertThat(output).contains("[collect] 인터럽트로 중단").doesNotContain("실패 appId=1245620");
		assertThat(result.failed()).isZero();   // 실패가 아니라 인터럽트라 실패 수에 넣지 않는다
		assertThat(output.toString().split("\\[collect\\] 인터럽트로 중단", -1)).hasSize(2);
		verify(steamClient, never()).fetchAppDetails(730L);
	}

	@Test
	void 차단이_계속되면_그날_수집을_멈추고_남은_게임은_요청하지_않으며_순위도_그대로_둔다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();   // 순위: 엘든 링 1위, CS2 2위
		givenStore(730L, 1245620L, 570L);
		given(steamClient.fetchAppDetails(730L)).willThrow(new SteamBlockedException("재시도 3회 뒤에도 차단 응답 status=429"));

		CollectJob.Result second = collectJob.run();

		assertCounts(second, 0, 0, 1, true, 0);
		// 다음 순위와 순위 밖 정보·가격 요청을 보내지 않는다(엘든 링은 첫 실행의 1번뿐)
		verify(steamClient, times(1)).fetchAppDetails(1245620L);
		verify(steamClient, never()).fetchAppDetails(570L);
		assertThat(gameRepository.findBySteamAppId(570L)).isEmpty();
		// 반쯤 모은 순위로 덮어쓰지 않는다
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
	}

	@Test
	void 상점_순위_요청이_차단되면_마지막_순위로_넘어가지_않고_멈춘다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		given(steamClient.fetchTopSellers(0, 3)).willThrow(new SteamBlockedException("Retry-After 600s 가 상한보다 김"));

		CollectJob.Result second = collectJob.run();

		assertCounts(second, 0, 0, 0, true, 0);
		verify(steamClient, times(1)).fetchAppDetails(1245620L);
		verify(steamClient, times(1)).fetchAppDetails(730L);
		assertThat(rankOf(1245620L)).isEqualTo(1);
	}

	@Test
	void 같은_날_두_게임이_순위에서_빠지면_둘_다_순위가_비고_박스도_빈다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		assertThat(reviewRepository.findAll()).anyMatch(Review::isInBox);
		gameRepository.saveAll(List.of(Game.register(111L), Game.register(222L)));
		givenPaidGame(111L);
		givenPaidGame(222L);
		givenStore(111L, 222L);

		collectJob.run();

		assertThat(rankOf(1245620L)).isNull();
		assertThat(rankOf(730L)).isNull();
		assertThat(rankOf(111L)).isEqualTo(1);
		assertThat(rankOf(222L)).isEqualTo(2);
		assertThat(reviewRepository.findAll()).noneMatch(Review::isInBox);
	}

	@Test
	void 도움순_차례에_0건이면_예전_도움순_순위와_박스를_그대로_둔다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		List<String> boxBefore = reviewRepository.findAll().stream().filter(Review::isInBox)
				.map(Review::getSteamReviewId).toList();
		setHelpfulSyncedAt(NOW.minus(Duration.ofDays(7)));
		givenReviews(1245620L, "koreana", ReviewSort.HELPFUL, "reviews_empty.json");
		givenReviews(1245620L, "english", ReviewSort.HELPFUL, "reviews_empty.json");

		collectJob.run();

		assertThat(reviewRepository.findAll()).filteredOn(Review::isInBox).extracting(Review::getSteamReviewId)
				.containsExactlyInAnyOrderElementsOf(boxBefore);
		assertThat(reviewRepository.findAll()).filteredOn(r -> r.getHelpfulRank() != null).hasSize(4);
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getHelpfulReviewsEmptyAt()).isEqualTo(NOW);
	}

	@Test
	void 순위_밖으로_밀려난_게임은_순위를_비우고_정보_가격_리뷰를_요청하지_않으며_돌아오면_그날_다시_받는다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		givenStore(730L);

		CollectJob.Result second = collectJob.run();

		assertCounts(second, 1, 0, 0, false, 1);
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(eldenRing.getStoreRank()).isNull();
		assertThat(eldenRing.getStoreRankedAt()).isEqualTo(NOW);
		assertThat(rankOf(730L)).isEqualTo(1);
		verify(steamClient, times(1)).fetchAppDetails(1245620L);
		verify(steamClient, times(1)).fetchReviews(eq(1245620L), eq("english"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt());
		verify(steamClient, times(1)).fetchReviewSummary(eq(1245620L), any());

		givenStore(1245620L, 730L);
		collectJob.run();

		verify(steamClient, times(2)).fetchAppDetails(1245620L);
		assertThat(rankOf(1245620L)).isEqualTo(1);
	}

	@Test
	void 상점_순위_요청이_실패하면_마지막_순위로_수집하고_순위는_그대로_둔다() {
		givenStore(730L, 431960L, 1245620L);
		given(steamClient.fetchAppDetails(431960L)).willReturn(read("appdetails_431960_application.json"));
		givenEldenRing();
		givenCs2();
		collectJob.run();
		given(steamClient.fetchTopSellers(0, 3)).willThrow(new ResourceAccessException("Read timed out"));

		CollectJob.Result second = collectJob.run();

		assertCounts(second, 2, 0, 0, false, 1);
		assertThat(second.rankingFromStore()).isFalse();   // 요약 알림에 "마지막 순위로 수집"이 나간다
		// 제외 앱은 번호를 차지하지 않아 엘든 링은 2위. 첫 페이지가 실패한 날은 그 순위를 바꾸지 않는다
		assertThat(rankOf(730L)).isEqualTo(1);
		assertThat(rankOf(1245620L)).isEqualTo(2);
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getStoreRankedAt()).isEqualTo(NOW);
		verify(steamClient, times(2)).fetchAppDetails(1245620L);
		verify(steamClient, times(1)).fetchAppDetails(431960L);
	}

	@Test
	void 상점_순위_형식이_바뀌어도_마지막_순위로_수집한다() {
		givenEldenRing();
		givenCs2();
		collectJob.run();
		given(steamClient.fetchTopSellers(0, 3)).willReturn("{\"success\":2}");

		assertCounts(collectJob.run(), 2, 0, 0, false, 1);
		assertThat(rankOf(1245620L)).isEqualTo(1);
	}

	@Test
	void 상점_순위도_마지막_순위도_없으면_아무것도_수집하지_않는다() {
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		eldenRing.updateAppType("game");
		gameRepository.save(eldenRing);
		given(steamClient.fetchTopSellers(0, 3)).willThrow(new ResourceAccessException("Read timed out"));

		assertCounts(collectJob.run(), 0, 0, 0, false, 0);
		verify(steamClient, never()).fetchAppDetails(anyLong());
	}

	@Test
	void 한국_상점에_없는_앱은_자리를_세지_않고_다음_순위로_채운다() {
		givenStore(2357570L, 1245620L, 730L);
		givenNotInKoreanStore(2357570L);
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 1, 0, false, 1);
		assertThat(rankOf(2357570L)).isNull();
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		// 비게임처럼 표시하지 않으므로 다음 날 다시 확인한다(한국 상점에 들어오면 자동 수집)
		assertThat(gameRepository.findBySteamAppId(2357570L).orElseThrow().getAppType()).isNull();
	}

	@Test
	void 이미_순위에_있던_앱이_한국_상점에_없으면_다음_실행에서_목록에서_빠진다() {
		// A 적용 전에 Overwatch 가 실패한 채로 순위를 차지하고 있던 상황
		Game overwatch = gameRepository.save(Game.register(2357570L));
		overwatch.rankInStore(23, NOW);
		gameRepository.save(overwatch);
		givenStore(2357570L, 1245620L, 730L);
		givenNotInKoreanStore(2357570L);
		givenEldenRing();
		givenCs2();

		collectJob.run();

		assertThat(rankOf(2357570L)).isNull();
		assertThat(gameRepository.findRanked()).extracting(Game::getSteamAppId).containsExactly(1245620L, 730L);
	}

	@Test
	void 설정의_제외_앱은_요청하지_않고_자리도_세지_않는다() {
		givenStore(999777L, 1245620L, 730L);
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 0, 0, false, 1);
		assertThat(gameRepository.findBySteamAppId(999777L)).isEmpty();
		verify(steamClient, never()).fetchAppDetails(999777L);
		assertThat(rankOf(1245620L)).isEqualTo(1);
	}

	@Test
	void 이미_수집된_게임을_제외_목록에_넣으면_순위가_비워지고_정보와_가격도_받지_않는다() {
		Game excluded = gameRepository.save(Game.register(999777L));
		excluded.updateAppType("game");
		excluded.rankInStore(1, NOW);
		gameRepository.save(excluded);
		givenStore(999777L, 1245620L, 730L);
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 0, 0, false, 1);
		assertThat(rankOf(999777L)).isNull();
		verify(steamClient, never()).fetchAppDetails(999777L);
	}

	@Test
	void 한쪽_언어_리뷰가_없어서_reviews_필드가_빠져도_수집에_성공한다() {
		givenEldenRing();
		givenReviews(1245620L, "koreana", ReviewSort.HELPFUL, "reviews_no_reviews_field.json");
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 0, 0, false, 1);
		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(eldenRing.getLastSyncedAt()).isEqualTo(NOW);
		assertThat(reviewsOf(eldenRing)).extracting(Review::getLanguage).containsOnly("english");
	}

	// ---- 리뷰 품질 기준 ----

	@Test
	void 품질_기준에_못_미치는_리뷰는_저장하지_않는다() {
		givenEldenRing();
		// 반복 문자만 있는 리뷰(접으면 1자)와 정상 리뷰. 상한 2건 안에 둘 다 들어온다
		given(steamClient.fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt()))
				.willReturn(reviewsJson("koreana",
						"ko-junk", "ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ",
						"ko-good", "보스 패턴을 익히는 재미가 있어요"));
		givenCs2();

		assertCounts(collectJob.run(), 2, 0, 0, false, 1);

		Game eldenRing = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(reviewsOf(eldenRing)).filteredOn(r -> r.getLanguage().equals("koreana"))
				.extracting(Review::getSteamReviewId)
				.containsExactly("ko-good");
		// 걸러진 리뷰가 있어도 수집은 성공이다
		assertThat(eldenRing.getHelpfulReviewsSyncedAt()).isEqualTo(NOW);
	}

	// ---- 리뷰 페이지: 통과 수 기준, 페이지 상한, 품질 통계 ----

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 통과분이_목표에_못_미치면_다음_페이지를_100건씩_받고_넘은_통과분은_버린다(CapturedOutput output) {
		// 새 게임이라 도움이 됨 순 목표는 박스 크기 4
		givenStore(1245620L);
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json"));
		// 첫 페이지: 통과 1 + 플레이 10분 1 → 목표(4) 미달. 둘째 페이지: 통과 4 → 3건만 저장
		givenReviewPage(1245620L, "koreana", "*", "c1",
				reviewItemJson("ko-1", "보스 패턴 익히는 재미", 600), reviewItemJson("ko-2", "보스 패턴 익히는 재미", 10));
		givenReviewPage(1245620L, "koreana", "c1", "c2",
				reviewItemJson("ko-3", "탐험이 정말 즐거워요", 600), reviewItemJson("ko-4", "탐험이 정말 즐거워요", 600),
				reviewItemJson("ko-5", "탐험이 정말 즐거워요", 600), reviewItemJson("ko-6", "탐험이 정말 즐거워요", 600));

		collectJob.run();

		Game game = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(reviewsOf(game)).extracting(Review::getSteamReviewId)
				.containsExactlyInAnyOrder("ko-1", "ko-3", "ko-4", "ko-5");
		assertThat(game.getHelpfulReviewsSyncedAt()).isEqualTo(NOW);
		verify(steamClient).fetchReviews(1245620L, "koreana", ReviewSort.HELPFUL, ReviewPurchaseType.STEAM, "*", 100);
		verify(steamClient).fetchReviews(1245620L, "koreana", ReviewSort.HELPFUL, ReviewPurchaseType.STEAM, "c1", 100);
		verify(steamClient, never()).fetchReviews(eq(1245620L), eq("koreana"), any(), any(), eq("c2"), anyInt());
		// 받은 수(분모)에는 버린 통과분도 들어간다: 받음 6, 제외 1
		String stats = "받음=6 품질제외=1(17%) 플레이없음=0(0%) 플레이짧음=1(17%) 글자수=0(0%) 반복=0(0%)";
		assertThat(output).contains("[collect] [유료 1/2 · 무료 0] 성공 appId=1245620").contains(stats + " 페이지상한=false");
		assertThat(output).contains("[collect] 완료").contains("리뷰 " + stats + " 페이지상한=0개");
		assertThat(output).doesNotContain("페이지 상한 도달");
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 페이지_상한에_닿으면_멈추고_모인_만큼_저장하며_완료로_기록한다(CapturedOutput output) {
		givenStore(1245620L);
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json"));
		// 첫 페이지만 통과 1건, 그 뒤로는 계속 플레이 10분 리뷰만 다음 커서와 함께 온다
		given(steamClient.fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt()))
				.willAnswer(inv -> {
					String cursor = inv.getArgument(4);
					return cursor.equals("*")
							? pageJson("koreana", "p1", reviewItemJson("ko-ok", "보스 패턴 익히는 재미", 600))
							: pageJson("koreana", cursor + "x", reviewItemJson("ko-" + cursor, "보스 패턴 익히는 재미", 10));
				});

		collectJob.run();

		Game game = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		verify(steamClient, times(10)).fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(),
				anyInt());
		assertThat(reviewsOf(game)).extracting(Review::getSteamReviewId).containsExactly("ko-ok");
		assertThat(game.getHelpfulReviewsSyncedAt()).isEqualTo(NOW);
		assertThat(output).contains("[collect] 페이지 상한 도달 appId=1245620 정렬=HELPFUL 언어=koreana 페이지=10 통과=1/4건");
		assertThat(output).contains("페이지상한=1개");
	}

	@Test
	void 페이지_상한에_닿고_통과가_0건이어도_완료로_기록한다() {
		givenStore(1245620L);
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json"));
		given(steamClient.fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(), anyInt()))
				.willAnswer(inv -> pageJson("koreana", inv.getArgument(4) + "x",
						reviewItemJson("ko-" + inv.getArgument(4), "보스 패턴 익히는 재미", null)));

		CollectJob.Result result = collectJob.run();

		assertThat(result.noReviews()).isZero();
		assertThat(gameRepository.findBySteamAppId(1245620L).orElseThrow().getHelpfulReviewsSyncedAt()).isEqualTo(NOW);
		verify(steamClient, times(10)).fetchReviews(eq(1245620L), eq("koreana"), eq(ReviewSort.HELPFUL), any(), anyString(),
				anyInt());
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 받았지만_모두_품질_기준에_걸리면_완료로_기록하고_로그를_남긴다(CapturedOutput output) {
		givenStore(1245620L);
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json"));
		givenReviewPage(1245620L, "koreana", "*", "*",
				reviewItemJson("ko-1", "ㅋㅋ", 600), reviewItemJson("ko-2", "보스 패턴 익히는 재미", null));

		CollectJob.Result result = collectJob.run();

		Game game = gameRepository.findBySteamAppId(1245620L).orElseThrow();
		assertThat(result.noReviews()).isZero();
		assertThat(reviewsOf(game)).isEmpty();
		assertThat(game.getHelpfulReviewsSyncedAt()).isEqualTo(NOW);
		assertThat(output).contains("[collect] 도움순 리뷰 모두 품질 제외 appId=1245620")
				.contains("받음=2 품질제외=2(100%) 플레이없음=1(50%) 플레이짧음=0(0%) 글자수=1(50%) 반복=0(0%)");
		assertThat(output).doesNotContain("페이지 상한 도달");
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void 리뷰를_받은_뒤_실패한_게임의_품질_통계는_완료_요약에_넣지_않는다(CapturedOutput output) {
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json"));
		givenReviewPage(1245620L, "koreana", "*", "*",
				reviewItemJson("ko-1", "보스 패턴 익히는 재미", 600), reviewItemJson("ko-2", "ㅋㅋ", 600));
		given(steamClient.fetchReviewSummary(eq(1245620L), any())).willThrow(new IllegalStateException("요약 실패"));
		givenCs2();
		givenReviewPage(730L, "koreana", "*", "*", reviewItemJson("cs-1", "총소리가 정말 좋아요", 600));

		CollectJob.Result result = collectJob.run();

		assertThat(result.failed()).isEqualTo(1);
		assertThat(output).contains("[collect] 완료")
				.contains("리뷰 받음=1 품질제외=0(0%) 플레이없음=0(0%) 플레이짧음=0(0%) 글자수=0(0%) 반복=0(0%) 페이지상한=0개");
	}

	// ---- 순위 번호: 게임만 센다 ----

	@Test
	void 번호를_차지하지_않는_줄이_섞여도_게임_번호에_빈칸이_없다() {
		// 제외 앱 · 한국 상점에 없음 · 비게임 · 성인 게임이 섞여도 게임은 1위·2위(한국 가격 없음은 따로 확인)
		givenStore(999777L, 2357570L, 1245620L, 431960L, 4107690L, 730L);
		givenNotInKoreanStore(2357570L);
		given(steamClient.fetchAppDetails(431960L)).willReturn(read("appdetails_431960_application.json"));
		givenAdultGame();
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 3, 0, false, 1);
		assertThat(gameRepository.findRanked()).extracting(Game::getSteamAppId, Game::getStoreRank)
				.containsExactly(tuple(1245620L, 1), tuple(730L, 2));
	}

	@Test
	void 비게임_줄_다음_게임이_그_번호를_받는다() {
		givenStore(1245620L, 431960L, 730L);   // 2번째 줄이 비게임이면 3번째 줄 게임이 2위
		given(steamClient.fetchAppDetails(431960L)).willReturn(read("appdetails_431960_application.json"));
		givenEldenRing();
		givenCs2();

		collectJob.run();

		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
		assertThat(rankOf(431960L)).isNull();
	}

	// ---- 성인 게임 ----

	@Test
	void 제외_콘텐츠_분류가_있는_게임은_정보_가격_리뷰를_저장하지_않고_번호를_차지하지_않는다() {
		givenStore(4107690L, 1245620L, 730L);
		givenAdultGame();
		givenEldenRing();
		givenCs2();

		CollectJob.Result result = collectJob.run();

		assertCounts(result, 2, 1, 0, false, 1);
		Game adult = gameRepository.findBySteamAppId(4107690L).orElseThrow();
		assertThat(adult.getName()).isNull();
		assertThat(adult.getStoreRank()).isNull();
		assertThat(linkCount(adult.getId())).isZero();   // 응답에 장르·카테고리가 있어도 저장하지 않는다
		assertThat(priceHistoryRepository.findByGameIdOrderByCollectedDateDesc(adult.getId())).isEmpty();
		verify(steamClient, never()).fetchReviews(eq(4107690L), anyString(), any(), any(), anyString(), anyInt());
		verify(steamClient, never()).fetchReviewSummary(eq(4107690L), any());
		assertThat(rankOf(1245620L)).isEqualTo(1);
		assertThat(rankOf(730L)).isEqualTo(2);
	}

	@Test
	void 일반_성인_등급만_있는_게임은_그대로_수집한다() {
		givenStore(4107690L, 1245620L);
		given(steamClient.fetchAppDetails(4107690L)).willReturn(read("appdetails_4107690_adult.json")
				.replace("\"ids\": [1, 3, 4, 5]", "\"ids\": [1, 5]"));
		givenEldenRing();

		collectJob.run();

		assertThat(rankOf(4107690L)).isEqualTo(1);
		assertThat(gameRepository.findBySteamAppId(4107690L).orElseThrow().getName()).isEqualTo("Sample Adult Game");
	}

	@Test
	void 어제_순위에_있던_게임이_오늘_성인_게임으로_판정되면_순위가_비워진다() {
		givenStore(4107690L, 1245620L);
		given(steamClient.fetchAppDetails(4107690L)).willReturn(read("appdetails_4107690_adult.json")
				.replace("\"ids\": [1, 3, 4, 5]", "\"ids\": [1, 5]"));
		givenEldenRing();
		collectJob.run();
		assertThat(rankOf(4107690L)).isEqualTo(1);
		givenAdultGame();

		collectJob.run();

		assertThat(rankOf(4107690L)).isNull();
		assertThat(rankOf(1245620L)).isEqualTo(1);
	}

	@Test
	void review_테이블에는_작성자_정보_컬럼이_없다() {
		List<String> columns = jdbcTemplate.queryForList(
				"select column_name from information_schema.columns where table_name = 'review'", String.class);

		assertThat(columns).noneMatch(column -> column.contains("author") || column.contains("steamid")
				|| column.contains("steam_id"));
	}

	/** 주어진 순서대로 1위부터 상점 순위를 매긴다. page-size(3)줄씩 나눠 페이지마다 응답을 정한다 */
	private void givenStore(long... appIds) {
		int pageSize = 3;
		for (int start = 0; start < appIds.length; start += pageSize) {
			StringBuilder rows = new StringBuilder();
			for (int i = start; i < Math.min(start + pageSize, appIds.length); i++) {
				rows.append("<a href=\\\"https://store/app/%d/\\\" data-ds-appid=\\\"%d\\\" class=\\\"search_result_row\\\"></a>"
						.formatted(appIds[i], appIds[i]));
			}
			given(steamClient.fetchTopSellers(start, pageSize)).willReturn(
					"{\"success\":1,\"results_html\":\"%s\",\"total_count\":%d}".formatted(rows, appIds.length));
		}
	}

	/** 상점 순위 한 페이지. appIds 를 비우면 줄이 하나도 없는 페이지다 */
	private void givenStorePage(int start, int totalCount, long... appIds) {
		StringBuilder rows = new StringBuilder();
		for (long appId : appIds) {
			rows.append("<a data-ds-appid=\\\"%d\\\" class=\\\"search_result_row\\\"></a>".formatted(appId));
		}
		given(steamClient.fetchTopSellers(start, 3)).willReturn(
				"{\"success\":1,\"results_html\":\"%s\",\"total_count\":%d}".formatted(rows, totalCount));
	}

	private long boxedCount() {
		return jdbcTemplate.queryForObject("SELECT count(*) FROM review WHERE in_box", Long.class);
	}

	private Integer rankOf(long steamAppId) {
		return gameRepository.findBySteamAppId(steamAppId).orElseThrow().getStoreRank();
	}

	/** 결과의 수(성공·건너뜀·실패·차단·리뷰 0건)만 비교한다. 소요 등은 실행마다 바뀐다 */
	private static void assertCounts(CollectJob.Result actual, int succeeded, int skipped, int failed, boolean blocked,
			int noReviews) {
		assertThat(List.of(actual.succeeded(), actual.skipped(), actual.failed(), actual.blocked(), actual.noReviews()))
				.as("성공·건너뜀·실패·차단·리뷰 0건")
				.containsExactly(succeeded, skipped, failed, blocked, noReviews);
	}

	private List<String> genreNames(Long gameId) {
		return jdbcTemplate.queryForList("SELECT g.name FROM game_genre gg JOIN genre g ON g.id = gg.genre_id"
				+ " WHERE gg.game_id = ? ORDER BY g.id", String.class, gameId);
	}

	private List<Integer> categoryIds(Long gameId) {
		return jdbcTemplate.queryForList("SELECT category_id FROM game_category WHERE game_id = ? ORDER BY 1",
				Integer.class, gameId);
	}

	private int linkCount(Long gameId) {
		return jdbcTemplate.queryForObject("SELECT (SELECT count(*) FROM game_genre WHERE game_id = ?)"
				+ " + (SELECT count(*) FROM game_category WHERE game_id = ?)", Integer.class, gameId, gameId);
	}

	private void givenEldenRing() {
		given(steamClient.fetchAppDetails(1245620L)).willReturn(read("appdetails_1245620.json"));
		givenReviews(1245620L, "koreana", ReviewSort.HELPFUL, "reviews_koreana_helpful.json");
		givenReviews(1245620L, "english", ReviewSort.HELPFUL, "reviews_english_helpful.json");
	}

	private void givenNotInKoreanStore(long appId) {
		given(steamClient.fetchAppDetails(appId)).willReturn("{\"%d\":{\"success\":false}}".formatted(appId));
	}

	/** content_descriptors 에 3(성인 전용 성적 콘텐츠)이 있는 게임 */
	private void givenAdultGame() {
		given(steamClient.fetchAppDetails(4107690L)).willReturn(read("appdetails_4107690_adult.json"));
	}

	private void givenFreeGame(long appId) {
		given(steamClient.fetchAppDetails(appId)).willReturn("""
				{"%d":{"success":true,"data":{"type":"game","name":"Free %d","steam_appid":%d,"is_free":true}}}
				""".formatted(appId, appId, appId));
	}

	private void givenPaidGame(long appId) {
		given(steamClient.fetchAppDetails(appId)).willReturn("""
				{"%d":{"success":true,"data":{"type":"game","name":"Paid %d","steam_appid":%d,"is_free":false,
				"price_overview":{"currency":"KRW","initial":1000000,"final":1000000,"discount_percent":0}}}}
				""".formatted(appId, appId, appId));
	}

	/** 테스트용으로 CS2 를 유료 게임으로 가정한 응답. 무료 게임은 유료 자리를 세지 않으므로 대부분의 테스트는 이쪽을 쓴다 */
	private void givenCs2() {
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_paid.json"));
	}

	/** 실제처럼 무료인 CS2 */
	private void givenCs2Free() {
		given(steamClient.fetchAppDetails(730L)).willReturn(read("appdetails_730_free.json"));
	}

	private void givenReviews(long appId, String language, ReviewSort sort, String fixture) {
		given(steamClient.fetchReviews(eq(appId), eq(language), eq(sort), any(), anyString(), anyInt()))
				.willReturn(read(fixture));
	}

	/** 지정한 커서로 요청하면 리뷰 한 페이지와 다음 커서를 준다 */
	private void givenReviewPage(long appId, String language, String cursor, String nextCursor, String... reviews) {
		given(steamClient.fetchReviews(eq(appId), eq(language), eq(ReviewSort.HELPFUL), any(), eq(cursor), anyInt()))
				.willReturn(pageJson(language, nextCursor, reviews));
	}

	/** 리뷰 한 건 JSON(언어는 pageJson 이 채운다). playtime 이 null 이면 playtime_at_review 를 넣지 않는다 */
	private static String reviewItemJson(String id, String content, Integer playtime) {
		String author = playtime == null ? "{}" : "{\"playtime_at_review\":" + playtime + "}";
		return """
				{"recommendationid":"%s","author":%s,"language":"%%LANG%%","review":"%s",
				"timestamp_created":1794664878,"voted_up":true,"votes_up":1}""".formatted(id, author, content);
	}

	private static String pageJson(String language, String nextCursor, String... reviews) {
		return """
				{"response":{"query_summary":{"num_reviews":%d},"reviews":[%s],"cursor":"%s"}}"""
				.formatted(reviews.length, String.join(",", reviews).replace("%LANG%", language), nextCursor);
	}

	/** id, 본문 순서로 받은 리뷰들로 GetAppReviews 첫 페이지 응답을 만든다 */
	private static String reviewsJson(String language, String... idAndContent) {
		StringBuilder reviews = new StringBuilder();
		for (int i = 0; i < idAndContent.length; i += 2) {
			if (i > 0) {
				reviews.append(',');
			}
			reviews.append("""
					{"recommendationid":"%s","author":{"playtime_at_review":600},"language":"%s","review":"%s",
					"timestamp_created":1794664878,"voted_up":true,"votes_up":1}"""
					.formatted(idAndContent[i], language, idAndContent[i + 1]));
		}
		return """
				{"response":{"query_summary":{"num_reviews":%d,"review_score":8,"total_positive":0,"total_negative":0,
				"total_reviews":10},"reviews":[%s],"cursor":"*"}}""".formatted(idAndContent.length / 2, reviews);
	}

	/** 엘든 링이 어제도 순위에 있었고 수집을 마쳤으며, 도움이 됨 순은 syncedAt 에 받았다고 둔다 */
	private void setHelpfulSyncedAt(Instant syncedAt) {
		jdbcTemplate.update("update game set helpful_reviews_synced_at = ?, last_synced_at = ?, store_rank = 1,"
				+ " store_ranked_at = ? where steam_app_id = 1245620",
				Timestamp.from(syncedAt), Timestamp.from(syncedAt), Timestamp.from(syncedAt));
	}

	private List<Review> reviewsOf(Game game) {
		return reviewRepository.findByGameIdOrderByWrittenAtDesc(game.getId(), Pageable.unpaged()).getContent();
	}

	/** 테스트에서 시각을 옮길 수 있는 시계 */
	static final class MovableClock extends Clock {

		private volatile Instant now = NOW;

		void set(Instant instant) {
			now = instant;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return Clock.fixed(now, zone);
		}

		@Override
		public Instant instant() {
			return now;
		}
	}
}
