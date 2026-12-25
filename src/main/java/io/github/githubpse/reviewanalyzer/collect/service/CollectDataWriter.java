package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameTagRepository;
import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.PriceInfo;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewSummary;
import io.github.githubpse.reviewanalyzer.collect.dto.SteamTag;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 수집 결과 저장. 게임 1개 단위 트랜잭션이라 실패하면 그 게임의 저장만 롤백된다.
 * HTTP 호출은 이 클래스 밖(트랜잭션 밖)에서 끝낸 뒤 결과만 넘겨받는다.
 */
@Component
public class CollectDataWriter {

	private final GameRepository gameRepository;
	private final GameTagRepository gameTagRepository;
	private final GamePriceHistoryRepository priceHistoryRepository;
	private final ReviewRepository reviewRepository;
	private final ReviewAnalysisRepository reviewAnalysisRepository;
	private final SteamProperties.Review reviewConfig;

	public CollectDataWriter(GameRepository gameRepository, GameTagRepository gameTagRepository,
			GamePriceHistoryRepository priceHistoryRepository,
			ReviewRepository reviewRepository, ReviewAnalysisRepository reviewAnalysisRepository,
			SteamProperties properties) {
		this.gameRepository = gameRepository;
		this.gameTagRepository = gameTagRepository;
		this.priceHistoryRepository = priceHistoryRepository;
		this.reviewRepository = reviewRepository;
		this.reviewAnalysisRepository = reviewAnalysisRepository;
		this.reviewConfig = properties.collect().review();
	}

	/**
	 * 앱 종류를 기록하고, 게임이면 정보(개발사·배급사·메타크리틱 점수, 장르·카테고리 연결, 스크린샷 주소 포함)를 갱신한 뒤
	 * 유료 게임이면 오늘(collectedDate) 가격을 저장한다.
	 * 비게임 앱은 종류만 기록하고 정보·가격은 저장하지 않는다.
	 *
	 * @return 가격 이력을 새로 저장했으면 true (비게임, 무료, 가격 정보 없음, 오늘 이미 저장됨이면 false)
	 */
	@Transactional
	public boolean saveDetails(Long gameId, AppDetails details, LocalDate collectedDate) {
		Game game = gameRepository.findById(gameId)
				.orElseThrow(() -> new IllegalStateException("game not found: " + gameId));
		game.updateAppType(details.type());
		if (!details.isGame()) {
			return false;
		}
		game.updateDetails(details.name(), details.shortDescription(), details.headerImageUrl(),
				details.koreanTextSupported(), details.koreanVoiceSupported(),
				details.releaseDateText(), details.releaseDate(), details.comingSoon(), details.free());
		game.updateCredits(details.developers(), details.publishers(), details.metacriticScore());
		game.updateScreenshots(details.screenshots());
		gameTagRepository.replaceGenres(gameId, namesById(details.genres()));
		gameTagRepository.replaceCategories(gameId, namesById(details.categories()));

		PriceInfo price = details.price();
		if (Boolean.TRUE.equals(details.free()) || price == null) {
			return false;
		}
		if (priceHistoryRepository.existsByGameIdAndCollectedDate(gameId, collectedDate)) {
			return false;
		}
		priceHistoryRepository.save(GamePriceHistory.of(game, price.currency(), price.initialPrice(),
				price.finalPrice(), price.discountPercent(), collectedDate));
		return true;
	}

	/** 응답 순서를 지킨 id → 이름. 파서가 같은 id 를 이미 하나로 줄였다 */
	private static Map<Integer, String> namesById(List<SteamTag> tags) {
		Map<Integer, String> result = new LinkedHashMap<>();
		tags.forEach(tag -> result.put(tag.id(), tag.name()));
		return result;
	}

	/**
	 * 오늘 고른 게임(유료 TOP N + 순위 안 무료)에 상점 순위를 기록하고, 그 밖의 게임은 순위를 비우고 리뷰를 모두 박스 밖으로 뺀다.
	 * 목록 API 가 순위로 대상을 고르므로 한 트랜잭션에서 바꾼다.
	 */
	@Transactional
	public void updateStoreRanks(List<RankedGame> ranked, Instant rankedAt) {
		Map<Long, RankedGame> byGameId = new LinkedHashMap<>();
		ranked.forEach(r -> byGameId.put(r.gameId(), r));

		List<Long> dropped = new ArrayList<>();
		for (Game game : gameRepository.findRanked()) {
			if (!byGameId.containsKey(game.getId())) {
				game.dropFromStoreRanking();
				dropped.add(game.getId());
			}
		}
		if (!dropped.isEmpty()) {
			reviewRepository.clearBox(dropped);
		}
		for (RankedGame r : byGameId.values()) {
			Game game = gameRepository.findById(r.gameId())
					.orElseThrow(() -> new IllegalStateException("game not found: " + r.gameId()));
			game.rankInStore(r.rank(), rankedAt);
		}
	}

	/** 순위를 기록할 게임. rank 는 순위를 기록하는 게임만 센 번호(1부터 빈칸 없음)다. */
	public record RankedGame(Long gameId, int rank) {
	}

	/**
	 * 받은 리뷰를 저장하고 게임의 리뷰 박스를 다시 계산한 뒤 리뷰 요약·동기화 시각을 기록한다. 품질 기준은 호출하는 쪽에서 이미 적용했다.
	 *
	 * <ul>
	 *   <li>새 리뷰는 저장하고, 이미 있는 리뷰는 다시 받은 값으로 갱신한다(도움이 됨 수, 수정된 본문).
	 *       본문을 덮어쓴 리뷰는 예전 분석을 지워 다시 분석하게 한다.</li>
	 *   <li>도움이 됨 순 차례였으면 예전 순위를 지우고 이번 순서로 다시 매긴다. Steam 이 0건을 돌려줬으면 예전 순위와 수집 시각은 두고
	 *       다음 날 다시 받게 표시한다.</li>
	 *   <li>다시 받았는데 품질 기준에 걸린 기존 리뷰는 두 칸 후보에서 뺀다.</li>
	 * </ul>
	 *
	 * @return 새로 저장한 리뷰 수와 다시 분석하게 된(본문을 덮어쓴) 리뷰 수
	 */
	@Transactional
	public SavedReviews saveReviews(Long gameId, ReviewSummary summary, ReviewBatch batch, Instant collectedAt) {
		// Steam 이 0건을 돌려준 날은 받지 않은 것으로 보고 예전 순위를 그대로 둔다(일시적인 0건에 박스가 흔들리지 않게)
		boolean rerank = batch.helpfulFetched() && batch.helpfulReceived() > 0;
		if (rerank) {
			reviewRepository.clearHelpfulRanks(gameId);   // 영속성 컨텍스트를 비우므로 엔티티를 읽기 전에 한다
		}
		Game game = gameRepository.findById(gameId)
				.orElseThrow(() -> new IllegalStateException("game not found: " + gameId));

		Set<String> ids = new HashSet<>();
		batch.helpfulPassed().forEach(item -> ids.add(item.steamReviewId()));
		batch.recentPassed().forEach(item -> ids.add(item.steamReviewId()));
		batch.rejected().forEach(item -> ids.add(item.steamReviewId()));
		Map<String, Review> stored = new HashMap<>();
		if (!ids.isEmpty()) {
			reviewRepository.findBySteamReviewIdIn(ids).forEach(r -> stored.put(r.getSteamReviewId(), r));
		}

		Counts counts = new Counts();
		Map<String, Integer> rankByLanguage = new HashMap<>();
		Set<String> ranked = new HashSet<>();
		for (ReviewItem item : batch.helpfulPassed()) {
			Review review = upsert(game, item, stored, collectedAt, counts);
			// 페이지를 넘기는 사이 같은 리뷰가 두 페이지에 걸칠 수 있어 처음 나온 순서만 쓴다
			if (ranked.add(item.steamReviewId())) {
				review.rankInHelpful(rankByLanguage.merge(item.language(), 1, Integer::sum));
			}
		}
		for (ReviewItem item : batch.recentPassed()) {
			upsert(game, item, stored, collectedAt, counts).markRecentFetched();
		}
		for (ReviewItem item : batch.rejected()) {
			Review review = stored.get(item.steamReviewId());
			if (review != null) {
				refresh(review, item, counts);
				review.excludeFromSlots();
			}
		}
		if (!counts.modified.isEmpty()) {
			reviewAnalysisRepository.deleteByReviewIds(counts.modified);
		}
		reviewRepository.flush();

		Set<Long> box = ReviewBoxCalculator.select(reviewRepository.findBoxCandidates(gameId),
				reviewConfig.languages(), reviewConfig.helpfulSlot(), reviewConfig.recentSlot());
		reviewRepository.updateBox(gameId, box.toArray(Long[]::new));

		game = gameRepository.findById(gameId).orElseThrow();   // 위의 UPDATE 가 영속성 컨텍스트를 비웠다
		game.updateReviewSummary(summary.reviewScore(), summary.totalPositive(),
				summary.totalNegative(), summary.totalReviews());
		game.markSynced(collectedAt);
		if (batch.helpfulFetched()) {
			if (batch.helpfulReceived() > 0) {
				game.markHelpfulReviewsSynced(collectedAt);
			} else {
				game.markHelpfulReviewsEmpty(collectedAt);
			}
		}
		return new SavedReviews(counts.created, counts.modified.size(), box.size());
	}

	/** 이미 있으면 다시 받은 값으로 갱신하고, 없으면 새로 만든다(같은 실행에서 두 번 나오면 처음 만든 것을 쓴다) */
	private Review upsert(Game game, ReviewItem item, Map<String, Review> stored, Instant collectedAt, Counts counts) {
		Review review = stored.get(item.steamReviewId());
		if (review != null) {
			if (counts.refreshed.add(item.steamReviewId())) {
				refresh(review, item, counts);
			}
			return review;
		}
		review = reviewRepository.save(Review.of(game, item.steamReviewId(), item.language(), item.positive(),
				item.content(), item.playtimeAtReview(), item.votesUp(), item.writtenAt(), item.updatedAt(), collectedAt));
		stored.put(item.steamReviewId(), review);
		counts.refreshed.add(item.steamReviewId());
		counts.created++;
		return review;
	}

	private static void refresh(Review review, ReviewItem item, Counts counts) {
		if (review.refresh(item.positive(), item.content(), item.votesUp(), item.updatedAt())) {
			counts.modified.add(review.getId());
		}
	}

	/**
	 * 리뷰 저장 결과.
	 *
	 * @param created    새로 저장한 리뷰 수
	 * @param modified   본문을 덮어써 다시 분석하게 된 리뷰 수
	 * @param boxSize 다시 계산한 박스 크기
	 */
	public record SavedReviews(int created, int modified, int boxSize) {
	}

	private static final class Counts {
		int created;
		final List<Long> modified = new ArrayList<>();
		final Set<String> refreshed = new HashSet<>();
	}
}
