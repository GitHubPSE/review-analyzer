package io.github.githubpse.reviewanalyzer.collect.parser;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * release_date.date ("2022년 2월 24일") → LocalDate.
 * "2025년 4분기", "출시 예정" 처럼 날짜가 확정되지 않은 문자열은 null.
 */
public final class ReleaseDateParser {

	private static final DateTimeFormatter KOREAN_DATE =
			DateTimeFormatter.ofPattern("uuuu년 M월 d일").withResolverStyle(ResolverStyle.STRICT);

	private ReleaseDateParser() {
	}

	public static LocalDate parse(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(text.trim(), KOREAN_DATE);
		} catch (DateTimeParseException e) {
			return null;
		}
	}
}
