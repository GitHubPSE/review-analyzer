package io.github.githubpse.reviewanalyzer.catalog.repository;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GameRepository extends JpaRepository<Game, Long> {

	Optional<Game> findBySteamAppId(Long steamAppId);

	/**
	 * 현재 TOP N 에 든 게임(목록 화면 대상), 순위순. 비게임 앱은 뺀다.
	 * 순위에 들었지만 아직 수집 전(app_type NULL)인 게임도 포함한다.
	 */
	@Query("select g from Game g where g.chartRank is not null"
			+ " and (g.appType is null or g.appType = '" + Game.APP_TYPE_GAME + "')"
			+ " order by g.chartRank, g.id")
	List<Game> findRanked();

	/** 목록에서 이 Steam 순위보다 앞에 있는 게임 수. 목록 안 순위(1위부터) = 이 값 + 1 */
	@Query("select count(g) from Game g where g.chartRank is not null and g.chartRank < :chartRank"
			+ " and (g.appType is null or g.appType = '" + Game.APP_TYPE_GAME + "')")
	long countRankedBefore(@Param("chartRank") int chartRank);

	/** 게임으로 확인된(app_type = 'game') 전체. TOP N 밖 게임의 정보·가격 수집 대상을 고를 때 쓴다. */
	@Query("select g from Game g where g.appType = '" + Game.APP_TYPE_GAME + "' order by g.id")
	List<Game> findAllGames();
}
