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
	 * 현재 수집 대상 순위에 든 게임 전체(유료 TOP N + 순위 안 무료), 상점 순위순. 비게임 앱은 뺀다.
	 * 순위에 들었지만 아직 수집 전(app_type NULL)인 게임도 포함한다.
	 */
	@Query("select g from Game g where g.storeRank is not null"
			+ " and (g.appType is null or g.appType = '" + Game.APP_TYPE_GAME + "')"
			+ " order by g.storeRank, g.id")
	List<Game> findRanked();

	/** 목록(무료 포함): 상점 순위 maxRank 위 안의 유료·무료 게임, 상점 순위순 */
	@Query("select g from Game g where g.storeRank is not null and g.storeRank <= :maxRank"
			+ " and (g.appType is null or g.appType = '" + Game.APP_TYPE_GAME + "')"
			+ " order by g.storeRank, g.id")
	List<Game> findRankedWithin(@Param("maxRank") int maxRank);

	/** 목록(유료만): 순위에 든 유료 게임(무료 여부를 아직 모르는 수집 전 게임 포함), 상점 순위순 */
	@Query("select g from Game g where g.storeRank is not null and (g.free is null or g.free = false)"
			+ " and (g.appType is null or g.appType = '" + Game.APP_TYPE_GAME + "')"
			+ " order by g.storeRank, g.id")
	List<Game> findRankedPaid();

	/**
	 * 유료 순위: 목록(유료만, {@link #findRankedPaid()})과 같은 기준으로, 순위에 든 유료 게임 중 상점 순위가 storeRank 이하인 수.
	 * 무료 여부를 아직 모르는 게임(free NULL)은 유료로 센다.
	 */
	@Query("select count(g) from Game g where g.storeRank is not null and g.storeRank <= :storeRank"
			+ " and (g.free is null or g.free = false)"
			+ " and (g.appType is null or g.appType = '" + Game.APP_TYPE_GAME + "')")
	long countRankedPaidUpTo(@Param("storeRank") int storeRank);
}
