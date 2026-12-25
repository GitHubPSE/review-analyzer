package io.github.githubpse.reviewanalyzer.analysis;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpec;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpecs;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersion;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

/** 분석 테스트 공용. 실제 Ollama 를 부르지 않고 응답 JSON 을 만든다 */
public final class AnalysisFixtures {

	public static final JsonMapper JSON = JsonMapper.builder().build();

	/**
	 * 테스트용 두 번째 버전(prompts/aspect-test.txt, 테스트 자원). 항목은 스토리·게임플레이 둘뿐이고,
	 * 화면 순서(story, gameplay)와 AI 순서(gameplay, story)가 다르다
	 */
	public static final AnalysisSpec TEST_SPEC = new AnalysisSpec("aspect-test", List.of(Aspect.STORY, Aspect.GAMEPLAY),
			List.of(Aspect.GAMEPLAY, Aspect.STORY), AnalysisSpec.AnswerFormat.MENTIONED_ONLY);

	/** 실제 규격(aspect-v4, aspect-v5)과 테스트 규격(aspect-test) */
	public static AnalysisSpecs specs() {
		return new AnalysisSpecs(List.of(AnalysisSpecs.ASPECT_V4, AnalysisSpecs.ASPECT_V5, TEST_SPEC));
	}

	public static AnalysisVersions versions(AnalysisProperties properties) {
		return new AnalysisVersions(properties, specs());
	}

	/** 지금 버전 aspect-v4(다음 버전 없음) */
	public static AnalysisVersion v4() {
		return versions(properties(20, 10000, 3000)).current();
	}

	/** 지금 버전을 aspect-v5 로 바꾼 것 */
	public static AnalysisVersion v5() {
		return versions(properties("aspect-v5", null, null)).current();
	}

	/** 테스트 버전 aspect-test */
	public static AnalysisVersion testVersion() {
		return versions(properties("aspect-test", null, null)).current();
	}

	public static final Duration MAX_RUN = Duration.ofHours(16);

	private AnalysisFixtures() {
	}

	public static AnalysisProperties properties(int batchSize, int batchMaxChars, int reviewMaxChars) {
		return properties(true, batchSize, batchMaxChars, reviewMaxChars, MAX_RUN, null, null);
	}

	public static AnalysisProperties properties(boolean enabled, int batchSize, int batchMaxChars, int reviewMaxChars,
			Duration maxRunDuration, AnalysisProperties.FailureStop failureStop,
			AnalysisProperties.OldVersions oldVersions) {
		return properties(enabled, "aspect-v4", null, batchSize, batchMaxChars, reviewMaxChars, maxRunDuration,
				failureStop, oldVersions);
	}

	/** 지금 버전·다음 버전만 바꾼 설정(나머지는 기본값) */
	public static AnalysisProperties properties(String promptVersion, String nextPromptVersion,
			AnalysisProperties.OldVersions oldVersions) {
		return properties(true, promptVersion, nextPromptVersion, 20, 10000, 3000, MAX_RUN, null, oldVersions);
	}

	private static AnalysisProperties properties(boolean enabled, String promptVersion, String nextPromptVersion,
			int batchSize, int batchMaxChars, int reviewMaxChars, Duration maxRunDuration,
			AnalysisProperties.FailureStop failureStop, AnalysisProperties.OldVersions oldVersions) {
		return new AnalysisProperties(enabled, "http://ollama.example", "qwen3.5:27b", promptVersion, nextPromptVersion,
				Duration.ofSeconds(1), Duration.ofMinutes(5), 16384, "30m", batchSize, batchMaxChars, reviewMaxChars,
				maxRunDuration, 10_000, failureStop, oldVersions);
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

	/** aspect-v5 결과 1건. 준 항목 말고는 모두 x */
	public static String v5Result(int i, Map<String, String> codes) {
		var result = JSON.createObjectNode().put("i", i);
		AnalysisSpecs.ASPECT_V5.promptOrder()
				.forEach(aspect -> result.put(aspect.key(), codes.getOrDefault(aspect.key(), "x")));
		return JSON.writeValueAsString(result);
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
