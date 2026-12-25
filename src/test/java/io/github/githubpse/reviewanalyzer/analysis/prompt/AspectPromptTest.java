package io.github.githubpse.reviewanalyzer.analysis.prompt;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.TEST_SPEC;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.review;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class AspectPromptTest {

	AspectPrompt prompt = new AspectPrompt(properties(20, 10000, 10));

	@Test
	void 프롬프트_버전에_맞는_지시문_파일을_읽는다() {
		AnalysisVersion v4 = new AnalysisVersions(properties(20, 10000, 3000), new AnalysisSpecs()).current();

		assertThat(v4.name()).isEqualTo("aspect-v4");
		assertThat(v4.spec()).isEqualTo(AnalysisSpecs.ASPECT_V4);
		assertThat(v4.systemPrompt()).contains("gameplay: p = positive, n = negative.", "difficulty: e = easy",
				"length: s = short", "What does not count:", "service: p / n.", "BattlEye",
				"Rating aspects (gameplay, story, graphics, sound, performance, value, service) are only p or n.");
		assertThat(v4.systemPrompt()).doesNotContain("m = mixed", "p / n / m");
	}

	@Test
	void 리뷰에_1부터_번호를_붙여_이어_쓴다() {
		AspectPrompt full = new AspectPrompt(properties(20, 10000, 3000));

		String message = full.userMessage(List.of(review(10, "좋아요"), review(11, "Great game")));

		assertThat(message).isEqualTo("Review 1:\n좋아요\n\nReview 2:\nGreat game");
	}

	@Test
	void BBCode를_지우고_공백을_줄인다() {
		AspectPrompt full = new AspectPrompt(properties(20, 10000, 3000));

		assertThat(full.clean("[h1]총평[/h1]\n\n\n[b]스토리[/b]  최고   [10/10]\r\n[list][*]음악[/list]"))
				.isEqualTo("총평\n스토리 최고 [10/10]\n음악");
	}

	@Test
	void 긴_리뷰는_앞부분만_보내고_이모지를_반으로_자르지_않는다() {
		assertThat(prompt.clean("가나다라마바사아자차카타파하")).isEqualTo("가나다라마바사아자차");
		assertThat(prompt.clean("😀😀😀😀😀😀😀😀😀😀😀")).isEqualTo("😀".repeat(10));
		assertThat(prompt.cleanedLength(review(1, "😀😀😀"))).isEqualTo(3);
	}

	@Test
	void 스키마는_결과_수를_묶음_크기로_고정하고_항목별_한_글자_값만_허용한다() {
		JsonNode schema = prompt.schema(AnalysisSpecs.ASPECT_V4, 3);
		JsonNode results = schema.path("properties").path("results");
		JsonNode item = results.path("items");

		assertThat(results.path("minItems").asInt()).isEqualTo(3);
		assertThat(results.path("maxItems").asInt()).isEqualTo(3);
		assertThat(item.path("properties").path("i").path("maximum").asInt()).isEqualTo(3);
		assertThat(item.path("required").toString()).isEqualTo("[\"i\"]");
		assertThat(item.path("additionalProperties").asBoolean()).isFalse();
		assertThat(item.path("properties").path("story").path("enum").toString()).isEqualTo("[\"p\",\"n\"]");
		assertThat(item.path("properties").path("service").path("enum").toString()).isEqualTo("[\"p\",\"n\"]");
		assertThat(item.path("properties").path("difficulty").path("enum").toString()).isEqualTo("[\"e\",\"n\",\"h\"]");
		assertThat(item.path("properties").path("length").path("enum").toString()).isEqualTo("[\"s\",\"m\",\"l\"]");
		// i + 9개 항목. aspect-v5 의 재미(fun)와 x 는 끼어들지 않는다
		assertThat(item.path("properties").propertyNames()).containsExactly("i", "gameplay", "story", "graphics", "sound",
				"performance", "value", "service", "difficulty", "length");
	}

	@Test
	void v5_스키마는_시험한_순서로_8개_항목을_모두_필수로_하고_x를_허용한다() {
		JsonNode item = prompt.schema(AnalysisSpecs.ASPECT_V5, 3).path("properties").path("results").path("items");

		assertThat(item.path("properties").propertyNames()).containsExactly("i", "story", "graphics", "sound",
				"performance", "value", "service", "fun", "gameplay");
		assertThat(item.path("required").toString()).isEqualTo("[\"i\",\"story\",\"graphics\",\"sound\","
				+ "\"performance\",\"value\",\"service\",\"fun\",\"gameplay\"]");
		assertThat(item.path("additionalProperties").asBoolean()).isFalse();
		AnalysisSpecs.ASPECT_V5.promptOrder().forEach(aspect -> assertThat(
				item.path("properties").path(aspect.key()).path("enum").toString()).isEqualTo("[\"x\",\"p\",\"n\"]"));
	}

	@Test
	void 스키마에는_그_버전_규격의_항목만_AI_순서대로_넣는다() {
		JsonNode properties = prompt.schema(TEST_SPEC, 2).path("properties").path("results").path("items")
				.path("properties");

		assertThat(properties.propertyNames()).containsExactly("i", "gameplay", "story");
		assertThat(properties.path("story").path("enum").toString()).isEqualTo("[\"p\",\"n\"]");
	}
}
