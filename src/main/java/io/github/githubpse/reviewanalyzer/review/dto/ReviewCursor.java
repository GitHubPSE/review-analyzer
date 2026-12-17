package io.github.githubpse.reviewanalyzer.review.dto;

import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 리뷰 목록 키셋 커서: 정렬 종류와 마지막으로 받은 리뷰의 정렬 키(key, id).
 * key 는 최신순이면 작성 시각(written_at)의 epoch 마이크로초(DB 정밀도와 같다), 도움이 됨 순이면 votes_up 이다.
 * 바깥에는 "v2:{정렬}:{key}:{id}" 를 base64url(패딩 없음)로 감싼 문자열로 준다. 클라이언트는 해석하지 않고 그대로 돌려보낸다.
 * 앞의 v2 는 형식 버전이다. 예전 v1(정렬 종류 없음) 커서와 요청 정렬이 다른 커서는 받지 않는다.
 */
public record ReviewCursor(ReviewListSort sort, long key, long id) {

	private static final String VERSION = "v2";
	private static final Pattern FORMAT = Pattern.compile("v2:([a-z]+):(\\d{1,18}):(\\d{1,18})");

	public static ReviewCursor of(Review review, ReviewListSort sort) {
		long key = switch (sort) {
			case RECENT -> ChronoUnit.MICROS.between(Instant.EPOCH, review.getWrittenAt());
			case HELPFUL -> review.getVotesUp();
		};
		return new ReviewCursor(sort, key, review.getId());
	}

	/** 최신순 키를 작성 시각으로 */
	public Instant writtenAt() {
		return Instant.EPOCH.plus(key, ChronoUnit.MICROS);
	}

	/** 도움이 됨 순 키를 votes_up 으로 */
	public int votesUp() {
		return Math.toIntExact(key);
	}

	public String encode() {
		String raw = VERSION + ":" + sort.value() + ":" + key + ":" + id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * @param expected 이번 요청의 정렬. 커서의 정렬과 다르면 받지 않는다
	 * @throws InvalidCursorException 형식이 맞지 않거나(예전 v1 포함) 정렬이 다르면
	 */
	public static ReviewCursor decode(String cursor, ReviewListSort expected) {
		String raw;
		try {
			raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			throw new InvalidCursorException();
		}
		Matcher matcher = FORMAT.matcher(raw);
		if (!matcher.matches() || !expected.value().equals(matcher.group(1))) {
			throw new InvalidCursorException();
		}
		long key = Long.parseLong(matcher.group(2));
		if (expected == ReviewListSort.HELPFUL && key > Integer.MAX_VALUE) {
			throw new InvalidCursorException();
		}
		return new ReviewCursor(expected, key, Long.parseLong(matcher.group(3)));
	}
}
