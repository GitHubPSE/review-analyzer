package io.github.githubpse.reviewanalyzer.catalog.repository;

import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GamePriceHistoryRepository extends JpaRepository<GamePriceHistory, Long> {

	List<GamePriceHistory> findByGameIdOrderByCollectedDateDesc(Long gameId);

	boolean existsByGameIdAndCollectedDate(Long gameId, LocalDate collectedDate);

	Optional<GamePriceHistory> findFirstByGameIdOrderByCollectedDateDesc(Long gameId);

	/** from 이후(포함)의 가격 이력을 날짜 오름차순으로. */
	List<GamePriceHistory> findByGameIdAndCollectedDateGreaterThanEqualOrderByCollectedDateAsc(
			Long gameId, LocalDate from);

	/** 게임마다 가장 최근 수집일의 가격 1건씩. 목록 화면에서 N+1 없이 한 번에 가져온다. */
	@Query("""
			select p from GamePriceHistory p
			where p.collectedDate = (
				select max(p2.collectedDate) from GamePriceHistory p2 where p2.game = p.game)
			""")
	List<GamePriceHistory> findLatestOfEachGame();
}
