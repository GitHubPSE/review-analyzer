package io.github.githubpse.reviewanalyzer.global.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * 로그에 찍는 시각을 한국 시각 문자열로 바꾼다. 운영 확인은 한국 시각으로 하므로 Instant 의 UTC(Z) 표기를 쓰지 않는다.
 * 서버 기본 시간대에 기대지 않고 Asia/Seoul 을 직접 쓴다.
 */
public final class LogTimes {

	public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZONE);
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZONE);
	private static final DateTimeFormatter MONTH_DAY_TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZONE);
	private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM-dd").withZone(ZONE);

	private LogTimes() {
	}

	/** 예: 2026-12-17 07:20:00 */
	public static String dateTime(Instant instant) {
		return DATE_TIME.format(instant);
	}

	/** 예: 12-17 */
	public static String monthDay(Instant instant) {
		return MONTH_DAY.format(instant);
	}

	/** 예: 12-17 07:20 */
	public static String monthDayTime(Instant instant) {
		return MONTH_DAY_TIME.format(instant);
	}

	/** now 와 같은 날(한국 날짜)이면 "07:20", 다른 날이면 "12-18 07:20" */
	public static String timeOrDate(Instant instant, Instant now) {
		LocalDate day = instant.atZone(ZONE).toLocalDate();
		return day.equals(now.atZone(ZONE).toLocalDate()) ? TIME.format(instant) : MONTH_DAY_TIME.format(instant);
	}
}
