package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * 로컬 샘플 데이터(db/local-sample)는 local 프로필에서만 읽는다. 운영(prod)과 기본 설정(테스트)에 들어가면 안 된다.
 */
class LocalSampleDataProfileTest {

	static final String SAMPLE_LOCATION = "db/local-sample";

	@Test
	void 기본_설정과_운영_프로필은_샘플_데이터_위치를_읽지_않는다() throws IOException {
		assertThat(flywayLocations("application.yml")).isEqualTo("classpath:db/migration");
		assertThat(flywayLocations("application-prod.yml")).isNull();   // 기본 설정을 그대로 쓴다
		assertThat(allValues("application.yml")).doesNotContain(SAMPLE_LOCATION);
		assertThat(allValues("application-prod.yml")).doesNotContain(SAMPLE_LOCATION);
	}

	@Test
	void 로컬_프로필만_샘플_데이터_위치를_더한다() throws IOException {
		assertThat(flywayLocations("application-local.yml"))
				.isEqualTo("classpath:db/migration,classpath:db/local-sample");
	}

	private static Object flywayLocations(String file) throws IOException {
		return load(file).stream().map(source -> source.getProperty("spring.flyway.locations"))
				.filter(value -> value != null).map(Object::toString).findFirst().orElse(null);
	}

	private static String allValues(String file) throws IOException {
		return new ClassPathResource(file).getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
	}

	private static List<PropertySource<?>> load(String file) throws IOException {
		return new YamlPropertySourceLoader().load(file, new ClassPathResource(file));
	}
}
