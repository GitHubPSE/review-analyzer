package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.global.PingController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(controllers = PingController.class, properties = "app.cors.allowed-origins=https://front.example, https://other.example")
class CorsConfigTest {

	static final String ALLOWED = "https://front.example";

	@Autowired
	MockMvcTester mvc;

	@Test
	void 허용한_출처의_GET_에는_허용_헤더를_붙인다() {
		assertThat(mvc.get().uri("/api/ping").header(HttpHeaders.ORIGIN, ALLOWED))
				.hasStatusOk()
				.hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED)
				.doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS);
	}

	@Test
	void 목록의_두번째_출처도_허용한다() {
		assertThat(mvc.get().uri("/api/ping").header(HttpHeaders.ORIGIN, "https://other.example"))
				.hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://other.example");
	}

	@Test
	void 허용하지_않은_출처는_거절한다() {
		assertThat(mvc.get().uri("/api/ping").header(HttpHeaders.ORIGIN, "https://evil.example"))
				.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void GET_이_아닌_메서드의_사전_요청은_거절한다() {
		assertThat(mvc.options().uri("/api/ping")
				.header(HttpHeaders.ORIGIN, ALLOWED)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
				.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void GET_사전_요청은_허용한다() {
		assertThat(mvc.options().uri("/api/ping")
				.header(HttpHeaders.ORIGIN, ALLOWED)
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
				.hasStatusOk()
				.hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ALLOWED);
	}
}
