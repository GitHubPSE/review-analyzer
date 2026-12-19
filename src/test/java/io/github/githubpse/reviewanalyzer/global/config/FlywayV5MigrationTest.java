package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * V5(개발사·배급사·메타크리틱, 장르·카테고리 연결 테이블, 옛 리뷰 인덱스 삭제)가
 * 빈 DB와 V4까지 적용되고 데이터가 있는 DB 모두에 적용되는지 검증한다. 테스트마다 따로 만든 스키마에 Flyway 를 직접 돌린다.
 * Flyway 는 자기 연결로 적용하므로, 넣은 데이터가 보이고 잠금이 겹치지 않게 테스트 트랜잭션을 쓰지 않는다.
 */
@RepositoryTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FlywayV5MigrationTest {

	@Autowired
	DataSource dataSource;

	/** 같은 컨테이너를 쓰는 다른 테스트에 스키마가 남지 않게 지운다 */
	@AfterEach
	void dropSchemas() {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		jdbc.execute("DROP SCHEMA IF EXISTS v5_empty CASCADE");
		jdbc.execute("DROP SCHEMA IF EXISTS v5_from_v4 CASCADE");
	}

	@Test
	void 빈_DB에_V5까지_적용된다() {
		Flyway flyway = flyway("v5_empty", null);

		flyway.migrate();

		assertThat(flyway.info().current().getVersion()).isEqualTo(MigrationVersion.fromVersion("5"));
		assertV5Schema("v5_empty");
	}

	@Test
	void V4_상태의_DB에_V5를_적용해도_기존_게임과_리뷰가_남는다() {
		flyway("v5_from_v4", "4").migrate();
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		jdbc.update("INSERT INTO v5_from_v4.game (steam_app_id, name, created_at, updated_at) VALUES (1245620, 'ELDEN RING', now(), now())");
		jdbc.update("""
				INSERT INTO v5_from_v4.review (game_id, steam_review_id, language, is_positive, content, votes_up,
				  written_at, collected_at, in_box, recent_fetched)
				SELECT id, 'r1', 'koreana', true, '좋아요', 3, now(), now(), true, true FROM v5_from_v4.game
				""");
		assertThat(indexes("v5_from_v4")).contains("idx_review_game_lang_votes");

		flyway("v5_from_v4", null).migrate();

		assertV5Schema("v5_from_v4");
		assertThat(jdbc.queryForObject("SELECT name FROM v5_from_v4.game", String.class)).isEqualTo("ELDEN RING");
		assertThat(jdbc.queryForObject("SELECT developers IS NULL AND publishers IS NULL AND metacritic_score IS NULL"
				+ " FROM v5_from_v4.game", Boolean.class)).isTrue();
		assertThat(jdbc.queryForObject("SELECT count(*) FROM v5_from_v4.review", Integer.class)).isEqualTo(1);
	}

	private Flyway flyway(String schema, String target) {
		var config = Flyway.configure()
				.dataSource(dataSource)
				.schemas(schema)
				.createSchemas(true)
				.locations("classpath:db/migration");
		if (target != null) {
			config.target(MigrationVersion.fromVersion(target));
		}
		return config.load();
	}

	private void assertV5Schema(String schema) {
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		assertThat(jdbc.queryForList("SELECT column_name || ':' || udt_name FROM information_schema.columns"
						+ " WHERE table_schema = ? AND table_name = 'game'"
						+ " AND column_name IN ('developers', 'publishers', 'metacritic_score') ORDER BY 1",
				String.class, schema))
				.containsExactly("developers:_text", "metacritic_score:int4", "publishers:_text");
		assertThat(jdbc.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema = ?"
						+ " AND table_name IN ('genre', 'game_genre', 'category', 'game_category') ORDER BY 1",
				String.class, schema))
				.containsExactly("category", "game_category", "game_genre", "genre");
		List<String> indexes = indexes(schema);
		assertThat(indexes).contains("idx_game_genre_genre_game", "idx_game_category_category_game")
				.doesNotContain("idx_review_game_lang_votes");
	}

	private List<String> indexes(String schema) {
		return new JdbcTemplate(dataSource).queryForList(
				"SELECT indexname FROM pg_indexes WHERE schemaname = ?", String.class, schema);
	}
}
