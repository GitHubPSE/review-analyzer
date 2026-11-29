package io.github.githubpse.reviewanalyzer.catalog.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 일별 가격 이력 (게임당 하루 1건). 가격은 Steam 원본 단위(KRW x 100) 그대로 저장한다.
 * collectedDate 는 Asia/Seoul 기준 날짜다.
 */
@Getter
@Entity
@Table(name = "game_price_history",
		uniqueConstraints = @UniqueConstraint(name = "uk_price_history_game_date",
				columnNames = {"game_id", "collected_date"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GamePriceHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "game_id", nullable = false)
	private Game game;

	@Column(nullable = false, length = 3)
	private String currency;

	@Column(nullable = false)
	private Long initialPrice;

	@Column(nullable = false)
	private Long finalPrice;

	@Column(nullable = false)
	private Integer discountPercent;

	@Column(nullable = false)
	private LocalDate collectedDate;

	private GamePriceHistory(Game game, String currency, Long initialPrice, Long finalPrice,
			Integer discountPercent, LocalDate collectedDate) {
		this.game = game;
		this.currency = currency;
		this.initialPrice = initialPrice;
		this.finalPrice = finalPrice;
		this.discountPercent = discountPercent;
		this.collectedDate = collectedDate;
	}

	public static GamePriceHistory of(Game game, String currency, Long initialPrice, Long finalPrice,
			Integer discountPercent, LocalDate collectedDate) {
		return new GamePriceHistory(game, currency, initialPrice, finalPrice, discountPercent, collectedDate);
	}
}
