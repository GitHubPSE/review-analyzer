package io.github.githubpse.reviewanalyzer.review.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 리뷰 목록 v2 커서: 정렬 종류를 담고, 예전 v1·다른 정렬·형식 오류는 받지 않는다. */
class ReviewCursorTest {

	@Test
	void 인코딩한_커서를_같은_정렬로_다시_읽으면_같은_값이다() {
		ReviewCursor cursor = new ReviewCursor(ReviewListSort.HELPFUL, 1234, 98765L);

		String encoded = cursor.encode();

		assertThat(encoded).doesNotContain("=", "+", "/");   // URL 에 그대로 넣을 수 있다
		assertThat(ReviewCursor.decode(encoded, ReviewListSort.HELPFUL)).isEqualTo(cursor);
	}

	@Test
	void 버전과_정렬과_키가_들어_있고_최신순_키는_마이크로초다() {
		long micros = 1_793_491_200_000_003L;   // 2026-11-01T00:00:00.000003Z
		ReviewCursor cursor = new ReviewCursor(ReviewListSort.RECENT, micros, 42L);

		String raw = new String(Base64.getUrlDecoder().decode(cursor.encode()), StandardCharsets.UTF_8);

		assertThat(raw).isEqualTo("v2:recent:1793491200000003:42");
		assertThat(cursor.writtenAt()).isEqualTo(Instant.parse("2026-11-01T00:00:00.000003Z"));
	}

	@Test
	void 정렬이_다른_커서는_InvalidCursorException() {
		String recent = new ReviewCursor(ReviewListSort.RECENT, 1L, 42L).encode();

		assertThatThrownBy(() -> ReviewCursor.decode(recent, ReviewListSort.HELPFUL))
				.isInstanceOf(InvalidCursorException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = {"v1:5:42", "v2:helpful:-1:42", "v2:helpful:abc:42", "v2:oldest:5:42", "v2:helpful:5",
			"v2:helpful:2147483648:42"})
	void 형식이_맞지_않으면_InvalidCursorException(String raw) {
		String cursor = Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> ReviewCursor.decode(cursor, ReviewListSort.HELPFUL))
				.isInstanceOf(InvalidCursorException.class);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "%%%", "not-a-cursor"})
	void base64가_아니거나_비어_있으면_InvalidCursorException(String cursor) {
		assertThatThrownBy(() -> ReviewCursor.decode(cursor, ReviewListSort.RECENT))
				.isInstanceOf(InvalidCursorException.class);
	}
}
