package io.github.githubpse.reviewanalyzer.analysis;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties.Window;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

/** 분석 테스트 공용. 실제 Ollama 를 부르지 않고 응답 JSON 을 만든다 */
public final class AnalysisFixtures {

	public static final JsonMapper JSON = JsonMapper.builder().build();

	public static final List<Window> DEFAULT_WINDOWS = List.of(
			new Window(LocalTime.of(1, 0), LocalTime.of(3, 40), true),
			new Window(LocalTime.of(4, 30), LocalTime.of(8, 0), false));

	private AnalysisFixtures() {
	}

	public static AnalysisProperties properties(int batchSize, int batchMaxChars, int reviewMaxChars) {
		return properties(batchSize, batchMaxChars, reviewMaxChars, DEFAULT_WINDOWS, LocalTime.of(4, 0));
	}

	public static AnalysisProperties properties(int batchSize, int batchMaxChars, int reviewMaxChars,
			List<Window> windows, LocalTime backupTime) {
		return new AnalysisProperties(true, "http://ollama.example", "qwen3.5:27b", "aspect-v2",
				Duration.ofSeconds(1), Duration.ofMinutes(5), 16384, "30m", batchSize, batchMaxChars, reviewMaxChars,
				windows, backupTime, Duration.ofMinutes(30), null);
	}

	/** Ollama /api/chat 응답. content 는 모델이 낸 JSON 문자열 */
	public static String chatResponse(String content) {
		var root = JSON.createObjectNode().put("model", "qwen3.5:27b").put("done", true).put("done_reason", "stop")
				.put("prompt_eval_count", 500).put("prompt_eval_duration", 1_000_000_000L)
				.put("eval_count", 20).put("eval_duration", 2_000_000_000L);
		root.putObject("message").put("role", "assistant").put("content", content);
		return JSON.writeValueAsString(root);
	}

	/** 묶음 크기만큼 i=1..n, 모두 story=p 인 응답 */
	public static String allStoryPositive(int size) {
		StringBuilder results = new StringBuilder();
		for (int i = 1; i <= size; i++) {
			results.append(i > 1 ? "," : "").append("{\"i\":").append(i).append(",\"story\":\"p\"}");
		}
		return chatResponse("{\"results\":[" + results + "]}");
	}

	public static String read(String name) {
		try (InputStream in = AnalysisFixtures.class.getResourceAsStream("/ollama/" + name)) {
			if (in == null) {
				throw new IllegalArgumentException("fixture 없음: " + name);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	public static PendingReview review(long id, String content) {
		return new PendingReview() {
			@Override
			public Long getId() {
				return id;
			}

			@Override
			public String getContent() {
				return content;
			}
		};
	}
}
