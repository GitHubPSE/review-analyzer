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
import io.github.githubpse.reviewanalyzer.review.dto.RecentReviewKey;
import io.github.githubpse.reviewanalyzer.review.dto.BoxCandidate;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 게임 1개 수집: Steam 호출 → 파싱 → 저장. 실패하면 예외를 그대로 던지고 CollectJob 이 격리한다.
 *
 * <p>리뷰는 게임마다 박스(도움이 됨 순 칸 + 최신순 칸)를 채운다. 최신순은 매일 지난번 이후 새 리뷰만 받고,
 * 도움이 됨 순은 주기·요일마다 받는다. 새로 순위에 든 날은 둘 다 받아 당일 박스를 채운다.
 * 페이지(100건)를 받을 때마다 품질 기준으로 거르고 통과 수로 목표를 센다. 정렬·언어마다 페이지 상한을 지킨다.
 * 리뷰 요약은 전체 언어 기준으로 매일 별도 요청한다. 리뷰와 요약 모두 무료 게임은 전체, 유료 게임은 Steam 구매 기준이다.
 * 다시 받아서 달라질 수 있을 때만 다음 날 다시 시도한다: 도움이 됨 순에서 Steam 이 0건을 돌려주면 요일과 상관없이 다음 날 다시 받고,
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
	private final ReviewRepository reviewRepository;
	private final SteamProperties.Review reviewConfig;
	private final Set<Integer> excludedContentDescriptors;
	private final Clock clock;

	public GameCollectService(SteamClient steamClient, AppDetailsParser appDetailsParser,
			ReviewPageParser reviewPageParser, CollectDataWriter writer, ReviewQualityFilter qualityFilter,
			ReviewRepository reviewRepository, SteamProperties properties, Clock clock) {
		this.steamClient = steamClient;
		this.appDetailsParser = appDetailsParser;
		this.reviewPageParser = reviewPageParser;
		this.writer = writer;
		this.qualityFilter = qualityFilter;
		this.reviewRepository = reviewRepository;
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
		// 새로 순위에 든 날(순위 밖에서 돌아온 날 포함)과 아직 한 번도 수집을 마치지 못한 게임은 박스를 당일 채운다
		boolean firstDay = !game.isRanked() || game.getLastSyncedAt() == null || reviewConfig.fillAllToday();
		boolean helpfulDue = isHelpfulDue(game, today, firstDay, reviewConfig);
		// 받은 응답을 담아 두고, 플레이 시간 검사를 생략하기로 하면 같은 응답으로 한 번 더 거른다(Steam 에 다시 요청하지 않음)
		Map<String, String> pages = new HashMap<>();
		ReviewFetch fetch = fetchReviews(appId, game.getId(), purchaseType, firstDay, helpfulDue, false, pages);
		PlaytimeCheck playtime = playtimeCheck(game.getId(), fetch.quality);
		if (playtime.skip()) {
			fetch = fetchReviews(appId, game.getId(), purchaseType, firstDay, helpfulDue, true, pages);
		}
		fetch.deferredLogs.forEach(Runnable::run);
		// 도움이 됨 순에서 Steam 이 0건을 돌려줬을 때만 다음 날 다시 받는다(받았는데 모두 걸러졌으면 다시 받아도 같다)
		boolean noReviews = helpfulDue && fetch.helpfulReceived == 0;
		ReviewSummary summary = reviewPageParser.parseSummary(steamClient.fetchReviewSummary(appId, purchaseType));
		CollectDataWriter.SavedReviews saved = writer.saveReviews(game.getId(), summary,
				new ReviewBatch(helpfulDue, fetch.helpfulReceived, fetch.helpful.passed, fetch.recent.passed, fetch.rejected),
				now);

		// 성공 줄은 진행률을 붙여 CollectJob 이 찍는다
		String detail = ("appId=%d name=%s 무료=%s 가격저장=%s 도움이됨수집=%s 신규리뷰=%d건 재분석=%d건 박스=%d건 %s"
				+ " 페이지상한=%s 최신순멈춤=%s 플레이검사생략=%s 플레이시간없음=%s").formatted(
				appId, details.name(), free, priceSaved, helpfulDue, saved.created(), saved.modified(),
				saved.boxSize(), fetch.quality.summary(), fetch.pageCapped, fetch.recentStops(), playtime.skip(),
				playtime.evidence());
		if (noReviews) {
			log.warn("[collect] 도움순 리뷰 0건 appId={} name={} 구매기준={} (다음 날 요일과 상관없이 다시 시도)",
					appId, details.name(), purchaseType);
			CollectOutcome outcome = free ? CollectOutcome.COLLECTED_FREE_NO_REVIEWS : CollectOutcome.COLLECTED_NO_REVIEWS;
			return new GameCollectResult(outcome, fetch.quality, fetch.pageCapped, detail);
		}
		if (helpfulDue && fetch.helpful.passed.isEmpty()) {
			log.info("[collect] 도움순 리뷰 모두 품질 제외 appId={} name={} 받음={}건 (다시 받아도 같아 수집 완료로 기록)",
					appId, details.name(), fetch.helpfulReceived);
		}
		CollectOutcome outcome = free ? CollectOutcome.COLLECTED_FREE : CollectOutcome.COLLECTED;
		return new GameCollectResult(outcome, fetch.quality, fetch.pageCapped, detail);
	}

	/** 그날 받을 리뷰를 받는다(첫날: 도움이 됨 순 → 최신순 → 박스에 못 들 리뷰 버림, 평소: 최신순 → 차례면 도움이 됨 순) */
	private ReviewFetch fetchReviews(long appId, Long gameId, ReviewPurchaseType purchaseType, boolean firstDay,
			boolean helpfulDue, boolean skipPlaytime, Map<String, String> pages) {
		ReviewFetch fetch = new ReviewFetch(skipPlaytime, pages, reviewRepository.findRecentFetchedKeys(gameId));
		if (firstDay) {
			fetchHelpful(appId, purchaseType, fetch);
			fetchRecent(appId, gameId, purchaseType, true, fetch);
			trimToBox(fetch);
		} else {
			fetchRecent(appId, gameId, purchaseType, false, fetch);
			if (helpfulDue) {
				fetchHelpful(appId, purchaseType, fetch);
			}
		}
		return fetch;
	}

	/**
	 * 이 게임만 플레이 시간 검사를 생략할지 정한다. 통합 런처로 실행되는 게임은 Steam 이 작성 시점 플레이 시간을 기록하지 않아
	 * 거의 모든 리뷰가 '플레이없음'으로 걸린다. 그날 받은 리뷰(최소 표본 이상)에서 플레이 시간이 없는 비율이 기준 이상이면 생략한다.
	 * 그날 받은 수가 표본보다 적으면 이미 저장된 리뷰의 비율로 본다(생략한 날 저장된 리뷰는 플레이 시간이 비어 있다).
	 * 판정은 저장하지 않고 매번 새로 한다.
	 */
	PlaytimeCheck playtimeCheck(Long gameId, ReviewQualityStats received) {
		SteamProperties.Quality quality = reviewConfig.quality();
		long total = received.fetched();
		long missing = received.rejected(ReviewRejectReason.NO_PLAYTIME);   // 플레이 시간 검사가 가장 먼저라 없음 수와 같다
		String basis = "받은리뷰";
		if (total < quality.noPlaytimeMinSample()) {
			total = reviewRepository.countByGameId(gameId);
			missing = reviewRepository.countByGameIdAndPlaytimeAtReviewIsNull(gameId);
			basis = "저장리뷰";
		}
		if (total < quality.noPlaytimeMinSample()) {
			return new PlaytimeCheck(false, "표본부족");
		}
		boolean skip = missing >= quality.noPlaytimeSkipRatio() * total;
		return new PlaytimeCheck(skip, missing + "/" + total + "(" + basis + ")");
	}

	/**
	 * 플레이 시간 검사 생략 판정.
	 *
	 * @param evidence 로그용 판정 근거: "2280/2285(받은리뷰)", "480/500(저장리뷰)", "표본부족"
	 */
	record PlaytimeCheck(boolean skip, String evidence) {
	}

	/**
	 * 오늘 도움이 됨 순을 받을 차례인지. 날짜는 KST 기준.
	 * 새로 순위에 든 날, 한 번도 받은 적 없을 때, 지난번에 Steam 이 0건을 돌려줬을 때는 바로 받는다.
	 * 그 밖에는 마지막 수집 뒤 주기(일)가 지났고, 요일 나누기를 켰으면 게임마다 정해진 요일(게임 id % 7)일 때만 받는다.
	 */
	static boolean isHelpfulDue(Game game, LocalDate today, boolean firstDay, SteamProperties.Review config) {
		Instant lastSynced = game.getHelpfulReviewsSyncedAt();
		if (firstDay || lastSynced == null || game.getHelpfulReviewsEmptyAt() != null) {
			return true;
		}
		LocalDate lastDate = LocalDate.ofInstant(lastSynced, COLLECT_ZONE);
		if (ChronoUnit.DAYS.between(lastDate, today) < config.helpfulIntervalDays()) {
			return false;
		}
		return !config.helpfulWeekdaySplit() || Math.floorMod(game.getId(), 7) == today.getDayOfWeek().getValue() % 7;
	}

	/**
	 * 도움이 됨 순 칸 후보를 받는다. 목표는 박스 크기에서 최신순 칸이 차지할 수(최대 recentSlot)를 뺀 수라서,
	 * 최신순이 모자라면 남는 자리까지 받는다. 언어 순서대로 받고, 앞 언어로 목표가 차면 다음 언어는 요청하지 않는다.
	 * 최신순 리뷰(DB 에 있는 것과 이번에 받은 것)와 겹친 리뷰는 최신순 칸에서 이미 셌으므로 목표에 세지 않는다.
	 */
	private void fetchHelpful(long appId, ReviewPurchaseType purchaseType, ReviewFetch fetch) {
		Set<String> recentIds = new HashSet<>(fetch.recent.passedIds);
		fetch.storedRecent.forEach(stored -> recentIds.add(stored.steamReviewId()));
		int target = reviewConfig.boxSize() - Math.min(recentIds.size(), reviewConfig.recentSlot());
		fetch.helpfulFetched = true;
		int counted = 0;
		for (String language : reviewConfig.languages()) {
			int need = target - counted;
			if (need <= 0) {
				break;
			}
			PageResult result = fetchPages(appId, language, ReviewSort.HELPFUL, purchaseType, need, null, fetch,
					fetch.helpful, recentIds);
			fetch.helpfulReceived += result.received();
			counted += result.passed();
		}
	}

	/**
	 * 첫날은 최신순이 모자랄 때를 대비해 도움이 됨 순을 박스 크기까지 받는다. 최신순을 받은 뒤 박스를 미리 계산해 보고,
	 * 박스에 들어가지 못하는 새 리뷰는 정렬과 상관없이 저장하지 않고 버린다(목표를 넘은 통과분은 버린다는 원칙).
	 * 겹친 리뷰는 목표에 세지 않고 받으므로 최신순도 칸보다 많이 모일 수 있다.
	 * 미리 계산에는 이번에 받은 두 정렬과 DB 에 이미 있는 최신순 리뷰(돌아온 게임)를 쓰고, 이번에 품질 기준에 걸린 리뷰는 뺀다.
	 */
	private void trimToBox(ReviewFetch fetch) {
		Set<String> rejectedIds = new HashSet<>();
		fetch.rejected.forEach(item -> rejectedIds.add(item.steamReviewId()));
		Map<String, Long> keys = new HashMap<>();
		Map<String, BoxCandidate> candidates = new LinkedHashMap<>();
		for (RecentReviewKey stored : fetch.storedRecent) {
			if (!rejectedIds.contains(stored.steamReviewId())) {
				long key = keys.computeIfAbsent(stored.steamReviewId(), id -> (long) keys.size());
				candidates.put(stored.steamReviewId(),
						new BoxCandidate(key, stored.language(), null, true, stored.writtenAt()));
			}
		}
		for (ReviewItem item : fetch.recent.passed) {
			long key = keys.computeIfAbsent(item.steamReviewId(), id -> (long) keys.size());
			candidates.put(item.steamReviewId(), new BoxCandidate(key, item.language(), null, true, item.writtenAt()));
		}
		Map<String, Integer> rankByLanguage = new HashMap<>();
		for (ReviewItem item : fetch.helpful.passed) {
			long key = keys.computeIfAbsent(item.steamReviewId(), id -> (long) keys.size());
			int rank = rankByLanguage.merge(item.language(), 1, Integer::sum);
			boolean recent = candidates.containsKey(item.steamReviewId());
			candidates.put(item.steamReviewId(), new BoxCandidate(key, item.language(), rank, recent, item.writtenAt()));
		}
		Set<Long> box = ReviewBoxCalculator.select(List.copyOf(candidates.values()), reviewConfig.languages(),
				reviewConfig.helpfulSlot(), reviewConfig.recentSlot());
		fetch.helpful.passed.removeIf(item -> !box.contains(keys.get(item.steamReviewId())));
		fetch.recent.passed.removeIf(item -> !box.contains(keys.get(item.steamReviewId())));
	}

	/**
	 * 최신순 칸 후보를 받는다. 언어마다 최신순 기준 시각(최신순으로 받은 가장 최근 리뷰의 작성 시각)보다 오래된 리뷰를 만나면 멈춘다.
	 * 앞 언어부터 받고, 앞 언어로 최신순 칸이 차 있으면 다음 언어는 요청하지 않는다(그 언어의 기준 시각도 그대로).
	 * 이미 있는 게임은 하루 상한(언어 합계)까지만 받고, 건너뛴 리뷰는 다시 받지 않는다. 첫날은 상한 없이 칸까지 받는다.
	 * 도움이 됨 순 리뷰(이번에 받았으면 그것, 아니면 DB 의 순위)와 겹친 리뷰는 도움이 됨 순 칸에서 이미 셌으므로
	 * 가진 수와 목표 어디에도 세지 않는다.
	 */
	private void fetchRecent(long appId, Long gameId, ReviewPurchaseType purchaseType, boolean firstDay,
			ReviewFetch fetch) {
		Set<String> helpfulIds = fetch.helpfulFetched ? fetch.helpful.passedIds
				: new HashSet<>(reviewRepository.findHelpfulRankedSteamReviewIds(gameId));
		int slot = reviewConfig.boxSize() - Math.min(helpfulIds.size(), reviewConfig.helpfulSlot());
		int capLeft = firstDay ? Integer.MAX_VALUE : reviewConfig.recentDailyCap();
		long earlierLanguages = 0;
		for (String language : reviewConfig.languages()) {
			long have = fetch.storedRecent.stream()
					.filter(stored -> stored.language().equals(language) && !helpfulIds.contains(stored.steamReviewId()))
					.count();
			long need = slot - earlierLanguages;
			if (need <= 0 || capLeft <= 0) {
				fetch.recentStops.put(language, RecentStop.NOT_FETCHED);
				continue;
			}
			int limit = (int) Math.min(capLeft, need);
			Instant stopBefore = reviewRepository.findNewestRecentWrittenAt(gameId, language);
			PageResult result = fetchPages(appId, language, ReviewSort.RECENT, purchaseType, limit, stopBefore, fetch,
					fetch.recent, helpfulIds);
			RecentStop stop = result.stop() == PageStop.LIMIT
					? (limit < need ? RecentStop.DAILY_CAP : RecentStop.SLOT_FULL)
					: RecentStop.of(result.stop());
			fetch.recentStops.put(language, stop);
			if (stop == RecentStop.DAILY_CAP) {
				fetch.deferredLogs.add(() -> log.warn(
						"[collect] 최신순 하루 상한 도달 appId={} 언어={} 상한={}건 (건너뛴 리뷰는 다시 받지 않음)",
						appId, language, reviewConfig.recentDailyCap()));
			}
			capLeft -= result.passed();
			earlierLanguages += have + result.passed();
		}
	}

	/**
	 * 한 정렬·언어의 리뷰를 페이지(100건)씩 받아 품질 기준으로 거르고, 통과한 리뷰를 lane 에 limit 건까지 더한다.
	 * 다른 칸에서 이미 센 리뷰(otherSlotIds)는 두 칸에 겹쳐 박스에서 한 번만 세므로, lane 에 더하되 limit 에는 세지 않는다
	 * (겹친 만큼 다른 리뷰를 더 받아 빈자리를 채운다).
	 * 받은 리뷰는 모두 품질 통계에 세고, 걸린 리뷰는 fetch.rejected 에 모은다.
	 * 페이지를 넘기는 사이 순서가 바뀌어 같은 리뷰가 다시 오면 처음 것만 센다(seen).
	 * 기준 시각과 같은 초의 리뷰(대개 이미 가진 리뷰)도 통과 수에 들어가 하루 상한을 한두 건 깎을 수 있다.
	 * 페이지 끝에서 통과 수가 limit 에 정확히 닿으면 다음 페이지를 보지 않으므로, 새 리뷰가 딱 limit 건인 날도 상한 도달로 남는다.
	 *
	 * @param stopBefore 이 시각보다 오래된(작성 시각 &lt; stopBefore) 리뷰를 만나면 멈춘다. null 이면 보지 않는다
	 */
	private PageResult fetchPages(long appId, String language, ReviewSort sort, ReviewPurchaseType purchaseType,
			int limit, Instant stopBefore, ReviewFetch fetch, Lane lane, Set<String> otherSlotIds) {
		int maxPages = reviewConfig.maxPagesPerLanguage();
		int passed = 0;
		int received = 0;
		int overflow = 0;   // 통과했지만 limit 를 넘어 버린 수. 0 보다 크면 받지 못한 새 리뷰가 있다
		String cursor = FIRST_CURSOR;
		for (int pages = 0; ; pages++) {
			if (pages == maxPages) {
				int passedSoFar = passed;
				fetch.deferredLogs.add(() -> log.info("[collect] 페이지 상한 도달 appId={} 정렬={} 언어={} 페이지={} 통과={}/{}건"
						+ " (Steam 에 더 있을 수 있음, 모인 만큼 저장)", appId, sort, language, maxPages, passedSoFar, limit));
				fetch.pageCapped = true;
				return new PageResult(PageStop.PAGE_CAP, passed, received);
			}
			String pageCursor = cursor;
			ReviewPage page = reviewPageParser.parse(fetch.pages.computeIfAbsent(
					sort + "|" + language + "|" + purchaseType + "|" + cursor,
					key -> steamClient.fetchReviews(appId, language, sort, purchaseType, pageCursor, PAGE_SIZE)));
			for (ReviewItem review : page.reviews()) {
				if (stopBefore != null && review.writtenAt().isBefore(stopBefore)) {
					return new PageResult(overflow > 0 ? PageStop.LIMIT : PageStop.REACHED_KNOWN, passed, received);
				}
				if (!lane.seen.add(review.steamReviewId())) {
					continue;
				}
				received++;
				Optional<ReviewRejectReason> reason = qualityFilter.check(review, fetch.skipPlaytime);
				fetch.quality.count(reason);
				if (reason.isPresent()) {
					fetch.rejected.add(review);
				} else if (otherSlotIds.contains(review.steamReviewId())) {
					lane.add(review);
				} else if (passed < limit) {
					lane.add(review);
					passed++;
				} else if (stopBefore == null || !review.writtenAt().equals(stopBefore)) {
					// 기준 시각과 같은 초의 리뷰는 대개 이미 가진 리뷰라 넘친 수로 세지 않는다
					overflow++;
				}
			}
			String next = page.cursor();
			boolean last = page.reviews().isEmpty() || next == null || next.equals(cursor);
			if (overflow > 0) {
				return new PageResult(PageStop.LIMIT, passed, received);
			}
			if (last) {
				return new PageResult(PageStop.END, passed, received);
			}
			if (passed >= limit) {
				return new PageResult(PageStop.LIMIT, passed, received);   // 다음 페이지에 더 있을 수 있다
			}
			cursor = next;
		}
	}

	/** 페이지 받기를 멈춘 이유 */
	private enum PageStop { LIMIT, REACHED_KNOWN, END, PAGE_CAP }

	private record PageResult(PageStop stop, int passed, int received) {
	}

	/** 최신순이 멈춘 이유. label 은 로그에 쓰는 고정 이름이라 운영에서 grep 한다 */
	enum RecentStop {
		REACHED_KNOWN("가진리뷰"), SLOT_FULL("칸참"), DAILY_CAP("하루상한"), END("끝"), PAGE_CAP("페이지상한"),
		NOT_FETCHED("안받음");

		private final String label;

		RecentStop(String label) {
			this.label = label;
		}

		static RecentStop of(PageStop stop) {
			return switch (stop) {
				case REACHED_KNOWN -> REACHED_KNOWN;
				case END -> END;
				case PAGE_CAP -> PAGE_CAP;
				case LIMIT -> SLOT_FULL;
			};
		}
	}

	/** 한 정렬에서 이번에 통과한 리뷰(순서대로)와 본 리뷰 id */
	private static final class Lane {
		final List<ReviewItem> passed = new ArrayList<>();
		final Set<String> passedIds = new HashSet<>();
		final Set<String> seen = new HashSet<>();

		void add(ReviewItem review) {
			passed.add(review);
			passedIds.add(review.steamReviewId());
		}
	}

	/** 게임 하나에서 이번에 받은 리뷰와 통계 */
	private static final class ReviewFetch {
		final boolean skipPlaytime;
		/** 받은 응답(정렬|언어|구매기준|커서 → 본문). 다시 거를 때 같은 응답을 쓴다 */
		final Map<String, String> pages;
		/** DB 에 이미 있는 최신순 리뷰(받기 전에 한 번 읽는다) */
		final List<RecentReviewKey> storedRecent;
		/** 최종 결과에서만 남길 로그(다시 거르면 처음 것은 버린다) */
		final List<Runnable> deferredLogs = new ArrayList<>();
		final ReviewQualityStats quality = new ReviewQualityStats();
		final Lane helpful = new Lane();
		final Lane recent = new Lane();
		final List<ReviewItem> rejected = new ArrayList<>();
		final Map<String, RecentStop> recentStops = new LinkedHashMap<>();
		boolean helpfulFetched;
		int helpfulReceived;
		boolean pageCapped;

		ReviewFetch(boolean skipPlaytime, Map<String, String> pages, List<RecentReviewKey> storedRecent) {
			this.skipPlaytime = skipPlaytime;
			this.pages = pages;
			this.storedRecent = storedRecent;
		}

		/** 로그용: "koreana:가진리뷰,english:안받음" */
		String recentStops() {
			return recentStops.entrySet().stream()
					.map(e -> e.getKey() + ":" + e.getValue().label)
					.collect(Collectors.joining(","));
		}
	}
}
