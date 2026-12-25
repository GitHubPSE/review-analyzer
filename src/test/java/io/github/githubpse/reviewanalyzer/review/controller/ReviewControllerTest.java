package io.github.githubpse.reviewanalyzer.review.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewListSort;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewPageResponse;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewResponse;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidReviewAspectException;
import io.github.githubpse.reviewanalyzer.review.service.ReviewQueryService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(ReviewController.class)
class ReviewControllerTest {

	@Autowired
	MockMvcTester mvc;

	@MockitoBean
	ReviewQueryService reviewQueryService;

	@Test
	void 파라미터를_생략하면_최신순_첫_페이지_20건() {
		given(reviewQueryService.getReviews(anyLong(), any(), any(), any(), any(), anyInt())).willReturn(page("djE6NTo0Mg"));

		assertThat(mvc.get().uri("/api/games/1/reviews"))
				.hasStatusOk()
				.bodyJson()
				.satisfies(json -> {
					assertThat(json).extractingPath("$.data.nextCursor").isEqualTo("djE6NTo0Mg");
					assertThat(json).extractingPath("$.data.reviews[0].content").isEqualTo("보스가 어렵지만 재밌어요");
					assertThat(json).extractingPath("$.data.reviews[0].aspects.performance").isEqualTo("negative");
					assertThat(json).extractingPath("$.data.steamReviewsUrl")
							.isEqualTo("https://steamcommunity.com/app/1245620/reviews/");
				});

		then(reviewQueryService).should().getReviews(eq(1L), eq(ReviewListSort.RECENT), isNull(), isNull(), isNull(), eq(20));
	}

	@Test
	void 정렬과_커서와_크기를_넘긴다() {
		given(reviewQueryService.getReviews(anyLong(), any(), any(), any(), any(), anyInt())).willReturn(page(null));

		assertThat(mvc.get().uri("/api/games/1/reviews?sort=helpful&cursor=djE6NTo0Mg&size=10")).hasStatusOk();

		then(reviewQueryService).should().getReviews(1L, ReviewListSort.HELPFUL, null, null, "djE6NTo0Mg", 10);
	}

	@ParameterizedTest
	@ValueSource(strings = {"size=0", "size=51", "size=abc", "sort=oldest", "sort=RECENT"})
	void 잘못된_크기나_정렬은_400(String query) {
		assertThat(mvc.get().uri("/api/games/1/reviews?" + query))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("INVALID_REQUEST");
	}

	@Test
	void 항목_조건을_넘긴다() {
		given(reviewQueryService.getReviews(anyLong(), any(), any(), any(), any(), anyInt())).willReturn(page(null));

		assertThat(mvc.get().uri("/api/games/1/reviews?sort=helpful&aspect=performance&value=negative")).hasStatusOk();

		then(reviewQueryService).should().getReviews(1L, ReviewListSort.HELPFUL, "performance", "negative", null, 20);
	}

	@Test
	void 항목_조건이_맞지_않으면_400_INVALID_REQUEST() {
		given(reviewQueryService.getReviews(anyLong(), any(), any(), any(), any(), anyInt()))
				.willThrow(new InvalidReviewAspectException());

		assertThat(mvc.get().uri("/api/games/1/reviews?aspect=performance&value=hard"))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("INVALID_REQUEST");
	}

	@Test
	void 빈_값은_없는_것으로_바꾸지_않고_그대로_넘긴다() {
		given(reviewQueryService.getReviews(anyLong(), any(), any(), any(), any(), anyInt())).willReturn(page(null));

		assertThat(mvc.get().uri("/api/games/1/reviews?aspect=&value=")).hasStatusOk();

		then(reviewQueryService).should().getReviews(1L, ReviewListSort.RECENT, "", "", null, 20);
	}

	@Test
	void 잘못된_커서는_400_INVALID_CURSOR() {
		given(reviewQueryService.getReviews(anyLong(), any(), any(), any(), any(), anyInt())).willThrow(new InvalidCursorException());

		assertThat(mvc.get().uri("/api/games/1/reviews?cursor=broken"))
				.hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("INVALID_CURSOR");
	}

	@Test
	void 없는_게임이면_404() {
		given(reviewQueryService.getReviews(anyLong(), any(), any(), any(), any(), anyInt())).willThrow(new GameNotFoundException(99L));

		assertThat(mvc.get().uri("/api/games/99/reviews"))
				.hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson()
				.extractingPath("$.code").isEqualTo("GAME_NOT_FOUND");
	}

	private ReviewPageResponse page(String nextCursor) {
		ReviewResponse review = new ReviewResponse(42L, true, "보스가 어렵지만 재밌어요", 12, 5,
				Instant.parse("2026-11-01T00:00:00Z"), Map.of("performance", "negative"));
		return new ReviewPageResponse(List.of(review), nextCursor, "https://steamcommunity.com/app/1245620/reviews/");
	}
}
