package io.github.githubpse.reviewanalyzer.review.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ReviewCursorTest {

	@Test
	void 인코딩한_커서를_다시_읽으면_같은_값이다() {
		ReviewCursor cursor = new ReviewCursor(1234, 98765L);

		String encoded = cursor.encode();

		assertThat(encoded).doesNotContain("=", "+", "/");   // URL 에 그대로 넣을 수 있다
		assertThat(ReviewCursor.decode(encoded)).isEqualTo(cursor);
	}

	@Test
	void 버전과_정렬_키가_들어_있다() {
		String raw = new String(Base64.getUrlDecoder().decode(new ReviewCursor(5, 42L).encode()), StandardCharsets.UTF_8);

		assertThat(raw).isEqualTo("v1:5:42");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "%%%", "not-a-cursor", "djI6NTo0Mg", "djE6LTE6NDI", "djE6YWJjOjQy"})
	void 형식이_맞지_않으면_InvalidCursorException(String cursor) {
		// djI6NTo0Mg = "v2:5:42"(다른 버전), djE6LTE6NDI = "v1:-1:42"(음수), djE6YWJjOjQy = "v1:abc:42"
		assertThatThrownBy(() -> ReviewCursor.decode(cursor)).isInstanceOf(InvalidCursorException.class);
	}
}
