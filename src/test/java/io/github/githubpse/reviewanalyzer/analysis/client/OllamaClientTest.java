package io.github.githubpse.reviewanalyzer.analysis.client;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.JSON;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpecs;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AspectPrompt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** 생각 모드 끔, 출력 스키마, 고정 컨텍스트 등 설계한 값이 요청에 정확히 들어가는지 확인한다 */
class OllamaClientTest {

	MockRestServiceServer server;
	OllamaClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		client = new OllamaClient(builder.build(), JSON, properties(20, 10000, 3000));
	}

	@Test
	void 생각_모드를_끄고_스키마와_고정_컨텍스트로_요청한다() {
		var schema = new AspectPrompt(properties(20, 10000, 3000)).schema(AnalysisSpecs.ASPECT_V4, 2);
		server.expect(requestTo("http://ollama.example/api/chat"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().json("""
						{
						  "model": "qwen3.5:27b",
						  "stream": false,
						  "think": false,
						  "keep_alive": "30m",
						  "options": { "num_ctx": 16384, "temperature": 0, "num_predict": 160 },
						  "messages": [
						    { "role": "system", "content": "지시문" },
						    { "role": "user", "content": "Review 1:\\n좋아요" }
						  ]
						}
						"""))
				.andExpect(content().json("{\"format\":" + JSON.writeValueAsString(schema) + "}"))
				.andRespond(withSuccess("{\"done\":true}", MediaType.APPLICATION_JSON));

		String body = client.chat("지시문", "Review 1:\n좋아요", schema, 160);

		assertThat(body).isEqualTo("{\"done\":true}");
		server.verify();
	}

	@Test
	void HTTP_오류는_Ollama_사용_불가로_바꾼다() {
		server.expect(requestTo("http://ollama.example/api/chat")).andRespond(withServerError());

		assertThatThrownBy(() -> client.chat("지시문", "리뷰", JSON.createObjectNode(), 10))
				.isInstanceOf(OllamaUnavailableException.class);
	}
}
