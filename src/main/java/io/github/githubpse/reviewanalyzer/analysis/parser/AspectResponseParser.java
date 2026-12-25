package io.github.githubpse.reviewanalyzer.analysis.parser;

import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.OllamaUsage;
import io.github.githubpse.reviewanalyzer.analysis.exception.AnalysisResponseException;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpec;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ollama /api/chat 응답 해석. message.content 안의 JSON 이 약속한 형식인지 검사한다.
 * 스키마로 형식을 강제하지만 모델·Ollama 버전에 따라 어긋날 수 있으므로 저장 전에 다시 확인한다.
 *
 * <p>하나라도 어긋나면 묶음 전체를 실패로 본다(AnalysisResponseException). 어느 리뷰가 문제인지
 * 알 수 없으므로, 묶음을 반으로 나눠 다시 요청하는 쪽(ReviewBatchAnalyzer)에 맡긴다.
 *
 * <p>예외: 평가형 항목에 예전 값 mixed(m)가 오면 그 항목만 버리고 나머지는 저장한다. 스키마에 m 이 없으므로
 * 스키마 강제가 어긋났을 때만 생긴다. "장단점이 비슷하면 넣지 않는다"는 규칙과 같은 결과라 실패로 보지 않는다.
 *
 * <p>모든 항목을 답하는 형식이면 x(언급 없음)는 저장하지 않고, 빠진 항목이 있으면 형식 오류로 본다.
 * 빠진 것을 "언급 없음"으로 넘기면 모델이나 스키마 강제가 고장 나도 모르고 지나간다.
 */
@Component
public class AspectResponseParser {

	/** 평가형의 예전 mixed 값 */
	private static final String MIXED_CODE = "m";

	private final JsonMapper jsonMapper;

	public AspectResponseParser(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	/**
	 * @param size 묶음 크기. 결과는 i = 1..size 가 정확히 한 번씩 있어야 한다
	 * @param spec 이 요청의 분석 규격. 규격에 없는 항목이 오면 형식 오류다
	 */
	public Parsed parse(String body, int size, AnalysisSpec spec) {
		JsonNode root = read(body, "응답");
		OllamaUsage usage = new OllamaUsage(
				root.path("prompt_eval_count").asInt(0), Duration.ofNanos(root.path("prompt_eval_duration").asLong(0)),
				root.path("eval_count").asInt(0), Duration.ofNanos(root.path("eval_duration").asLong(0)));
		String doneReason = root.path("done_reason").asString("");
		if ("length".equals(doneReason)) {
			throw new AnalysisResponseException("출력 길이 상한(num_predict)에 걸려 응답이 잘림");
		}
		JsonNode content = root.path("message").path("content");
		if (!content.isString()) {
			throw new AnalysisResponseException("message.content 가 없음");
		}
		JsonNode results = read(content.asString(), "message.content").path("results");
		if (!results.isArray()) {
			throw new AnalysisResponseException("results 배열이 없음");
		}
		if (results.size() != size) {
			throw new AnalysisResponseException("결과 수 " + results.size() + "건, 묶음 " + size + "건");
		}

		Map<String, Integer> ignoredMixed = new TreeMap<>();
		List<Map<String, String>> byIndex = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			byIndex.add(null);
		}
		for (JsonNode result : results) {
			int index = result.path("i").asInt(0);
			if (!result.path("i").isIntegralNumber() || index < 1 || index > size) {
				throw new AnalysisResponseException("번호(i)가 없거나 범위 밖: " + result.path("i"));
			}
			if (byIndex.get(index - 1) != null) {
				throw new AnalysisResponseException("번호(i) 중복: " + index);
			}
			byIndex.set(index - 1, aspects(result, spec, ignoredMixed));
		}
		return new Parsed(byIndex, usage, ignoredMixed);
	}

	private Map<String, String> aspects(JsonNode result, AnalysisSpec spec, Map<String, Integer> ignoredMixed) {
		boolean allAspects = spec.answerFormat() == AnalysisSpec.AnswerFormat.ALL_ASPECTS;
		if (allAspects) {
			List<String> missing = spec.promptOrder().stream().map(Aspect::key).filter(key -> !result.has(key)).toList();
			if (!missing.isEmpty()) {
				throw new AnalysisResponseException("빠진 항목: " + String.join(", ", missing));
			}
		}
		Map<String, String> aspects = new HashMap<>();
		for (Map.Entry<String, JsonNode> field : result.properties()) {
			if (field.getKey().equals("i")) {
				continue;
			}
			Aspect aspect = Aspect.fromKey(field.getKey()).filter(spec::contains)
					.orElseThrow(() -> new AnalysisResponseException("모르는 항목: " + field.getKey()));
			String code = field.getValue().isString() ? field.getValue().asString() : "";
			if (allAspects && AnalysisSpec.NOT_MENTIONED_CODE.equals(code)) {
				continue;
			}
			if (aspect.isRating() && MIXED_CODE.equals(code)) {
				ignoredMixed.merge(aspect.key(), 1, Integer::sum);
				continue;
			}
			String value = aspect.decode(code)
					.orElseThrow(() -> new AnalysisResponseException(
							"정해지지 않은 값: " + aspect.key() + "=" + field.getValue()));
			aspects.put(aspect.key(), value);
		}
		return aspects;
	}

	private JsonNode read(String json, String what) {
		if (json == null || json.isBlank()) {
			throw new AnalysisResponseException(what + " 이 비어 있음");
		}
		try {
			return jsonMapper.readTree(json);
		} catch (JacksonException e) {
			throw new AnalysisResponseException(what + " JSON 파싱 실패: " + e.getOriginalMessage(), e);
		}
	}

	/**
	 * @param aspects 묶음 순서대로 리뷰별 항목(언급한 항목만, 키 → 저장 값)
	 * @param usage        처리량
	 * @param ignoredMixed 평가형에 mixed 가 와서 버린 항목 수(항목 키 → 건수)
	 */
	public record Parsed(List<Map<String, String>> aspects, OllamaUsage usage, Map<String, Integer> ignoredMixed) {
	}
}
