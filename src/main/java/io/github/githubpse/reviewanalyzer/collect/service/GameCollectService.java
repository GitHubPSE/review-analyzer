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
import java.util.Optional;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 게임 1개 수집: Steam 호출 → 파싱 → 저장. 실패하면 예외를 그대로 던지고 CollectJob 이 격리한다.
 *
 * <p>리뷰는 언어마다 "도움이 됨 순"만 주기마다(처음 등록 시 즉시) 받는다. 페이지(100건)를 받을 때마다 품질 기준으로 거르고,
 * 통과한 리뷰가 목표 수(helpful-count)에 닿거나 Steam 이 더 없다고 하거나 페이지 상한에 닿을 때까지 다음 페이지를 받는다.
 * 리뷰 요약은 전체 언어 기준으로 매일 별도 요청한다. 리뷰와 요약 모두 무료 게임은 전체, 유료 게임은 Steam 구매 기준이다.
 * 다시 받아서 달라질 수 있을 때만 다음 날 다시 시도한다: Steam 이 리뷰를 0건 돌려주면 수집 완료로 기록하지 않고,
 * 받았지만 모두 걸러졌거나 페이지 상한에 걸린 경우는 완료로 기록한다.
 */
@Slf4j
@Service
public class GameCollectService {

	/** collected_date, 도움이 됨 순 주기 판단 기준 시간대 */
	static final ZoneId COLLECT_ZONE = ZoneId.of("Asia/Seoul");
	private static final String FIRST_CURSOR = "*";
	/** 리뷰 페이지 크기. Steam 이 한 번에 주는 최대 수로 항상 요청한다 */
	private static final int PAGE_SIZE = 100;

	private final SteamClient steamClient;
	private final AppDetailsParser appDetailsParser;
	private final ReviewPageParser reviewPageParser;
	private final CollectDataWriter writer;
	private final ReviewQualityFilter qualityFilter;
	private final SteamProperties.Review reviewConfig;
	private final Set<Integer> excludedContentDescriptors;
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
		this.excludedContentDescriptors = properties.collect().excludedContentDescriptors();
		this.clock = clock;
	}

	/**
	 * 순위에 든 게임 1개: 정보·가격·리뷰.
	 *
	 * @param freeAllowed 무료 게임도 리뷰까지 받을지(게임 번호 free-max-rank 위 안). false 면 무료 게임은 정보만 저장한다
	 */
	public GameCollectResult collect(Game game, boolean freeAllowed) {
		long appId = game.getSteamAppId();
		Instant now = clock.instant();
		LocalDate today = LocalDate.ofInstant(now, COLLECT_ZONE);

		AppDetails details = appDetailsParser.parse(appId, steamClient.fetchAppDetails(appId));
		// 공개 화면에 내보내지 않을 게임은 정보·가격도 저장하지 않는다(설정을 비우면 다음 실행부터 다시 수집)
		if (details.hasAnyContentDescriptor(excludedContentDescriptors)) {
			log.info("[collect] 제외 콘텐츠 분류 게임 제외 appId={} 분류={} (정보·가격·리뷰 저장 안 함)",
					appId, details.contentDescriptorIds());
			return GameCollectResult.of(CollectOutcome.SKIPPED_ADULT);
		}
		boolean priceSaved = writer.saveDetails(game.getId(), details, today);
		if (!details.isGame()) {
			log.warn("[collect] 비게임 앱 제외 appId={} name={} type={} (다음 실행부터 수집하지 않음)",
					appId, details.name(), details.type());
			return GameCollectResult.of(CollectOutcome.SKIPPED_NOT_GAME);
		}
		boolean free = Boolean.TRUE.equals(details.free());
		if (free && !freeAllowed) {
			log.info("[collect] 순위 밖 무료 게임 제외 appId={} name={}", appId, details.name());
			return GameCollectResult.of(CollectOutcome.SKIPPED_FREE);
		}
		if (!free && details.price() == null) {
			log.info("[collect] 한국 가격 없음 제외 appId={} name={} 출시예정={} (출시 전·묶음 판매·판매 중단 등)",
					appId, details.name(), details.comingSoon());
			return GameCollectResult.of(CollectOutcome.SKIPPED_NO_PRICE);
		}

		ReviewPurchaseType purchaseType = ReviewPurchaseType.of(free);
		boolean helpfulDue = isHelpfulDue(game, today);
		ReviewQualityStats quality = new ReviewQualityStats();
		List<ReviewItem> accepted = new ArrayList<>();
		boolean pageCapped = false;
		if (helpfulDue) {
			for (String language : reviewConfig.languages()) {
				pageCapped |= fetchHelpfulReviews(appId, language, purchaseType, quality, accepted);
			}
		}
		// Steam 이 0건을 돌려줬을 때만 다음 날 다시 시도한다(받았는데 모두 걸러졌으면 다시 받아도 같다)
		boolean noReviews = helpfulDue && quality.fetched() == 0;
		ReviewSummary summary = reviewPageParser.parseSummary(steamClient.fetchReviewSummary(appId, purchaseType));
		int reviewsSaved = writer.saveReviews(game.getId(), summary, accepted, now, helpfulDue && !noReviews);

		log.info("[collect] 성공 appId={} name={} 무료={} 가격저장={} 도움이됨수집={} 신규리뷰={}건 {} 페이지상한={}",
				appId, details.name(), free, priceSaved, helpfulDue, reviewsSaved, quality.summary(), pageCapped);
		if (noReviews) {
			log.warn("[collect] 도움순 리뷰 0건 appId={} name={} 구매기준={} (수집 완료로 기록하지 않고 다음 날 다시 시도)",
					appId, details.name(), purchaseType);
			CollectOutcome outcome = free ? CollectOutcome.COLLECTED_FREE_NO_REVIEWS : CollectOutcome.COLLECTED_NO_REVIEWS;
			return new GameCollectResult(outcome, quality, pageCapped);
		}
		if (helpfulDue && accepted.isEmpty()) {
			log.info("[collect] 도움순 리뷰 모두 품질 제외 appId={} name={} 받음={}건 (다시 받아도 같아 수집 완료로 기록)",
					appId, details.name(), quality.fetched());
		}
		return new GameCollectResult(free ? CollectOutcome.COLLECTED_FREE : CollectOutcome.COLLECTED, quality, pageCapped);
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

	/**
	 * 한 언어의 "도움이 됨 순" 리뷰를 받아 품질 기준을 통과한 것만 accepted 에 목표 수까지 더한다.
	 * 받은 리뷰는 모두 quality 에 센다(목표를 넘어 버린 통과분 포함).
	 *
	 * @return 페이지 상한 때문에 멈췄으면 true(Steam 이 더 없다고 해서 멈춘 경우는 false). Steam 은 끝을 다음 요청의 빈 목록으로만
	 *         알려 주므로, 마지막 리뷰가 정확히 상한 페이지에서 끝나도 true 가 된다(로그 숫자만 다르고 저장·완료 기록은 같다)
	 */
	private boolean fetchHelpfulReviews(long appId, String language, ReviewPurchaseType purchaseType,
			ReviewQualityStats quality, List<ReviewItem> accepted) {
		int target = reviewConfig.helpfulCount();
		int maxPages = reviewConfig.maxPagesPerLanguage();
		int passed = 0;
		String cursor = FIRST_CURSOR;
		for (int pages = 0; passed < target; pages++) {
			if (pages == maxPages) {
				log.info("[collect] 페이지 상한 도달 appId={} 언어={} 페이지={} 통과={}/{}건 (Steam 에 더 있을 수 있음, 모인 만큼 저장)",
						appId, language, maxPages, passed, target);
				return true;
			}
			ReviewPage page = reviewPageParser.parse(
					steamClient.fetchReviews(appId, language, ReviewSort.HELPFUL, purchaseType, cursor, PAGE_SIZE));
			for (ReviewItem review : page.reviews()) {
				Optional<ReviewRejectReason> reason = qualityFilter.check(review);
				quality.count(reason);
				if (reason.isEmpty() && passed < target) {
					accepted.add(review);
					passed++;
				}
			}
			String next = page.cursor();
			if (page.reviews().isEmpty() || next == null || next.equals(cursor)) {
				break;
			}
			cursor = next;
		}
		return false;
	}
}
