package io.github.githubpse.reviewanalyzer.collect.parser;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ReleaseDateParserTest {

	@Test
	void 한국어_날짜_문자열을_변환한다() {
		assertThat(ReleaseDateParser.parse("2022년 2월 24일")).isEqualTo(LocalDate.of(2022, 2, 24));
		assertThat(ReleaseDateParser.parse("2012년 8월 21일")).isEqualTo(LocalDate.of(2012, 8, 21));
		assertThat(ReleaseDateParser.parse("2026년 12월 1일")).isEqualTo(LocalDate.of(2026, 12, 1));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"2025년 4분기", "출시 예정", "2026년 2월", "2026년", "2022년 2월 30일", "Feb 24, 2022"})
	void 확정된_날짜가_아니면_null을_반환한다(String text) {
		assertThat(ReleaseDateParser.parse(text)).isNull();
	}
}
