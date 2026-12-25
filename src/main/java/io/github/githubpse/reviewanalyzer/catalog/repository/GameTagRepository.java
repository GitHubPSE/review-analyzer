package io.github.githubpse.reviewanalyzer.catalog.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 게임의 장르·카테고리 연결(game_genre, game_category)과 이름표(genre, category) 저장과 읽기.
 * 엔티티 없이 고정 쿼리 몇 개로 응답과 맞춘다: 이름 넣기·바꾸기 1번, 없어진 연결 빼기 1번, 새 연결 넣기 1번.
 * 그대로인 연결과 이름은 건드리지 않고, 아무 게임도 쓰지 않게 된 이름표는 지우지 않는다(남아도 무해).
 * 호출한 쪽 트랜잭션 안에서 실행된다.
 */
@Repository
public class GameTagRepository {

	/** 표 이름은 이 두 값만 쓴다(사용자 입력이 아님) */
	private enum Kind {
		GENRE("genre", "game_genre", "genre_id"),
		CATEGORY("category", "game_category", "category_id");

		private final String tagTable;
		private final String linkTable;
		private final String tagColumn;

		Kind(String tagTable, String linkTable, String tagColumn) {
			this.tagTable = tagTable;
			this.linkTable = linkTable;
			this.tagColumn = tagColumn;
		}
	}

	private final JdbcClient jdbcClient;

	public GameTagRepository(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	/** 게임의 장르 연결을 namesById(Steam 장르 id → 이름)와 같게 맞춘다. 비어 있으면 연결을 모두 뺀다 */
	public void replaceGenres(long gameId, Map<Integer, String> namesById) {
		replace(Kind.GENRE, gameId, namesById);
	}

	/** 게임의 카테고리 연결을 namesById(Steam 카테고리 id → 이름)와 같게 맞춘다. 비어 있으면 연결을 모두 뺀다 */
	public void replaceCategories(long gameId, Map<Integer, String> namesById) {
		replace(Kind.CATEGORY, gameId, namesById);
	}

	/**
	 * 여러 게임의 장르 이름을 한 번의 쿼리로 읽는다(게임 id → Steam 장르 번호 순 이름). 장르가 없는 게임은 결과에 없다.
	 * 목록 화면이 게임 수만큼 쿼리를 보내지 않게 하려는 것이다.
	 */
	public Map<Long, List<String>> findGenreNames(Collection<Long> gameIds) {
		if (gameIds.isEmpty()) {
			return Map.of();
		}
		Map<Long, List<String>> names = new HashMap<>();
		jdbcClient.sql("""
				SELECT gg.game_id, g.name
				FROM game_genre gg
				JOIN genre g ON g.id = gg.genre_id
				WHERE gg.game_id = ANY(CAST(:ids AS BIGINT[]))
				ORDER BY gg.game_id, gg.genre_id
				""")
				.param("ids", gameIds.toArray(Long[]::new))
				.query((rs, rowNum) -> Map.entry(rs.getLong("game_id"), rs.getString("name")))
				.list()
				.forEach(row -> names.computeIfAbsent(row.getKey(), id -> new ArrayList<>()).add(row.getValue()));
		return names;
	}

	/** 게임 하나의 Steam 카테고리 번호. 없으면 빈 목록 */
	public List<Integer> findCategoryIds(long gameId) {
		return jdbcClient.sql("SELECT category_id FROM game_category WHERE game_id = :gameId ORDER BY category_id")
				.param("gameId", gameId)
				.query(Integer.class)
				.list();
	}

	private void replace(Kind kind, long gameId, Map<Integer, String> namesById) {
		Integer[] ids = namesById.keySet().toArray(Integer[]::new);
		String[] names = namesById.values().toArray(String[]::new);
		if (ids.length > 0) {
			jdbcClient.sql("""
					INSERT INTO %1$s (id, name)
					SELECT * FROM unnest(CAST(:ids AS INTEGER[]), CAST(:names AS TEXT[]))
					ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name
					WHERE %1$s.name IS DISTINCT FROM EXCLUDED.name
					""".formatted(kind.tagTable))
					.param("ids", ids)
					.param("names", names)
					.update();
		}
		jdbcClient.sql("DELETE FROM %s WHERE game_id = :gameId AND %s <> ALL(CAST(:ids AS INTEGER[]))"
						.formatted(kind.linkTable, kind.tagColumn))
				.param("gameId", gameId)
				.param("ids", ids)
				.update();
		if (ids.length > 0) {
			jdbcClient.sql("""
					INSERT INTO %s (game_id, %s)
					SELECT :gameId, unnest(CAST(:ids AS INTEGER[]))
					ON CONFLICT DO NOTHING
					""".formatted(kind.linkTable, kind.tagColumn))
					.param("gameId", gameId)
					.param("ids", ids)
					.update();
		}
	}
}
