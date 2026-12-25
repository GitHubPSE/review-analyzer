package io.github.githubpse.reviewanalyzer.catalog.repository;

import io.github.githubpse.reviewanalyzer.catalog.entity.GamePriceHistory;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GamePriceHistoryRepository extends JpaRepository<GamePriceHistory, Long> {

	List<GamePriceHistory> findByGameIdOrderByCollectedDateDesc(Long gameId);

	boolean existsByGameIdAndCollectedDate(Long gameId, LocalDate collectedDate);

	Optional<GamePriceHistory> findFirstByGameIdOrderByCollectedDateDesc(Long gameId);

	/** from 이후(포함)의 가격 이력을 날짜 오름차순으로. */
	List<GamePriceHistory> findByGameIdAndCollectedDateGreaterThanEqualOrderByCollectedDateAsc(
			Long gameId, LocalDate from);

	/**
	 * 주어진 게임마다 가장 최근 수집일의 가격 1건씩(가격이 없는 게임은 빠진다). 목록 화면에서 N+1 없이 한 번에 가져온다.
	 * 게임마다 (game_id, collected_date) 인덱스에서 맨 끝 1건만 읽어, 이력이 쌓여도 느려지지 않는다.
	 */
	@Query(value = """
			SELECT latest.* FROM unnest(CAST(:gameIds AS BIGINT[])) AS listed(game_id)
			CROSS JOIN LATERAL (
			  SELECT * FROM game_price_history p
			  WHERE p.game_id = listed.game_id
			  ORDER BY p.collected_date DESC
			  LIMIT 1
			) latest
			""", nativeQuery = true)
	List<GamePriceHistory> findLatestOf(@Param("gameIds") Long[] gameIds);
}
