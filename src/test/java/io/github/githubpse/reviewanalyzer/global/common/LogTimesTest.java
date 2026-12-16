package io.github.githubpse.reviewanalyzer.global.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/** 로그 시각은 서버 시간대와 상관없이 한국 시각으로 찍힌다. */
class LogTimesTest {

	@Test
	void UTC_시각을_한국_시각으로_찍는다() {
		assertThat(LogTimes.dateTime(Instant.parse("2026-12-16T22:20:00Z"))).isEqualTo("2026-12-17 07:20:00");
	}

	@Test
	void 같은_한국_날짜면_시각만_다른_날이면_날짜도_붙인다() {
		Instant now = Instant.parse("2026-12-16T16:00:00Z");   // 한국 12-17 01:00
		assertThat(LogTimes.timeOrDate(Instant.parse("2026-12-16T22:20:00Z"), now)).isEqualTo("07:20");
		assertThat(LogTimes.timeOrDate(Instant.parse("2026-12-17T22:20:00Z"), now)).isEqualTo("12-18 07:20");
	}
}
