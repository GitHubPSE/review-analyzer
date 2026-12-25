package io.github.githubpse.reviewanalyzer.catalog.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

@RepositoryTest
class GamePriceHistoryRepositoryTest {

	@Autowired
	GameRepository gameRepository;

	@Autowired
	GamePriceHistoryRepository priceHistoryRepository;

	@Autowired
	EntityManager em;

	Game game;

	@BeforeEach
	void setUp() {
		game = gameRepository.saveAndFlush(Game.register(999_101L));
	}

	@Test
	void 가격_이력을_저장하고_최신_수집일_순으로_조회한다() {
		priceHistoryRepository.save(price(LocalDate.of(2026, 11, 13), 6480000L, 0));
		priceHistoryRepository.save(price(LocalDate.of(2026, 11, 14), 3240000L, 50));
		priceHistoryRepository.flush();
		em.clear();

		List<GamePriceHistory> histories = priceHistoryRepository.findByGameIdOrderByCollectedDateDesc(game.getId());

		assertThat(histories).hasSize(2);
		GamePriceHistory latest = histories.get(0);
		assertThat(latest.getCollectedDate()).isEqualTo(LocalDate.of(2026, 11, 14));
		assertThat(latest.getInitialPrice()).isEqualTo(6480000L);
		assertThat(latest.getFinalPrice()).isEqualTo(3240000L);
		assertThat(latest.getDiscountPercent()).isEqualTo(50);
		assertThat(latest.getCurrency()).isEqualTo("KRW");
	}

	@Test
	void 같은_게임_같은_날짜로_중복_저장하면_예외가_발생한다() {
		LocalDate today = LocalDate.of(2026, 11, 14);
		priceHistoryRepository.saveAndFlush(price(today, 6480000L, 0));

		assertThatThrownBy(() -> priceHistoryRepository.saveAndFlush(price(today, 3240000L, 50)))
				.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 주어진_게임마다_가장_최근_수집일의_가격을_한_건씩_가져온다() {
		Game other = gameRepository.saveAndFlush(Game.register(999_102L));
		priceHistoryRepository.save(price(LocalDate.of(2026, 11, 13), 6480000L, 0));
		priceHistoryRepository.save(price(LocalDate.of(2026, 11, 14), 3240000L, 50));
		priceHistoryRepository.save(GamePriceHistory.of(other, "KRW", 1000000L, 1000000L, 0, LocalDate.of(2026, 11, 10)));
		Game notListed = gameRepository.saveAndFlush(Game.register(999_103L));
		priceHistoryRepository.save(GamePriceHistory.of(notListed, "KRW", 1000000L, 1000000L, 0, LocalDate.of(2026, 11, 14)));
		Game withoutPrice = gameRepository.saveAndFlush(Game.register(999_104L));
		priceHistoryRepository.flush();
		em.clear();

		List<GamePriceHistory> latest = priceHistoryRepository.findLatestOf(
				new Long[] {game.getId(), other.getId(), withoutPrice.getId()});

		assertThat(latest)
				.extracting(p -> p.getGame().getId(), GamePriceHistory::getCollectedDate)
				.containsExactlyInAnyOrder(
						tuple(game.getId(), LocalDate.of(2026, 11, 14)),
						tuple(other.getId(), LocalDate.of(2026, 11, 10)));
		assertThat(priceHistoryRepository.findLatestOf(new Long[0])).isEmpty();
	}

	@Test
	void 기간_안의_가격_이력을_날짜_오름차순으로_가져온다() {
		priceHistoryRepository.save(price(LocalDate.of(2026, 8, 1), 6480000L, 0));
		priceHistoryRepository.save(price(LocalDate.of(2026, 11, 14), 3240000L, 50));
		priceHistoryRepository.save(price(LocalDate.of(2026, 11, 13), 6480000L, 0));
		priceHistoryRepository.flush();
		em.clear();

		List<GamePriceHistory> histories = priceHistoryRepository
				.findByGameIdAndCollectedDateGreaterThanEqualOrderByCollectedDateAsc(game.getId(), LocalDate.of(2026, 11, 13));

		assertThat(histories).extracting(GamePriceHistory::getCollectedDate)
				.containsExactly(LocalDate.of(2026, 11, 13), LocalDate.of(2026, 11, 14));
	}

	private GamePriceHistory price(LocalDate date, long finalPrice, int discount) {
		return GamePriceHistory.of(game, "KRW", 6480000L, finalPrice, discount, date);
	}
}
