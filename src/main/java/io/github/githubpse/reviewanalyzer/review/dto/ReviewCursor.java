package io.github.githubpse.reviewanalyzer.review.dto;

import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 리뷰 목록 키셋 커서: 마지막으로 받은 리뷰의 정렬 키(votes_up, id).
 * 바깥에는 "v1:{votesUp}:{id}" 를 base64url(패딩 없음)로 감싼 문자열로 준다. 클라이언트는 해석하지 않고 그대로 돌려보낸다.
 * 앞의 v1 은 정렬 기준이 바뀌었을 때 예전 커서를 구분하기 위한 버전이다.
 */
public record ReviewCursor(int votesUp, long id) {

	private static final String VERSION = "v1";
	private static final Pattern FORMAT = Pattern.compile("v1:(\\d{1,9}):(\\d{1,18})");

	public static ReviewCursor of(Review review) {
		return new ReviewCursor(review.getVotesUp(), review.getId());
	}

	public String encode() {
		String raw = VERSION + ":" + votesUp + ":" + id;
		return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
	}

	/** @throws InvalidCursorException 형식이 맞지 않으면 */
	public static ReviewCursor decode(String cursor) {
		String raw;
		try {
			raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			throw new InvalidCursorException();
		}
		Matcher matcher = FORMAT.matcher(raw);
		if (!matcher.matches()) {
			throw new InvalidCursorException();
		}
		return new ReviewCursor(Integer.parseInt(matcher.group(1)), Long.parseLong(matcher.group(2)));
	}
}
