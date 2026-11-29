package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.time.Instant;

/**
 * 게임 목록 항목. 수집 중(COLLECTING)이면 아직 받지 못한 필드는 null 이다.
 * price 는 무료 게임이거나 가격 이력이 없으면 null.
 * rank 는 목록 안 순위(1위부터, 무료·비게임 등을 뺀 순서). 화면에는 이 값을 보여 준다.
 * chartRank 는 Steam 최고 동시접속자 차트(전 세계) 원래 순위로, 뺀 앱 때문에 번호가 건너뛴다.
 * chartRankedAt 은 이 순위를 반영한 시각(수집 시각). 화면은 "기준 날짜"로 보여 준다.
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
		Integer rank,
		Integer chartRank,
		Integer chartPeakPlayers,
		Instant chartRankedAt,
		PriceResponse price) {

	public static GameSummaryResponse of(Game game, Integer rank, PriceResponse latestPrice) {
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
				rank,
				game.getChartRank(),
				game.getChartPeakPlayers(),
				game.getChartRankedAt(),
				latestPrice);
	}
}
