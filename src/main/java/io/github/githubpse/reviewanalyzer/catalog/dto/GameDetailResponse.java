package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 게임 상세. 스팀 평가는 전체 언어 기준이다.
 * storeRank 는 Steam 상점 한국 "최고 인기" 순위를 게임만 센 번호(1부터 빈칸 없음), paidRank 는 유료 게임만 센 번호
 * (목록에서 유료만 볼 때의 화면 순위와 같다, 무료 게임이면 null). storeRankedAt 은 마지막으로 순위를 매긴 시각
 * (상점 순위를 받기 시작한 시각)이고, 순위 밖이면 마지막으로 순위에 든 시각이다.
 *
 * <p>ranked 가 false 면 오늘 수집 대상 순위 밖이다. 상세는 계속 볼 수 있지만 정보·가격·리뷰를 더 이상 갱신하지 않으므로,
 * 바뀌지 않는 정보(이름, 소개, 이미지, 출시일, 무료 여부, 한국어 지원, 장르, 개발사, 배급사, 플레이 방식, 상점 링크)만 주고
 * 순위·가격·가격 추이·Steam 평가·메타크리틱 점수·스크린샷은 null 이나 빈 값으로 숨긴다. 다시 순위에 들면 그날부터 갱신된다.
 * genres 와 metacriticScore 는 목록 응답과 같은 이름·형태다. genres·developers·publishers·features 는 없으면 빈 배열이다.
 * screenshots 는 상점에 나온 순서대로 최대 5장이고, 스크린샷이 없거나 아직 수집하지 않았으면 빈 배열이다.
 * priceHistory 는 최근 기간의 일별 가격을 날짜 오름차순으로 담는다(차트용). 무료 게임이면 비어 있다.
 */
public record GameDetailResponse(
		Long id,
		Long steamAppId,
		GameStatus status,
		String name,
		String shortDescription,
		String headerImageUrl,
		List<ScreenshotResponse> screenshots,
		String releaseDateText,
		LocalDate releaseDate,
		Boolean comingSoon,
		Boolean free,
		Boolean koreanTextSupported,
		Boolean koreanVoiceSupported,
		List<String> genres,
		List<String> developers,
		List<String> publishers,
		List<GameFeature> features,
		Integer reviewScore,
		String reviewScoreLabel,
		Integer totalPositive,
		Integer totalNegative,
		Integer totalReviews,
		Integer metacriticScore,
		Instant lastSyncedAt,
		boolean ranked,
		Integer storeRank,
		Integer paidRank,
		Instant storeRankedAt,
		String storeUrl,
		PriceResponse price,
		List<PriceResponse> priceHistory) {

	/**
	 * @param genres   장르 이름. 없으면 빈 목록
	 * @param features 플레이 방식. 없으면 빈 목록
	 * @param paidRank 유료 순위. 무료 게임이나 순위 밖이면 null
	 */
	public static GameDetailResponse of(Game game, List<String> genres, List<GameFeature> features,
			Integer paidRank, PriceResponse latestPrice, List<PriceResponse> priceHistory) {
		boolean ranked = game.isRanked();
		return new GameDetailResponse(
				game.getId(),
				game.getSteamAppId(),
				GameStatus.of(game),
				game.getName(),
				game.getShortDescription(),
				game.getHeaderImageUrl(),
				ranked ? screenshotsOf(game) : List.of(),
				game.getReleaseDateText(),
				game.getReleaseDate(),
				game.getComingSoon(),
				game.getFree(),
				game.getKoreanTextSupported(),
				game.getKoreanVoiceSupported(),
				List.copyOf(genres),
				orEmpty(game.getDevelopers()),
				orEmpty(game.getPublishers()),
				List.copyOf(features),
				ranked ? game.getReviewScore() : null,
				ranked ? ReviewScoreLabel.labelOf(game.getReviewScore()) : null,
				ranked ? game.getTotalPositive() : null,
				ranked ? game.getTotalNegative() : null,
				ranked ? game.getTotalReviews() : null,
				ranked ? game.getMetacriticScore() : null,
				game.getLastSyncedAt(),
				ranked,
				game.getStoreRank(),
				ranked ? paidRank : null,
				game.getStoreRankedAt(),
				"https://store.steampowered.com/app/" + game.getSteamAppId() + "/",
				ranked ? latestPrice : null,
				ranked ? priceHistory : List.of());
	}

	/** 저장된 null(아직 수집 전)도 빈 배열로 준다 */
	private static List<ScreenshotResponse> screenshotsOf(Game game) {
		return game.getScreenshots() == null ? List.of()
				: game.getScreenshots().stream().map(ScreenshotResponse::from).toList();
	}

	/** 저장된 null(정보 없음)을 빈 배열로 준다 */
	private static List<String> orEmpty(List<String> names) {
		return names == null ? List.of() : List.copyOf(names);
	}
}
