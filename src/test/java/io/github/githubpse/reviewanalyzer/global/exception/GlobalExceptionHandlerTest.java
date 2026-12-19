package io.github.githubpse.reviewanalyzer.global.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.githubpse.reviewanalyzer.catalog.controller.GameController;
import io.github.githubpse.reviewanalyzer.catalog.service.GameQueryService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Spring MVC 의 요청 오류(406, 415, 필수 파라미터 없음)가 500 이 아니라 원래 상태로 나가고,
 * 스택 트레이스 ERROR 가 아니라 요청 값 없는 WARN 한 줄만 남는지 검증한다.
 */
@WebMvcTest(GameController.class)
@Import(GlobalExceptionHandlerTest.RequestErrorController.class)
@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

	@Autowired
	MockMvcTester mvc;

	@MockitoBean
	GameQueryService gameQueryService;

	/** 실제 API 는 GET 뿐이고 필수 파라미터·본문이 없어서, 415 와 필수 파라미터 없음을 내려고 테스트에서만 쓴다 */
	@RestController
	static class RequestErrorController {

		@GetMapping("/test/required")
		String required(@RequestParam String name) {
			return name;
		}

		@PostMapping(value = "/test/json", consumes = MediaType.APPLICATION_JSON_VALUE)
		String json(@RequestBody String body) {
			return body;
		}
	}

	@Test
	void JSON을_받지_않는_요청은_본문_없이_406이고_ERROR를_남기지_않는다(CapturedOutput output) {
		assertThat(mvc.get().uri("/api/games").header(HttpHeaders.ACCEPT, "text/html"))
				.hasStatus(HttpStatus.NOT_ACCEPTABLE)
				.body().isEmpty();

		assertThat(output).contains("[api] 요청 오류 종류=HttpMediaTypeNotAcceptableException 상태=406 메서드=GET 경로=/api/games")
				.doesNotContain("ERROR").doesNotContain("\tat ");
	}

	@Test
	void 브라우저처럼_모든_형식을_받는다고_하면_200이다() {
		given(gameQueryService.getGames(true)).willReturn(List.of());

		assertThat(mvc.get().uri("/api/games").header(HttpHeaders.ACCEPT, "text/html,*/*")).hasStatusOk();
	}

	@Test
	void 지원하지_않는_Content_Type은_415이고_WARN만_남긴다(CapturedOutput output) {
		assertThat(mvc.post().uri("/test/json").contentType(MediaType.TEXT_PLAIN).content("비밀값"))
				.hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
				.bodyJson().extractingPath("$.code").isEqualTo("UNSUPPORTED_MEDIA_TYPE");

		assertThat(output).contains("상태=415").doesNotContain("ERROR").doesNotContain("비밀값");
	}

	@Test
	void 필수_파라미터가_없으면_400이고_메시지에_실제_상태를_쓴다(CapturedOutput output) {
		assertThat(mvc.get().uri("/test/required"))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson().satisfies(json -> {
					json.assertThat().extractingPath("$.code").isEqualTo("INVALID_REQUEST");
					json.assertThat().extractingPath("$.message").isEqualTo("요청 값이 올바르지 않습니다. (상태 400)");
				});

		assertThat(output).contains("종류=MissingServletRequestParameterException 상태=400")
				.doesNotContain("ERROR").doesNotContain("\tat ");
	}

	@Test
	void 진짜_버그는_지금처럼_500과_ERROR로_남는다(CapturedOutput output) {
		given(gameQueryService.getGames(true)).willThrow(new IllegalStateException("내부 정보"));

		assertThat(mvc.get().uri("/api/games"))
				.hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
				.bodyJson().satisfies(json -> {
					json.assertThat().extractingPath("$.code").isEqualTo("INTERNAL_SERVER_ERROR");
					json.assertThat().extractingPath("$.message").isEqualTo("서버 오류가 발생했습니다.");
				});

		assertThat(output).contains("ERROR").contains("[api] 처리되지 않은 예외");
	}
}
