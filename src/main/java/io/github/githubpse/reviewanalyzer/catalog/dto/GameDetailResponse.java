package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 게임 상세. 스팀 평가는 전체 언어 기준이다.
 * storeRank 는 Steam 상점 한국 "최고 인기" 순위를 게임만 센 번호(1부터 빈칸 없음). null 이면 현재 수집 대상 순위 밖이다.
 * 상세는 계속 볼 수 있고, 정보·가격·리뷰는 더 이상 갱신하지 않는다(다시 순위에 들면 그날부터 갱신).
 * priceHistory 는 최근 기간의 일별 가격을 날짜 오름차순으로 담는다(차트용). 무료 게임이면 비어 있다.
 */
public record GameDetailResponse(
		Long id,
		Long steamAppId,
		GameStatus status,
		String name,
		String shortDescription,
		String headerImageUrl,
		String releaseDateText,
		LocalDate releaseDate,
		Boolean comingSoon,
		Boolean free,
		Boolean koreanTextSupported,
		Boolean koreanVoiceSupported,
		Integer reviewScore,
		String reviewScoreLabel,
		Integer totalPositive,
		Integer totalNegative,
		Integer totalReviews,
		Instant lastSyncedAt,
		Integer storeRank,
		String storeUrl,
		PriceResponse price,
		List<PriceResponse> priceHistory) {

	public static GameDetailResponse of(Game game, PriceResponse latestPrice, List<PriceResponse> priceHistory) {
		return new GameDetailResponse(
				game.getId(),
				game.getSteamAppId(),
				GameStatus.of(game),
				game.getName(),
				game.getShortDescription(),
				game.getHeaderImageUrl(),
				game.getReleaseDateText(),
				game.getReleaseDate(),
				game.getComingSoon(),
				game.getFree(),
				game.getKoreanTextSupported(),
				game.getKoreanVoiceSupported(),
				game.getReviewScore(),
				ReviewScoreLabel.labelOf(game.getReviewScore()),
				game.getTotalPositive(),
				game.getTotalNegative(),
				game.getTotalReviews(),
				game.getLastSyncedAt(),
				game.getStoreRank(),
				"https://store.steampowered.com/app/" + game.getSteamAppId() + "/",
				latestPrice,
				priceHistory);
	}
}
