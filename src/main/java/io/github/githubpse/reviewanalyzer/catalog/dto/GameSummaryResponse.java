package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 게임 목록 항목. 수집 중(COLLECTING)이면 아직 받지 못한 필드는 null 이다.
 * price 는 무료 게임이거나 가격 이력이 없으면 null.
 * rank 는 화면에 보여 줄 순위다. 무료 포함 목록이면 storeRank 와 같고, 유료만 보는 목록이면 1부터 다시 매긴다.
 * storeRank 는 Steam 상점 한국 "최고 인기" 순위를 게임만 센 번호(1부터 빈칸 없음)다. 제외 앱·비게임 등 뺀 줄은 번호를 차지하지 않는다.
 * storeRankedAt 은 이 순위를 반영한 시각(수집 시각). 화면은 "기준 날짜"로 보여 준다.
 * releaseDate·totalPositive·totalNegative 는 상세 응답과 같은 이름·형태다(화면은 출시 연도와 추천 비율에 쓴다).
 * genres 는 Steam 장르 이름을 Steam 장르 번호 순으로 담고, 없으면 빈 배열이다. metacriticScore 는 없으면 null.
 * aspectSummary 는 항목별 평가(AI 리뷰 분석)이고, 평가할 분석이 하나도 없으면 null.
 */
public record GameSummaryResponse(
		Long id,
		Long steamAppId,
		GameStatus status,
		String name,
		String headerImageUrl,
		Boolean free,
		Boolean koreanTextSupported,
		Boolean koreanVoiceSupported,
		Integer reviewScore,
		String reviewScoreLabel,
		Integer totalReviews,
		LocalDate releaseDate,
		Integer totalPositive,
		Integer totalNegative,
		List<String> genres,
		Integer metacriticScore,
		Integer rank,
		Integer storeRank,
		Instant storeRankedAt,
		PriceResponse price,
		GameAspectSummary aspectSummary) {

	public static GameSummaryResponse of(Game game, Integer rank, PriceResponse latestPrice, List<String> genres,
			GameAspectSummary aspectSummary) {
		return new GameSummaryResponse(
				game.getId(),
				game.getSteamAppId(),
				GameStatus.of(game),
				game.getName(),
				game.getHeaderImageUrl(),
				game.getFree(),
				game.getKoreanTextSupported(),
				game.getKoreanVoiceSupported(),
				game.getReviewScore(),
				ReviewScoreLabel.labelOf(game.getReviewScore()),
				game.getTotalReviews(),
				game.getReleaseDate(),
				game.getTotalPositive(),
				game.getTotalNegative(),
				List.copyOf(genres),
				game.getMetacriticScore(),
				rank,
				game.getStoreRank(),
				game.getStoreRankedAt(),
				latestPrice,
				aspectSummary);
	}
}
