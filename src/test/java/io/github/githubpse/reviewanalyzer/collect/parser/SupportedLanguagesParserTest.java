package io.github.githubpse.reviewanalyzer.collect.parser;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.collect.parser.SupportedLanguagesParser.KoreanSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SupportedLanguagesParserTest {

	private static final String LEGEND = "<br><strong>*</strong>음성이 지원되는 언어";

	@ParameterizedTest(name = "[{index}] {0} → 자막={1}, 음성={2}")
	@CsvSource(delimiter = '|', value = {
			"영어<strong>*</strong>, 한국어, 일본어          | true  | false",
			"영어<strong>*</strong>, 한국어<strong>*</strong> | true  | true",
			"영어<strong>*</strong>, 일본어<strong>*</strong> | false | false",
			"English<strong>*</strong>, Korean<strong>*</strong> | true | true",
			"한국어                                           | true  | false",
	})
	void 한국어_자막과_음성_지원_여부를_파싱한다(String languages, boolean text, boolean voice) {
		KoreanSupport result = SupportedLanguagesParser.parseKorean(languages.trim() + LEGEND);

		assertThat(result.text()).isEqualTo(text);
		assertThat(result.voice()).isEqualTo(voice);
	}

	@Test
	void 범례의_별표는_음성_지원으로_보지_않는다() {
		KoreanSupport result = SupportedLanguagesParser.parseKorean("영어, 한국어<br/><strong>*</strong>음성이 지원되는 언어");

		assertThat(result.text()).isTrue();
		assertThat(result.voice()).isFalse();
	}

	@Test
	void 필드가_없으면_알_수_없음으로_null을_반환한다() {
		KoreanSupport result = SupportedLanguagesParser.parseKorean(null);

		assertThat(result.text()).isNull();
		assertThat(result.voice()).isNull();
	}
}
