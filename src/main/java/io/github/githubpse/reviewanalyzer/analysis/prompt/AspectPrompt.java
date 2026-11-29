package io.github.githubpse.reviewanalyzer.analysis.prompt;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * 분석 요청의 지시문·리뷰 묶음·출력 스키마를 만든다.
 *
 * <ul>
 *   <li>지시문은 prompts/{prompt-version}.txt 이다. 프롬프트를 바꾸면 새 파일을 만들고 버전을 올린다.
 *       요청마다 같은 지시문을 맨 앞에 두므로 Ollama 가 앞 요청에서 처리한 부분을 다시 쓸 수 있다.</li>
 *   <li>리뷰는 "Review 1:" 처럼 번호를 붙여 이어 쓴다. BBCode 를 지우고 공백을 줄인 뒤 앞 review-max-chars 자만 보낸다.</li>
 *   <li>스키마는 묶음마다 만든다. 결과 개수를 묶음 크기로 고정하고, 항목은 정해진 키와 한 글자 값만 허용한다.</li>
 * </ul>
 */
@Component
public class AspectPrompt {

	/** 알려진 BBCode 태그. 안의 글자는 남긴다. [10/10] 같은 대괄호는 건드리지 않는다 */
	private static final Pattern BBCODE_TAG = Pattern.compile(
			"\\[/?(?:b|i|u|strike|spoiler|noparse|code|quote|h1|h2|h3|url|list|olist|table|tr|th|td|img|hr|\\*)(?:=[^\\]]*)?]",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern HORIZONTAL_SPACE = Pattern.compile("[\\t\\x0B\\f\\r \\u00A0\\u3000]+");
	private static final Pattern BLANK_LINES = Pattern.compile("\\s*\\n\\s*");

	private final String systemPrompt;
	private final int reviewMaxChars;

	public AspectPrompt(AnalysisProperties properties) {
		this.systemPrompt = load("prompts/" + properties.promptVersion() + ".txt");
		this.reviewMaxChars = properties.reviewMaxChars();
	}

	public String systemPrompt() {
		return systemPrompt;
	}

	/** 번호를 붙인 리뷰 묶음. 번호는 1부터 reviews 순서대로다 */
	public String userMessage(List<? extends PendingReview> reviews) {
		StringBuilder message = new StringBuilder();
		for (int i = 0; i < reviews.size(); i++) {
			if (i > 0) {
				message.append("\n\n");
			}
			message.append("Review ").append(i + 1).append(":\n").append(clean(reviews.get(i).getContent()));
		}
		return message.toString();
	}

	/** 요청에 실을 본문 길이(묶음 글자 수 상한 계산용) */
	public int cleanedLength(PendingReview review) {
		String cleaned = clean(review.getContent());
		return cleaned.codePointCount(0, cleaned.length());
	}

	/**
	 * Ollama format 에 넣을 JSON 스키마. {"results":[{"i":1,"story":"p",...}, ...]} 이고 results 는 정확히 size 개다.
	 */
	public ObjectNode schema(int size) {
		JsonNodeFactory json = JsonNodeFactory.instance;
		ObjectNode item = json.objectNode().put("type", "object");
		ObjectNode itemProperties = item.putObject("properties");
		itemProperties.putObject("i").put("type", "integer").put("minimum", 1).put("maximum", size);
		for (Aspect aspect : Aspect.values()) {
			ObjectNode property = itemProperties.putObject(aspect.key()).put("type", "string");
			ArrayNode values = property.putArray("enum");
			aspect.codes().forEach(values::add);
		}
		item.putArray("required").add("i");
		item.put("additionalProperties", false);

		ObjectNode root = json.objectNode().put("type", "object");
		ObjectNode results = root.putObject("properties").putObject("results")
				.put("type", "array").put("minItems", size).put("maxItems", size);
		results.set("items", item);
		root.putArray("required").add("results");
		root.put("additionalProperties", false);
		return root;
	}

	/** BBCode 를 지우고 공백을 줄인 뒤 앞 reviewMaxChars 자(코드 포인트)만 남긴다 */
	String clean(String content) {
		if (content == null) {
			return "";
		}
		String text = BBCODE_TAG.matcher(content).replaceAll(" ");
		text = HORIZONTAL_SPACE.matcher(text).replaceAll(" ");
		text = BLANK_LINES.matcher(text).replaceAll("\n").strip();
		if (text.codePointCount(0, text.length()) > reviewMaxChars) {
			text = text.substring(0, text.offsetByCodePoints(0, reviewMaxChars)).strip();
		}
		return text;
	}

	private static String load(String path) {
		ClassPathResource resource = new ClassPathResource(path);
		if (!resource.exists()) {
			throw new IllegalStateException("분석 프롬프트 파일이 없습니다: " + path + " (analysis.prompt-version 확인)");
		}
		try {
			return resource.getContentAsString(StandardCharsets.UTF_8).strip();
		} catch (IOException e) {
			throw new UncheckedIOException("분석 프롬프트를 읽지 못했습니다: " + path, e);
		}
	}
}
