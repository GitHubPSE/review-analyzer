package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import io.github.githubpse.reviewanalyzer.catalog.repository.GamePriceHistoryRepository;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.PriceInfo;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewSummary;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Instant;
import java.time.LocalDate;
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
	private final GamePriceHistoryRepository priceHistoryRepository;
	private final ReviewRepository reviewRepository;

	public CollectDataWriter(GameRepository gameRepository, GamePriceHistoryRepository priceHistoryRepository,
			ReviewRepository reviewRepository) {
		this.gameRepository = gameRepository;
		this.priceHistoryRepository = priceHistoryRepository;
		this.reviewRepository = reviewRepository;
	}

	/**
	 * 앱 종류를 기록하고, 게임이면 정보를 갱신한 뒤 유료 게임이면 오늘(collectedDate) 가격을 저장한다.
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

	/**
	 * 오늘 TOP N 으로 고른 게임에 순위를 기록하고, 그 밖의 게임은 순위를 비운다.
	 * 목록 API 가 순위로 대상을 고르므로 한 트랜잭션에서 바꾼다.
	 */
	@Transactional
	public void updateChartRanks(List<RankedGame> ranked, Instant rankedAt) {
		Map<Long, RankedGame> byGameId = new LinkedHashMap<>();
		ranked.forEach(r -> byGameId.put(r.gameId(), r));

		for (Game game : gameRepository.findRanked()) {
			if (!byGameId.containsKey(game.getId())) {
				game.dropFromChart();
			}
		}
		for (RankedGame r : byGameId.values()) {
			Game game = gameRepository.findById(r.gameId())
					.orElseThrow(() -> new IllegalStateException("game not found: " + r.gameId()));
			game.rankInChart(r.rank(), r.peakPlayers(), rankedAt);
		}
	}

	/** 순위를 기록할 게임. rank 는 Steam 차트 순위(비게임 앱 포함 순위라 건너뛰는 번호가 있을 수 있다). */
	public record RankedGame(Long gameId, int rank, int peakPlayers) {
	}

	/**
	 * 새 리뷰만 저장하고 리뷰 요약을 갱신한 뒤 동기화 시각을 기록한다. 품질 기준은 호출하는 쪽에서 이미 적용했다.
	 *
	 * @param helpfulCollected 이번 실행에 "도움이 됨 순"까지 수집했으면 true → helpful_reviews_synced_at 갱신
	 * @return 새로 저장한 리뷰 수
	 */
	@Transactional
	public int saveReviews(Long gameId, ReviewSummary summary, List<ReviewItem> items, Instant collectedAt,
			boolean helpfulCollected) {
		Game game = gameRepository.findById(gameId)
				.orElseThrow(() -> new IllegalStateException("game not found: " + gameId));

		// 페이지를 넘기는 사이 같은 리뷰가 두 페이지에 걸칠 수 있어 먼저 메모리에서 중복 제거
		Map<String, ReviewItem> unique = new LinkedHashMap<>();
		items.forEach(item -> unique.putIfAbsent(item.steamReviewId(), item));

		Set<String> existing = unique.isEmpty()
				? Set.of()
				: reviewRepository.findExistingSteamReviewIds(unique.keySet());

		List<Review> newReviews = unique.values().stream()
				.filter(item -> !existing.contains(item.steamReviewId()))
				.map(item -> Review.of(game, item.steamReviewId(), item.language(), item.positive(),
						item.content(), item.playtimeAtReview(), item.votesUp(), item.writtenAt(), collectedAt))
				.toList();
		reviewRepository.saveAll(newReviews);

		game.updateReviewSummary(summary.reviewScore(), summary.totalPositive(),
				summary.totalNegative(), summary.totalReviews());
		game.markSynced(collectedAt);
		if (helpfulCollected) {
			game.markHelpfulReviewsSynced(collectedAt);
		}
		return newReviews.size();
	}
}
