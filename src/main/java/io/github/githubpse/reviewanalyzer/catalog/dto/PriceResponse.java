package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import java.time.LocalDate;

/**
 * 가격. DB 는 Steam 원본 단위(KRW x 100)로 저장하므로 여기서 원 단위로 바꾼다.
 */
public record PriceResponse(
		String currency,
		long initialPrice,
		long finalPrice,
		int discountPercent,
		LocalDate collectedDate) {

	private static final long STEAM_PRICE_UNIT = 100;

	public static PriceResponse from(GamePriceHistory history) {
		return new PriceResponse(
				history.getCurrency(),
				history.getInitialPrice() / STEAM_PRICE_UNIT,
				history.getFinalPrice() / STEAM_PRICE_UNIT,
				history.getDiscountPercent(),
				history.getCollectedDate());
	}
}
