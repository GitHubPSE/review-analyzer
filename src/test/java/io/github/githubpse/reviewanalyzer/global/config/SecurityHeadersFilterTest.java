package io.github.githubpse.reviewanalyzer.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.githubpse.reviewanalyzer.catalog.controller.GameController;
import io.github.githubpse.reviewanalyzer.catalog.service.GameQueryService;
import java.util.List;
import org.assertj.core.api.AbstractAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 정상·오류(404·500) 응답 모두에 보안 헤더가 붙고, CORS 허용 헤더도 함께 나오는지 검증한다(health 는 ExposedEndpointsTest) */
@WebMvcTest(controllers = GameController.class, properties = "app.cors.allowed-origins=https://front.example")
class SecurityHeadersFilterTest {

	@Autowired
	MockMvcTester mvc;

	@MockitoBean
	GameQueryService gameQueryService;

	@Test
	void 정상_응답에_보안_헤더를_붙이고_CORS_헤더도_그대로_나온다() {
		given(gameQueryService.getGames(true)).willReturn(List.of());

		MvcTestResult result = mvc.get().uri("/api/games").header(HttpHeaders.ORIGIN, "https://front.example").exchange();

		assertThat(result).hasStatusOk().hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "https://front.example");
		assertSecurityHeaders(result);
	}

	@Test
	void 없는_경로_404에도_붙는다() {
		MvcTestResult result = mvc.get().uri("/api/none").exchange();

		assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
		assertSecurityHeaders(result);
	}

	@Test
	void 처리되지_않은_예외_500에도_붙는다() {
		given(gameQueryService.getGames(true)).willThrow(new IllegalStateException());

		MvcTestResult result = mvc.get().uri("/api/games").exchange();

		assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
		assertSecurityHeaders(result);
	}

	static AbstractAssert<?, ?> assertSecurityHeaders(MvcTestResult result) {
		return assertThat(result)
				.hasHeader("X-Content-Type-Options", "nosniff")
				.hasHeader("X-Frame-Options", "DENY")
				.hasHeader("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'")
				.hasHeader("Referrer-Policy", "no-referrer");
	}
}
