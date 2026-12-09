package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.collect.client.ReviewPurchaseType;
import io.github.githubpse.reviewanalyzer.collect.client.ReviewSort;
import io.github.githubpse.reviewanalyzer.collect.client.SteamClient;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewPage;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewSummary;
import io.github.githubpse.reviewanalyzer.collect.parser.AppDetailsParser;
import io.github.githubpse.reviewanalyzer.collect.parser.ReviewPageParser;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 게임 1개 수집: Steam 호출 → 파싱 → 저장. 실패하면 예외를 그대로 던지고 CollectJob 이 격리한다.
 *
 * <p>리뷰는 언어마다 "도움이 됨 순"만 주기마다(처음 등록 시 즉시) 받고, 품질 기준에 못 미치는 리뷰는 저장하지 않는다.
 * 리뷰 요약은 전체 언어 기준으로 매일 별도 요청한다. 리뷰와 요약 모두 무료 게임은 전체, 유료 게임은 Steam 구매 기준이다.
 * 도움이 됨 순 차례인데 Steam 이 리뷰를 0건 돌려주면 수집 완료로 기록하지 않고 다음 날 다시 시도한다.
 */
@Slf4j
@Service
public class GameCollectService {

	/** collected_date, 도움이 됨 순 주기 판단 기준 시간대 */
	static final ZoneId COLLECT_ZONE = ZoneId.of("Asia/Seoul");
	private static final String FIRST_CURSOR = "*";
	private static final int MAX_PAGE_SIZE = 100;

	private final SteamClient steamClient;
	private final AppDetailsParser appDetailsParser;
	private final ReviewPageParser reviewPageParser;
	private final CollectDataWriter writer;
	private final ReviewQualityFilter qualityFilter;
	private final SteamProperties.Review reviewConfig;
	private final Clock clock;

	public GameCollectService(SteamClient steamClient, AppDetailsParser appDetailsParser,
			ReviewPageParser reviewPageParser, CollectDataWriter writer, ReviewQualityFilter qualityFilter,
			SteamProperties properties, Clock clock) {
		this.steamClient = steamClient;
		this.appDetailsParser = appDetailsParser;
		this.reviewPageParser = reviewPageParser;
		this.writer = writer;
		this.qualityFilter = qualityFilter;
		this.reviewConfig = properties.collect().review();
		this.clock = clock;
	}

	/**
	 * 순위에 든 게임 1개: 정보·가격·리뷰.
	 *
	 * @param freeAllowed 무료 게임도 리뷰까지 받을지(전체 순위 free-max-rank 위 안). false 면 무료 게임은 정보만 저장한다
	 */
	public CollectOutcome collect(Game game, boolean freeAllowed) {
		long appId = game.getSteamAppId();
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, COLLECT_ZONE);

		AppDetails details = appDetailsParser.parse(appId, steamClient.fetchAppDetails(appId));
		boolean priceSaved = writer.saveDetails(game.getId(), details, today);
		if (!details.isGame()) {
			log.warn("[collect] 비게임 앱 제외 appId={} name={} type={} (다음 실행부터 수집하지 않음)",
					appId, details.name(), details.type());
			return CollectOutcome.SKIPPED_NOT_GAME;
		}
		boolean free = Boolean.TRUE.equals(details.free());
		if (free && !freeAllowed) {
			log.info("[collect] 순위 밖 무료 게임 제외 appId={} name={}", appId, details.name());
			return CollectOutcome.SKIPPED_FREE;
		}
		if (!free && details.price() == null) {
			log.info("[collect] 한국 가격 없음 제외 appId={} name={} 출시예정={} (출시 전·묶음 판매·판매 중단 등)",
					appId, details.name(), details.comingSoon());
			return CollectOutcome.SKIPPED_NO_PRICE;
		}

		ReviewPurchaseType purchaseType = ReviewPurchaseType.of(free);
		boolean helpfulDue = isHelpfulDue(game, today);
		List<ReviewItem> fetched = new ArrayList<>();
		if (helpfulDue) {
			for (String language : reviewConfig.languages()) {
				fetched.addAll(fetchHelpfulReviews(appId, language, purchaseType, reviewConfig.helpfulCount()));
			}
		}
		// Steam 이 0건을 돌려줬으면 완료로 기록하지 않는다(품질 기준으로만 0건이면 다시 받아도 같으니 완료로 기록한다)
		boolean noReviews = helpfulDue && fetched.isEmpty();
		List<ReviewItem> accepted = fetched.stream().filter(qualityFilter::accepts).toList();
		ReviewSummary summary = reviewPageParser.parseSummary(steamClient.fetchReviewSummary(appId, purchaseType));
		int reviewsSaved = writer.saveReviews(game.getId(), summary, accepted, now, helpfulDue && !noReviews);

		log.info("[collect] 성공 appId={} name={} 무료={} 가격저장={} 도움이됨수집={} 신규리뷰={}건 품질제외={}건",
				appId, details.name(), free, priceSaved, helpfulDue, reviewsSaved, fetched.size() - accepted.size());
		if (noReviews) {
			log.warn("[collect] 도움순 리뷰 0건 appId={} name={} 구매기준={} (수집 완료로 기록하지 않고 다음 날 다시 시도)",
					appId, details.name(), purchaseType);
			return free ? CollectOutcome.COLLECTED_FREE_NO_REVIEWS : CollectOutcome.COLLECTED_NO_REVIEWS;
		}
		return free ? CollectOutcome.COLLECTED_FREE : CollectOutcome.COLLECTED;
	}

	/**
	 * TOP N 밖 게임: 정보·가격만 갱신한다(리뷰는 받지 않는다). 가격 이력은 다시 받을 수 없어서 계속 쌓는다.
	 * last_synced_at(정보·가격·리뷰 모두 성공한 시각)은 갱신하지 않는다.
	 */
	public CollectOutcome collectDetailsOnly(Game game) {
		long appId = game.getSteamAppId();
		LocalDate today = LocalDate.ofInstant(clock.instant(), COLLECT_ZONE);

		AppDetails details = appDetailsParser.parse(appId, steamClient.fetchAppDetails(appId));
		boolean priceSaved = writer.saveDetails(game.getId(), details, today);
		if (!details.isGame()) {
			log.warn("[collect] 비게임 앱으로 바뀜 appId={} name={} type={} (다음 실행부터 수집하지 않음)",
					appId, details.name(), details.type());
			return CollectOutcome.SKIPPED_NOT_GAME;
		}
		if (Boolean.TRUE.equals(details.free())) {
			log.info("[collect] 무료로 바뀜 appId={} name={} (가격이 없어 다음 실행부터 순위밖 수집에서 뺌)", appId, details.name());
			return CollectOutcome.SKIPPED_FREE;
		}
		log.info("[collect] 순위밖 정보·가격 appId={} name={} 가격저장={}", appId, details.name(), priceSaved);
		return CollectOutcome.DETAILS_ONLY;
	}

	/** 처음 등록된 게임(한 번도 수집 안 함)이거나 마지막 수집일로부터 주기(일)가 지났으면 true. 날짜는 KST 기준. */
	boolean isHelpfulDue(Game game, LocalDate today) {
		Instant lastSynced = game.getHelpfulReviewsSyncedAt();
		if (lastSynced == null) {
			return true;
		}
		LocalDate lastDate = LocalDate.ofInstant(lastSynced, COLLECT_ZONE);
		return ChronoUnit.DAYS.between(lastDate, today) >= reviewConfig.helpfulIntervalDays();
	}

	/** 한 언어의 "도움이 됨 순" 리뷰를 limit 건까지 받는다. */
	private List<ReviewItem> fetchHelpfulReviews(long appId, String language, ReviewPurchaseType purchaseType,
			int limit) {
		List<ReviewItem> items = new ArrayList<>();
		String cursor = FIRST_CURSOR;
		while (items.size() < limit) {
			int pageSize = Math.min(limit - items.size(), MAX_PAGE_SIZE);
			ReviewPage page = reviewPageParser.parse(
					steamClient.fetchReviews(appId, language, ReviewSort.HELPFUL, purchaseType, cursor, pageSize));
			List<ReviewItem> reviews = page.reviews();
			items.addAll(reviews.subList(0, Math.min(reviews.size(), limit - items.size())));

			if (reviews.isEmpty()) {
				break;
			}
			String next = page.cursor();
			if (next == null || next.equals(cursor)) {
				break;
			}
			cursor = next;
		}
		return items;
	}
}
