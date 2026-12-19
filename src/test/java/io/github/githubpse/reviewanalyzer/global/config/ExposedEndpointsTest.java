package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 외부(Tunnel)에 열리는 경로는 조회 API(GET /api/**)와 /actuator/health 뿐이어야 한다.
 * 쓰기 API 나 actuator 노출이 실수로 생기면 여기서 깨진다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ExposedEndpointsTest {

	@Autowired
	MockMvcTester mvc;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	RequestMappingHandlerMapping handlerMapping;

	@Test
	void actuator_는_health_만_열려_있다() {
		assertThat(mvc.get().uri("/actuator/health")).hasStatusOk()
				.hasHeader("X-Content-Type-Options", "nosniff")
				.hasHeader("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'");
		assertThat(mvc.get().uri("/actuator")).hasStatus(HttpStatus.NOT_FOUND);
		for (String endpoint : new String[] {"env", "info", "metrics", "beans", "configprops", "mappings", "loggers",
				"heapdump", "threaddump", "shutdown"}) {
			assertThat(mvc.get().uri("/actuator/" + endpoint)).as(endpoint).hasStatus(HttpStatus.NOT_FOUND);
		}
	}

	/** Spring 기본 오류 경로(/error)는 빼고, 이 프로젝트의 컨트롤러만 본다 */
	@Test
	void 컨트롤러_경로는_모두_GET_api_다() {
		var ours = handlerMapping.getHandlerMethods().entrySet().stream()
				.filter(entry -> entry.getValue().getBeanType().getPackageName().startsWith("io.github.githubpse"))
				.map(Map.Entry::getKey)
				.toList();
		assertThat(ours).isNotEmpty().allSatisfy(info -> {
			assertThat(info.getPatternValues()).allSatisfy(pattern -> assertThat(pattern).startsWith("/api/"));
			assertThat(info.getMethodsCondition().getMethods()).isEqualTo(Set.of(RequestMethod.GET));
		});
	}
}
