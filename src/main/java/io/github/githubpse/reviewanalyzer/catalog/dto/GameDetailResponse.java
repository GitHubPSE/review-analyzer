package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 게임 상세. 스팀 평가는 전체 언어 기준이다.
 * storeRank 는 Steam 상점 한국 "최고 인기" 순위(상점 화면 번호 그대로). null 이면 현재 수집 대상 순위 밖이다.
 * 상세는 계속 볼 수 있고, 리뷰는 갱신되지 않으며 유료 게임의 가격은 계속 수집된다.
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
