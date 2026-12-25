package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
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
 * V6(게임 스크린샷 열)이 V5까지 적용되고 데이터가 있는 DB에 적용되고, 기존 게임은 "아직 수집 전"(NULL)으로 남는지 검증한다.
 * Flyway 는 자기 연결로 적용하므로 테스트 트랜잭션을 쓰지 않는다.
 */
@RepositoryTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FlywayV6MigrationTest {

	private static final String SCHEMA = "v6_from_v5";

	@Autowired
	DataSource dataSource;

	/** 같은 컨테이너를 쓰는 다른 테스트에 스키마가 남지 않게 지운다 */
	@AfterEach
	void dropSchema() {
		new JdbcTemplate(dataSource).execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
	}

	@Test
	void V5_상태의_DB에_V6를_적용하면_기존_게임의_스크린샷은_NULL이다() {
		migrateTo("5");
		JdbcTemplate jdbc = new JdbcTemplate(dataSource);
		jdbc.update("INSERT INTO " + SCHEMA + ".game (steam_app_id, name, created_at, updated_at)"
				+ " VALUES (1245620, 'ELDEN RING', now(), now())");

		migrateTo("6");

		assertThat(jdbc.queryForObject("SELECT udt_name || ':' || is_nullable || ':' || (column_default IS NULL)"
						+ " FROM information_schema.columns"
						+ " WHERE table_schema = ? AND table_name = 'game' AND column_name = 'screenshots'",
				String.class, SCHEMA)).isEqualTo("jsonb:YES:true");
		assertThat(jdbc.queryForObject("SELECT name FROM " + SCHEMA + ".game WHERE screenshots IS NULL", String.class))
				.isEqualTo("ELDEN RING");
	}

	private void migrateTo(String version) {
		Flyway.configure()
				.dataSource(dataSource)
				.schemas(SCHEMA)
				.createSchemas(true)
				.locations("classpath:db/migration")
				.target(MigrationVersion.fromVersion(version))
				.load()
				.migrate();
	}
}
