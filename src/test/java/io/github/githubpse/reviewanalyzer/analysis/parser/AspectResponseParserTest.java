package io.github.githubpse.reviewanalyzer.analysis.parser;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.JSON;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.TEST_SPEC;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.chatResponse;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.read;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.v5Result;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.githubpse.reviewanalyzer.analysis.exception.AnalysisResponseException;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpec;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisSpecs;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AspectResponseParserTest {

	static final AnalysisSpec V4 = AnalysisSpecs.ASPECT_V4;
	static final AnalysisSpec V5 = AnalysisSpecs.ASPECT_V5;

	AspectResponseParser parser = new AspectResponseParser(JSON);

	@Test
	void 한_글자_값을_저장_값으로_바꾸고_언급하지_않은_항목은_넣지_않는다() {
		AspectResponseParser.Parsed parsed = parser.parse(read("chat_response.json"), 3, V4);
		assertThat(parsed.ignoredMixed()).isEmpty();

		assertThat(parsed.aspects()).containsExactly(
				Map.of("story", "positive", "performance", "negative", "length", "long"),
				Map.of("gameplay", "positive", "value", "negative", "difficulty", "hard"),
				Map.of());
		assertThat(parsed.usage().promptTokens()).isEqualTo(1240);
		assertThat(parsed.usage().outputTokens()).isEqualTo(43);
		assertThat(parsed.usage().outputDuration()).isEqualTo(Duration.ofSeconds(5));
		assertThat(parsed.usage().outputTokensPerSecond()).isCloseTo(8.6, within(0.001));
	}

	@Test
	void 결과는_번호_순서대로_정리한다() {
		String body = chatResponse("{\"results\":[{\"i\":2,\"sound\":\"p\"},{\"i\":1,\"graphics\":\"n\"}]}");

		assertThat(parser.parse(body, 2, V4).aspects())
				.containsExactly(Map.of("graphics", "negative"), Map.of("sound", "positive"));
	}

	@Test
	void 평가형에_mixed가_오면_그_항목만_버리고_항목별로_센다() {
		String body = chatResponse("""
				{"results":[{"i":1,"story":"m","graphics":"p","length":"m"},{"i":2,"story":"m","service":"m"}]}""");

		AspectResponseParser.Parsed parsed = parser.parse(body, 2, V4);

		// 분량(length)의 m 은 medium 이라 그대로 저장한다
		assertThat(parsed.aspects()).containsExactly(Map.of("graphics", "positive", "length", "medium"), Map.of());
		assertThat(parsed.ignoredMixed()).containsExactly(Map.entry("service", 1), Map.entry("story", 2));
	}

	@Test
	void 운영_서비스_항목도_평가형_값으로_바꾼다() {
		String body = chatResponse("{\"results\":[{\"i\":1,\"service\":\"n\",\"performance\":\"n\"}]}");

		assertThat(parser.parse(body, 1, V4).aspects())
				.containsExactly(Map.of("service", "negative", "performance", "negative"));
	}

	@Test
	void 출력_길이_상한에_걸려_잘린_응답은_실패다() {
		assertThatThrownBy(() -> parser.parse(read("chat_response_length.json"), 2, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("num_predict");
	}

	@Test
	void 결과_수가_묶음_크기와_다르면_실패다() {
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1}]}"), 2, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("결과 수 1건, 묶음 2건");
	}

	@Test
	void 번호가_겹치거나_범위_밖이면_실패다() {
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1},{\"i\":1}]}"), 2, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("중복");
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1},{\"i\":3}]}"), 2, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("범위 밖");
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"story\":\"p\"}]}"), 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("번호(i)");
	}

	@Test
	void 모르는_항목이나_정해지지_않은_값이면_실패다() {
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1,\"music\":\"p\"}]}"), 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("모르는 항목: music");
		// 난이도에 평가형 값(p)을 쓰면 안 된다
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1,\"difficulty\":\"p\"}]}"), 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("difficulty");
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1,\"story\":\"positive\"}]}"), 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("정해지지 않은 값");
	}

	@Test
	void v4_응답에_x나_재미가_오면_실패다() {
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1,\"story\":\"x\"}]}"), 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("정해지지 않은 값");
		assertThatThrownBy(() -> parser.parse(chatResponse("{\"results\":[{\"i\":1,\"fun\":\"p\"}]}"), 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("모르는 항목: fun");
	}

	@Test
	void v5_응답의_x는_버리고_모두_x인_리뷰도_성공이다() {
		String body = v5Response(v5Result(1, Map.of("fun", "p", "service", "n")), v5Result(2, Map.of()));

		AspectResponseParser.Parsed parsed = parser.parse(body, 2, V5);

		assertThat(parsed.aspects()).containsExactly(Map.of("fun", "positive", "service", "negative"), Map.of());
		assertThat(parsed.ignoredMixed()).isEmpty();
	}

	@Test
	void v5_응답에_mixed가_오면_그_항목만_버리고_센다() {
		AspectResponseParser.Parsed parsed = parser.parse(
				v5Response(v5Result(1, Map.of("fun", "p", "story", "m"))), 1, V5);

		assertThat(parsed.aspects()).containsExactly(Map.of("fun", "positive"));
		assertThat(parsed.ignoredMixed()).containsExactly(Map.entry("story", 1));
	}

	@Test
	void v5_응답에_항목이_빠지거나_없는_항목이_오면_실패다() {
		String full = v5Result(1, Map.of("fun", "p"));

		assertThatThrownBy(() -> parser.parse(v5Response(full.replace(",\"gameplay\":\"x\"", "")), 1, V5))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("빠진 항목: gameplay");
		assertThatThrownBy(() -> parser.parse(v5Response(full.replace("}", ",\"difficulty\":\"h\"}")), 1, V5))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("모르는 항목: difficulty");
		assertThatThrownBy(() -> parser.parse(v5Response(full.replace("\"p\"", "\"y\"")), 1, V5))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("정해지지 않은 값: fun");
	}

	private static String v5Response(String... results) {
		return chatResponse("{\"results\":[" + String.join(",", results) + "]}");
	}

	@Test
	void 내용이_JSON이_아니면_실패다() {
		assertThatThrownBy(() -> parser.parse(chatResponse("스토리가 좋습니다"), 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("JSON 파싱 실패");
		assertThatThrownBy(() -> parser.parse("", 1, V4)).isInstanceOf(AnalysisResponseException.class);
		assertThatThrownBy(() -> parser.parse("{\"done\":true}", 1, V4))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("message.content");
	}

	@Test
	void 그_버전_규격에_없는_항목이_오면_묶음_실패다() {
		String body = chatResponse("{\"results\":[{\"i\":1,\"story\":\"p\",\"graphics\":\"n\"}]}");

		assertThat(parser.parse(body, 1, V4).aspects()).containsExactly(Map.of("story", "positive", "graphics", "negative"));
		assertThatThrownBy(() -> parser.parse(body, 1, TEST_SPEC))
				.isInstanceOf(AnalysisResponseException.class).hasMessageContaining("모르는 항목: graphics");
		assertThat(parser.parse(chatResponse("{\"results\":[{\"i\":1,\"story\":\"p\"}]}"), 1, TEST_SPEC).aspects())
				.containsExactly(Map.of("story", "positive"));
	}
}
