package io.github.githubpse.reviewanalyzer.catalog.repository;

import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 게임의 장르·카테고리 연결(game_genre, game_category)과 이름표(genre, category) 저장.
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
