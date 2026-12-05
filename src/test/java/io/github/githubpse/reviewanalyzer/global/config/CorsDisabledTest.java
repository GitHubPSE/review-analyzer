package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.global.PingController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** 허용 출처가 비어 있으면(기본값) CORS 를 열지 않는다 */
@WebMvcTest(PingController.class)
class CorsDisabledTest {

	@Autowired
	MockMvcTester mvc;

	@Test
	void 다른_출처의_요청에_허용_헤더를_붙이지_않는다() {
		assertThat(mvc.get().uri("/api/ping").header(HttpHeaders.ORIGIN, "https://front.example"))
				.doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
	}

	@Test
	void 사전_요청도_허용하지_않는다() {
		assertThat(mvc.options().uri("/api/ping")
				.header(HttpHeaders.ORIGIN, "https://front.example")
				.header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
				.doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
	}
}
