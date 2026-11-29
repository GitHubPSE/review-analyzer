package io.github.githubpse.reviewanalyzer.global;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * 응답 Content-Type에 charset=UTF-8이 붙는지 실제 Tomcat으로 확인한다.
 * charset이 없으면 브라우저가 한국어 기본값(CP949)으로 추측해 한글이 깨진다.
 * MockMvc는 에러 응답에서 Tomcat과 다르게 charset을 유지하므로 이 검증에 쓰지 않는다.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ResponseCharsetTest {

	@LocalServerPort
	int port;

	HttpClient client = HttpClient.newHttpClient();

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({
			"/api/games, 200",
			"/api/games/999999, 404",       // BusinessException
			"/api/games/abc, 400",          // 타입 변환 실패
			"/api/nothing-here, 404",       // 없는 경로
	})
	void JSON_응답에_UTF_8을_명시한다(String path, int status) throws Exception {
		HttpResponse<String> response = client.send(
				HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
				HttpResponse.BodyHandlers.ofString());

		assertThat(response.statusCode()).isEqualTo(status);
		assertThat(response.headers().firstValue("Content-Type"))
				.hasValue("application/json;charset=UTF-8");
	}
}
