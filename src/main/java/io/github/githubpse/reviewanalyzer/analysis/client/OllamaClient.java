package io.github.githubpse.reviewanalyzer.analysis.client;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Ollama /api/chat 호출만 담당한다. 응답은 원본 JSON 문자열로 돌려주고 해석은 parser 가 한다.
 * Spring AI 를 쓰지 않는다. 묶음마다 다른 JSON 스키마(format), think·num_ctx 같은 Ollama 전용 옵션,
 * 처리량·종료 사유(done_reason)를 그대로 다루고, 실패 처리(반으로 나눠 재요청·중단)를 직접 정하기 위해서다.
 *
 * <p>요청에 항상 넣는 값:
 * <ul>
 *   <li>think: false (생각 모드 끔), stream: false</li>
 *   <li>format: 묶음마다 만든 JSON 스키마(출력 형식을 강제)</li>
 *   <li>options.num_ctx(고정), temperature 0, num_predict(출력 상한), keep_alive</li>
 * </ul>
 */
@Component
public class OllamaClient {

	private final RestClient restClient;
	private final JsonMapper jsonMapper;
	private final AnalysisProperties properties;

	public OllamaClient(RestClient ollamaRestClient, JsonMapper jsonMapper, AnalysisProperties properties) {
		this.restClient = ollamaRestClient;
		this.jsonMapper = jsonMapper;
		this.properties = properties;
	}

	/**
	 * @param systemPrompt 지시문(요청마다 같다)
	 * @param userMessage  번호를 붙인 리뷰 묶음
	 * @param format       출력 JSON 스키마
	 * @param maxTokens    출력 토큰 상한(num_predict). 넘으면 done_reason=length 로 끝난다
	 * @throws OllamaUnavailableException 연결 실패, 제한 시간 초과, HTTP 오류
	 */
	public String chat(String systemPrompt, String userMessage, JsonNode format, int maxTokens) {
		ObjectNode body = jsonMapper.createObjectNode()
				.put("model", properties.model())
				.put("stream", false)
				.put("think", false)
				.put("keep_alive", properties.keepAlive());
		body.set("format", format);
		body.putObject("options")
				.put("num_ctx", properties.numCtx())
				.put("temperature", 0)
				.put("num_predict", maxTokens);
		body.putArray("messages")
				.add(message("system", systemPrompt))
				.add(message("user", userMessage));
		try {
			return restClient.post()
					.uri(properties.baseUrl().replaceAll("/+$", "") + "/api/chat")
					.contentType(MediaType.APPLICATION_JSON)
					.body(jsonMapper.writeValueAsString(body))
					.retrieve()
					.body(String.class);
		} catch (RestClientException e) {
			throw new OllamaUnavailableException("Ollama 요청 실패: " + e.getMessage(), e);
		}
	}

	private ObjectNode message(String role, String content) {
		return jsonMapper.createObjectNode().put("role", role).put("content", content);
	}
}
